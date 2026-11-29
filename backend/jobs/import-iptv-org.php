<?php
declare(strict_types=1);

/**
 * NorthStream — iptv-org importer (plan §6, §17 Phase 3).
 *
 * CLI only. Run from cron on the host:
 *   /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-iptv-org.php
 *
 * Upstream (iptv-org static JSON API on GitHub Pages, no key — verified
 * live 2026-11-29, all HTTP 200):
 *   https://iptv-org.github.io/api/channels.json   (~8.0 MB, 31,976 rows)
 *   https://iptv-org.github.io/api/feeds.json      (~8.1 MB, 45,570 rows)
 *   https://iptv-org.github.io/api/streams.json    (~4.1 MB, 19,426 rows)
 *   https://iptv-org.github.io/api/logos.json      (~5.8 MB, 35,811 rows)
 *   https://iptv-org.github.io/api/blocklist.json  (~80 KB, 776 rows)
 *
 * Field shapes (verified 2026-11-29):
 *   channels: {id, name, alt_names[], network, country, categories[],
 *              is_nsfw, closed, replaced_by, website}
 *     NOTE: channels.json carries NO language field. English is decided
 *     from feeds.json (a feed whose languages[] contains "eng").
 *   feeds:    {channel, id, name, alt_names[], is_main, broadcast_area[],
 *              timezones[], languages[], format}
 *   streams:  {channel, feed, title, url, quality, labels[],
 *              user_agent, referrer}  (channel/feed may be null)
 *   logos:    {channel, feed, in_use, width, height, format, url}
 *   blocklist:{channel, reason, ref}
 *
 * Filter (applied in memory, before any INSERT):
 *   country CA or US, is_nsfw is false, not in blocklist.json, not
 *   closed upstream, and at least one feed with language "eng".
 *   On 2026-11-29 data that yields ~4,700 channels, ~2,709 streams,
 *   ~5,700 logos (CA 652 / US 5,246 channels before filtering).
 *
 * APPROVAL BOUNDARY (mandatory, plan §5/§6): imported streams are
 * inserted WITHOUT the status / approval_status columns, so the schema
 * defaults apply: approval_status='unapproved', status='disabled'.
 * The importer NEVER writes to stream_approvals and NEVER sets a
 * stream to approved/active. Import never authorizes.
 *
 * BLOCKLIST + NSFW (mandatory): blocklisted IDs are stored in the
 * `blocklist` table (migration 003-phase3.sql) and are never inserted
 * as channels; a channel that becomes blocklisted or NSFW upstream is
 * set status='excluded' in the enforce stage. See DEPLOY.md Phase 3
 * for the copy-paste verification queries (counts must be 0).
 *
 * CHUNKED + RESUMABLE: the run is a row in the `jobs` table
 * (job_name='import-iptv-org'); its JSON payload holds the current
 * stage, the offset inside the current stage's file, per-stage counts
 * and the cache directory. Each chunk (default 500 records) commits
 * in its own transaction and the checkpoint is saved immediately, so
 * an interrupted run resumes from the last checkpoint on the next
 * cron invocation — never from zero. Each invocation processes at
 * most --max-chunks chunks (default 20) and then exits 0; the next
 * cron run continues. A run that finished successfully less than
 * 24 hours ago is skipped (use --force to re-run sooner, --fresh to
 * discard the checkpoint and start over).
 *
 * A flock on a lock file in the system temp dir prevents two imports
 * running at once. Upstream files are downloaded once per run into
 * the cache dir and reused across invocations; a failed fetch or a
 * suspiciously small file fails the run WITHOUT touching stored data.
 *
 * Usage:
 *   php import-iptv-org.php [--fresh] [--force] [--max-chunks=N]
 *       [--cache-dir=PATH] [--help]
 *   --max-chunks=0 means no per-invocation limit.
 */

const NS_IPTV_BASE = 'https://iptv-org.github.io/api/';
const NS_IPTV_FILES = ['channels', 'feeds', 'streams', 'logos', 'blocklist'];
const NS_IPTV_CHUNK_SIZE = 500;
const NS_IPTV_MIN_COUNTS = [
    'channels' => 10000, 'feeds' => 10000, 'streams' => 5000,
    'logos' => 5000, 'blocklist' => 100,
];
const NS_IPTV_JOB = 'import-iptv-org';
const NS_IPTV_RERUN_HOURS = 24;

// --- bootstrap ------------------------------------------------------------
$bootstrapCandidates = [
    __DIR__ . '/../src/bootstrap.php',
    '/home/xdhb2564/northstream-src/bootstrap.php',
    dirname(__DIR__) . '/src/bootstrap.php',
];
$bootstrapped = false;
foreach ($bootstrapCandidates as $candidate) {
    if (is_file($candidate)) {
        require_once $candidate;
        $bootstrapped = true;
        break;
    }
}
if (!$bootstrapped) {
    fwrite(STDERR, "import-iptv-org: cannot find src/bootstrap.php\n");
    exit(1);
}

$options = getopt('', ['fresh', 'force', 'max-chunks:', 'cache-dir:', 'help']);
if (isset($options['help'])) {
    echo "Usage: php import-iptv-org.php [--fresh] [--force] [--max-chunks=N]"
        . " [--cache-dir=PATH]\n";
    echo "  --fresh       discard any checkpoint and start a new run\n";
    echo "  --force       re-run even if a run finished < 24h ago\n";
    echo "  --max-chunks  chunks per invocation (default 20, 0 = unlimited)\n";
    echo "  --cache-dir   where upstream JSON is cached (default: host cache dir)\n";
    exit(0);
}
$fresh = isset($options['fresh']);
$force = isset($options['force']);
$maxChunks = isset($options['max-chunks']) ? (int) $options['max-chunks'] : 20;
$cacheDir = (string) ($options['cache-dir'] ?? getenv('NS_IPTV_CACHE_DIR') ?: '');
if ($cacheDir === '') {
    $cacheDir = is_dir('/home/xdhb2564/northstream-cache')
        ? '/home/xdhb2564/northstream-cache/iptv-org'
        : rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-iptv-org';
}

function nsOut(string $msg): void
{
    echo '[' . gmdate('Y-m-d H:i:s') . '] ' . $msg . "\n";
}

function nsFail(PDO $pdo, ?int $jobId, string $msg, array $payload): int
{
    nsOut('FAILED: ' . $msg);
    if ($jobId !== null) {
        $payload['message'] = $msg;
        Db::exec(
            "UPDATE jobs SET state = 'failed', finished_at = NOW(), message = ?,"
            . ' payload = ? WHERE id = ?',
            [$msg, json_encode($payload, JSON_UNESCAPED_SLASHES), $jobId]
        );
    }
    try {
        Logger::log($pdo, 'error', 'import.iptv_org_failed', ['message' => $msg]);
    } catch (Throwable) {
        // Logging must never mask the failure.
    }
    return 1;
}

// --- single-instance lock -------------------------------------------------
$lockFile = rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-import-iptv-org.lock';
$lockFh = fopen($lockFile, 'c');
if ($lockFh === false || !flock($lockFh, LOCK_EX | LOCK_NB)) {
    fwrite(STDERR, "import-iptv-org: another import is already running\n");
    exit(2);
}

try {
    $pdo = Db::pdo();
    $exit = runImport($pdo, $fresh, $force, $maxChunks, $cacheDir);
    exit($exit);
} catch (Throwable $e) {
    fwrite(STDERR, 'import-iptv-org: ' . $e->getMessage() . "\n");
    try {
        Logger::log(Db::pdo(), 'error', 'import.iptv_org_exception', ['message' => $e->getMessage()]);
    } catch (Throwable) {
        // Never mask the original error.
    }
    exit(1);
} finally {
    flock($lockFh, LOCK_UN);
    fclose($lockFh);
}

/** @return int process exit code */
function runImport(PDO $pdo, bool $fresh, bool $force, int $maxChunks, string $cacheDir): int
{
    // --- resume or start ---------------------------------------------------
    $job = null;
    if (!$fresh) {
        $job = Db::fetchOne(
            'SELECT id, payload, state, finished_at FROM jobs WHERE job_name = ?'
            . ' ORDER BY id DESC LIMIT 1',
            [NS_IPTV_JOB]
        );
    }
    $payload = [];
    $jobId = null;
    if ($job !== null && $job['payload'] !== null && $job['payload'] !== '') {
        $decoded = json_decode((string) $job['payload'], true);
        if (is_array($decoded)) {
            $payload = $decoded;
        }
    }
    $state = (string) ($job['state'] ?? '');
    if ($job !== null && $state === 'done' && !$force && !$fresh) {
        $finishedAt = strtotime((string) ($job['finished_at'] ?? ''));
        if ($finishedAt !== false && (time() - $finishedAt) < NS_IPTV_RERUN_HOURS * 3600) {
            nsOut('Last successful run finished less than ' . NS_IPTV_RERUN_HOURS
                . 'h ago; skipping (use --force to re-run).');
            return 0;
        }
    }

    if ($job === null || $state === 'done' || $fresh) {
        $payload = [
            'stage' => 'fetch', 'offset' => 0, 'cache_dir' => $cacheDir,
            'counts' => [], 'source_id' => null, 'started' => gmdate('Y-m-d H:i:s'),
            'message' => '',
        ];
        Db::exec(
            "INSERT INTO jobs (job_name, payload, state, attempts, started_at)"
            . " VALUES (?, ?, 'running', 0, NOW())",
            [NS_IPTV_JOB, json_encode($payload, JSON_UNESCAPED_SLASHES)]
        );
        $jobId = (int) $pdo->lastInsertId();
        nsOut('Started new import run (job #' . $jobId . ').');
    } else {
        $jobId = (int) $job['id'];
        $payload['cache_dir'] = $cacheDir;
        Db::exec(
            "UPDATE jobs SET state = 'running', attempts = attempts + 1,"
            . ' started_at = NOW(), finished_at = NULL WHERE id = ?',
            [$jobId]
        );
        nsOut('Resuming job #' . $jobId . ' at stage '
            . (string) ($payload['stage'] ?? '?') . ' offset '
            . (int) ($payload['offset'] ?? 0) . '.');
    }

    $save = static function (array $p) use ($pdo, $jobId): void {
        Db::exec(
            'UPDATE jobs SET payload = ?, message = ? WHERE id = ?',
            [
                json_encode($p, JSON_UNESCAPED_SLASHES),
                (string) ($p['message'] ?? ''),
                $jobId,
            ]
        );
    };

    // The iptv-org source row (pending approval; NEVER approved here).
    $sourceId = ensureSource($pdo);
    $payload['source_id'] = $sourceId;
    $save($payload);

    $chunksLeft = $maxChunks; // 0 = unlimited
    $stages = ['fetch', 'channels', 'feeds', 'streams', 'logos', 'enforce', 'duplicates', 'done'];
    $stageIndex = array_search((string) ($payload['stage'] ?? 'fetch'), $stages, true);
    if ($stageIndex === false) {
        $stageIndex = 0;
    }

    for (; $stageIndex < count($stages); $stageIndex++) {
        $stage = $stages[$stageIndex];
        $payload['stage'] = $stage;
        $payload['offset'] = (int) ($payload['offset'] ?? 0);
        $save($payload);

        if ($stage === 'done') {
            break;
        }
        if ($stage === 'fetch') {
            $ok = stageFetch($pdo, $payload, $cacheDir);
            if ($ok !== true) {
                return nsFail($pdo, $jobId, (string) $ok, $payload);
            }
            $payload['stage'] = 'channels';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }
        if ($stage === 'enforce') {
            stageEnforce($pdo, $payload);
            $payload['stage'] = 'duplicates';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }
        if ($stage === 'duplicates') {
            $found = DuplicateDetector::detect($pdo);
            $payload['counts']['duplicates_new'] = $found;
            nsOut('Duplicate detection: ' . json_encode($found, JSON_UNESCAPED_SLASHES));
            $payload['stage'] = 'done';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }

        // Chunked data stages: channels / feeds / streams / logos.
        while (true) {
            if ($chunksLeft !== 0 && $chunksLeft <= 0) {
                nsOut('Chunk budget reached; progress saved at stage ' . $stage
                    . ' offset ' . (int) $payload['offset']
                    . '. Next cron run resumes here.');
                return 0;
            }
            $result = stageChunk($pdo, $stage, $payload, $cacheDir);
            if (is_string($result)) {
                return nsFail($pdo, $jobId, $result, $payload);
            }
            [$advanced, $finished] = $result;
            $payload['offset'] += $advanced;
            $save($payload);
            if ($chunksLeft > 0) {
                $chunksLeft--;
            }
            if ($finished) {
                nsOut('Stage ' . $stage . ' complete ('
                    . (int) ($payload['counts'][$stage]['processed'] ?? 0) . ' processed).');
                $payload['stage'] = $stages[$stageIndex + 1];
                $payload['offset'] = 0;
                $save($payload);
                break;
            }
        }
    }

    // --- done ---------------------------------------------------------------
    Db::exec(
        "UPDATE jobs SET state = 'done', finished_at = NOW(), message = ?, payload = ? WHERE id = ?",
        [
            'Import complete.',
            json_encode($payload, JSON_UNESCAPED_SLASHES),
            $jobId,
        ]
    );
    Db::exec(
        "UPDATE sources SET last_import = NOW(), import_status = 'done' WHERE id = ?",
        [$sourceId]
    );
    Logger::log($pdo, 'info', 'import.iptv_org_done', [
        'job_id' => $jobId, 'counts' => $payload['counts'] ?? [],
    ]);
    nsOut('Import complete. Counts: ' . json_encode($payload['counts'] ?? [], JSON_UNESCAPED_SLASHES));
    return 0;
}

/** Ensure the iptv-org source row exists (approval_status stays 'pending'). */
function ensureSource(PDO $pdo): int
{
    $row = Db::fetchOne(
        "SELECT id FROM sources WHERE type = 'iptv-org' AND name = 'iptv-org' LIMIT 1"
    );
    if ($row !== null) {
        return (int) $row['id'];
    }
    Db::exec(
        'INSERT INTO sources (name, type, url, attribution)'
        . ' VALUES (?, ?, ?, ?)',
        [
            'iptv-org',
            'iptv-org',
            'https://iptv-org.github.io/api/',
            'iptv-org — channel/stream metadata, CC0 public-domain data. '
            . 'Imported streams are discovery/metadata only and stay unapproved '
            . 'and disabled until a documented authorization basis exists.',
        ]
    );
    return (int) $pdo->lastInsertId();
}

/** Download all five upstream files into the cache dir; validate them. */
function stageFetch(PDO $pdo, array &$payload, string $cacheDir): bool|string
{
    if (!is_dir($cacheDir) && !mkdir($cacheDir, 0750, true) && !is_dir($cacheDir)) {
        return 'Cannot create cache directory: ' . $cacheDir;
    }
    foreach (NS_IPTV_FILES as $name) {
        $url = NS_IPTV_BASE . $name . '.json';
        $path = $cacheDir . '/' . $name . '.json';
        nsOut('Fetching ' . $url);
        $body = fetchUrl($url);
        if ($body === null) {
            return 'Failed to fetch ' . $url . ' (no response / HTTP error). Stored data untouched.';
        }
        $decoded = json_decode($body, true);
        if (!is_array($decoded)) {
            return 'Invalid JSON from ' . $url . '. Stored data untouched.';
        }
        $min = NS_IPTV_MIN_COUNTS[$name] ?? 0;
        if (count($decoded) < $min) {
            return 'Suspiciously small ' . $name . '.json (' . count($decoded)
                . ' rows, expected >= ' . $min . '). Stored data untouched.';
        }
        if (file_put_contents($path, $body) === false) {
            return 'Cannot write cache file: ' . $path;
        }
        $payload['counts']['fetched'][$name] = count($decoded);
    }
    // Derived per-run files must be recomputed from the fresh downloads.
    @unlink($cacheDir . '/eligible-ids.json');
    @unlink($cacheDir . '/channel-languages.json');
    // Blocklist is small: store it in the DB now (REPLACE), so the
    // verification queries in DEPLOY.md can JOIN against it.
    $blocklist = loadCacheJson($cacheDir, 'blocklist');
    if (!is_array($blocklist)) {
        return 'Cannot read cached blocklist.json.';
    }
    $pdo->beginTransaction();
    try {
        $pdo->exec('DELETE FROM blocklist');
        $stmt = $pdo->prepare(
            'INSERT INTO blocklist (channel_id, reason, ref) VALUES (?, ?, ?)'
            . ' ON DUPLICATE KEY UPDATE reason = VALUES(reason), ref = VALUES(ref)'
        );
        // Upstream blocklist.json repeats some channel ids (e.g.
        // 'AstroPremierLeague.my' appears twice) — a plain INSERT
        // dies with 1062 on the PRIMARY KEY and fails the whole run.
        // Dedupe in PHP (first occurrence wins) and keep
        // ON DUPLICATE KEY UPDATE as the backstop, so a repeat can
        // never fail the run again.
        $seen = [];
        $stored = 0;
        foreach ($blocklist as $entry) {
            if (!is_array($entry) || empty($entry['channel'])) {
                continue;
            }
            $channelId = (string) $entry['channel'];
            if (isset($seen[$channelId])) {
                continue;
            }
            $seen[$channelId] = true;
            $stmt->execute([
                $channelId,
                isset($entry['reason']) ? (string) $entry['reason'] : null,
                isset($entry['ref']) ? (string) $entry['ref'] : null,
            ]);
            $stored++;
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'Failed to store blocklist: ' . $e->getMessage();
    }
    $payload['counts']['blocklist_stored'] = $stored;
    nsOut('Fetched all upstream files; blocklist stored (' . $stored . ' entries).');
    return true;
}

/** Fetch a URL with a timeout; return the body or null on any failure. */
function fetchUrl(string $url): ?string
{
    $context = stream_context_create([
        'http' => [
            'method' => 'GET',
            'timeout' => 60,
            'header' => "User-Agent: NorthStream-importer/1.0\r\nAccept: application/json\r\n",
            'ignore_errors' => true,
        ],
        'ssl' => ['verify_peer' => true, 'verify_peer_name' => true],
    ]);
    $body = @file_get_contents($url, false, $context);
    if ($body === false || $body === '') {
        return null;
    }
    $status = 0;
    foreach ($http_response_header ?? [] as $header) {
        if (preg_match('#^HTTP/\S+\s+(\d{3})#', $header, $m)) {
            $status = (int) $m[1];
        }
    }
    return $status === 200 ? $body : null;
}

/** @return array<int,mixed>|null */
function loadCacheJson(string $cacheDir, string $name): ?array
{
    $raw = @file_get_contents($cacheDir . '/' . $name . '.json');
    if ($raw === false) {
        return null;
    }
    $decoded = json_decode($raw, true);
    return is_array($decoded) ? $decoded : null;
}

/**
 * Process one chunk of a data stage.
 * @return array{int,bool}|string  [records advanced, stage finished] or error
 */
function stageChunk(PDO $pdo, string $stage, array &$payload, string $cacheDir): array|string
{
    $offset = (int) ($payload['offset'] ?? 0);
    $counts = &$payload['counts'][$stage];
    if (!is_array($counts)) {
        $counts = ['processed' => 0, 'inserted' => 0, 'updated' => 0, 'skipped' => 0];
    }

    if ($stage === 'channels') {
        return chunkChannels($pdo, $payload, $cacheDir, $offset, $counts);
    }
    if ($stage === 'feeds') {
        return chunkFeeds($pdo, $payload, $cacheDir, $offset, $counts);
    }
    if ($stage === 'streams') {
        return chunkStreams($pdo, $payload, $cacheDir, $offset, $counts);
    }
    if ($stage === 'logos') {
        return chunkLogos($pdo, $payload, $cacheDir, $offset, $counts);
    }
    return 'Unknown stage: ' . $stage;
}

/** Eligible channel IDs, from channels + feeds + blocklist (computed once). */
function eligibleChannelIds(string $cacheDir): array
{
    $channels = loadCacheJson($cacheDir, 'channels');
    $feeds = loadCacheJson($cacheDir, 'feeds');
    $blocklist = loadCacheJson($cacheDir, 'blocklist');
    if (!is_array($channels) || !is_array($feeds) || !is_array($blocklist)) {
        return [];
    }
    $blocked = [];
    foreach ($blocklist as $entry) {
        if (is_array($entry) && !empty($entry['channel'])) {
            $blocked[(string) $entry['channel']] = true;
        }
    }
    $hasEng = [];
    foreach ($feeds as $feed) {
        if (!is_array($feed) || empty($feed['channel'])) {
            continue;
        }
        foreach ((array) ($feed['languages'] ?? []) as $lang) {
            if (strtolower((string) $lang) === 'eng') {
                $hasEng[(string) $feed['channel']] = true;
                break;
            }
        }
    }
    $eligible = [];
    foreach ($channels as $ch) {
        if (!is_array($ch) || empty($ch['id'])) {
            continue;
        }
        $id = (string) $ch['id'];
        if (($ch['country'] ?? null) !== 'CA' && ($ch['country'] ?? null) !== 'US') {
            continue;
        }
        if (!empty($ch['is_nsfw']) || isset($blocked[$id]) || !empty($ch['closed'])) {
            continue;
        }
        if (empty($hasEng[$id])) {
            continue;
        }
        $eligible[$id] = true;
    }
    return $eligible;
}

/** Languages per channel, unioned across its feeds (for channels.languages). */
function channelLanguages(string $cacheDir): array
{
    $feeds = loadCacheJson($cacheDir, 'feeds');
    $out = [];
    if (!is_array($feeds)) {
        return $out;
    }
    foreach ($feeds as $feed) {
        if (!is_array($feed) || empty($feed['channel'])) {
            continue;
        }
        foreach ((array) ($feed['languages'] ?? []) as $lang) {
            $lang = strtolower(trim((string) $lang));
            if ($lang !== '') {
                $out[(string) $feed['channel']][$lang] = true;
            }
        }
    }
    $result = [];
    foreach ($out as $channelId => $langs) {
        $result[$channelId] = array_values(array_keys($langs));
    }
    return $result;
}

/** Map iptv_org_id => internal channel id (all rows, any status). */
function channelIdMap(PDO $pdo): array
{
    $map = [];
    foreach (Db::fetchAll('SELECT id, iptv_org_id FROM channels WHERE iptv_org_id IS NOT NULL') as $row) {
        $map[(string) $row['iptv_org_id']] = (int) $row['id'];
    }
    return $map;
}

/** Map "channelId|feedId" => internal feed id. */
function feedIdMap(PDO $pdo): array
{
    $map = [];
    foreach (Db::fetchAll('SELECT id, channel_id, feed_id FROM feeds') as $row) {
        $map[(int) $row['channel_id'] . '|' . (string) ($row['feed_id'] ?? '')] = (int) $row['id'];
    }
    return $map;
}

/** @return array{int,bool}|string */
function chunkChannels(PDO $pdo, array &$payload, string $cacheDir, int $offset, array &$counts): array|string
{
    $channels = loadCacheJson($cacheDir, 'channels');
    if (!is_array($channels)) {
        return 'Cannot read cached channels.json.';
    }
    $eligible = null;
    $eligiblePath = $cacheDir . '/eligible-ids.json';
    if (is_file($eligiblePath)) {
        $raw = @file_get_contents($eligiblePath);
        $ids = $raw === false ? [] : (array) json_decode($raw, true);
        $eligible = array_fill_keys(array_map('strval', $ids), true);
    }
    if ($eligible === null || $eligible === []) {
        $eligible = eligibleChannelIds($cacheDir);
        if ($eligible === []) {
            return 'Eligibility computation returned no channels; refusing to proceed.';
        }
        // Persist the eligible set once so later stages (and later
        // chunks) need no re-computation over the raw files.
        file_put_contents($eligiblePath, (string) json_encode(array_keys($eligible)));
    }
    $languagesPath = $cacheDir . '/channel-languages.json';
    if (is_file($languagesPath)) {
        $raw = @file_get_contents($languagesPath);
        $languages = $raw === false ? [] : (array) json_decode($raw, true);
    } else {
        $languages = channelLanguages($cacheDir);
        file_put_contents($languagesPath, (string) json_encode($languages));
    }
    $slice = array_slice($channels, $offset, NS_IPTV_CHUNK_SIZE);

    $pdo->beginTransaction();
    try {
        $upsert = $pdo->prepare(
            'INSERT INTO channels (iptv_org_id, name, alt_names, network, country,'
            . ' categories, languages, is_nsfw, website)'
            . ' VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)'
            . ' ON DUPLICATE KEY UPDATE name = VALUES(name),'
            . ' alt_names = VALUES(alt_names), network = VALUES(network),'
            . ' country = VALUES(country), categories = VALUES(categories),'
            . ' languages = VALUES(languages), is_nsfw = VALUES(is_nsfw),'
            . ' website = VALUES(website)'
            // Deliberately NOT updating status: an admin-excluded or
            // merged channel is never silently reactivated by an import.
        );
        $closeStmt = $pdo->prepare(
            "UPDATE channels SET status = 'excluded' WHERE iptv_org_id = ? AND status = 'active'"
        );
        foreach ($slice as $ch) {
            if (!is_array($ch) || empty($ch['id']) || empty($ch['name'])) {
                $counts['skipped']++;
                continue;
            }
            $id = (string) $ch['id'];
            if (!empty($ch['closed'])) {
                // Defunct upstream: exclude it if we already have it.
                $closeStmt->execute([$id]);
                $counts['skipped']++;
                continue;
            }
            if (!isset($eligible[$id])) {
                $counts['skipped']++;
                continue;
            }
            $upsert->execute([
                $id,
                mb_substr((string) $ch['name'], 0, 255),
                json_encode(array_values((array) ($ch['alt_names'] ?? [])), JSON_UNESCAPED_SLASHES),
                isset($ch['network']) ? mb_substr((string) $ch['network'], 0, 255) : null,
                (string) ($ch['country'] ?? ''),
                json_encode(array_values((array) ($ch['categories'] ?? [])), JSON_UNESCAPED_SLASHES),
                json_encode($languages[$id] ?? [], JSON_UNESCAPED_SLASHES),
                !empty($ch['is_nsfw']) ? 1 : 0,
                isset($ch['website']) ? mb_substr((string) $ch['website'], 0, 512) : null,
            ]);
            $counts[$upsert->rowCount() === 1 ? 'inserted' : 'updated']++;
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'channels chunk failed at offset ' . $offset . ': ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return [count($slice), $offset + count($slice) >= count($channels)];
}

/** @return array{int,bool}|string */
function chunkFeeds(PDO $pdo, array &$payload, string $cacheDir, int $offset, array &$counts): array|string
{
    $feeds = loadCacheJson($cacheDir, 'feeds');
    if (!is_array($feeds)) {
        return 'Cannot read cached feeds.json.';
    }
    $eligibleRaw = @file_get_contents($cacheDir . '/eligible-ids.json');
    $eligible = $eligibleRaw === false ? [] : array_flip((array) json_decode($eligibleRaw, true));
    $channelMap = channelIdMap($pdo);
    $slice = array_slice($feeds, $offset, NS_IPTV_CHUNK_SIZE);

    $pdo->beginTransaction();
    try {
        $upsert = $pdo->prepare(
            'INSERT INTO feeds (channel_id, feed_id, name, is_main, broadcast_area,'
            . ' timezones, languages, format) VALUES (?, ?, ?, ?, ?, ?, ?, ?)'
            . ' ON DUPLICATE KEY UPDATE name = VALUES(name), is_main = VALUES(is_main),'
            . ' broadcast_area = VALUES(broadcast_area), timezones = VALUES(timezones),'
            . ' languages = VALUES(languages), format = VALUES(format)'
        );
        foreach ($slice as $feed) {
            if (!is_array($feed) || empty($feed['channel']) || empty($feed['id'])) {
                $counts['skipped']++;
                continue;
            }
            $iptvId = (string) $feed['channel'];
            if (!isset($eligible[$iptvId]) || !isset($channelMap[$iptvId])) {
                $counts['skipped']++;
                continue;
            }
            $upsert->execute([
                $channelMap[$iptvId],
                mb_substr((string) $feed['id'], 0, 191),
                isset($feed['name']) ? mb_substr((string) $feed['name'], 0, 255) : null,
                !empty($feed['is_main']) ? 1 : 0,
                json_encode(array_values((array) ($feed['broadcast_area'] ?? [])), JSON_UNESCAPED_SLASHES),
                json_encode(array_values((array) ($feed['timezones'] ?? [])), JSON_UNESCAPED_SLASHES),
                json_encode(array_values((array) ($feed['languages'] ?? [])), JSON_UNESCAPED_SLASHES),
                isset($feed['format']) ? mb_substr((string) $feed['format'], 0, 64) : null,
            ]);
            $counts[$upsert->rowCount() === 1 ? 'inserted' : 'updated']++;
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'feeds chunk failed at offset ' . $offset . ': ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return [count($slice), $offset + count($slice) >= count($feeds)];
}

/** @return array{int,bool}|string */
function chunkStreams(PDO $pdo, array &$payload, string $cacheDir, int $offset, array &$counts): array|string
{
    $streams = loadCacheJson($cacheDir, 'streams');
    if (!is_array($streams)) {
        return 'Cannot read cached streams.json.';
    }
    $eligibleRaw = @file_get_contents($cacheDir . '/eligible-ids.json');
    $eligible = $eligibleRaw === false ? [] : array_flip((array) json_decode($eligibleRaw, true));
    $channelMap = channelIdMap($pdo);
    $feedMap = feedIdMap($pdo);
    $sourceId = (int) ($payload['source_id'] ?? 0);
    $slice = array_slice($streams, $offset, NS_IPTV_CHUNK_SIZE);

    $pdo->beginTransaction();
    try {
        $find = $pdo->prepare(
            'SELECT id FROM streams WHERE channel_id = ? AND url = ? LIMIT 1'
        );
        // NOTE: status and approval_status are deliberately absent here.
        // Schema defaults apply: status='disabled', approval_status=
        // 'unapproved'. The importer never authorizes a stream.
        $insert = $pdo->prepare(
            'INSERT INTO streams (channel_id, feed_id, title, url, referrer,'
            . ' user_agent, quality, labels, source_id)'
            . ' VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $update = $pdo->prepare(
            'UPDATE streams SET feed_id = ?, title = ?, referrer = ?,'
            . ' user_agent = ?, quality = ?, labels = ?, source_id = ? WHERE id = ?'
        );
        foreach ($slice as $stream) {
            if (!is_array($stream) || empty($stream['channel']) || empty($stream['url'])) {
                $counts['skipped']++;
                continue;
            }
            $iptvId = (string) $stream['channel'];
            if (!isset($eligible[$iptvId]) || !isset($channelMap[$iptvId])) {
                $counts['skipped']++;
                continue;
            }
            $url = trim((string) $stream['url']);
            if (!str_starts_with($url, 'http://') && !str_starts_with($url, 'https://')) {
                $counts['skipped']++;
                continue;
            }
            $channelId = $channelMap[$iptvId];
            $feedId = null;
            if (!empty($stream['feed'])) {
                $feedId = $feedMap[$channelId . '|' . (string) $stream['feed']] ?? null;
            }
            $labels = json_encode(array_values((array) ($stream['labels'] ?? [])), JSON_UNESCAPED_SLASHES);
            $find->execute([$channelId, $url]);
            $existing = $find->fetchColumn();
            if ($existing === false) {
                $insert->execute([
                    $channelId,
                    $feedId,
                    isset($stream['title']) ? mb_substr((string) $stream['title'], 0, 255) : null,
                    $url,
                    isset($stream['referrer']) ? mb_substr((string) $stream['referrer'], 0, 512) : null,
                    isset($stream['user_agent']) ? mb_substr((string) $stream['user_agent'], 0, 512) : null,
                    isset($stream['quality']) ? mb_substr((string) $stream['quality'], 0, 32) : null,
                    $labels,
                    $sourceId > 0 ? $sourceId : null,
                ]);
                $counts['inserted']++;
            } else {
                // Refresh metadata only — never touch status/approval_status.
                $update->execute([
                    $feedId,
                    isset($stream['title']) ? mb_substr((string) $stream['title'], 0, 255) : null,
                    isset($stream['referrer']) ? mb_substr((string) $stream['referrer'], 0, 512) : null,
                    isset($stream['user_agent']) ? mb_substr((string) $stream['user_agent'], 0, 512) : null,
                    isset($stream['quality']) ? mb_substr((string) $stream['quality'], 0, 32) : null,
                    $labels,
                    $sourceId > 0 ? $sourceId : null,
                    (int) $existing,
                ]);
                $counts['updated']++;
            }
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'streams chunk failed at offset ' . $offset . ': ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return [count($slice), $offset + count($slice) >= count($streams)];
}

/** @return array{int,bool}|string */
function chunkLogos(PDO $pdo, array &$payload, string $cacheDir, int $offset, array &$counts): array|string
{
    $logos = loadCacheJson($cacheDir, 'logos');
    if (!is_array($logos)) {
        return 'Cannot read cached logos.json.';
    }
    $eligibleRaw = @file_get_contents($cacheDir . '/eligible-ids.json');
    $eligible = $eligibleRaw === false ? [] : array_flip((array) json_decode($eligibleRaw, true));
    $channelMap = channelIdMap($pdo);
    $feedMap = feedIdMap($pdo);
    $slice = array_slice($logos, $offset, NS_IPTV_CHUNK_SIZE);

    $pdo->beginTransaction();
    try {
        $find = $pdo->prepare(
            'SELECT id FROM logos WHERE channel_id = ? AND url = ? LIMIT 1'
        );
        $insert = $pdo->prepare(
            'INSERT INTO logos (channel_id, feed_id, url, width, height, format, in_use)'
            . ' VALUES (?, ?, ?, ?, ?, ?, ?)'
        );
        foreach ($slice as $logo) {
            if (!is_array($logo) || empty($logo['channel']) || empty($logo['url'])) {
                $counts['skipped']++;
                continue;
            }
            // Only the logo iptv-org marks in use; the rest is noise.
            if (empty($logo['in_use'])) {
                $counts['skipped']++;
                continue;
            }
            $iptvId = (string) $logo['channel'];
            if (!isset($eligible[$iptvId]) || !isset($channelMap[$iptvId])) {
                $counts['skipped']++;
                continue;
            }
            $channelId = $channelMap[$iptvId];
            $feedId = null;
            if (!empty($logo['feed'])) {
                $feedId = $feedMap[$channelId . '|' . (string) $logo['feed']] ?? null;
            }
            $url = trim((string) $logo['url']);
            $find->execute([$channelId, $url]);
            if ($find->fetchColumn() !== false) {
                $counts['updated']++;
                continue;
            }
            $insert->execute([
                $channelId,
                $feedId,
                mb_substr($url, 0, 1024),
                isset($logo['width']) ? (int) $logo['width'] : null,
                isset($logo['height']) ? (int) $logo['height'] : null,
                isset($logo['format']) ? mb_substr((string) $logo['format'], 0, 16) : null,
                1,
            ]);
            $counts['inserted']++;
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'logos chunk failed at offset ' . $offset . ': ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return [count($slice), $offset + count($slice) >= count($logos)];
}

/**
 * Enforcement stage (runs after every import, idempotent SQL):
 * any stored channel that is now blocklisted or NSFW is excluded.
 * Nothing is deleted. Streams need no action here — they are already
 * unapproved/disabled unless a human approved them, and the API only
 * serves approved+active streams of active channels.
 */
function stageEnforce(PDO $pdo, array &$payload): void
{
    $blocked = Db::exec(
        "UPDATE channels c JOIN blocklist b ON b.channel_id = c.iptv_org_id"
        . " SET c.status = 'excluded' WHERE c.status = 'active'"
    );
    $nsfw = Db::exec(
        "UPDATE channels SET status = 'excluded' WHERE is_nsfw = 1 AND status = 'active'"
    );
    $payload['counts']['enforce'] = ['blocklisted_excluded' => $blocked, 'nsfw_excluded' => $nsfw];
    nsOut('Enforce: excluded ' . $blocked . ' newly-blocklisted and ' . $nsfw . ' NSFW channels.');
    Logger::log($pdo, 'info', 'import.iptv_org_enforce', $payload['counts']['enforce']);
}
