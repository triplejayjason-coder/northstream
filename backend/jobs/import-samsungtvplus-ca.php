<?php
declare(strict_types=1);

/**
 * NorthStream — Samsung TV Plus Canada importer (plan §6.3 FAST source).
 *
 * CLI only. Run from cron on the host:
 *   /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-samsungtvplus-ca.php
 *
 * Upstream: the public Samsung TV Plus Canada playlist published by
 * app-m3u-generator (BuddyChewChew), generated from Samsung TV Plus's
 * own published channel list (verified live 2026-11-30, 293 channels):
 *   https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/samsungtvplus_ca.m3u
 * The playlist's #EXTM3U header also names its EPG source
 * (https://github.com/matthuisman/i.mjh.nz/raw/master/SamsungTVPlus/ca.xml.gz)
 * — recorded here for Phase 5, NOT fetched by this importer.
 *
 * Playlist shape (verified 2026-11-30):
 *   #EXTINF:-1 channel-id="<id>" tvg-id="<id>" tvg-chno="<n>"
 *     tvg-name="<name>" tvg-logo="<https://tvpnlogopus.samsungcloud.tv/...>"
 *     group-title="<group>",<display name>
 *   <https://jmp2.uk/stvp-<id>>
 * All 293 entries carry a channel-id, a channel number and a logo;
 * all 293 stream URLs are on jmp2.uk. The jmp2.uk URL is a redirector:
 * it 302-redirects to Samsung's own stream domain
 * (sis-global.prod.samsungtv.plus) — verified live 2026-11-30. So the
 * content IS Samsung's own stream, reached via the playlist's published
 * redirect form. That is stated in the source attribution and in every
 * approval basis that cites it.
 *
 * APPROVAL BOUNDARY (mandatory, plan §5/§6.3): imported streams are
 * inserted WITHOUT the status / approval_status columns, so the schema
 * defaults apply: approval_status='unapproved', status='disabled'.
 * The importer NEVER writes to stream_approvals or source_approvals
 * and NEVER sets a stream or a source to approved/active. Import
 * never authorizes. FAST sources are individually evaluated (§6.3);
 * the Samsung source row stays approval_status='pending' until a human
 * approves it with a documented basis (see
 * approve-samsungtvplus-canada.sql).
 *
 * CHANNEL KEY: Samsung TV Plus channels are keyed by
 * (name, network='Samsung TV Plus'). iptv-org channels with the same
 * display name are separate rows — this importer never touches
 * iptv-org data. One feed per channel (feed_id = the Samsung
 * channel-id, is_main=1) and one stream per playlist entry. Logos are
 * stored with in_use=1.
 *
 * EXPECTED DUPLICATES: some Samsung stream URLs may already exist in
 * the DB under iptv-org's Samsung-branded channels. The end-of-run
 * duplicate detection flags those as same-url pairs for admin review
 * — it never merges or deletes.
 *
 * CHUNKED + RESUMABLE: same pattern as import-iptv-org.php — a row in
 * the `jobs` table (job_name='import-samsungtvplus-ca') holds stage,
 * offset, counts and the cache dir; each chunk (default 500 records)
 * commits in its own transaction and the checkpoint is saved
 * immediately. A run finished <24h ago is skipped unless --force;
 * --fresh discards the checkpoint. Single-instance flock. The playlist
 * is downloaded once per run into the cache dir and reused across
 * invocations; a failed fetch or a suspiciously small playlist fails
 * the run WITHOUT touching stored data.
 *
 * --dry-run parses the playlist and reports counts (channels, new vs
 * existing channels, streams, new vs existing streams, URLs already
 * present in the DB under another channel) without writing anything.
 *
 * Usage:
 *   php import-samsungtvplus-ca.php [--fresh] [--force] [--max-chunks=N]
 *       [--cache-dir=PATH] [--playlist-url=URL] [--dry-run] [--help]
 *   --max-chunks=0 means no per-invocation limit.
 */

const NS_SAMSUNG_PLAYLIST_URL = 'https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/samsungtvplus_ca.m3u';
const NS_SAMSUNG_CHUNK_SIZE = 500;
const NS_SAMSUNG_MIN_CHANNELS = 100;
const NS_SAMSUNG_JOB = 'import-samsungtvplus-ca';
const NS_SAMSUNG_RERUN_HOURS = 24;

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
    fwrite(STDERR, "import-samsungtvplus-ca: cannot find src/bootstrap.php\n");
    exit(1);
}

$options = getopt('', ['fresh', 'force', 'max-chunks:', 'cache-dir:', 'playlist-url:', 'dry-run', 'help']);
if (isset($options['help'])) {
    echo "Usage: php import-samsungtvplus-ca.php [--fresh] [--force] [--max-chunks=N]"
        . " [--cache-dir=PATH] [--playlist-url=URL] [--dry-run]\n";
    echo "  --fresh        discard any checkpoint and start a new run\n";
    echo "  --force        re-run even if a run finished < 24h ago\n";
    echo "  --max-chunks   chunks per invocation (default 20, 0 = unlimited)\n";
    echo "  --cache-dir    where the playlist is cached (default: host cache dir)\n";
    echo "  --playlist-url playlist URL (default: the Samsung TV Plus Canada playlist)\n";
    echo "  --dry-run      parse + report counts only; write nothing\n";
    exit(0);
}
$fresh = isset($options['fresh']);
$force = isset($options['force']);
$dryRun = isset($options['dry-run']);
$maxChunks = isset($options['max-chunks']) ? (int) $options['max-chunks'] : 20;
$playlistUrl = (string) ($options['playlist-url'] ?? NS_SAMSUNG_PLAYLIST_URL);
$cacheDir = (string) ($options['cache-dir'] ?? getenv('NS_SAMSUNG_CACHE_DIR') ?: '');
if ($cacheDir === '') {
    $cacheDir = is_dir('/home/xdhb2564/northstream-cache')
        ? '/home/xdhb2564/northstream-cache/samsungtvplus-ca'
        : rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-samsungtvplus-ca';
}

function nsSamsungOut(string $msg): void
{
    echo '[' . gmdate('Y-m-d H:i:s') . '] ' . $msg . "\n";
}

function nsSamsungFail(PDO $pdo, ?int $jobId, string $msg, array $payload): int
{
    nsSamsungOut('FAILED: ' . $msg);
    if ($jobId !== null) {
        $payload['message'] = $msg;
        Db::exec(
            "UPDATE jobs SET state = 'failed', finished_at = NOW(), message = ?,"
            . ' payload = ? WHERE id = ?',
            [$msg, json_encode($payload, JSON_UNESCAPED_SLASHES), $jobId]
        );
    }
    try {
        Logger::log($pdo, 'error', 'import.samsungtvplus_ca_failed', ['message' => $msg]);
    } catch (Throwable) {
        // Logging must never mask the failure.
    }
    return 1;
}

// --- single-instance lock (skipped for --dry-run: it writes nothing) -----
$lockFh = null;
if (!$dryRun) {
    $lockFile = rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-import-samsungtvplus-ca.lock';
    $lockFh = fopen($lockFile, 'c');
    if ($lockFh === false || !flock($lockFh, LOCK_EX | LOCK_NB)) {
        fwrite(STDERR, "import-samsungtvplus-ca: another import is already running\n");
        exit(2);
    }
}

try {
    $pdo = Db::pdo();
    if ($dryRun) {
        exit(dryRunImport($pdo, $playlistUrl, $cacheDir));
    }
    $exit = runImport($pdo, $fresh, $force, $maxChunks, $cacheDir, $playlistUrl);
    exit($exit);
} catch (Throwable $e) {
    fwrite(STDERR, 'import-samsungtvplus-ca: ' . $e->getMessage() . "\n");
    try {
        Logger::log(Db::pdo(), 'error', 'import.samsungtvplus_ca_exception', ['message' => $e->getMessage()]);
    } catch (Throwable) {
        // Never mask the original error.
    }
    exit(1);
} finally {
    if ($lockFh !== null) {
        flock($lockFh, LOCK_UN);
        fclose($lockFh);
    }
}

/**
 * Parse a Samsung-style M3U playlist into channel entries.
 * @return array<int, array{channel_id:string, name:string, group:string, logo:string, url:string}>|string
 *   entries, or an error message.
 */
function parseSamsungPlaylist(string $raw): array|string
{
    $lines = preg_split('/\r\n|\r|\n/', $raw);
    if ($lines === false || count($lines) < 2 || trim((string) $lines[0]) === ''
        || !str_starts_with(trim((string) $lines[0]), '#EXTM3U')) {
        return 'Playlist does not start with #EXTM3U.';
    }
    $entries = [];
    $current = null;
    foreach ($lines as $line) {
        $line = trim($line);
        if ($line === '') {
            continue;
        }
        if (str_starts_with($line, '#EXTINF')) {
            $current = null;
            if (!preg_match('/^#EXTINF:-1\s+(.*),(.*)$/', $line, $m)) {
                continue;
            }
            $attrs = [];
            if (preg_match_all('/([\w-]+)="([^"]*)"/', $m[1], $am, PREG_SET_ORDER)) {
                foreach ($am as $pair) {
                    $attrs[$pair[1]] = $pair[2];
                }
            }
            $name = trim($m[2]);
            if ($name === '' || empty($attrs['channel-id'])) {
                continue;
            }
            $current = [
                'channel_id' => (string) $attrs['channel-id'],
                'name' => $name,
                'group' => (string) ($attrs['group-title'] ?? ''),
                'logo' => (string) ($attrs['tvg-logo'] ?? ''),
                'url' => '',
            ];
            continue;
        }
        if ($current !== null && !str_starts_with($line, '#')) {
            $current['url'] = $line;
            if (str_starts_with($line, 'http://') || str_starts_with($line, 'https://')) {
                $entries[] = $current;
            }
            $current = null;
        }
    }
    return $entries;
}

/** Fetch a URL with a timeout; return the body or null on any failure. */
function samsungFetchUrl(string $url): ?string
{
    $context = stream_context_create([
        'http' => [
            'method' => 'GET',
            'timeout' => 60,
            'header' => "User-Agent: NorthStream-importer/1.0\r\nAccept: */*\r\n",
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

/** Download the playlist into the cache dir; return entries or an error. */
function fetchPlaylist(string $playlistUrl, string $cacheDir): array|string
{
    if (!is_dir($cacheDir) && !mkdir($cacheDir, 0750, true) && !is_dir($cacheDir)) {
        return 'Cannot create cache directory: ' . $cacheDir;
    }
    nsSamsungOut('Fetching ' . $playlistUrl);
    $body = samsungFetchUrl($playlistUrl);
    if ($body === null) {
        return 'Failed to fetch ' . $playlistUrl . ' (no response / HTTP error). Stored data untouched.';
    }
    $entries = parseSamsungPlaylist($body);
    if (is_string($entries)) {
        return 'Invalid playlist from ' . $playlistUrl . ': ' . $entries . ' Stored data untouched.';
    }
    if (count($entries) < NS_SAMSUNG_MIN_CHANNELS) {
        return 'Suspiciously small playlist (' . count($entries)
            . ' channels, expected >= ' . NS_SAMSUNG_MIN_CHANNELS . '). Stored data untouched.';
    }
    $path = $cacheDir . '/samsungtvplus_ca.m3u';
    if (file_put_contents($path, $body) === false) {
        return 'Cannot write cache file: ' . $path;
    }
    $jsonPath = $cacheDir . '/samsung-channels.json';
    if (file_put_contents($jsonPath, (string) json_encode($entries, JSON_UNESCAPED_SLASHES)) === false) {
        return 'Cannot write cache file: ' . $jsonPath;
    }
    return $entries;
}

/** @return array<int, array<string, string>>|null */
function loadCachedEntries(string $cacheDir): ?array
{
    $raw = @file_get_contents($cacheDir . '/samsung-channels.json');
    if ($raw === false) {
        return null;
    }
    $decoded = json_decode($raw, true);
    return is_array($decoded) ? $decoded : null;
}

/** Dry run: parse + report counts only. No writes, no job row. */
function dryRunImport(PDO $pdo, string $playlistUrl, string $cacheDir): int
{
    $entries = fetchPlaylist($playlistUrl, $cacheDir);
    if (is_string($entries)) {
        nsSamsungOut('DRY RUN FAILED: ' . $entries);
        return 1;
    }
    $existingChannels = [];
    foreach (Db::fetchAll("SELECT id, name FROM channels WHERE network = 'Samsung TV Plus'") as $row) {
        $existingChannels[(string) $row['name']] = (int) $row['id'];
    }
    $existingUrls = [];
    foreach (Db::fetchAll('SELECT DISTINCT url FROM streams') as $row) {
        $existingUrls[(string) $row['url']] = true;
    }
    $newChannels = 0;
    $newStreams = 0;
    $dupUrls = 0;
    foreach ($entries as $entry) {
        if (!isset($existingChannels[$entry['name']])) {
            $newChannels++;
        }
        if (isset($existingUrls[$entry['url']])) {
            $dupUrls++;
        } else {
            $newStreams++;
        }
    }
    nsSamsungOut('DRY RUN — Samsung TV Plus Canada playlist: ' . count($entries) . ' channels.');
    nsSamsungOut('  channels: ' . $newChannels . ' new, '
        . (count($entries) - $newChannels) . ' already present (name + network Samsung TV Plus).');
    nsSamsungOut('  streams: ' . $newStreams . ' new URLs, ' . $dupUrls
        . ' URLs already in the DB under another channel (same-url duplicates will be flagged, not merged).');
    nsSamsungOut('DRY RUN — nothing written.');
    return 0;
}

/** @return int process exit code */
function runImport(PDO $pdo, bool $fresh, bool $force, int $maxChunks, string $cacheDir, string $playlistUrl): int
{
    // --- resume or start ---------------------------------------------------
    $job = null;
    if (!$fresh) {
        $job = Db::fetchOne(
            'SELECT id, payload, state, finished_at FROM jobs WHERE job_name = ?'
            . ' ORDER BY id DESC LIMIT 1',
            [NS_SAMSUNG_JOB]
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
        if ($finishedAt !== false && (time() - $finishedAt) < NS_SAMSUNG_RERUN_HOURS * 3600) {
            nsSamsungOut('Last successful run finished less than ' . NS_SAMSUNG_RERUN_HOURS
                . 'h ago; skipping (use --force to re-run).');
            return 0;
        }
    }

    if ($job === null || $state === 'done' || $fresh) {
        $payload = [
            'stage' => 'fetch', 'offset' => 0, 'cache_dir' => $cacheDir,
            'playlist_url' => $playlistUrl,
            'counts' => [], 'source_id' => null, 'started' => gmdate('Y-m-d H:i:s'),
            'message' => '',
        ];
        Db::exec(
            "INSERT INTO jobs (job_name, payload, state, attempts, started_at)"
            . " VALUES (?, ?, 'running', 0, NOW())",
            [NS_SAMSUNG_JOB, json_encode($payload, JSON_UNESCAPED_SLASHES)]
        );
        $jobId = (int) $pdo->lastInsertId();
        nsSamsungOut('Started new import run (job #' . $jobId . ').');
    } else {
        $jobId = (int) $job['id'];
        $payload['cache_dir'] = $cacheDir;
        $payload['playlist_url'] = $playlistUrl;
        Db::exec(
            "UPDATE jobs SET state = 'running', attempts = attempts + 1,"
            . ' started_at = NOW(), finished_at = NULL WHERE id = ?',
            [$jobId]
        );
        nsSamsungOut('Resuming job #' . $jobId . ' at stage '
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

    // The Samsung TV Plus Canada source row (pending approval; NEVER approved here).
    $sourceId = ensureSamsungSource($pdo, $playlistUrl);
    $payload['source_id'] = $sourceId;
    $save($payload);

    $chunksLeft = $maxChunks; // 0 = unlimited
    $stages = ['fetch', 'channels', 'feeds', 'streams', 'logos', 'duplicates', 'done'];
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
            $entries = fetchPlaylist($playlistUrl, $cacheDir);
            if (is_string($entries)) {
                return nsSamsungFail($pdo, $jobId, $entries, $payload);
            }
            $payload['counts']['fetched']['channels'] = count($entries);
            nsSamsungOut('Fetched playlist: ' . count($entries) . ' channels.');
            $payload['stage'] = 'channels';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }
        if ($stage === 'duplicates') {
            $found = DuplicateDetector::detect($pdo);
            $payload['counts']['duplicates_new'] = $found;
            nsSamsungOut('Duplicate detection: ' . json_encode($found, JSON_UNESCAPED_SLASHES));
            $payload['stage'] = 'done';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }

        // Chunked data stages: channels / feeds / streams / logos.
        while (true) {
            if ($chunksLeft !== 0 && $chunksLeft <= 0) {
                nsSamsungOut('Chunk budget reached; progress saved at stage ' . $stage
                    . ' offset ' . (int) $payload['offset']
                    . '. Next cron run resumes here.');
                return 0;
            }
            $result = stageChunk($pdo, $stage, $payload, $cacheDir);
            if (is_string($result)) {
                return nsSamsungFail($pdo, $jobId, $result, $payload);
            }
            [$advanced, $finished] = $result;
            $payload['offset'] += $advanced;
            $save($payload);
            if ($chunksLeft > 0) {
                $chunksLeft--;
            }
            if ($finished) {
                nsSamsungOut('Stage ' . $stage . ' complete ('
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
    Logger::log($pdo, 'info', 'import.samsungtvplus_ca_done', [
        'job_id' => $jobId, 'counts' => $payload['counts'] ?? [],
    ]);
    nsSamsungOut('Import complete. Counts: ' . json_encode($payload['counts'] ?? [], JSON_UNESCAPED_SLASHES));
    return 0;
}

/** Ensure the Samsung TV Plus Canada source row exists (approval_status stays 'pending'). */
function ensureSamsungSource(PDO $pdo, string $playlistUrl): int
{
    $row = Db::fetchOne(
        "SELECT id FROM sources WHERE type = 'fast' AND name = 'samsungtvplus-ca' LIMIT 1"
    );
    if ($row !== null) {
        return (int) $row['id'];
    }
    Db::exec(
        'INSERT INTO sources (name, type, url, attribution)'
        . ' VALUES (?, ?, ?, ?)',
        [
            'samsungtvplus-ca',
            'fast',
            $playlistUrl,
            'Samsung TV Plus Canada — free ad-supported FAST service. '
            . 'Public playlist published by app-m3u-generator '
            . "(BuddyChewChew) from Samsung TV Plus's published channel "
            . 'list. Stream URLs are the playlist\'s published URLs '
            . '(jmp2.uk redirector to Samsung\'s own '
            . 'sis-global.prod.samsungtv.plus). Imported streams are '
            . 'discovery/metadata only and stay unapproved and disabled '
            . 'until a documented authorization basis exists.',
        ]
    );
    return (int) $pdo->lastInsertId();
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
    $entries = loadCachedEntries($cacheDir);
    if (!is_array($entries)) {
        return 'Cannot read cached samsung-channels.json (run the fetch stage first).';
    }
    $total = count($entries);
    $slice = array_slice($entries, $offset, NS_SAMSUNG_CHUNK_SIZE);

    if ($stage === 'channels') {
        $advanced = chunkChannels($pdo, $slice, $counts);
    } elseif ($stage === 'feeds') {
        $advanced = chunkFeeds($pdo, $slice, $counts);
    } elseif ($stage === 'streams') {
        $advanced = chunkStreams($pdo, $slice, $payload, $counts);
    } elseif ($stage === 'logos') {
        $advanced = chunkLogos($pdo, $slice, $counts);
    } else {
        return 'Unknown stage: ' . $stage;
    }
    if (is_string($advanced)) {
        return $advanced;
    }
    return [$advanced, $offset + $advanced >= $total];
}

/** Map Samsung TV Plus channel name => internal channel id (Samsung TV Plus rows only). */
function samsungChannelMap(PDO $pdo): array
{
    $map = [];
    foreach (Db::fetchAll("SELECT id, name FROM channels WHERE network = 'Samsung TV Plus'") as $row) {
        $map[(string) $row['name']] = (int) $row['id'];
    }
    return $map;
}

/** Map "channelId|feedId" => internal feed id. */
function samsungFeedMap(PDO $pdo): array
{
    $map = [];
    foreach (Db::fetchAll('SELECT id, channel_id, feed_id FROM feeds') as $row) {
        $map[(int) $row['channel_id'] . '|' . (string) ($row['feed_id'] ?? '')] = (int) $row['id'];
    }
    return $map;
}

/** @return int|string  records advanced, or error */
function chunkChannels(PDO $pdo, array $slice, array &$counts): int|string
{
    $pdo->beginTransaction();
    try {
        $find = $pdo->prepare(
            "SELECT id FROM channels WHERE name = ? AND network = 'Samsung TV Plus' LIMIT 1"
        );
        // No unique key on (name, network): the find above decides
        // insert vs update, so this is a plain INSERT.
        $insert = $pdo->prepare(
            'INSERT INTO channels (iptv_org_id, name, alt_names, network, country,'
            . ' categories, languages, is_nsfw, website)'
            . ' VALUES (NULL, ?, ?, ?, ?, ?, ?, 0, NULL)'
        );
        $update = $pdo->prepare(
            'UPDATE channels SET categories = ?, languages = ? WHERE id = ?'
        );
        foreach ($slice as $entry) {
            if (!is_array($entry) || empty($entry['name']) || empty($entry['channel_id'])) {
                $counts['skipped']++;
                continue;
            }
            $name = mb_substr((string) $entry['name'], 0, 255);
            $categories = json_encode(
                ($entry['group'] ?? '') !== '' ? [(string) $entry['group']] : [],
                JSON_UNESCAPED_SLASHES
            );
            $find->execute([$name]);
            $existing = $find->fetchColumn();
            if ($existing === false) {
                $insert->execute([
                    $name,
                    json_encode([], JSON_UNESCAPED_SLASHES),
                    'Samsung TV Plus',
                    'CA',
                    $categories,
                    json_encode(['eng'], JSON_UNESCAPED_SLASHES),
                ]);
                $counts['inserted']++;
            } else {
                // Refresh categories only — never touch status: an
                // admin-excluded channel is never silently reactivated.
                $update->execute([
                    $categories,
                    json_encode(['eng'], JSON_UNESCAPED_SLASHES),
                    (int) $existing,
                ]);
                $counts['updated']++;
            }
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'channels chunk failed: ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return count($slice);
}

/** @return int|string  records advanced, or error */
function chunkFeeds(PDO $pdo, array $slice, array &$counts): int|string
{
    $channelMap = samsungChannelMap($pdo);
    $pdo->beginTransaction();
    try {
        $upsert = $pdo->prepare(
            'INSERT INTO feeds (channel_id, feed_id, name, is_main, broadcast_area,'
            . ' timezones, languages, format) VALUES (?, ?, ?, 1, ?, ?, ?, ?)'
            . ' ON DUPLICATE KEY UPDATE name = VALUES(name), is_main = VALUES(is_main),'
            . ' broadcast_area = VALUES(broadcast_area), timezones = VALUES(timezones),'
            . ' languages = VALUES(languages), format = VALUES(format)'
        );
        foreach ($slice as $entry) {
            if (!is_array($entry) || empty($entry['name']) || empty($entry['channel_id'])) {
                $counts['skipped']++;
                continue;
            }
            $channelId = $channelMap[(string) $entry['name']] ?? null;
            if ($channelId === null) {
                $counts['skipped']++;
                continue;
            }
            $upsert->execute([
                $channelId,
                mb_substr((string) $entry['channel_id'], 0, 191),
                mb_substr((string) $entry['name'], 0, 255),
                'CA',
                json_encode([], JSON_UNESCAPED_SLASHES),
                json_encode(['eng'], JSON_UNESCAPED_SLASHES),
                'HLS',
            ]);
            $counts[$upsert->rowCount() === 1 ? 'inserted' : 'updated']++;
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'feeds chunk failed: ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return count($slice);
}

/** @return int|string  records advanced, or error */
function chunkStreams(PDO $pdo, array $slice, array &$payload, array &$counts): int|string
{
    $channelMap = samsungChannelMap($pdo);
    $feedMap = samsungFeedMap($pdo);
    $sourceId = (int) ($payload['source_id'] ?? 0);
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
            . ' VALUES (?, ?, ?, ?, NULL, NULL, NULL, ?, ?)'
        );
        $update = $pdo->prepare(
            'UPDATE streams SET feed_id = ?, title = ?, labels = ?, source_id = ? WHERE id = ?'
        );
        foreach ($slice as $entry) {
            if (!is_array($entry) || empty($entry['name']) || empty($entry['url'])) {
                $counts['skipped']++;
                continue;
            }
            $channelId = $channelMap[(string) $entry['name']] ?? null;
            if ($channelId === null) {
                $counts['skipped']++;
                continue;
            }
            $url = trim((string) $entry['url']);
            if (!str_starts_with($url, 'http://') && !str_starts_with($url, 'https://')) {
                $counts['skipped']++;
                continue;
            }
            $feedId = $feedMap[$channelId . '|' . (string) ($entry['channel_id'] ?? '')] ?? null;
            $labels = json_encode(['samsung-tv-plus'], JSON_UNESCAPED_SLASHES);
            $find->execute([$channelId, $url]);
            $existing = $find->fetchColumn();
            if ($existing === false) {
                $insert->execute([
                    $channelId,
                    $feedId,
                    mb_substr((string) $entry['name'], 0, 255),
                    $url,
                    $labels,
                    $sourceId > 0 ? $sourceId : null,
                ]);
                $counts['inserted']++;
            } else {
                // Refresh metadata only — never touch status/approval_status.
                $update->execute([
                    $feedId,
                    mb_substr((string) $entry['name'], 0, 255),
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
        return 'streams chunk failed: ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return count($slice);
}

/** @return int|string  records advanced, or error */
function chunkLogos(PDO $pdo, array $slice, array &$counts): int|string
{
    $channelMap = samsungChannelMap($pdo);
    $feedMap = samsungFeedMap($pdo);
    $pdo->beginTransaction();
    try {
        $find = $pdo->prepare(
            'SELECT id FROM logos WHERE channel_id = ? AND url = ? LIMIT 1'
        );
        $insert = $pdo->prepare(
            'INSERT INTO logos (channel_id, feed_id, url, width, height, format, in_use)'
            . ' VALUES (?, ?, ?, NULL, NULL, ?, 1)'
        );
        foreach ($slice as $entry) {
            if (!is_array($entry) || empty($entry['name']) || empty($entry['logo'])) {
                $counts['skipped']++;
                continue;
            }
            $channelId = $channelMap[(string) $entry['name']] ?? null;
            if ($channelId === null) {
                $counts['skipped']++;
                continue;
            }
            $url = trim((string) $entry['logo']);
            $find->execute([$channelId, $url]);
            if ($find->fetchColumn() !== false) {
                $counts['updated']++;
                continue;
            }
            $feedId = $feedMap[$channelId . '|' . (string) ($entry['channel_id'] ?? '')] ?? null;
            $insert->execute([
                $channelId,
                $feedId,
                mb_substr($url, 0, 1024),
                'png',
            ]);
            $counts['inserted']++;
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'logos chunk failed: ' . $e->getMessage();
    }
    $counts['processed'] += count($slice);
    return count($slice);
}
