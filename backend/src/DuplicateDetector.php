<?php
declare(strict_types=1);

/**
 * NorthStream — duplicate detection (plan §6.7, §17 Phase 3).
 *
 * Finds candidate duplicate channel pairs and inserts them into the
 * `duplicates` table with status 'pending'. NEVER auto-merges, NEVER
 * deletes anything: a human decides merge / exclude / prioritise in
 * the admin queue (admin/duplicates.php).
 *
 * Match types (all SQL-driven, no PHP pairwise scan):
 *   same-url — two different channels share an identical stream URL.
 *   same-id  — two channel rows share one iptv_org_id (the UNIQUE key
 *              on channels.iptv_org_id normally prevents this; kept as
 *              a safety check, e.g. after a manual add that bypassed it).
 *   name     — same normalised name (lowercased, non-alphanumerics
 *              stripped) in the same country. Only 'active' channels
 *              are considered, and names shorter than 3 normalised
 *              characters are ignored to avoid junk matches.
 *
 * A pair already present in `duplicates` (either order, same
 * match_type, any status) is never inserted twice. Used both by the
 * standalone CLI (jobs/detect-duplicates.php) and by the importer,
 * which calls ::detect() at the end of a successful run.
 */
final class DuplicateDetector
{
    /**
     * Run all three detectors. Returns counts per match type of
     * NEW pending rows inserted.
     *
     * @return array{same-url:int,same-id:int,name:int}
     */
    public static function detect(PDO $pdo): array
    {
        $inserted = ['same-url' => 0, 'same-id' => 0, 'name' => 0];

        $inserted['same-url'] = self::detectSameUrl($pdo);
        $inserted['same-id'] = self::detectSameId($pdo);
        $inserted['name'] = self::detectName($pdo);

        Logger::log($pdo, 'info', 'duplicates.detect', $inserted);
        return $inserted;
    }

    private static function detectSameUrl(PDO $pdo): int
    {
        // One row per (url, channel): a channel with the same URL twice
        // is not a duplicate of itself.
        $rows = Db::fetchAll(
            'SELECT s.url, GROUP_CONCAT(DISTINCT s.channel_id ORDER BY s.channel_id) AS channel_ids'
            . ' FROM streams s'
            . ' GROUP BY s.url HAVING COUNT(DISTINCT s.channel_id) > 1'
        );
        $count = 0;
        foreach ($rows as $row) {
            $ids = array_map(
                'intval',
                explode(',', (string) ($row['channel_ids'] ?? ''))
            );
            $count += self::insertPairs($pdo, $ids, 'same-url');
        }
        return $count;
    }

    private static function detectSameId(PDO $pdo): int
    {
        $rows = Db::fetchAll(
            'SELECT iptv_org_id, GROUP_CONCAT(id ORDER BY id) AS channel_ids'
            . ' FROM channels WHERE iptv_org_id IS NOT NULL AND iptv_org_id <> \'\''
            . ' GROUP BY iptv_org_id HAVING COUNT(*) > 1'
        );
        $count = 0;
        foreach ($rows as $row) {
            $ids = array_map(
                'intval',
                explode(',', (string) ($row['channel_ids'] ?? ''))
            );
            $count += self::insertPairs($pdo, $ids, 'same-id');
        }
        return $count;
    }

    private static function detectName(PDO $pdo): int
    {
        $rows = Db::fetchAll(
            "SELECT LOWER(REGEXP_REPLACE(name, '[^a-z0-9]', '')) AS norm,"
            . ' country, GROUP_CONCAT(id ORDER BY id) AS channel_ids'
            . " FROM channels WHERE status = 'active'"
            . " GROUP BY norm, country"
            . ' HAVING COUNT(*) > 1 AND CHAR_LENGTH(norm) >= 3'
        );
        $count = 0;
        foreach ($rows as $row) {
            $ids = array_map(
                'intval',
                explode(',', (string) ($row['channel_ids'] ?? ''))
            );
            $count += self::insertPairs($pdo, $ids, 'name');
        }
        return $count;
    }

    /**
     * Insert every unordered pair from $ids as a pending duplicate.
     * Returns the number of NEW rows inserted.
     *
     * @param int[] $ids
     */
    private static function insertPairs(PDO $pdo, array $ids, string $matchType): int
    {
        $ids = array_values(array_unique(array_filter($ids, static fn ($id) => $id > 0)));
        sort($ids);
        $count = 0;
        $n = count($ids);
        for ($i = 0; $i < $n; $i++) {
            for ($j = $i + 1; $j < $n; $j++) {
                $a = $ids[$i];
                $b = $ids[$j];
                $exists = Db::fetchOne(
                    'SELECT id FROM duplicates'
                    . ' WHERE match_type = ?'
                    . ' AND ((channel_id_a = ? AND channel_id_b = ?)'
                    . ' OR (channel_id_a = ? AND channel_id_b = ?)) LIMIT 1',
                    [$matchType, $a, $b, $b, $a]
                );
                if ($exists !== null) {
                    continue;
                }
                Db::exec(
                    'INSERT INTO duplicates (channel_id_a, channel_id_b, match_type, status)'
                    . " VALUES (?, ?, ?, 'pending')",
                    [$a, $b, $matchType]
                );
                $count++;
            }
        }
        return $count;
    }
}
