<?php
declare(strict_types=1);

/**
 * NorthStream — EPG importer, FAST XMLTV feeds (Phase 5, plan §10).
 *
 * CLI only. Run from cron on the host:
 *   /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-epg.php
 *
 * DEFAULT PATH (Phase 5): the four verified FAST XMLTV feeds below.
 * The iptv-org Node grabber is the SECOND path — see
 * jobs/import-epg-grabber.php; it is NOT run by this job and is NOT
 * the default. This job never runs Node.
 *
 * Per source, in order: fetch → map → programmes → prune → export.
 *   fetch      download the .xml.gz (fail the run on fetch failure or a
 *              suspiciously small file, WITHOUT touching stored data),
 *              gunzip to disk, streaming count-parse to validate floors.
 *   map        build the coverable set — channels with >=1 approved+active
 *              stream FROM this source — join via feeds.feed_id, and
 *              upsert epg_mappings ONLY on an EXACT tvg-id match
 *              (feeds.feed_id == guide <channel id>), confidence 1.0.
 *              Never fuzzy-matched, never guessed. Partial coverage is
 *              expected and is reported honestly in epg-report.json.
 *              Stale mappings (channel no longer served by this source)
 *              are removed, with that channel's stored programmes.
 *   programmes stream-parse the gunzipped guide and upsert programmes
 *              for MAPPED channels only (ON DUPLICATE KEY UPDATE on
 *              (channel_id, epg_source_id, start_at)). Unmapped guide
 *              channels are counted and skipped, never stored.
 *   prune      delete stored programmes for this source that ended
 *              more than 6 hours ago.
 *   export     write the subset guide (<slug>-guide.xml.gz: mapped
 *              channels + their stored programmes only) and the report
 *              (<slug>-epg-report.json) into the cache dir; update
 *              epg_sources.last_fetch/status. A full run (all sources)
 *              also writes the combined guide.xml.gz + epg-report.json
 *              that GET /api/v1/guide.xml serves.
 *
 * APPROVAL BOUNDARY (mandatory, plan §5/§6): this job writes ONLY
 * epg_mappings, programmes, epg_sources (last_fetch/status) and the
 * jobs table. It NEVER touches streams/channels approval state, NEVER
 * writes stream_approvals or source_approvals, and NEVER sets a stream
 * or a source to approved/active. Import never authorizes.
 *
 * CHUNKED + RESUMABLE: one `jobs` row per source
 * (job_name='import-epg-<slug>') holds stage, offset (valid programme
 * elements examined) and counts. Programme upserts commit one batch
 * (500) per transaction; the checkpoint is saved after each batch, and
 * a resumed run re-streams the gunzipped guide and skips what was
 * already stored. --max-chunks bounds one invocation; 0 = unlimited.
 * Default is unlimited: the four feeds total ~55,000 programmes and a
 * single CLI run (no web time limit) finishes them; chunking/resume
 * stays for safety, not because a daily run needs many invocations.
 * A run finished <24h ago is skipped per source unless --force;
 * --fresh discards the checkpoint.
 *
 * --report prints the missing-guide report (per source: approved
 * channels with no mapping) from the database only — no fetch, no
 * writes. --dry-run fetches + parses and reports counts without
 * writing any database row (cache files only, like import-pluto-tv.php).
 *
 * Usage:
 *   php import-epg.php [--fresh] [--force] [--max-chunks=N]
 *       [--cache-dir=PATH] [--source=SLUG] [--guide-file=PATH]
 *       [--dry-run] [--report] [--help]
 *   --source   one of pluto-tv-ca, plex-ca, samsungtvplus-ca,
 *              xumo-play, iptv-org-grabber (default: all four FAST feeds;
 *              the grabber source is only usable with --guide-file).
 *   --guide-file  local .xml/.xml.gz to import instead of fetching
 *              (used by the grabber wrapper's output).
 *   --max-chunks=0 means no per-invocation limit (default).
 */

// Feed URLs verified live 2026-11-30 (see PHASE-5-PROGRESS.md).
// Sizes/counts below are the probe numbers; the floors are set well
// under them so a normal daily refresh passes and a truncated or
// empty upstream file fails loudly instead of wiping stored data.
const NS_EPG_SOURCES = [
    'pluto-tv-ca' => [
        'name' => 'pluto-tv-ca',
        'stream_source' => 'pluto-tv-ca',
        'url' => 'https://github.com/matthuisman/i.mjh.nz/raw/master/PlutoTV/ca.xml.gz',
        'min_gz_bytes' => 100000, 'min_channels' => 100, 'min_programmes' => 1000,
    ],
    'plex-ca' => [
        'name' => 'plex-ca',
        'stream_source' => 'plex-ca',
        'url' => 'https://github.com/matthuisman/i.mjh.nz/raw/master/Plex/ca.xml.gz',
        'min_gz_bytes' => 200000, 'min_channels' => 100, 'min_programmes' => 1000,
    ],
    'samsungtvplus-ca' => [
        'name' => 'samsungtvplus-ca',
        'stream_source' => 'samsungtvplus-ca',
        'url' => 'https://github.com/matthuisman/i.mjh.nz/raw/master/SamsungTVPlus/ca.xml.gz',
        'min_gz_bytes' => 50000, 'min_channels' => 100, 'min_programmes' => 500,
    ],
    'xumo-play' => [
        'name' => 'xumo-play',
        'stream_source' => 'xumo-play',
        'url' => 'https://raw.githubusercontent.com/BuddyChewChew/xumo-playlist-generator/main/playlists/xumo_epg.xml.gz',
        'min_gz_bytes' => 200000, 'min_channels' => 100, 'min_programmes' => 1000,
    ],
    // Second path (grabber output only — no feed URL; --guide-file required).
    'iptv-org-grabber' => [
        'name' => 'iptv-org-grabber',
        'stream_source' => 'iptv-org',
        'url' => null,
        'min_gz_bytes' => 0, 'min_channels' => 1, 'min_programmes' => 1,
    ],
];
const NS_EPG_FAST_SLUGS = ['pluto-tv-ca', 'plex-ca', 'samsungtvplus-ca', 'xumo-play'];
const NS_EPG_CHUNK_PROGRAMMES = 500;
const NS_EPG_JOB_PREFIX = 'import-epg-';
const NS_EPG_RERUN_HOURS = 24;
const NS_EPG_PRUNE_HOURS = 6;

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
    fwrite(STDERR, "import-epg: cannot find src/bootstrap.php\n");
    exit(1);
}

$options = getopt('', ['fresh', 'force', 'max-chunks:', 'cache-dir:', 'source:', 'guide-file:', 'dry-run', 'report', 'help']);
if (isset($options['help'])) {
    echo "Usage: php import-epg.php [--fresh] [--force] [--max-chunks=N]"
        . " [--cache-dir=PATH] [--source=SLUG] [--guide-file=PATH] [--dry-run] [--report]\n";
    echo "  --fresh        discard any checkpoint and start new run(s)\n";
    echo "  --force        re-run even if a run finished < 24h ago\n";
    echo "  --max-chunks   programme batches per invocation, per source (default 0 = unlimited)\n";
    echo "  --cache-dir    where guides/reports are cached (default: host cache dir)\n";
    echo "  --source       one source slug (default: all four FAST feeds)\n";
    echo "  --guide-file   local .xml/.xml.gz to import instead of fetching\n";
    echo "  --dry-run      fetch + parse + report counts only; write no DB rows\n";
    echo "  --report       print the missing-guide report from the DB; write nothing\n";
    exit(0);
}
$fresh = isset($options['fresh']);
$force = isset($options['force']);
$dryRun = isset($options['dry-run']);
$reportOnly = isset($options['report']);
$maxChunks = isset($options['max-chunks']) ? (int) $options['max-chunks'] : 0;
$guideFile = isset($options['guide-file']) ? (string) $options['guide-file'] : '';
$cacheDir = (string) ($options['cache-dir'] ?? getenv('NS_EPG_CACHE_DIR') ?: '');
if ($cacheDir === '') {
    $cacheDir = is_dir('/home/xdhb2564/northstream-cache')
        ? '/home/xdhb2564/northstream-cache/epg'
        : rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-epg';
}
$slugs = NS_EPG_FAST_SLUGS;
if (isset($options['source'])) {
    $wanted = (string) $options['source'];
    if (!isset(NS_EPG_SOURCES[$wanted])) {
        fwrite(STDERR, 'import-epg: unknown source: ' . $wanted . "\n");
        exit(1);
    }
    $slugs = [$wanted];
}
if ($guideFile !== '' && count($slugs) !== 1) {
    fwrite(STDERR, "import-epg: --guide-file needs exactly one --source\n");
    exit(1);
}
if ($guideFile !== '' && !is_file($guideFile)) {
    fwrite(STDERR, 'import-epg: guide file not found: ' . $guideFile . "\n");
    exit(1);
}

function nsEpgOut(string $msg): void
{
    echo '[' . gmdate('Y-m-d H:i:s') . '] ' . $msg . "\n";
}

/** Fail one source's job row (stored data untouched) and return exit 1. */
function nsEpgFail(PDO $pdo, ?int $jobId, string $slug, string $msg, array $payload): int
{
    nsEpgOut('FAILED [' . $slug . ']: ' . $msg);
    if ($jobId !== null) {
        $payload['message'] = $msg;
        Db::exec(
            "UPDATE jobs SET state = 'failed', finished_at = NOW(), message = ?,"
            . ' payload = ? WHERE id = ?',
            [$msg, json_encode($payload, JSON_UNESCAPED_SLASHES), $jobId]
        );
    }
    $epgSourceId = (int) ($payload['epg_source_id'] ?? 0);
    if ($epgSourceId > 0) {
        Db::exec(
            "UPDATE epg_sources SET status = ? WHERE id = ?",
            ['failed: ' . mb_substr($msg, 0, 200), $epgSourceId]
        );
    }
    try {
        Logger::log($pdo, 'error', 'import.epg_failed', ['source' => $slug, 'message' => $msg]);
    } catch (Throwable) {
        // Logging must never mask the failure.
    }
    return 1;
}

// --- single-instance lock (skipped for read-only modes) -------------------
$lockFh = null;
if (!$dryRun && !$reportOnly) {
    $lockFile = rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-import-epg.lock';
    $lockFh = fopen($lockFile, 'c');
    if ($lockFh === false || !flock($lockFh, LOCK_EX | LOCK_NB)) {
        fwrite(STDERR, "import-epg: another EPG import is already running\n");
        exit(2);
    }
}

try {
    $pdo = Db::pdo();
    if ($reportOnly) {
        exit(reportMissingGuide($pdo, $slugs));
    }
    if ($dryRun) {
        exit(dryRunImport($pdo, $slugs, $cacheDir, $guideFile));
    }
    $exit = 0;
    foreach ($slugs as $slug) {
        $code = runSource($pdo, $slug, $fresh, $force, $maxChunks, $cacheDir, $guideFile);
        if ($code !== 0) {
            $exit = $code; // Keep going with the other sources; report failure.
        }
    }
    // Combined export only on a full FAST run: a single-source run must
    // not rewrite the combined file from a partial picture.
    if ($exit === 0 && $slugs === NS_EPG_FAST_SLUGS) {
        $code = writeCombinedExport($pdo, $cacheDir);
        if ($code !== 0) {
            $exit = $code;
        }
    } elseif ($slugs !== NS_EPG_FAST_SLUGS) {
        nsEpgOut('Single-source run: combined guide.xml.gz / epg-report.json'
            . ' not rewritten (needs a full run).');
    }
    exit($exit);
} catch (Throwable $e) {
    fwrite(STDERR, 'import-epg: ' . $e->getMessage() . "\n");
    try {
        Logger::log(Db::pdo(), 'error', 'import.epg_exception', ['message' => $e->getMessage()]);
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

/** Fetch a URL with a timeout; return the body or null on any failure. */
function epgFetchUrl(string $url): ?string
{
    $context = stream_context_create([
        'http' => [
            'method' => 'GET',
            'timeout' => 120,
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

/** Ensure the epg_sources row exists (never changes enabled/status here). */
function ensureEpgSource(PDO $pdo, string $slug): int
{
    $def = NS_EPG_SOURCES[$slug];
    $row = Db::fetchOne('SELECT id FROM epg_sources WHERE name = ? LIMIT 1', [$def['name']]);
    if ($row !== null) {
        return (int) $row['id'];
    }
    Db::exec(
        'INSERT INTO epg_sources (name, url, country, format, enabled)'
        . ' SELECT ?, ?, ?, ?, ? WHERE NOT EXISTS'
        . ' (SELECT 1 FROM epg_sources WHERE name = ?)',
        [$def['name'], $def['url'], 'CA', 'xmltv', 1, $def['name']]
    );
    $row = Db::fetchOne('SELECT id FROM epg_sources WHERE name = ? LIMIT 1', [$def['name']]);
    if ($row === null) {
        throw new RuntimeException('Cannot create epg_sources row for ' . $def['name']);
    }
    return (int) $row['id'];
}

/**
 * Coverable set for a source: channels with >=1 approved+active stream
 * from this source, with their feed ids. One row per (channel, feed).
 * @return array<int, array{channel_id:int, name:string, feed_id:string}>
 */
function coverableChannels(PDO $pdo, string $slug): array
{
    $def = NS_EPG_SOURCES[$slug];
    $sourceRow = Db::fetchOne(
        "SELECT id FROM sources WHERE type = 'fast' AND name = ? LIMIT 1",
        [$def['stream_source']]
    );
    if ($sourceRow === null) {
        // iptv-org (grabber path) and any source not yet imported.
        $sourceRow = Db::fetchOne(
            'SELECT id FROM sources WHERE name = ? LIMIT 1',
            [$def['stream_source']]
        );
    }
    if ($sourceRow === null) {
        return [];
    }
    return Db::fetchAll(
        'SELECT c.id AS channel_id, c.name AS name, f.feed_id AS feed_id'
        . ' FROM channels c'
        . ' JOIN feeds f ON f.channel_id = c.id AND f.feed_id IS NOT NULL AND f.feed_id <> \'\''
        . ' JOIN streams s ON s.channel_id = c.id AND s.source_id = ?'
        . " AND s.approval_status = 'approved' AND s.status = 'active'"
        . " WHERE c.status = 'active'"
        . ' GROUP BY c.id, c.name, f.feed_id ORDER BY c.name ASC',
        [(int) $sourceRow['id']]
    );
}

/** Mapped channel ids for an epg source: epg_channel_id => channel_id. */
function mappingForSource(PDO $pdo, int $epgSourceId): array
{
    $map = [];
    foreach (Db::fetchAll(
        'SELECT channel_id, epg_channel_id FROM epg_mappings WHERE epg_source_id = ?',
        [$epgSourceId]
    ) as $row) {
        $map[(string) $row['epg_channel_id']] = (int) $row['channel_id'];
    }
    return $map;
}

/**
 * Fetch + validate one source's guide into the cache dir.
 * Returns ['xml' => path, 'channels' => [id => display-name], 'counts' => [...]]
 * or an error string. Writes cache files only — no DB writes.
 */
function fetchGuide(string $slug, string $cacheDir, string $guideFile): array|string
{
    $def = NS_EPG_SOURCES[$slug];
    if (!is_dir($cacheDir) && !mkdir($cacheDir, 0750, true) && !is_dir($cacheDir)) {
        return 'Cannot create cache directory: ' . $cacheDir;
    }
    $gzPath = $cacheDir . '/' . $slug . '.xml.gz';
    $xmlPath = $cacheDir . '/' . $slug . '.xml';

    if ($guideFile !== '') {
        nsEpgOut('[' . $slug . '] Using local guide file: ' . $guideFile);
        $sameGz = realpath($guideFile) !== false && realpath($gzPath) !== false
            && realpath($guideFile) === realpath($gzPath);
        $sameXml = realpath($guideFile) !== false && realpath($xmlPath) !== false
            && realpath($guideFile) === realpath($xmlPath);
        if (str_ends_with(strtolower($guideFile), '.gz')) {
            if (!$sameGz && !copy($guideFile, $gzPath)) {
                return 'Cannot copy guide file to cache: ' . $gzPath;
            }
        } else {
            if (!$sameXml && !copy($guideFile, $xmlPath)) {
                return 'Cannot copy guide file to cache: ' . $xmlPath;
            }
            // A stale .gz must never overwrite the local .xml below.
            if (is_file($gzPath)) {
                unlink($gzPath);
            }
        }
    } else {
        if ($def['url'] === null) {
            return 'Source ' . $slug . ' has no feed URL; use --guide-file with a local guide.';
        }
        nsEpgOut('[' . $slug . '] Fetching ' . $def['url']);
        $body = epgFetchUrl($def['url']);
        if ($body === null) {
            return 'Failed to fetch ' . $def['url'] . ' (no response / HTTP error). Stored data untouched.';
        }
        if (strlen($body) < $def['min_gz_bytes']) {
            return 'Suspiciously small guide file (' . strlen($body)
                . ' bytes, expected >= ' . $def['min_gz_bytes'] . '). Stored data untouched.';
        }
        if (file_put_contents($gzPath, $body) === false) {
            return 'Cannot write cache file: ' . $gzPath;
        }
    }

    // Gunzip to disk (streaming), then a counting parse to validate floors.
    if (is_file($gzPath)) {
        if (!EpgParser::gunzip($gzPath, $xmlPath)) {
            return 'Cannot gunzip cached guide: ' . $gzPath . '. Stored data untouched.';
        }
    } elseif (!is_file($xmlPath)) {
        return 'No guide file in cache for ' . $slug . '. Stored data untouched.';
    }
    $channels = [];
    try {
        $counts = EpgParser::parse(
            $xmlPath,
            static function (string $id, string $name) use (&$channels): void {
                $channels[$id] = $name;
            },
            static function (array $batch): void {},
            EpgParser::DEFAULT_BATCH_SIZE
        );
    } catch (Throwable $e) {
        return 'Guide parse failed for ' . $slug . ': ' . $e->getMessage() . '. Stored data untouched.';
    }
    if (count($channels) < $def['min_channels']) {
        return 'Suspiciously few guide channels for ' . $slug . ' (' . count($channels)
            . ', expected >= ' . $def['min_channels'] . '). Stored data untouched.';
    }
    if ($counts['programmes'] < $def['min_programmes']) {
        return 'Suspiciously few guide programmes for ' . $slug . ' (' . $counts['programmes']
            . ', expected >= ' . $def['min_programmes'] . '). Stored data untouched.';
    }
    if (file_put_contents(
        $cacheDir . '/' . $slug . '-guide-channels.json',
        (string) json_encode($channels, JSON_UNESCAPED_SLASHES)
    ) === false) {
        return 'Cannot write cache file: ' . $cacheDir . '/' . $slug . '-guide-channels.json';
    }
    return ['xml' => $xmlPath, 'channels' => $channels, 'counts' => $counts];
}

/** @return int process exit code for this source */
function runSource(PDO $pdo, string $slug, bool $fresh, bool $force, int $maxChunks, string $cacheDir, string $guideFile): int
{
    $def = NS_EPG_SOURCES[$slug];
    $jobName = NS_EPG_JOB_PREFIX . $slug;

    // --- resume or start ---------------------------------------------------
    $job = null;
    if (!$fresh) {
        $job = Db::fetchOne(
            'SELECT id, payload, state, finished_at FROM jobs WHERE job_name = ?'
            . ' ORDER BY id DESC LIMIT 1',
            [$jobName]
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
        if ($finishedAt !== false && (time() - $finishedAt) < NS_EPG_RERUN_HOURS * 3600) {
            nsEpgOut('[' . $slug . '] Last successful run finished less than '
                . NS_EPG_RERUN_HOURS . 'h ago; skipping (use --force to re-run).');
            return 0;
        }
    }

    if ($job === null || $state === 'done' || $fresh) {
        $payload = [
            'stage' => 'fetch', 'offset' => 0, 'cache_dir' => $cacheDir,
            'counts' => [], 'epg_source_id' => null, 'started' => gmdate('Y-m-d H:i:s'),
            'message' => '',
        ];
        Db::exec(
            "INSERT INTO jobs (job_name, payload, state, attempts, started_at)"
            . " VALUES (?, ?, 'running', 0, NOW())",
            [$jobName, json_encode($payload, JSON_UNESCAPED_SLASHES)]
        );
        $jobId = (int) $pdo->lastInsertId();
        nsEpgOut('[' . $slug . '] Started new EPG run (job #' . $jobId . ').');
    } else {
        $jobId = (int) $job['id'];
        $payload['cache_dir'] = $cacheDir;
        Db::exec(
            "UPDATE jobs SET state = 'running', attempts = attempts + 1,"
            . ' started_at = NOW(), finished_at = NULL WHERE id = ?',
            [$jobId]
        );
        nsEpgOut('[' . $slug . '] Resuming job #' . $jobId . ' at stage '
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

    $epgSourceId = ensureEpgSource($pdo, $slug);
    $payload['epg_source_id'] = $epgSourceId;
    $save($payload);

    $chunksLeft = $maxChunks; // 0 = unlimited
    $stages = ['fetch', 'map', 'programmes', 'prune', 'export', 'done'];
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
            $fetched = fetchGuide($slug, $cacheDir, $guideFile);
            if (is_string($fetched)) {
                return nsEpgFail($pdo, $jobId, $slug, $fetched, $payload);
            }
            $payload['counts']['guide_channels'] = count($fetched['channels']);
            $payload['counts']['guide_programmes'] = $fetched['counts']['programmes'];
            $payload['counts']['guide_malformed'] = $fetched['counts']['skipped_malformed'];
            nsEpgOut('[' . $slug . '] Guide fetched: ' . count($fetched['channels'])
                . ' channels, ' . $fetched['counts']['programmes'] . ' programmes ('
                . $fetched['counts']['skipped_malformed'] . ' malformed skipped).');
            $payload['stage'] = 'map';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }

        if ($stage === 'map') {
            $result = stageMap($pdo, $slug, $epgSourceId, $cacheDir, $payload);
            if (is_string($result)) {
                return nsEpgFail($pdo, $jobId, $slug, $result, $payload);
            }
            $payload['stage'] = 'programmes';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }

        if ($stage === 'programmes') {
            $result = stageProgrammes($pdo, $slug, $epgSourceId, $cacheDir, $payload, $chunksLeft, $jobId);
            if (is_string($result)) {
                return nsEpgFail($pdo, $jobId, $slug, $result, $payload);
            }
            if ($result === 'budget') {
                nsEpgOut('[' . $slug . '] Chunk budget reached; progress saved at offset '
                    . (int) $payload['offset'] . '. Next run resumes here.');
                return 0;
            }
            $payload['stage'] = 'prune';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }

        if ($stage === 'prune') {
            $pruned = Db::exec(
                'DELETE FROM programmes WHERE epg_source_id = ?'
                . ' AND end_at < DATE_SUB(UTC_TIMESTAMP(), INTERVAL ' . NS_EPG_PRUNE_HOURS . ' HOUR)',
                [$epgSourceId]
            );
            $payload['counts']['pruned'] = $pruned;
            nsEpgOut('[' . $slug . '] Pruned ' . $pruned . ' programmes ended >'
                . NS_EPG_PRUNE_HOURS . 'h ago.');
            $payload['stage'] = 'export';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }

        if ($stage === 'export') {
            $result = stageExport($pdo, $slug, $epgSourceId, $cacheDir, $payload);
            if (is_string($result)) {
                return nsEpgFail($pdo, $jobId, $slug, $result, $payload);
            }
            $payload['stage'] = 'done';
            $payload['offset'] = 0;
            $save($payload);
            continue;
        }
    }

    // --- done ---------------------------------------------------------------
    Db::exec(
        "UPDATE jobs SET state = 'done', finished_at = NOW(), message = ?, payload = ? WHERE id = ?",
        ['EPG import complete.', json_encode($payload, JSON_UNESCAPED_SLASHES), $jobId]
    );
    Db::exec(
        "UPDATE epg_sources SET last_fetch = NOW(), status = 'ok' WHERE id = ?",
        [$epgSourceId]
    );
    Logger::log($pdo, 'info', 'import.epg_done', [
        'source' => $slug, 'job_id' => $jobId, 'counts' => $payload['counts'] ?? [],
    ]);
    nsEpgOut('[' . $slug . '] EPG import complete. Counts: '
        . json_encode($payload['counts'] ?? [], JSON_UNESCAPED_SLASHES));
    return 0;
}

/**
 * Map stage: exact tvg-id match only. Upserts epg_mappings for coverable
 * channels whose feed_id is a guide channel id; removes stale mappings
 * (and their programmes) for channels this source no longer serves.
 * @return null|string null on success, error message on failure.
 */
function stageMap(PDO $pdo, string $slug, int $epgSourceId, string $cacheDir, array &$payload): ?string
{
    $raw = @file_get_contents($cacheDir . '/' . $slug . '-guide-channels.json');
    if ($raw === false) {
        return 'Cannot read cached guide channel list (run the fetch stage first).';
    }
    $guideChannels = json_decode($raw, true);
    if (!is_array($guideChannels)) {
        return 'Cached guide channel list is corrupt.';
    }
    $coverable = coverableChannels($pdo, $slug);
    // Distinct coverable channels (a channel may have several feeds).
    $coverableById = [];
    foreach ($coverable as $row) {
        $coverableById[(int) $row['channel_id']] = (string) $row['name'];
    }
    $mapped = [];   // channel_id => epg_channel_id
    $unmapped = []; // channel names with no feed_id in the guide
    $mappedIds = [];
    foreach ($coverable as $row) {
        $channelId = (int) $row['channel_id'];
        $feedId = (string) $row['feed_id'];
        if (isset($guideChannels[$feedId]) && !isset($mapped[$channelId])) {
            $mapped[$channelId] = $feedId;
            $mappedIds[] = $channelId;
        }
    }
    foreach ($coverableById as $channelId => $name) {
        if (!isset($mapped[$channelId])) {
            $unmapped[] = $name;
        }
    }
    sort($unmapped);

    try {
        $pdo->beginTransaction();
        $upsert = $pdo->prepare(
            'INSERT INTO epg_mappings (channel_id, epg_source_id, epg_channel_id, confidence)'
            . ' VALUES (?, ?, ?, 1.0)'
            . ' ON DUPLICATE KEY UPDATE epg_channel_id = VALUES(epg_channel_id),'
            . ' confidence = VALUES(confidence)'
        );
        foreach ($mapped as $channelId => $epgChannelId) {
            // Exact match only — $epgChannelId came from feeds.feed_id
            // and was found verbatim in the guide channel ids.
            $upsert->execute([$channelId, $epgSourceId, $epgChannelId]);
        }
        // Stale mappings: channels mapped for this source that this
        // source no longer serves. Remove the mapping AND their stored
        // programmes, so the guide never serves a channel the catalogue
        // no longer serves. Approval state itself is never touched.
        $existing = Db::fetchAll(
            'SELECT channel_id FROM epg_mappings WHERE epg_source_id = ?',
            [$epgSourceId]
        );
        $stale = [];
        foreach ($existing as $row) {
            $cid = (int) $row['channel_id'];
            if (!in_array($cid, $mappedIds, true)) {
                $stale[] = $cid;
            }
        }
        if ($stale !== []) {
            $placeholders = implode(',', array_fill(0, count($stale), '?'));
            $params = array_merge([$epgSourceId], $stale);
            Db::exec(
                'DELETE FROM programmes WHERE epg_source_id = ? AND channel_id IN (' . $placeholders . ')',
                $params
            );
            Db::exec(
                'DELETE FROM epg_mappings WHERE epg_source_id = ? AND channel_id IN (' . $placeholders . ')',
                $params
            );
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        return 'map stage failed: ' . $e->getMessage();
    }

    $payload['counts']['approved_channels'] = count($coverableById);
    $payload['counts']['mapped_channels'] = count($mapped);
    $payload['counts']['unmapped_channels'] = $unmapped;
    $payload['counts']['stale_mappings_removed'] = count($stale ?? []);
    nsEpgOut('[' . $slug . '] Mapped ' . count($mapped) . ' of '
        . count($coverableById) . ' approved channels (exact tvg-id match only); '
        . count($unmapped) . ' approved channels have no guide here.');
    return null;
}

/**
 * Programmes stage: stream-parse the gunzipped guide, upsert programmes
 * for mapped channels only, one 500-programme batch per transaction.
 * @return null|'budget'|string null when finished, 'budget' when the chunk
 *   budget ran out (resume next run), error message on failure.
 */
function stageProgrammes(PDO $pdo, string $slug, int $epgSourceId, string $cacheDir, array &$payload, int &$chunksLeft, int $jobId): null|string
{
    $xmlPath = $cacheDir . '/' . $slug . '.xml';
    if (!is_file($xmlPath)) {
        return 'Cannot read cached guide XML (run the fetch stage first).';
    }
    $mapping = mappingForSource($pdo, $epgSourceId);
    if ($mapping === []) {
        // No mapped channels: nothing to store, but still count the parse.
        $payload['counts']['programmes_stored'] = 0;
        $payload['counts']['programmes_skipped_unmapped'] = 0;
        nsEpgOut('[' . $slug . '] No mapped channels; no programmes stored.');
        return null;
    }
    $offset = (int) ($payload['offset'] ?? 0);
    $counts = &$payload['counts'];
    foreach (['programmes_stored', 'programmes_inserted', 'programmes_updated', 'programmes_skipped_unmapped'] as $key) {
        if (!isset($counts[$key])) {
            $counts[$key] = 0;
        }
    }
    $examined = $offset; // Valid programme elements examined so far.
    $error = null;
    $budgetHit = false;

    $upsert = $pdo->prepare(
        'INSERT INTO programmes (channel_id, epg_source_id, epg_channel_id, title,'
        . ' description, start_at, end_at, icon_url, categories)'
        . ' VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)'
        . ' ON DUPLICATE KEY UPDATE title = VALUES(title),'
        . ' description = VALUES(description), end_at = VALUES(end_at),'
        . ' icon_url = VALUES(icon_url), categories = VALUES(categories)'
    );

    try {
        EpgParser::parse(
            $xmlPath,
            static function (string $id, string $name): void {},
            static function (array $batch) use (
                $pdo, $upsert, $mapping, $epgSourceId, &$counts, &$examined,
                &$chunksLeft, &$error, &$budgetHit, &$payload, $slug, $jobId
            ): bool {
                if ($chunksLeft !== 0 && $chunksLeft <= 0) {
                    $budgetHit = true;
                    return false;
                }
                $pdo->beginTransaction();
                try {
                    foreach ($batch as $programme) {
                        $channelId = $mapping[$programme['channel']] ?? null;
                        if ($channelId === null) {
                            $counts['programmes_skipped_unmapped']++;
                            continue;
                        }
                        $upsert->execute([
                            $channelId,
                            $epgSourceId,
                            $programme['channel'],
                            $programme['title'],
                            $programme['description'],
                            $programme['start'],
                            $programme['end'],
                            $programme['icon'],
                            $programme['categories'] === []
                                ? null
                                : json_encode($programme['categories'], JSON_UNESCAPED_SLASHES),
                        ]);
                        // ON DUPLICATE KEY UPDATE: 1 = inserted, 2 = updated.
                        $affected = $upsert->rowCount();
                        if ($affected === 1) {
                            $counts['programmes_inserted']++;
                        } elseif ($affected === 2) {
                            $counts['programmes_updated']++;
                        }
                        $counts['programmes_stored']++;
                    }
                    $pdo->commit();
                } catch (Throwable $e) {
                    $pdo->rollBack();
                    $error = 'programmes chunk failed: ' . $e->getMessage();
                    return false;
                }
                $examined += count($batch);
                $payload['offset'] = $examined;
                if ($chunksLeft > 0) {
                    $chunksLeft--;
                }
                // Checkpoint after every committed batch.
                Db::exec(
                    'UPDATE jobs SET payload = ? WHERE id = ?',
                    [json_encode($payload, JSON_UNESCAPED_SLASHES), $jobId]
                );
                return true;
            },
            NS_EPG_CHUNK_PROGRAMMES,
            $offset
        );
    } catch (Throwable $e) {
        return 'programmes stage failed: ' . $e->getMessage();
    }
    if ($error !== null) {
        return $error;
    }
    if ($budgetHit) {
        $payload['offset'] = $examined;
        return 'budget';
    }
    $payload['offset'] = $examined;
    nsEpgOut('[' . $slug . '] Programmes stored: ' . $counts['programmes_stored']
        . ' (' . $counts['programmes_inserted'] . ' inserted, '
        . $counts['programmes_updated'] . ' updated, '
        . $counts['programmes_skipped_unmapped'] . ' skipped — guide channel not mapped).');
    return null;
}

/**
 * Export stage: subset guide + report for this source, built from the
 * DATABASE (so the export always matches what is stored, not what the
 * feed happened to contain). Writes <slug>-guide.xml.gz and
 * <slug>-epg-report.json into the cache dir.
 * @return null|string null on success, error message on failure.
 */
function stageExport(PDO $pdo, string $slug, int $epgSourceId, string $cacheDir, array &$payload): ?string
{
    $channels = Db::fetchAll(
        'SELECT c.id AS channel_id, c.name AS name, m.epg_channel_id AS epg_channel_id,'
        . ' m.epg_source_id AS epg_source_id'
        . ' FROM epg_mappings m JOIN channels c ON c.id = m.channel_id'
        . ' WHERE m.epg_source_id = ? ORDER BY c.name ASC',
        [$epgSourceId]
    );
    $stored = (int) (Db::fetchOne(
        'SELECT COUNT(*) AS n FROM programmes WHERE epg_source_id = ?',
        [$epgSourceId]
    )['n'] ?? 0);
    $payload['counts']['stored_programmes'] = $stored;

    $gzPath = $cacheDir . '/' . $slug . '-guide.xml.gz';
    $tmpPath = $gzPath . '.tmp';
    $ok = writeSubsetGuide($pdo, $tmpPath, $channels, $epgSourceId);
    if (!$ok) {
        @unlink($tmpPath);
        return 'Cannot write subset guide: ' . $gzPath;
    }
    if (!rename($tmpPath, $gzPath)) {
        @unlink($tmpPath);
        return 'Cannot publish subset guide: ' . $gzPath;
    }

    $report = [
        'source' => $slug,
        'generated_at' => gmdate('c'),
        'guide_channels' => (int) ($payload['counts']['guide_channels'] ?? 0),
        'guide_programmes' => (int) ($payload['counts']['guide_programmes'] ?? 0),
        'malformed_programmes' => (int) ($payload['counts']['guide_malformed'] ?? 0),
        'approved_channels' => (int) ($payload['counts']['approved_channels'] ?? 0),
        'mapped_channels' => (int) ($payload['counts']['mapped_channels'] ?? 0),
        'unmapped_channels' => $payload['counts']['unmapped_channels'] ?? [],
        'stored_programmes' => $stored,
        'pruned' => (int) ($payload['counts']['pruned'] ?? 0),
    ];
    if (file_put_contents(
        $cacheDir . '/' . $slug . '-epg-report.json',
        (string) json_encode($report, JSON_UNESCAPED_SLASHES | JSON_PRETTY_PRINT)
    ) === false) {
        return 'Cannot write report: ' . $cacheDir . '/' . $slug . '-epg-report.json';
    }
    $payload['counts']['report'] = $report;
    nsEpgOut('[' . $slug . '] Exported subset guide (' . count($channels)
        . ' channels, ' . $stored . ' programmes) + report.');
    return null;
}

/**
 * Stream-write a subset XMLTV file (gzipped) for one source — or for
 * all sources when $channels covers them (combined export passes
 * $epgSourceId = 0 to mean "all"). XMLWriter streams in chunks; the
 * whole guide is never held in memory.
 */
function writeSubsetGuide(PDO $pdo, string $gzPath, array $channels, int $epgSourceId): bool
{
    $gz = @gzopen($gzPath, 'wb9');
    if ($gz === false) {
        return false;
    }
    try {
        $xw = new XMLWriter();
        $xw->openMemory();
        $xw->setIndent(false);
        $xw->startDocument('1.0', 'UTF-8');
        $xw->startElement('tv');
        $xw->writeAttribute('generator-info-name', 'NorthStream');
        $xw->writeAttribute('generator-info-url', 'https://northstream.goat-tees.ca/');
        foreach ($channels as $channel) {
            $xw->startElement('channel');
            $xw->writeAttribute('id', (string) $channel['epg_channel_id']);
            $xw->writeElement('display-name', (string) $channel['name']);
            $xw->endElement(); // channel
        }
        $chunk = $xw->flush(true);
        if ($chunk !== '' && gzwrite($gz, $chunk) === false) {
            return false;
        }

        // Programmes, streamed per channel in start order. A channel
        // mapped to several sources lists each source's programmes under
        // that source's epg_channel_id — hence the per-row source filter
        // in the combined export ($epgSourceId = 0).
        $stmtAll = $pdo->prepare(
            'SELECT title, description, start_at, end_at, icon_url, categories, epg_channel_id'
            . ' FROM programmes WHERE channel_id = ? ORDER BY start_at ASC'
        );
        $stmtOne = $pdo->prepare(
            'SELECT title, description, start_at, end_at, icon_url, categories, epg_channel_id'
            . ' FROM programmes WHERE channel_id = ? AND epg_source_id = ? ORDER BY start_at ASC'
        );
        foreach ($channels as $channel) {
            $rowSourceId = $epgSourceId > 0 ? $epgSourceId : (int) ($channel['epg_source_id'] ?? 0);
            if ($rowSourceId > 0) {
                $stmtOne->execute([(int) $channel['channel_id'], $rowSourceId]);
                $rows = $stmtOne->fetchAll();
            } else {
                $stmtAll->execute([(int) $channel['channel_id']]);
                $rows = $stmtAll->fetchAll();
            }
            foreach ($rows as $row) {
                $xw->startElement('programme');
                $xw->writeAttribute('start', epgXmltvTime((string) $row['start_at']));
                $xw->writeAttribute('stop', epgXmltvTime((string) $row['end_at']));
                $xw->writeAttribute('channel', (string) $row['epg_channel_id']);
                $xw->writeElement('title', (string) $row['title']);
                if ($row['description'] !== null && $row['description'] !== '') {
                    $xw->writeElement('desc', (string) $row['description']);
                }
                if ($row['icon_url'] !== null && $row['icon_url'] !== '') {
                    $xw->startElement('icon');
                    $xw->writeAttribute('src', (string) $row['icon_url']);
                    $xw->endElement();
                }
                $cats = json_decode((string) ($row['categories'] ?? ''), true);
                if (is_array($cats)) {
                    foreach ($cats as $cat) {
                        $xw->writeElement('category', (string) $cat);
                    }
                }
                $xw->endElement(); // programme
            }
            $chunk = $xw->flush(true);
            if ($chunk !== '' && gzwrite($gz, $chunk) === false) {
                return false;
            }
        }
        $xw->endElement(); // tv
        $xw->endDocument();
        $chunk = $xw->flush(true);
        if ($chunk !== '' && gzwrite($gz, $chunk) === false) {
            return false;
        }
        return true;
    } finally {
        gzclose($gz);
    }
}

/** 'Y-m-d H:i:s' (UTC) → XMLTV 'YYYYMMDDHHMMSS +0000'. */
function epgXmltvTime(string $datetime): string
{
    $ts = strtotime($datetime);
    if ($ts === false) {
        return '';
    }
    return gmdate('YmdHis', $ts) . ' +0000';
}

/**
 * Combined export (full FAST run only): guide.xml.gz + epg-report.json
 * covering all four FAST sources, built from the database.
 * @return int exit code.
 */
function writeCombinedExport(PDO $pdo, string $cacheDir): int
{
    $channels = Db::fetchAll(
        'SELECT c.id AS channel_id, c.name AS name, m.epg_channel_id AS epg_channel_id,'
        . ' m.epg_source_id AS epg_source_id'
        . ' FROM epg_mappings m JOIN channels c ON c.id = m.channel_id'
        . ' JOIN epg_sources es ON es.id = m.epg_source_id'
        . " WHERE es.name IN ('pluto-tv-ca','plex-ca','samsungtvplus-ca','xumo-play')"
        . ' ORDER BY c.name ASC, m.epg_channel_id ASC'
    );
    // One channel may map to several sources; the combined guide lists
    // each (channel, epg_channel_id) pair once, with its own programmes.
    $gzPath = $cacheDir . '/guide.xml.gz';
    $tmpPath = $gzPath . '.tmp';
    if (!writeSubsetGuide($pdo, $tmpPath, $channels, 0)) {
        @unlink($tmpPath);
        nsEpgOut('FAILED: Cannot write combined guide: ' . $gzPath);
        return 1;
    }
    if (!rename($tmpPath, $gzPath)) {
        @unlink($tmpPath);
        nsEpgOut('FAILED: Cannot publish combined guide: ' . $gzPath);
        return 1;
    }
    $combined = ['generated_at' => gmdate('c'), 'sources' => []];
    foreach (NS_EPG_FAST_SLUGS as $slug) {
        $raw = @file_get_contents($cacheDir . '/' . $slug . '-epg-report.json');
        $decoded = $raw === false ? null : json_decode($raw, true);
        $combined['sources'][$slug] = is_array($decoded) ? $decoded : ['error' => 'no per-source report'];
    }
    if (file_put_contents(
        $cacheDir . '/epg-report.json',
        (string) json_encode($combined, JSON_UNESCAPED_SLASHES | JSON_PRETTY_PRINT)
    ) === false) {
        nsEpgOut('FAILED: Cannot write combined report: ' . $cacheDir . '/epg-report.json');
        return 1;
    }
    nsEpgOut('Combined guide.xml.gz + epg-report.json written (' . count($channels) . ' mapped channel entries).');
    return 0;
}

/**
 * --report: missing-guide report from the database only. No fetch,
 * no writes. Per source: approved channels (source-scoped) with no
 * epg_mappings row.
 */
function reportMissingGuide(PDO $pdo, array $slugs): int
{
    echo "NorthStream — missing-guide report (" . gmdate('Y-m-d H:i:s') . " UTC)\n";
    echo "Read-only: no fetch, no writes.\n\n";
    $anyMissing = false;
    foreach ($slugs as $slug) {
        $def = NS_EPG_SOURCES[$slug];
        $epgRow = Db::fetchOne('SELECT id, last_fetch, status FROM epg_sources WHERE name = ? LIMIT 1', [$def['name']]);
        if ($epgRow === null) {
            echo '[' . $slug . "] no epg_sources row yet (migration 005 not applied, or never imported).\n\n";
            continue;
        }
        $epgSourceId = (int) $epgRow['id'];
        $coverable = coverableChannels($pdo, $slug);
        $mappedIds = [];
        foreach (Db::fetchAll(
            'SELECT channel_id FROM epg_mappings WHERE epg_source_id = ?',
            [$epgSourceId]
        ) as $row) {
            $mappedIds[(int) $row['channel_id']] = true;
        }
        $approvedNames = [];
        $unmapped = [];
        foreach ($coverable as $row) {
            $cid = (int) $row['channel_id'];
            if (!isset($approvedNames[$cid])) {
                $approvedNames[$cid] = (string) $row['name'];
            }
            if (!isset($mappedIds[$cid]) && !in_array((string) $row['name'], $unmapped, true)) {
                $unmapped[] = (string) $row['name'];
            }
        }
        sort($unmapped);
        $stored = (int) (Db::fetchOne(
            'SELECT COUNT(*) AS n FROM programmes WHERE epg_source_id = ?',
            [$epgSourceId]
        )['n'] ?? 0);
        echo '[' . $slug . '] last_fetch=' . (string) ($epgRow['last_fetch'] ?? 'never')
            . ' status=' . (string) ($epgRow['status'] ?? '—')
            . ' stored_programmes=' . $stored . "\n";
        echo '  approved channels: ' . count($approvedNames)
            . ' | mapped: ' . count($mappedIds)
            . ' | missing guide: ' . count($unmapped) . "\n";
        if ($unmapped !== []) {
            $anyMissing = true;
            $shown = array_slice($unmapped, 0, 50);
            foreach ($shown as $name) {
                echo '    - ' . $name . "\n";
            }
            if (count($unmapped) > 50) {
                echo '    ... and ' . (count($unmapped) - 50) . " more\n";
            }
        }
        echo "\n";
    }
    return 0; // Missing guide is a report, not a failure.
}

/**
 * --dry-run: fetch + parse + report counts. Writes cache files only;
 * no database rows are written.
 */
function dryRunImport(PDO $pdo, array $slugs, string $cacheDir, string $guideFile): int
{
    $failed = false;
    foreach ($slugs as $slug) {
        $fetched = fetchGuide($slug, $cacheDir, $guideFile);
        if (is_string($fetched)) {
            nsEpgOut('DRY RUN FAILED [' . $slug . ']: ' . $fetched);
            $failed = true;
            continue;
        }
        $coverable = coverableChannels($pdo, $slug);
        $coverableById = [];
        $wouldMap = 0;
        $seen = [];
        foreach ($coverable as $row) {
            $cid = (int) $row['channel_id'];
            $coverableById[$cid] = true;
            if (isset($fetched['channels'][(string) $row['feed_id']]) && !isset($seen[$cid])) {
                $seen[$cid] = true;
                $wouldMap++;
            }
        }
        nsEpgOut('DRY RUN [' . $slug . '] — guide: ' . count($fetched['channels'])
            . ' channels, ' . $fetched['counts']['programmes'] . ' programmes ('
            . $fetched['counts']['skipped_malformed'] . ' malformed).');
        nsEpgOut('  approved channels (this source): ' . count($coverableById)
            . ' | would map (exact tvg-id): ' . $wouldMap
            . ' | would stay unmapped: ' . (count($coverableById) - $wouldMap) . '.');
    }
    nsEpgOut($failed ? 'DRY RUN — failures above; nothing written.' : 'DRY RUN — nothing written to the database.');
    return $failed ? 1 : 0;
}
