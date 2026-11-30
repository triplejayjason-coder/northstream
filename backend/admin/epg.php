<?php
declare(strict_types=1);

/**
 * NorthStream admin — EPG status + manual mapping (plan §10, Phase 5).
 * Shows epg_sources status (last fetch, status, stored programme
 * count), per-source missing-guide lists (approved channels with no
 * mapping), and a manual mapping form (insert-or-update epg_mappings).
 *
 * A manual mapping only links a channel to a guide channel id — it
 * never approves anything and never touches streams/channels approval
 * state. The next import-epg.php run re-derives mappings from the
 * feeds on exact tvg-id match and removes stale ones; a manual
 * mapping for a channel the source no longer serves is removed then.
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
        if ($action === 'map') {
            $channelId = (int) ($_POST['channel_id'] ?? 0);
            $epgSourceId = (int) ($_POST['epg_source_id'] ?? 0);
            $epgChannelId = trim((string) ($_POST['epg_channel_id'] ?? ''));
            $confidenceRaw = trim((string) ($_POST['confidence'] ?? '1'));
            $confidence = is_numeric($confidenceRaw) ? (float) $confidenceRaw : -1.0;
            $channel = $channelId > 0
                ? Db::fetchOne('SELECT id, name FROM channels WHERE id = ?', [$channelId])
                : null;
            $epgSource = $epgSourceId > 0
                ? Db::fetchOne('SELECT id, name FROM epg_sources WHERE id = ?', [$epgSourceId])
                : null;
            if ($channel === null) {
                $error = 'Unknown channel id.';
            } elseif ($epgSource === null) {
                $error = 'Unknown EPG source.';
            } elseif ($epgChannelId === '' || mb_strlen($epgChannelId) > 255) {
                $error = 'EPG channel id is required (max 255 characters).';
            } elseif ($confidence < 0.0 || $confidence > 1.0) {
                $error = 'Confidence must be between 0 and 1.';
            } else {
                Db::exec(
                    'INSERT INTO epg_mappings (channel_id, epg_source_id, epg_channel_id, confidence)'
                    . ' VALUES (?, ?, ?, ?)'
                    . ' ON DUPLICATE KEY UPDATE epg_channel_id = VALUES(epg_channel_id),'
                    . ' confidence = VALUES(confidence)',
                    [$channelId, $epgSourceId, $epgChannelId, $confidence]
                );
                Logger::log($pdo, 'info', 'admin.epg_mapping', [
                    'user' => $username, 'channel_id' => $channelId,
                    'epg_source_id' => $epgSourceId, 'epg_channel_id' => $epgChannelId,
                    'confidence' => $confidence,
                ]);
                $notice = 'Mapping saved: ' . (string) $channel['name'] . ' → '
                    . (string) $epgSource['name'] . ' / ' . $epgChannelId
                    . ' (confidence ' . $confidence . ').';
            }
        } else {
            $error = 'Unknown action.';
        }
    }
}

$epgSources = Db::fetchAll(
    'SELECT es.id, es.name, es.url, es.last_fetch, es.status,'
    . ' (SELECT COUNT(*) FROM programmes p WHERE p.epg_source_id = es.id) AS stored_programmes,'
    . ' (SELECT COUNT(*) FROM epg_mappings m WHERE m.epg_source_id = es.id) AS mapped_channels'
    . ' FROM epg_sources es ORDER BY es.name ASC'
);

// Per-source missing-guide lists: channels with >=1 approved+active
// stream from the matching `sources` row, with no epg_mappings row for
// this epg source. (The importer reports the same numbers in
// epg-report.json.) Limited to 100 names per source on this page.
$missing = [];
foreach ($epgSources as $source) {
    $sourceRow = Db::fetchOne(
        'SELECT id FROM sources WHERE name = ? LIMIT 1',
        [(string) $source['name']]
    );
    if ($sourceRow === null) {
        // Grabber source: its streams live under the iptv-org source.
        $sourceRow = (string) $source['name'] === 'iptv-org-grabber'
            ? Db::fetchOne("SELECT id FROM sources WHERE name = 'iptv-org' LIMIT 1")
            : null;
    }
    $names = [];
    if ($sourceRow !== null) {
        $rows = Db::fetchAll(
            'SELECT DISTINCT c.name AS name FROM channels c'
            . ' JOIN streams s ON s.channel_id = c.id AND s.source_id = ?'
            . " AND s.approval_status = 'approved' AND s.status = 'active'"
            . " WHERE c.status = 'active' AND NOT EXISTS"
            . ' (SELECT 1 FROM epg_mappings m WHERE m.channel_id = c.id'
            . ' AND m.epg_source_id = ?)'
            . ' ORDER BY c.name ASC',
            [(int) $sourceRow['id'], (int) $source['id']]
        );
        foreach ($rows as $row) {
            $names[] = (string) $row['name'];
        }
    }
    $missing[(int) $source['id']] = $names;
}

$recentMappings = Db::fetchAll(
    'SELECT m.channel_id, c.name AS channel_name, es.name AS source_name,'
    . ' m.epg_channel_id, m.confidence, m.updated_at'
    . ' FROM epg_mappings m JOIN channels c ON c.id = m.channel_id'
    . ' JOIN epg_sources es ON es.id = m.epg_source_id'
    . ' ORDER BY m.updated_at DESC LIMIT 50'
);

AdminView::header('EPG');
?>
<h1>EPG</h1>
<p class="muted">Guide sources, coverage, and manual mappings. Guide data
covers only channels the catalogue already serves — mapping a channel
to a guide never approves a stream. Coverage is partial by design
(plan §10): a channel appears below when its source's guide has no
matching <code>tvg-id</code> for it. The daily importer
(<code>import-epg.php</code>) re-derives mappings on exact
<code>tvg-id</code> match and writes the full report to
<code>epg-report.json</code> in the cache dir.</p>
<?php if ($notice !== ''): ?>
<p class="ok"><?php echo AdminView::esc($notice); ?></p>
<?php endif; ?>
<?php if ($error !== ''): ?>
<p class="error"><?php echo AdminView::esc($error); ?></p>
<?php endif; ?>

<h2>Guide sources</h2>
<?php if ($epgSources === []): ?>
<p class="muted">No EPG sources yet. Apply migration 005 and run the importer.</p>
<?php else: ?>
<table>
    <tr><th>Source</th><th>Last fetch</th><th>Status</th><th>Mapped channels</th><th>Stored programmes</th><th>Missing guide</th></tr>
    <?php foreach ($epgSources as $source): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $source['name']); ?><br>
            <span class="muted"><?php echo AdminView::esc((string) ($source['url'] ?? '')); ?></span></td>
        <td><?php echo AdminView::esc((string) ($source['last_fetch'] ?? 'never')); ?></td>
        <td><?php echo AdminView::esc((string) ($source['status'] ?? '—')); ?></td>
        <td><?php echo (int) $source['mapped_channels']; ?></td>
        <td><?php echo (int) $source['stored_programmes']; ?></td>
        <td><?php echo count($missing[(int) $source['id']] ?? []); ?> channels</td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>

<h2>Missing guide, per source</h2>
<?php if ($epgSources === []): ?>
<p class="muted">No EPG sources yet.</p>
<?php else: ?>
<?php foreach ($epgSources as $source): ?>
<?php $names = $missing[(int) $source['id']] ?? []; ?>
<h3><?php echo AdminView::esc((string) $source['name']); ?>
    (<?php echo count($names); ?> approved channels without a mapping)</h3>
<?php if ($names === []): ?>
<p class="muted">Full coverage — every approved channel from this source has a guide mapping.</p>
<?php else: ?>
<p><?php echo AdminView::esc(implode(', ', array_slice($names, 0, 100))); ?><?php
    echo count($names) > 100 ? ' … and ' . (count($names) - 100) . ' more.' : ''; ?></p>
<?php endif; ?>
<?php endforeach; ?>
<?php endif; ?>

<h2>Manual mapping</h2>
<p class="muted">Link a channel to a guide channel id for one EPG source.
Use the exact <code>tvg-id</code> from that source's guide — never a
guess. Confidence 1.0 means an exact verified match; use a lower value
only when you verified the match another way and want it on record.</p>
<form method="post" action="/admin/epg" autocomplete="off">
    <?php echo Csrf::field(); ?>
    <input type="hidden" name="action" value="map">
    <p><label>Channel id (number — find it on <a href="/admin/channels">Channels</a>)<br>
        <input type="text" name="channel_id" required maxlength="20" inputmode="numeric"></label></p>
    <p><label>EPG source<br><select name="epg_source_id">
        <?php foreach ($epgSources as $source): ?>
        <option value="<?php echo (int) $source['id']; ?>"><?php echo AdminView::esc((string) $source['name']); ?></option>
        <?php endforeach; ?>
    </select></label></p>
    <p><label>EPG channel id (exact tvg-id from the guide)<br>
        <input type="text" name="epg_channel_id" required maxlength="255"></label></p>
    <p><label>Confidence (0–1, default 1)<br>
        <input type="text" name="confidence" value="1" maxlength="6"></label></p>
    <p><button type="submit">Save mapping</button></p>
</form>

<h2>Recent mappings</h2>
<?php if ($recentMappings === []): ?>
<p class="muted">No mappings yet.</p>
<?php else: ?>
<table>
    <tr><th>Channel</th><th>Source</th><th>EPG channel id</th><th>Confidence</th><th>Updated</th></tr>
    <?php foreach ($recentMappings as $row): ?>
    <tr>
        <td><?php echo AdminView::esc((string) $row['channel_name']); ?>
            <span class="muted">(<?php echo (int) $row['channel_id']; ?>)</span></td>
        <td><?php echo AdminView::esc((string) $row['source_name']); ?></td>
        <td><?php echo AdminView::esc((string) $row['epg_channel_id']); ?></td>
        <td><?php echo AdminView::esc((string) ($row['confidence'] ?? '')); ?></td>
        <td><?php echo AdminView::esc((string) ($row['updated_at'] ?? '')); ?></td>
    </tr>
    <?php endforeach; ?>
</table>
<?php endif; ?>
<?php
AdminView::footer();
