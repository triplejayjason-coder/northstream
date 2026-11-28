<?php
declare(strict_types=1);

/**
 * NorthStream admin — dashboard.
 * Shows REAL counts queried live with PDO prepared statements.
 * Zeros at first — never hardcoded, never faked.
 * Included only through the front controller (public/index.php).
 */
if (!defined('NS_BOOT')) {
    http_response_code(403);
    exit('Forbidden');
}

Auth::requireLogin();
$pdo = Db::pdo();

$count = static function (string $sql, array $params = []) use ($pdo): int {
    $stmt = $pdo->prepare($sql);
    $stmt->execute($params);
    return (int) $stmt->fetchColumn();
};

$counts = [
    'Channels'          => $count('SELECT COUNT(*) FROM channels'),
    'Streams (total)'   => $count('SELECT COUNT(*) FROM streams'),
    'Streams approved'  => $count(
        "SELECT COUNT(*) FROM streams WHERE approval_status = 'approved' AND status = 'active'"
    ),
    'Streams unapproved' => $count(
        "SELECT COUNT(*) FROM streams WHERE approval_status = 'unapproved'"
    ),
    'Sources'           => $count('SELECT COUNT(*) FROM sources'),
    'App versions'      => $count('SELECT COUNT(*) FROM app_versions'),
    'Current version'   => $count('SELECT COUNT(*) FROM app_versions WHERE is_current = 1'),
    'Pending duplicates' => $count("SELECT COUNT(*) FROM duplicates WHERE status = 'pending'"),
    'VOD items'         => $count('SELECT COUNT(*) FROM vod_items'),
    'Jobs pending'      => $count("SELECT COUNT(*) FROM jobs WHERE state = 'pending'"),
];

$logs = Db::fetchAll(
    'SELECT level, message, context, created_at FROM logs ORDER BY id DESC LIMIT 10'
);

AdminView::header('Dashboard');
?>
<h1>Dashboard</h1>
<p class="muted">Live counts from the database. The catalogue starts empty and
is populated only by real imports from approved sources — no mock data.</p>

<div class="cards">
<?php foreach ($counts as $label => $value): ?>
    <div class="card"><b><?php echo (int) $value; ?></b><?php echo AdminView::esc($label); ?></div>
<?php endforeach; ?>
</div>

<h2>Recent log entries</h2>
<?php if ($logs === []): ?>
<p class="muted">No log entries yet.</p>
<?php else: ?>
<table>
    <tr><th>When</th><th>Level</th><th>Message</th><th>Context</th></tr>
    <?php foreach ($logs as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['created_at']); ?></td>
        <td><?php echo AdminView::esc((string) $row['level']); ?></td>
        <td><?php echo AdminView::esc((string) $row['message']); ?></td>
        <td><?php echo AdminView::esc((string) ($row['context'] ?? '')); ?></td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>

<p class="muted">Approval boundary: the API serves only streams that are both
approved and active. Imported streams start unapproved and disabled.</p>
<?php
AdminView::footer();
