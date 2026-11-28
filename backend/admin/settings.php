<?php
declare(strict_types=1);

/**
 * NorthStream admin — settings page.
 * Reads/writes the `settings` table. Every change is logged.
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

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    if (!Csrf::validate()) {
        $error = 'Invalid request. Please try again.';
    } else {
        $action = (string) ($_POST['action'] ?? '');
        $key = trim((string) ($_POST['key'] ?? ''));
        $value = (string) ($_POST['value'] ?? '');

        if (!preg_match('/^[A-Za-z0-9_.\-]{1,191}$/', $key)) {
            $error = 'Invalid setting key. Use letters, digits, underscore, dot or hyphen (max 191 chars).';
        } elseif ($action === 'delete') {
            Db::exec('DELETE FROM settings WHERE `key` = ?', [$key]);
            Logger::log($pdo, 'info', 'admin.settings_delete', [
                'user' => (string) Auth::currentUsername(), 'key' => $key,
            ]);
            $notice = 'Setting deleted: ' . $key;
        } else {
            // Upsert.
            Db::exec(
                'INSERT INTO settings (`key`, `value`) VALUES (?, ?)'
                . ' ON DUPLICATE KEY UPDATE `value` = VALUES(`value`)',
                [$key, $value]
            );
            Logger::log($pdo, 'info', 'admin.settings_save', [
                'user' => (string) Auth::currentUsername(), 'key' => $key,
            ]);
            $notice = 'Setting saved: ' . $key;
        }
    }
}

$settings = Db::fetchAll('SELECT `key`, `value`, updated_at FROM settings ORDER BY `key` ASC');

AdminView::header('Settings');
?>
<h1>Settings</h1>
<p class="muted">Key/value configuration stored in the <code>settings</code> table.
Every change is logged. Nothing here is a credential — secrets live only in
the host config file, outside the web root.</p>
<?php if ($notice !== ''): ?>
<p class="ok"><?php echo AdminView::esc($notice); ?></p>
<?php endif; ?>
<?php if ($error !== ''): ?>
<p class="error"><?php echo AdminView::esc($error); ?></p>
<?php endif; ?>

<?php if ($settings === []): ?>
<p class="muted">No settings stored yet. Add the first one below.</p>
<?php else: ?>
<table>
    <tr><th>Key</th><th>Value</th><th>Updated</th><th></th></tr>
    <?php foreach ($settings as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['key']); ?></td>
        <td><?php echo AdminView::esc((string) ($row['value'] ?? '')); ?></td>
        <td><?php echo AdminView::esc((string) $row['updated_at']); ?></td>
        <td>
            <form method="post" action="/admin/settings" style="display:inline">
                <?php echo Csrf::field(); ?>
                <input type="hidden" name="action" value="delete">
                <input type="hidden" name="key" value="<?php echo AdminView::esc((string) $row['key']); ?>">
                <button type="submit" onclick="return confirm('Delete this setting?')">Delete</button>
            </form>
        </td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>

<h2>Add / update a setting</h2>
<form method="post" action="/admin/settings" autocomplete="off">
    <?php echo Csrf::field(); ?>
    <input type="hidden" name="action" value="save">
    <p><label>Key<br><input type="text" name="key" required maxlength="191"></label></p>
    <p><label>Value<br><input type="text" name="value"></label></p>
    <p><button type="submit">Save setting</button></p>
</form>
<?php
AdminView::footer();
