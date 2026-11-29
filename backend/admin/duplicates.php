<?php
declare(strict_types=1);

/**
 * NorthStream admin — duplicate queue (plan §6.7, §17 Phase 3).
 * Lists pending duplicates found by jobs/detect-duplicates.php (also
 * run at the end of every importer run). Admin actions, all POST +
 * CSRF, all logged, nothing silently deleted:
 *
 *   Merge A/B    — re-point the LOSING channel's streams to the
 *                   surviving channel, mark the loser status='merged',
 *                   mark the duplicate row status='merged'.
 *   Exclude A/B  — mark that channel status='excluded' (its streams
 *                   stay in the DB, unserved), duplicate row 'ignored'.
 *   Prioritise A/B — record the preferred channel on the duplicate row
 *                   (status='prioritised', preferred_channel_id);
 *                   channel statuses are NOT changed.
 *
 * Feeds/logos of a merged-away channel stay attached to that channel
 * row (which is kept, status='merged'); only streams are re-pointed,
 * per the Phase 3 contract.
 * Included only through the front controller (public/index.php).
 */
if (!defined('NS_BOOT')) {
    http_response_code(403);
    exit('Forbidden');
}

Auth::requireLogin();
$pdo = Db::pdo();
$notice = '';
$error = '';
$username = (string) Auth::currentUsername();

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    if (!Csrf::validate()) {
        $error = 'Invalid request. Please try again.';
    } else {
        $dupId = (int) ($_POST['duplicate_id'] ?? 0);
        $action = (string) ($_POST['action'] ?? '');
        $dup = $dupId > 0 ? Db::fetchOne(
            'SELECT * FROM duplicates WHERE id = ? LIMIT 1',
            [$dupId]
        ) : null;
        if ($dup === null) {
            $error = 'Unknown duplicate entry.';
        } elseif (!in_array($action, ['merge_a', 'merge_b', 'exclude_a', 'exclude_b', 'prioritise_a', 'prioritise_b'], true)) {
            $error = 'Unknown action.';
        } else {
            $a = (int) $dup['channel_id_a'];
            $b = (int) $dup['channel_id_b'];
            $winner = str_ends_with($action, '_a') ? $a : $b;
            $loser = str_ends_with($action, '_a') ? $b : $a;
            $kind = explode('_', $action)[0];

            $pdo->beginTransaction();
            try {
                if ($kind === 'merge') {
                    Db::exec(
                        'UPDATE streams SET channel_id = ? WHERE channel_id = ?',
                        [$winner, $loser]
                    );
                    Db::exec(
                        "UPDATE channels SET status = 'merged' WHERE id = ?",
                        [$loser]
                    );
                    Db::exec(
                        "UPDATE duplicates SET status = 'merged', preferred_channel_id = ?,"
                        . ' resolution_note = ?, resolved_by = ?, resolved_at = NOW() WHERE id = ?',
                        [
                            $winner,
                            'Merged channel #' . $loser . ' into #' . $winner . '; streams re-pointed.',
                            $username, $dupId,
                        ]
                    );
                    $notice = 'Merged channel #' . $loser . ' into #' . $winner . ' (streams re-pointed).';
                } elseif ($kind === 'exclude') {
                    Db::exec(
                        "UPDATE channels SET status = 'excluded' WHERE id = ?",
                        [$loser]
                    );
                    Db::exec(
                        "UPDATE duplicates SET status = 'ignored', preferred_channel_id = ?,"
                        . ' resolution_note = ?, resolved_by = ?, resolved_at = NOW() WHERE id = ?',
                        [
                            $winner,
                            'Excluded channel #' . $loser . '; kept #' . $winner . '.',
                            $username, $dupId,
                        ]
                    );
                    $notice = 'Channel #' . $loser . ' excluded; #' . $winner . ' kept.';
                } else { // prioritise
                    Db::exec(
                        "UPDATE duplicates SET status = 'prioritised', preferred_channel_id = ?,"
                        . ' resolution_note = ?, resolved_by = ?, resolved_at = NOW() WHERE id = ?',
                        [
                            $winner,
                            'Prioritised channel #' . $winner . ' over #' . $loser . '; both kept.',
                            $username, $dupId,
                        ]
                    );
                    $notice = 'Channel #' . $winner . ' recorded as preferred; both channels kept.';
                }
                $pdo->commit();
            } catch (Throwable $e) {
                $pdo->rollBack();
                $error = 'Action failed: ' . $e->getMessage();
            }
            if ($error === '') {
                Logger::log($pdo, 'info', 'admin.duplicate_' . $kind, [
                    'user' => $username, 'duplicate_id' => $dupId,
                    'winner' => $winner, 'loser' => $loser,
                ]);
            }
        }
    }
}

/** Channel label for the queue: name + iptv-org id + status. */
$label = static function (PDO $pdo, int $channelId): string {
    $row = Db::fetchOne(
        'SELECT name, iptv_org_id, status FROM channels WHERE id = ? LIMIT 1',
        [$channelId]
    );
    if ($row === null) {
        return '#' . $channelId . ' (deleted)';
    }
    return (string) $row['name'] . ' [' . (string) ($row['iptv_org_id'] ?? 'manual') . '] (' . (string) $row['status'] . ')';
};

$pending = Db::fetchAll(
    "SELECT id, channel_id_a, channel_id_b, match_type, created_at FROM duplicates"
    . " WHERE status = 'pending' ORDER BY id ASC LIMIT 200"
);
$resolved = Db::fetchAll(
    'SELECT id, channel_id_a, channel_id_b, match_type, status,'
    . ' preferred_channel_id, resolution_note, resolved_by, resolved_at'
    . " FROM duplicates WHERE status <> 'pending' ORDER BY id DESC LIMIT 20"
);

AdminView::header('Duplicates');
?>
<h1>Duplicate queue</h1>
<p class="muted">Candidate duplicates found by the detector (same stream
URL, same iptv-org ID, or same normalised name in the same country).
Nothing is auto-merged: pick an action per pair. Merge re-points the
loser's streams to the survivor and marks the loser merged; Exclude
marks that channel excluded; Prioritise records the preferred channel
and keeps both. Nothing is deleted.</p>
<?php if ($notice !== ''): ?>
<p class="ok"><?php echo AdminView::esc($notice); ?></p>
<?php endif; ?>
<?php if ($error !== ''): ?>
<p class="error"><?php echo AdminView::esc($error); ?></p>
<?php endif; ?>

<h2>Pending (<?php echo count($pending); ?> shown, max 200)</h2>
<?php if ($pending === []): ?>
<p class="muted">No pending duplicates. Run the detector (or an import) to populate the queue.</p>
<?php else: ?>
<table>
    <tr><th>Match</th><th>Channel A</th><th>Channel B</th><th>Found</th><th>Actions</th></tr>
    <?php foreach ($pending as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['match_type']); ?></td>
        <td>#<?php echo (int) $row['channel_id_a']; ?> <?php echo AdminView::esc($label($pdo, (int) $row['channel_id_a'])); ?></td>
        <td>#<?php echo (int) $row['channel_id_b']; ?> <?php echo AdminView::esc($label($pdo, (int) $row['channel_id_b'])); ?></td>
        <td><?php echo AdminView::esc((string) $row['created_at']); ?></td>
        <td>
            <form method="post" action="/admin/duplicates" style="display:inline">
                <?php echo Csrf::field(); ?>
                <input type="hidden" name="duplicate_id" value="<?php echo (int) $row['id']; ?>">
                <button type="submit" name="action" value="merge_a" onclick="return confirm('Merge B into A? B\'s streams move to A and B becomes merged.')">Merge B→A</button>
                <button type="submit" name="action" value="merge_b" onclick="return confirm('Merge A into B? A\'s streams move to B and A becomes merged.')">Merge A→B</button>
                <button type="submit" name="action" value="exclude_a">Exclude A</button>
                <button type="submit" name="action" value="exclude_b">Exclude B</button>
                <button type="submit" name="action" value="prioritise_a">Prefer A</button>
                <button type="submit" name="action" value="prioritise_b">Prefer B</button>
            </form>
        </td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>

<h2>Recently resolved</h2>
<?php if ($resolved === []): ?>
<p class="muted">Nothing resolved yet.</p>
<?php else: ?>
<table>
    <tr><th>Match</th><th>Channels</th><th>Outcome</th><th>Preferred</th><th>Note</th><th>By / when</th></tr>
    <?php foreach ($resolved as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['match_type']); ?></td>
        <td>#<?php echo (int) $row['channel_id_a']; ?> / #<?php echo (int) $row['channel_id_b']; ?></td>
        <td><?php echo AdminView::esc((string) $row['status']); ?></td>
        <td><?php echo $row['preferred_channel_id'] !== null ? '#' . (int) $row['preferred_channel_id'] : '—'; ?></td>
        <td><?php echo AdminView::esc((string) ($row['resolution_note'] ?? '')); ?></td>
        <td><?php echo AdminView::esc((string) ($row['resolved_by'] ?? '')); ?><br>
            <?php echo AdminView::esc((string) ($row['resolved_at'] ?? '')); ?></td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>
<?php
AdminView::footer();
