<?php
declare(strict_types=1);

/**
 * NorthStream admin — manual channel add/edit (plan §17 Phase 3).
 * Create a channel, or edit name / network / country / categories /
 * languages / website / status. Channels added here have no iptv_org_id
 * unless one is entered; the importer matches on iptv_org_id and never
 * overwrites a channel's status.
 *
 * Streams are NOT hand-edited here: they come from the importer and
 * are approved through the stream-approval flow, never here.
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

/** Parse a comma-separated field into a JSON array string (or null). */
$parseList = static function (string $raw): ?string {
    $parts = array_values(array_filter(array_map(
        static fn ($v) => trim((string) $v),
        explode(',', $raw)
    ), static fn ($v) => $v !== ''));
    return $parts === [] ? null : json_encode($parts, JSON_UNESCAPED_SLASHES);
};

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    if (!Csrf::validate()) {
        $error = 'Invalid request. Please try again.';
    } else {
        $id = (int) ($_POST['id'] ?? 0);
        $name = trim((string) ($_POST['name'] ?? ''));
        $iptvOrgId = trim((string) ($_POST['iptv_org_id'] ?? ''));
        $network = trim((string) ($_POST['network'] ?? ''));
        $country = strtoupper(trim((string) ($_POST['country'] ?? '')));
        $website = trim((string) ($_POST['website'] ?? ''));
        $status = (string) ($_POST['status'] ?? 'active');
        $categories = $parseList((string) ($_POST['categories'] ?? ''));
        $languages = $parseList((string) ($_POST['languages'] ?? ''));

        if ($name === '') {
            $error = 'A channel needs a name.';
        } elseif ($country !== '' && !preg_match('/^[A-Z]{2}$/', $country)) {
            $error = 'Country must be a 2-letter code (CA, US) or blank.';
        } elseif ($website !== '' && filter_var($website, FILTER_VALIDATE_URL) === false) {
            $error = 'Website URL is not valid.';
        } elseif (!in_array($status, ['active', 'excluded', 'merged'], true)) {
            $error = 'Invalid channel status.';
        } else {
            // iptv_org_id is unique where present; refuse a clash.
            if ($iptvOrgId !== '') {
                $clash = Db::fetchOne(
                    'SELECT id FROM channels WHERE iptv_org_id = ? AND id <> ? LIMIT 1',
                    [$iptvOrgId, $id]
                );
                if ($clash !== null) {
                    $error = 'That iptv-org ID already belongs to another channel.';
                }
            }
        }

        if ($error === '') {
            try {
                if ($id > 0) {
                    Db::exec(
                        'UPDATE channels SET name = ?, iptv_org_id = ?, network = ?,'
                        . ' country = ?, categories = ?, languages = ?, website = ?,'
                        . ' status = ? WHERE id = ?',
                        [
                            $name, $iptvOrgId === '' ? null : $iptvOrgId,
                            $network === '' ? null : $network,
                            $country === '' ? null : $country,
                            $categories, $languages,
                            $website === '' ? null : $website,
                            $status, $id,
                        ]
                    );
                    Logger::log($pdo, 'info', 'admin.channel_edit', ['user' => $username, 'channel_id' => $id]);
                    $notice = 'Channel updated.';
                } else {
                    Db::exec(
                        'INSERT INTO channels (iptv_org_id, name, network, country,'
                        . ' categories, languages, is_nsfw, website, status)'
                        . ' VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)',
                        [
                            $iptvOrgId === '' ? null : $iptvOrgId,
                            $name,
                            $network === '' ? null : $network,
                            $country === '' ? null : $country,
                            $categories, $languages,
                            $website === '' ? null : $website,
                            $status,
                        ]
                    );
                    $newId = (int) $pdo->lastInsertId();
                    Logger::log($pdo, 'info', 'admin.channel_add', ['user' => $username, 'channel_id' => $newId]);
                    $notice = 'Channel created (ID ' . $newId . '). Streams are added by the importer, not here.';
                }
            } catch (Throwable $e) {
                $error = 'Could not save the channel: ' . $e->getMessage();
            }
        }
    }
}

$editId = (int) ($_GET['id'] ?? 0);
$edit = null;
if ($editId > 0) {
    $edit = Db::fetchOne('SELECT * FROM channels WHERE id = ? LIMIT 1', [$editId]);
    if ($edit === null) {
        $error = 'Channel not found.';
        $editId = 0;
    }
}

$search = trim((string) ($_GET['q'] ?? ''));
$filterStatus = (string) ($_GET['status'] ?? '');
$page = max(1, (int) ($_GET['page'] ?? 1));
$perPage = 100;
$offset = ($page - 1) * $perPage;

$where = [];
$params = [];
if ($search !== '') {
    $where[] = '(name LIKE ? OR iptv_org_id LIKE ?)';
    $params[] = '%' . $search . '%';
    $params[] = '%' . $search . '%';
}
if (in_array($filterStatus, ['active', 'excluded', 'merged'], true)) {
    $where[] = 'status = ?';
    $params[] = $filterStatus;
}
$whereSql = $where === [] ? '' : ' WHERE ' . implode(' AND ', $where);

$totalRow = Db::fetchOne('SELECT COUNT(*) AS n FROM channels' . $whereSql, $params);
$total = (int) ($totalRow['n'] ?? 0);

// LIMIT/OFFSET are embedded, not bound: $perPage/$offset are ints
// produced by max()/casts above, and PDO native prepares reject
// string-bound LIMIT parameters.
$channels = Db::fetchAll(
    'SELECT c.*, (SELECT COUNT(*) FROM streams s WHERE s.channel_id = c.id) AS stream_count'
    . ' FROM channels c' . $whereSql
    . ' ORDER BY c.name ASC LIMIT ' . $perPage . ' OFFSET ' . $offset,
    $params
);

/** Decode a JSON column back to a comma-separated string for the form. */
$toCsv = static function (?string $json): string {
    if ($json === null || $json === '') {
        return '';
    }
    $decoded = json_decode($json, true);
    return is_array($decoded) ? implode(', ', $decoded) : '';
};

AdminView::header($edit !== null ? 'Edit channel' : 'Channels');
?>
<h1><?php echo $edit !== null ? 'Edit channel' : 'Channels'; ?></h1>
<p class="muted">Manual channel records. Streams stay managed through the
importer / approval flow — they are not hand-edited here. The importer
matches on iptv-org ID and never overwrites a channel's status, so a
channel you exclude here is not silently reactivated by an import.</p>
<?php if ($notice !== ''): ?>
<p class="ok"><?php echo AdminView::esc($notice); ?></p>
<?php endif; ?>
<?php if ($error !== ''): ?>
<p class="error"><?php echo AdminView::esc($error); ?></p>
<?php endif; ?>

<h2><?php echo $edit !== null ? 'Edit' : 'Add a channel'; ?></h2>
<form method="post" action="/admin/channels" autocomplete="off">
    <?php echo Csrf::field(); ?>
    <input type="hidden" name="id" value="<?php echo $edit !== null ? (int) $edit['id'] : 0; ?>">
    <p><label>Name<br><input type="text" name="name" required maxlength="255"
        value="<?php echo AdminView::esc((string) ($edit['name'] ?? '')); ?>"></label></p>
    <p><label>iptv-org ID (blank for a manual-only channel)<br><input type="text" name="iptv_org_id" maxlength="191"
        value="<?php echo AdminView::esc((string) ($edit['iptv_org_id'] ?? '')); ?>"></label></p>
    <p><label>Network<br><input type="text" name="network" maxlength="255"
        value="<?php echo AdminView::esc((string) ($edit['network'] ?? '')); ?>"></label></p>
    <p><label>Country (2-letter, e.g. CA)<br><input type="text" name="country" maxlength="2"
        value="<?php echo AdminView::esc((string) ($edit['country'] ?? '')); ?>"></label></p>
    <p><label>Categories (comma-separated)<br><input type="text" name="categories"
        value="<?php echo AdminView::esc($toCsv(isset($edit['categories']) ? (string) $edit['categories'] : null)); ?>"></label></p>
    <p><label>Languages (comma-separated, e.g. eng, fra)<br><input type="text" name="languages"
        value="<?php echo AdminView::esc($toCsv(isset($edit['languages']) ? (string) $edit['languages'] : null)); ?>"></label></p>
    <p><label>Website<br><input type="text" name="website" maxlength="512"
        value="<?php echo AdminView::esc((string) ($edit['website'] ?? '')); ?>"></label></p>
    <p><label>Status<br><select name="status">
        <?php foreach (['active', 'excluded', 'merged'] as $opt): ?>
        <option value="<?php echo $opt; ?>"<?php echo (($edit['status'] ?? 'active') === $opt) ? ' selected' : ''; ?>><?php echo $opt; ?></option>
        <?php endforeach; ?>
    </select></label></p>
    <p><button type="submit"><?php echo $edit !== null ? 'Save changes' : 'Add channel'; ?></button>
    <?php if ($edit !== null): ?><a href="/admin/channels">Cancel / add new</a><?php endif; ?></p>
</form>

<h2>Channels (<?php echo $total; ?>)</h2>
<form method="get" action="/admin/channels">
    <p><input type="text" name="q" placeholder="Search name or iptv-org ID"
        value="<?php echo AdminView::esc($search); ?>">
    <select name="status">
        <option value="">all statuses</option>
        <?php foreach (['active', 'excluded', 'merged'] as $opt): ?>
        <option value="<?php echo $opt; ?>"<?php echo $filterStatus === $opt ? ' selected' : ''; ?>><?php echo $opt; ?></option>
        <?php endforeach; ?>
    </select>
    <button type="submit">Filter</button></p>
</form>

<?php if ($channels === []): ?>
<p class="muted">No channels match. The catalogue starts empty and is populated by the iptv-org importer.</p>
<?php else: ?>
<table>
    <tr><th>Name</th><th>iptv-org ID</th><th>Country</th><th>Status</th><th>Streams</th><th></th></tr>
    <?php foreach ($channels as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['name']); ?><br>
            <span class="muted"><?php echo AdminView::esc((string) ($row['network'] ?? '')); ?></span></td>
        <td><?php echo AdminView::esc((string) ($row['iptv_org_id'] ?? '')); ?></td>
        <td><?php echo AdminView::esc((string) ($row['country'] ?? '')); ?></td>
        <td><?php echo AdminView::esc((string) $row['status']); ?></td>
        <td><?php echo (int) $row['stream_count']; ?></td>
        <td><a href="/admin/channels?id=<?php echo (int) $row['id']; ?>">Edit</a></td>
    </tr>
    <?php endforeach; ?>
</table>
<p class="muted">Page <?php echo $page; ?> — showing <?php echo count($channels); ?> of <?php echo $total; ?>.
<?php if ($offset + count($channels) < $total): ?>
<a href="/admin/channels?q=<?php echo urlencode($search); ?>&amp;status=<?php echo urlencode($filterStatus); ?>&amp;page=<?php echo $page + 1; ?>">Next page</a>
<?php endif; ?>
<?php if ($page > 1): ?>
<a href="/admin/channels?q=<?php echo urlencode($search); ?>&amp;status=<?php echo urlencode($filterStatus); ?>&amp;page=<?php echo $page - 1; ?>">Previous page</a>
<?php endif; ?></p>
<?php endif; ?>
<?php
AdminView::footer();
