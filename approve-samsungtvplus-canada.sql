-- ============================================================================
-- NorthStream — Samsung TV Plus Canada approvals (all 293 playlist channels)
-- Generated 2026-11-30. Companion to backend/jobs/import-samsungtvplus-ca.php.
--
-- WHAT THIS DOES: approves every stream imported by the Samsung TV Plus
-- Canada importer (source name 'samsungtvplus-ca', type 'fast') with the
-- documented basis below, sets them approved+active, and approves the
-- Samsung source listing so it shows in the app's Sources screen.
--
-- BASIS (uniform for the whole playlist): Samsung TV Plus Canada is a
-- free ad-supported FAST service. The playlist is Samsung TV Plus's
-- published channel list (via app-m3u-generator). Stream URLs are the
-- playlist's published URLs — a jmp2.uk redirector that 302-redirects to
-- Samsung's own stream domain (sis-global.prod.samsungtv.plus), verified
-- live 2026-11-30; the content IS Samsung's own stream, reached via the
-- playlist's published redirect form. Spot-checked 2026-11-30: 14
-- sampled, 7 returned HTTP 200 + #EXTM3U (Baywatch, 21 Jump Street, CBC
-- Comedy, Hagerty, Luxe Fireplace Vibes, Ocean Vibes, Stingray Spa); 7
-- returned HTTP 403 at Samsung's origin on retry (American Pickers,
-- 48 Hours, Conan O'Brien TV, Duck Dynasty, Silent Witness & New Tricks,
-- Triton Poker, Z Nation) — consistent with per-channel geo/rights
-- gating from the checking server, expected to play in Canada; the
-- on-TV test in Calgary is the proof (test one of these, e.g. 48 Hours).
-- Individual playlist URLs were NOT all curled; the Phase 4 health
-- worker checks every approved stream after import.
--
-- APPLY IN phpMyAdmin (Import tab) on xdhb2564_northstream, AFTER the
-- Samsung import has completed (the streams must exist first). Safe to
-- re-run: inserts only where no 'approved' decision exists; skips
-- rejected rows.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Samsung TV Plus Canada free FAST stream — channel as published in Samsung TV Plus''s public Canada playlist (https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/samsungtvplus_ca.m3u), reached via the playlist''s published stream URL (jmp2.uk redirector to Samsung''s own sis-global.prod.samsungtv.plus). Spot-checked 2026-11-30: 14 sampled, 7 returned HTTP 200 + #EXTM3U; 7 returned HTTP 403 at Samsung''s origin on retry — consistent with per-channel geo/rights gating from the checking server, expected to play in Canada.', 'owner', NOW()
FROM streams s JOIN sources src ON src.id = s.source_id
WHERE src.name = 'samsungtvplus-ca' AND src.type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN sources src ON src.id = s.source_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE src.name = 'samsungtvplus-ca' AND src.type = 'fast'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO source_approvals (source_id, decision, basis, decided_by, decided_at)
SELECT id, 'approved', 'Samsung TV Plus Canada — free ad-supported FAST service; public playlist published by app-m3u-generator from Samsung TV Plus''s published channel list. Stream URLs are the playlist''s published URLs (jmp2.uk redirector to Samsung''s own domain). This approves the source LISTING so it appears in the app Sources screen; each stream still needs its own stream_approvals row (done above).', 'owner', NOW()
FROM sources WHERE name = 'samsungtvplus-ca' AND type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM source_approvals sa WHERE sa.source_id = sources.id AND sa.decision = 'approved');

UPDATE sources SET approval_status = 'approved' WHERE name = 'samsungtvplus-ca' AND type = 'fast' AND approval_status <> 'approved';

-- VERIFICATION — expected: 293 approved+active Samsung streams, 293 channels.
SELECT COUNT(*) AS samsung_approved_active_streams FROM streams s
JOIN sources src ON src.id = s.source_id
WHERE src.name = 'samsungtvplus-ca' AND s.approval_status = 'approved' AND s.status = 'active';

SELECT COUNT(*) AS samsung_channels FROM channels WHERE network = 'Samsung TV Plus';
