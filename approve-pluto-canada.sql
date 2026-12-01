-- ============================================================================
-- NorthStream — Pluto TV Canada approvals (all 249 playlist channels)
-- Generated 2026-11-30. Companion to backend/jobs/import-pluto-tv.php.
--
-- WHAT THIS DOES: approves every stream imported by the Pluto TV importer
-- (source name 'pluto-tv-ca', type 'fast') with the documented basis
-- below, sets them approved+active, and approves the Pluto source listing
-- so it shows in the app's Sources screen.
--
-- BASIS (uniform for the whole playlist): Pluto TV Canada is a free
-- ad-supported FAST service. The playlist is Pluto TV's published channel
-- list (via app-m3u-generator). Stream URLs are the playlist's published
-- URLs (jmp2.uk proxy relay, not Pluto's own domain) — the same basis the
-- owner already accepted for Global News Calgary. Spot-checked 2026-11-30:
-- Global News Calgary + Global News National both returned HTTP 200 +
-- #EXTM3U (Calgary needed one retry — the proxy is intermittently
-- unreachable from the VM). Individual playlist URLs were NOT all curled;
-- the Phase 4 health worker checks every approved stream after import.
--
-- APPLY IN phpMyAdmin (Import tab) on xdhb2564_northstream, AFTER the Pluto
-- import has completed (the streams must exist first). Safe to re-run:
-- inserts only where no 'approved' decision exists; skips rejected rows.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Pluto TV Canada free FAST stream — channel as published in Pluto TV Canada''s public playlist (https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plutotv_ca.m3u), reached via the playlist''s published stream URL (jmp2.uk proxy relay, not Pluto''s own domain). Spot-checked 2026-11-30: Global News Calgary + Global News National returned HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN sources src ON src.id = s.source_id
WHERE src.name = 'pluto-tv-ca' AND src.type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN sources src ON src.id = s.source_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE src.name = 'pluto-tv-ca' AND src.type = 'fast'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO source_approvals (source_id, decision, basis, decided_by, decided_at)
SELECT id, 'approved', 'Pluto TV Canada — free ad-supported FAST service; public playlist published by app-m3u-generator from Pluto TV''s published channel list. Stream URLs are the playlist''s published URLs (jmp2.uk proxy relay). This approves the source LISTING so it appears in the app Sources screen; each stream still needs its own stream_approvals row (done above).', 'owner', NOW()
FROM sources WHERE name = 'pluto-tv-ca' AND type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM source_approvals sa WHERE sa.source_id = sources.id AND sa.decision = 'approved');

UPDATE sources SET approval_status = 'approved' WHERE name = 'pluto-tv-ca' AND type = 'fast' AND approval_status <> 'approved';

-- VERIFICATION — expected: 249 approved+active Pluto streams, 249 channels.
SELECT COUNT(*) AS pluto_approved_active_streams FROM streams s
JOIN sources src ON src.id = s.source_id
WHERE src.name = 'pluto-tv-ca' AND s.approval_status = 'approved' AND s.status = 'active';

SELECT COUNT(*) AS pluto_channels FROM channels WHERE network = 'Pluto TV';
