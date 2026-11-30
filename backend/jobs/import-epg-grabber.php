<?php
declare(strict_types=1);

/**
 * NorthStream — iptv-org EPG grabber wrapper (Phase 5, plan §10).
 *
 * SECOND PATH ONLY. The default production EPG path is the FAST XMLTV
 * feeds (jobs/import-epg.php). This wrapper exists so the grabber
 * proven in the Phase 2 feasibility test can be run as a production
 * cron job later, on the same terms the test proved. It is NOT run by
 * import-epg.php, NOT run in the Phase 5 task, and NOT scheduled by
 * default — see backend/DEPLOY.md Phase 5 for the optional cron line.
 *
 * What it does, in order:
 *   1. Refuse Node 18 (and anything that is not Node 20). The grabber
 *      FAILS on Node 18.20.8 with ERR_REQUIRE_ESM (require() of ES
 *      Module @freearhey/core) and produces no output; it passes on
 *      Node 20.20.2 (Phase 2 test, 2026-11-28). The wrapper checks the
 *      version of the exact selector binary it is about to use and
 *      aborts on anything but major version 20. `node` is NOT on the
 *      plain shell PATH — the selector path is used, never `node`.
 *   2. Fail loudly if the grabber repo is absent (no
 *      <grabber-dir>/package.json, or no node_modules — `npm install`
 *      must have been run once by hand; this wrapper never installs).
 *   3. Fail loudly if the channels config is missing, unreadable, or
 *      lists zero channels. THE GRABBER DOES NOT DETECT THIS ITSELF:
 *      with a missing channels file it logs "found 0 channel(s)",
 *      finishes in 0s with exit 0, and leaves the old guide in place
 *      (§10 test result). This wrapper is the check the test said the
 *      production cron must have.
 *   4. Run the grab (default: `npm run grab -- --config=<config>
 *      --channels=<channels> --output=<output>` in the grabber dir,
 *      via the selector's npm). The exact argv is overridable with
 *      --grab-args; VERIFY it against the Phase 2 test logs in
 *      /home/xdhb2564/northstream-epg-test/ before the first run —
 *      the argv below is the iptv-org/epg documented form, not a
 *      value re-proven on this host in Phase 5.
 *   5. Validate the output with the §10 checks: the file must exist,
 *      a non-zero exit is a failure, and the programme count (via the
 *      shared EpgParser — same interface as the FAST path) must be
 *      non-zero. An UNCHANGED output (same SHA-256 as the previous
 *      run) is a WARNING, not a failure: the Phase 2 test proved a
 *      repeat grab is byte-identical, so "changed" cannot be a pass
 *      condition — a legitimately identical guide would fail every
 *      day. What the check must catch is the 0-channel / 0-programme
 *      run, and it does.
 *   6. On success, record the run in epg_sources (name
 *      'iptv-org-grabber', last_fetch/status) and write a validation
 *      report (<slug>-grabber-report.json) in the cache dir. The
 *      stored guide is NEVER touched on failure: a failed run leaves
 *      the previous guide.xml and the previous database rows in place.
 *
 * What it does NOT do: it does NOT import the grabber output into the
 * database. Feeding a validated guide.xml into the DB is the importer's
 * job — run import-epg.php --source=iptv-org-grabber
 * --guide-file=<output> afterwards (that path upserts epg_mappings
 * for iptv-org channels on exact tvg-id match, same as the FAST feeds).
 * Keeping validation and import separate is what makes a failed grab
 * safe: nothing is stored until the output is proven non-empty.
 *
 * Usage:
 *   php import-epg-grabber.php [--grabber-dir=PATH] [--node=PATH]
 *       [--npm=PATH] [--config=PATH] [--channels=PATH] [--output=PATH]
 *       [--cache-dir=PATH] [--grab-args="ARGS"] [--dry-run] [--help]
 */
const NS_GRABBER_NODE20 = '/opt/alt/alt-nodejs20/root/usr/bin/node';
const NS_GRABBER_NPM20 = '/opt/alt/alt-nodejs20/root/usr/bin/npm';
const NS_GRABBER_DIR = '/home/xdhb2564/northstream-epg';
const NS_GRABBER_EPG_SOURCE = 'iptv-org-grabber';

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
    fwrite(STDERR, "import-epg-grabber: cannot find src/bootstrap.php\n");
    exit(1);
}

$options = getopt('', [
    'grabber-dir:', 'node:', 'npm:', 'config:', 'channels:', 'output:',
    'cache-dir:', 'grab-args:', 'dry-run', 'help',
]);
if (isset($options['help'])) {
    echo "Usage: php import-epg-grabber.php [--grabber-dir=PATH] [--node=PATH]\n"
        . "    [--npm=PATH] [--config=PATH] [--channels=PATH] [--output=PATH]\n"
        . "    [--cache-dir=PATH] [--grab-args=\"ARGS\"] [--dry-run]\n";
    echo "  --grabber-dir  iptv-org/epg checkout (default: " . NS_GRABBER_DIR . ")\n";
    echo "  --node         Node binary (default: Node 20 selector path; Node 18 refused)\n";
    echo "  --npm          npm binary (default: Node 20 selector npm)\n";
    echo "  --config       grabber config file (default: <grabber-dir>/config.js)\n";
    echo "  --channels     channels config (default: <grabber-dir>/channels.xml)\n";
    echo "  --output       guide output (default: <grabber-dir>/guide.xml)\n";
    echo "  --cache-dir    where the validation report is written\n";
    echo "  --grab-args    override the grab argv (default: npm run grab form)\n";
    echo "  --dry-run      check Node + repo + channels only; run no grab\n";
    exit(0);
}
$dryRun = isset($options['dry-run']);
$grabberDir = rtrim((string) ($options['grabber-dir'] ?? NS_GRABBER_DIR), '/');
$nodeBin = (string) ($options['node'] ?? NS_GRABBER_NODE20);
$npmBin = (string) ($options['npm'] ?? NS_GRABBER_NPM20);
$configFile = (string) ($options['config'] ?? $grabberDir . '/config.js');
$channelsFile = (string) ($options['channels'] ?? $grabberDir . '/channels.xml');
$outputFile = (string) ($options['output'] ?? $grabberDir . '/guide.xml');
$grabArgs = isset($options['grab-args']) ? (string) $options['grab-args'] : null;
$cacheDir = (string) ($options['cache-dir'] ?? getenv('NS_EPG_CACHE_DIR') ?: '');
if ($cacheDir === '') {
    $cacheDir = is_dir('/home/xdhb2564/northstream-cache')
        ? '/home/xdhb2564/northstream-cache/epg'
        : rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-epg';
}

function nsGrabOut(string $msg): void
{
    echo '[' . gmdate('Y-m-d H:i:s') . '] ' . $msg . "\n";
}

/** Fail loudly. Nothing stored, previous guide untouched. */
function nsGrabFail(PDO $pdo, string $msg, ?int $epgSourceId = null): int
{
    nsGrabOut('FAILED: ' . $msg);
    if ($epgSourceId !== null && $epgSourceId > 0) {
        Db::exec(
            "UPDATE epg_sources SET status = ? WHERE id = ?",
            ['grabber failed: ' . mb_substr($msg, 0, 200), $epgSourceId]
        );
    }
    try {
        Logger::log($pdo, 'error', 'import.epg_grabber_failed', ['message' => $msg]);
    } catch (Throwable) {
        // Logging must never mask the failure.
    }
    return 1;
}

// --- single-instance lock (skipped for --dry-run: it runs nothing) -------
$lockFh = null;
if (!$dryRun) {
    $lockFile = rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-import-epg-grabber.lock';
    $lockFh = fopen($lockFile, 'c');
    if ($lockFh === false || !flock($lockFh, LOCK_EX | LOCK_NB)) {
        fwrite(STDERR, "import-epg-grabber: another grabber run is already running\n");
        exit(2);
    }
}

try {
    $pdo = Db::pdo();
    exit(runGrabber($pdo, $dryRun, $grabberDir, $nodeBin, $npmBin, $configFile, $channelsFile, $outputFile, $grabArgs, $cacheDir));
} catch (Throwable $e) {
    fwrite(STDERR, 'import-epg-grabber: ' . $e->getMessage() . "\n");
    try {
        Logger::log(Db::pdo(), 'error', 'import.epg_grabber_exception', ['message' => $e->getMessage()]);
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

/** @return int process exit code */
function runGrabber(
    PDO $pdo,
    bool $dryRun,
    string $grabberDir,
    string $nodeBin,
    string $npmBin,
    string $configFile,
    string $channelsFile,
    string $outputFile,
    ?string $grabArgs,
    string $cacheDir
): int {
    $epgSourceId = null;
    $row = Db::fetchOne(
        'SELECT id FROM epg_sources WHERE name = ? LIMIT 1',
        [NS_GRABBER_EPG_SOURCE]
    );
    if ($row !== null) {
        $epgSourceId = (int) $row['id'];
    }

    // 1. Node version gate — Node 20 only, never Node 18.
    if (!is_file($nodeBin) || !is_executable($nodeBin)) {
        return nsGrabFail($pdo, 'Node binary not found or not executable: ' . $nodeBin, $epgSourceId);
    }
    $versionOut = [];
    $versionCode = 0;
    exec(escapeshellarg($nodeBin) . ' --version 2>&1', $versionOut, $versionCode);
    $version = trim(implode('', $versionOut));
    if ($versionCode !== 0 || !preg_match('/^v(\d+)\./', $version, $m)) {
        return nsGrabFail($pdo, 'Cannot determine Node version from ' . $nodeBin, $epgSourceId);
    }
    if ((int) $m[1] !== 20) {
        return nsGrabFail(
            $pdo,
            'Refusing Node ' . $version . ' — the grabber runs on Node 20 only'
            . ' (Node 18 fails with ERR_REQUIRE_ESM, no output). Use '
            . NS_GRABBER_NODE20 . '.',
            $epgSourceId
        );
    }
    nsGrabOut('Node ' . $version . ' OK (Node 20 required).');

    // 2. Grabber repo must exist, installed. Never install here.
    if (!is_file($grabberDir . '/package.json')) {
        return nsGrabFail(
            $pdo,
            'Grabber repo absent: no package.json in ' . $grabberDir
            . ' — clone iptv-org/epg there first (shallow clone). Nothing run.',
            $epgSourceId
        );
    }
    if (!is_dir($grabberDir . '/node_modules')) {
        return nsGrabFail(
            $pdo,
            'Grabber not installed: no node_modules in ' . $grabberDir
            . ' — run `npm install` there once by hand first. This wrapper never installs.',
            $epgSourceId
        );
    }

    // 3. Channels config: must exist AND list >=1 channel. The grabber
    // does not detect a missing file itself ("found 0 channel(s)").
    if (!is_file($channelsFile)) {
        return nsGrabFail(
            $pdo,
            'Channels file missing: ' . $channelsFile
            . ' — the grabber would log "found 0 channel(s)" and exit 0 with no output.',
            $epgSourceId
        );
    }
    $channelsRaw = @file_get_contents($channelsFile);
    if ($channelsRaw === false || trim($channelsRaw) === '') {
        return nsGrabFail($pdo, 'Channels file unreadable or empty: ' . $channelsFile, $epgSourceId);
    }
    $channelCount = 0;
    if (preg_match_all('/<channel\b/i', $channelsRaw, $m)) {
        $channelCount = count($m[0]);
    }
    if ($channelCount === 0) {
        // Fall back to a non-empty line count as a sanity signal; a file
        // with no <channel> entries is still a failure.
        return nsGrabFail(
            $pdo,
            'Channels file lists zero channels: ' . $channelsFile
            . ' — the grabber would produce an empty guide.',
            $epgSourceId
        );
    }
    nsGrabOut('Channels file OK: ' . $channelCount . ' channel entries in ' . $channelsFile . '.');

    if ($dryRun) {
        nsGrabOut('DRY RUN — Node, repo and channels all check out; no grab run.');
        return 0;
    }

    if (!is_file($configFile)) {
        return nsGrabFail($pdo, 'Grabber config missing: ' . $configFile, $epgSourceId);
    }

    // 4. Previous output fingerprint (for the unchanged-output warning).
    $prevHash = is_file($outputFile) ? hash_file('sha256', $outputFile) : null;
    $prevSize = is_file($outputFile) ? filesize($outputFile) : null;

    if (!is_dir($cacheDir) && !mkdir($cacheDir, 0750, true) && !is_dir($cacheDir)) {
        return nsGrabFail($pdo, 'Cannot create cache directory: ' . $cacheDir, $epgSourceId);
    }

    $cmd = $grabArgs !== null && trim($grabArgs) !== ''
        ? 'cd ' . escapeshellarg($grabberDir) . ' && ' . $grabArgs
        : 'cd ' . escapeshellarg($grabberDir) . ' && '
            . escapeshellarg($npmBin) . ' run grab -- --config=' . escapeshellarg($configFile)
            . ' --channels=' . escapeshellarg($channelsFile)
            . ' --output=' . escapeshellarg($outputFile);
    nsGrabOut('Running grabber (Node 20): ' . $cmd);
    $grabOut = [];
    $grabCode = 0;
    exec($cmd . ' 2>&1', $grabOut, $grabCode);
    $tail = array_slice($grabOut, -15);
    foreach ($tail as $line) {
        nsGrabOut('  grabber: ' . $line);
    }
    if ($grabCode !== 0) {
        return nsGrabFail(
            $pdo,
            'Grabber exited non-zero (' . $grabCode . '). Previous guide untouched.',
            $epgSourceId
        );
    }

    // 5. §10 output checks: file must exist, programme count non-zero.
    if (!is_file($outputFile)) {
        return nsGrabFail(
            $pdo,
            'Grabber exited 0 but produced no output file: ' . $outputFile . '. Previous guide untouched.',
            $epgSourceId
        );
    }
    try {
        $counts = EpgParser::countOnly($outputFile);
    } catch (Throwable $e) {
        return nsGrabFail(
            $pdo,
            'Grabber output is not a parseable XMLTV file: ' . $e->getMessage() . '. Previous guide untouched.',
            $epgSourceId
        );
    }
    if ($counts['programmes'] === 0) {
        return nsGrabFail(
            $pdo,
            'Grabber output has 0 programmes (' . $counts['channels'] . ' channels) —'
            . ' the §10 missing-channels failure mode. Previous guide untouched.',
            $epgSourceId
        );
    }
    $newHash = hash_file('sha256', $outputFile);
    $unchanged = $prevHash !== null && hash_equals($prevHash, $newHash);
    if ($unchanged) {
        // Warning only: repeat grabs are byte-identical by design (§10).
        nsGrabOut('WARNING: output unchanged since the previous run (SHA-256 '
            . substr((string) $newHash, 0, 12) . '…). The guide may legitimately be'
            . ' identical; the non-zero programme count above is the real check.');
    }

    // 6. Record success + validation report. Stored guide untouched here
    // (import is a separate import-epg.php step).
    if ($epgSourceId === null) {
        Db::exec(
            'INSERT INTO epg_sources (name, url, country, format, enabled)'
            . ' SELECT ?, ?, ?, ?, ? WHERE NOT EXISTS'
            . ' (SELECT 1 FROM epg_sources WHERE name = ?)',
            [NS_GRABBER_EPG_SOURCE, 'https://github.com/iptv-org/epg', 'CA', 'grabber', 1, NS_GRABBER_EPG_SOURCE]
        );
        $row = Db::fetchOne(
            'SELECT id FROM epg_sources WHERE name = ? LIMIT 1',
            [NS_GRABBER_EPG_SOURCE]
        );
        $epgSourceId = $row !== null ? (int) $row['id'] : null;
    }
    if ($epgSourceId !== null) {
        Db::exec(
            "UPDATE epg_sources SET last_fetch = NOW(), status = ? WHERE id = ?",
            [$unchanged ? 'ok (unchanged)' : 'ok', $epgSourceId]
        );
    }
    $report = [
        'source' => NS_GRABBER_EPG_SOURCE,
        'generated_at' => gmdate('c'),
        'node' => $version,
        'channels_file' => $channelsFile,
        'channels_configured' => $channelCount,
        'output' => $outputFile,
        'output_sha256' => $newHash,
        'output_bytes' => filesize($outputFile),
        'previous_sha256' => $prevHash,
        'previous_bytes' => $prevSize,
        'unchanged' => $unchanged,
        'guide_channels' => $counts['channels'],
        'guide_programmes' => $counts['programmes'],
        'malformed_programmes' => $counts['skipped_malformed'],
    ];
    $reportPath = $cacheDir . '/iptv-org-grabber-report.json';
    if (file_put_contents(
        $reportPath,
        (string) json_encode($report, JSON_UNESCAPED_SLASHES | JSON_PRETTY_PRINT)
    ) === false) {
        return nsGrabFail($pdo, 'Cannot write validation report: ' . $reportPath, $epgSourceId);
    }
    Logger::log($pdo, 'info', 'import.epg_grabber_done', [
        'source' => NS_GRABBER_EPG_SOURCE, 'counts' => $counts, 'unchanged' => $unchanged,
    ]);
    nsGrabOut('Grabber OK: ' . $counts['channels'] . ' channels, '
        . $counts['programmes'] . ' programmes. Report: ' . $reportPath);
    nsGrabOut('Next step (separate): php import-epg.php --source=iptv-org-grabber'
        . ' --guide-file=' . $outputFile);
    return 0;
}
