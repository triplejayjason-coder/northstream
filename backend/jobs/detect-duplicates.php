<?php
declare(strict_types=1);

/**
 * NorthStream — duplicate-detection runner (plan §6.7, §17 Phase 3).
 *
 * CLI only. Runs the SQL-driven detectors in src/DuplicateDetector.php
 * and inserts new pending rows into `duplicates`. Never merges,
 * never deletes — the admin queue (admin/duplicates.php) decides.
 *
 * The importer already calls the detector at the end of a successful
 * run; this script is the standalone backstop (e.g. after manual
 * channel adds). Safe to run repeatedly: pairs already present in
 * `duplicates` are never inserted twice.
 *
 * Run from cron on the host:
 *   /usr/local/bin/php /home/xdhb2564/northstream-jobs/detect-duplicates.php
 */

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
    fwrite(STDERR, "detect-duplicates: cannot find src/bootstrap.php\n");
    exit(1);
}

$lockFile = rtrim(sys_get_temp_dir(), DIRECTORY_SEPARATOR) . '/northstream-detect-duplicates.lock';
$lockFh = fopen($lockFile, 'c');
if ($lockFh === false || !flock($lockFh, LOCK_EX | LOCK_NB)) {
    fwrite(STDERR, "detect-duplicates: another detection run is already running\n");
    exit(2);
}

try {
    $pdo = Db::pdo();
    Db::exec(
        "INSERT INTO jobs (job_name, payload, state, attempts, started_at)"
        . " VALUES ('detect-duplicates', ?, 'running', 0, NOW())",
        [json_encode(['started' => gmdate('Y-m-d H:i:s')], JSON_UNESCAPED_SLASHES)]
    );
    $jobId = (int) $pdo->lastInsertId();

    $found = DuplicateDetector::detect($pdo);

    Db::exec(
        "UPDATE jobs SET state = 'done', finished_at = NOW(), message = ?, payload = ? WHERE id = ?",
        [
            'Duplicate detection complete.',
            json_encode(['found' => $found], JSON_UNESCAPED_SLASHES),
            $jobId,
        ]
    );
    echo '[' . gmdate('Y-m-d H:i:s') . '] Duplicate detection complete: '
        . json_encode($found, JSON_UNESCAPED_SLASHES) . "\n";
    exit(0);
} catch (Throwable $e) {
    fwrite(STDERR, 'detect-duplicates: ' . $e->getMessage() . "\n");
    try {
        Logger::log(Db::pdo(), 'error', 'duplicates.detect_failed', ['message' => $e->getMessage()]);
    } catch (Throwable) {
        // Never mask the original error.
    }
    exit(1);
} finally {
    flock($lockFh, LOCK_UN);
    fclose($lockFh);
}
