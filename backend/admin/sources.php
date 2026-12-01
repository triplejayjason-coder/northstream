<?php
declare(strict_types=1);

/**
 * NorthStream admin — source management (plan §6.3, §17 Phase 3).
 * List sources; add a source; enable/disable; edit attribution;
 * approval workflow recorded in `source_approvals`.
 *
 * Approving a SOURCE does not approve its streams: every stream still
 * needs its own documented basis in `stream_approvals` before the API
 * serves it. FAST sources stay out until individually approved here.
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
        $action = (string) ($_POST['action'] ?? '');
        $sourceId = (int) ($_POST['source_id'] ?? 0);

        if ($action === 'add') {
            $name = trim((string) ($_POST['name'] ?? ''));
            $type = (string) ($_POST['type'] ?? 'manual');
            $url = trim((string) ($_POST['url'] ?? ''));
            $attribution = trim((string) ($_POST['attribution'] ?? ''));
            if ($name === '') {
                $error = 'A source needs a name.';
            } elseif (!in_array($type, ['iptv-org', 'm3u', 'fast', 'manual', 'premium', 'subscription', 'custom'], true)) {
                $error = 'Invalid source type.';
            } elseif ($url !== '' && filter_var($url, FILTER_VALIDATE_URL) === false) {
                $error = 'URL is not valid.';
            } else {
                Db::exec(
                    'INSERT INTO sources (name, type, url, attribution)'
                    . ' VALUES (?, ?, ?, ?)',
                    [$name, $type, $url === '' ? null : $url, $attribution === '' ? null : $attribution]
                );
                Logger::log($pdo, 'info', 'admin.source_add', ['user' => $username, 'name' => $name]);
                $notice = 'Source added: ' . $name . ' (approval pending).';
            }
        } elseif ($sourceId <= 0) {
            $error = 'Unknown source.';
        } elseif ($action === 'toggle') {
            Db::exec(
                'UPDATE sources SET enabled = 1 - enabled WHERE id = ?',
                [$sourceId]
            );
            Logger::log($pdo, 'info', 'admin.source_toggle', ['user' => $username, 'source_id' => $sourceId]);
            $notice = 'Source enabled/disabled toggled.';
        } elseif ($action === 'attribution') {
            $attribution = trim((string) ($_POST['attribution'] ?? ''));
            Db::exec(
                'UPDATE sources SET attribution = ? WHERE id = ?',
                [$attribution === '' ? null : $attribution, $sourceId]
            );
            Logger::log($pdo, 'info', 'admin.source_attribution', ['user' => $username, 'source_id' => $sourceId]);
            $notice = 'Attribution updated.';
        } elseif ($action === 'approve' || $action === 'reject') {
            $basis = trim((string) ($_POST['basis'] ?? ''));
            if ($basis === '') {
                $error = 'A decision needs a documented basis (licence/authorization note + evidence link).';
            } else {
                $decision = $action === 'approve' ? 'approved' : 'rejected';
                $pdo->beginTransaction();
                try {
                    Db::exec(
                        'INSERT INTO source_approvals (source_id, decision, basis, decided_by, decided_at)'
                        . ' VALUES (?, ?, ?, ?, NOW())',
                        [$sourceId, $decision, $basis, $username]
                    );
                    Db::exec(
                        'UPDATE sources SET approval_status = ? WHERE id = ?',
                        [$decision, $sourceId]
                    );
                    $pdo->commit();
                } catch (Throwable $e) {
                    $pdo->rollBack();
                    $error = 'Approval could not be recorded: ' . $e->getMessage();
                }
                if ($error === '') {
                    Logger::log($pdo, 'info', 'admin.source_' . $decision, [
                        'user' => $username, 'source_id' => $sourceId, 'basis' => $basis,
                    ]);
                    $notice = 'Source ' . $decision . ' and decision recorded.';
                }
            }
        } else {
            $error = 'Unknown action.';
        }
    }
}

$sources = Db::fetchAll(
    'SELECT id, name, type, url, enabled, attribution, approval_status,'
    . ' last_import, import_status FROM sources ORDER BY name ASC'
);
$history = Db::fetchAll(
    'SELECT sa.source_id, s.name AS source_name, sa.decision, sa.basis,'
    . ' sa.decided_by, sa.decided_at FROM source_approvals sa'
    . ' JOIN sources s ON s.id = sa.source_id'
    . ' ORDER BY sa.id DESC LIMIT 20'
);

AdminView::header('Sources');
?>
<h1>Sources</h1>
<p class="muted">Upstream sources. A source appears in the app's
<code>/api/v1/sources</code> only when it is <b>enabled AND approved</b>.
Approving a source does <b>not</b> approve its streams — each stream
still needs its own documented basis before the API serves it.
FAST sources are individually evaluated and approved here, never
blanket-approved.</p>
<?php if ($notice !== ''): ?>
<p class="ok"><?php echo AdminView::esc($notice); ?></p>
<?php endif; ?>
<?php if ($error !== ''): ?>
<p class="error"><?php echo AdminView::esc($error); ?></p>
<?php endif; ?>

<?php if ($sources === []): ?>
<p class="muted">No sources yet. The iptv-org importer creates its source row on its first run.</p>
<?php else: ?>
<table>
    <tr><th>Name</th><th>Type</th><th>Status</th><th>Enabled</th><th>Last import</th><th>Attribution</th><th>Actions</th></tr>
    <?php foreach ($sources as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['name']); ?><br>
            <span class="muted"><?php echo AdminView::esc((string) ($row['url'] ?? '')); ?></span></td>
        <td><?php echo AdminView::esc((string) $row['type']); ?></td>
        <td><?php echo AdminView::esc((string) $row['approval_status']); ?></td>
        <td><?php echo ((int) $row['enabled'] === 1) ? 'yes' : 'no'; ?></td>
        <td><?php echo AdminView::esc((string) ($row['last_import'] ?? '—')); ?><br>
            <span class="muted"><?php echo AdminView::esc((string) ($row['import_status'] ?? '')); ?></span></td>
        <td><?php echo AdminView::esc((string) ($row['attribution'] ?? '')); ?></td>
        <td>
            <form method="post" action="/admin/sources" style="display:inline">
                <?php echo Csrf::field(); ?>
                <input type="hidden" name="action" value="toggle">
                <input type="hidden" name="source_id" value="<?php echo (int) $row['id']; ?>">
                <button type="submit"><?php echo ((int) $row['enabled'] === 1) ? 'Disable' : 'Enable'; ?></button>
            </form>
        </td>
    </tr>
    <tr>
        <td colspan="7">
            <form method="post" action="/admin/sources" style="display:inline">
                <?php echo Csrf::field(); ?>
                <input type="hidden" name="source_id" value="<?php echo (int) $row['id']; ?>">
                <input type="hidden" name="action" value="attribution">
                <label>Attribution<br>
                <input type="text" name="attribution" maxlength="1000"
                    value="<?php echo AdminView::esc((string) ($row['attribution'] ?? '')); ?>"></label>
                <button type="submit">Save attribution</button>
            </form>
            <form method="post" action="/admin/sources" style="display:inline">
                <?php echo Csrf::field(); ?>
                <input type="hidden" name="source_id" value="<?php echo (int) $row['id']; ?>">
                <label>Basis (licence/authorization + evidence link, required)<br>
                <input type="text" name="basis" maxlength="2000" required></label>
                <button type="submit" name="action" value="approve">Approve</button>
                <button type="submit" name="action" value="reject">Reject</button>
            </form>
        </td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>

<h2>Add a source</h2>
<form method="post" action="/admin/sources" autocomplete="off">
    <?php echo Csrf::field(); ?>
    <input type="hidden" name="action" value="add">
    <p><label>Name<br><input type="text" name="name" required maxlength="255"></label></p>
    <p><label>Type<br><select name="type">
        <option value="iptv-org">iptv-org</option>
        <option value="m3u">m3u</option>
        <option value="fast">fast</option>
        <option value="manual" selected>manual</option>
        <option value="premium">premium</option>
        <option value="subscription">subscription</option>
        <option value="custom">custom</option>
    </select></label></p>
    <p><label>URL<br><input type="text" name="url" maxlength="1024"></label></p>
    <p><label>Attribution<br><input type="text" name="attribution" maxlength="1000"></label></p>
    <p><button type="submit">Add source</button></p>
</form>

<h2>Recent approval decisions</h2>
<?php if ($history === []): ?>
<p class="muted">No decisions recorded yet.</p>
<?php else: ?>
<table>
    <tr><th>Source</th><th>Decision</th><th>Basis</th><th>By</th><th>When</th></tr>
    <?php foreach ($history as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['source_name']); ?></td>
        <td><?php echo AdminView::esc((string) $row['decision']); ?></td>
        <td><?php echo AdminView::esc((string) ($row['basis'] ?? '')); ?></td>
        <td><?php echo AdminView::esc((string) ($row['decided_by'] ?? '')); ?></td>
        <td><?php echo AdminView::esc((string) ($row['decided_at'] ?? '')); ?></td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>
<?php
AdminView::footer();
