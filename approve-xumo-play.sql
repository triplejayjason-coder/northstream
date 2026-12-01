-- ============================================================================
-- NorthStream — Xumo Play approvals (all 438 playlist channels)
-- Generated 2026-11-30. Companion to backend/jobs/import-xumo-play.php.
--
-- WHAT THIS DOES: approves every stream imported by the Xumo Play importer
-- (source name 'xumo-play', type 'fast') with the documented basis
-- below, sets them approved+active, and approves the Xumo source listing
-- so it shows in the app's Sources screen.
--
-- BASIS (uniform for the whole playlist): Xumo Play is a free
-- ad-supported FAST service. The playlist is Xumo Play's published channel
-- list (via xumo-playlist-generator). Stream URLs are the playlist's
-- published URLs, served from Xumo's own CloudFront distributions and
-- live-content.xumo.com; 8 CBS channels via Google DAI; 8 channels on the
-- channel provider's own host (Local Now, Magnolia Selects, NFL Channel,
-- HSN/QVC/QVC2, ShopLC, JTV Jewelry Love) — none of those is a
-- third-party relay of unknown provenance or a login-gated broadcaster
-- stream. Spot-checked 2026-11-30 (23 streams curled from this VM):
-- 22 returned HTTP 200 + #EXTM3U directly, including NBC News NOW, ABC
-- News Live, CBS News 24/7, LiveNOW from FOX, NBC Sports NOW, FOX Sports,
-- MovieSphere by Lionsgate, Hallmark Movies & More, Court TV and all 7
-- provider-hosted streams. The 23rd, Local Now, returns HTTP 200
-- application/json containing one URL string (an AWS MediaTailor master
-- playlist) which itself returns HTTP 200 + #EXTM3U — so it resolves to
-- a playable stream, but NOT as a direct manifest; fed the playlist URL
-- directly a player gets JSON. It is approved on the same basis and the
-- Phase 4 health worker will flag it (a resolver or exclusion can
-- follow). Individual playlist URLs were NOT all curled; the Phase 4
-- health worker checks every approved stream after import.
--
-- APPLY IN phpMyAdmin (Import tab) on xdhb2564_northstream, AFTER the Xumo
-- import has completed (the streams must exist first). Safe to re-run:
-- inserts only where no 'approved' decision exists; skips rejected rows.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Xumo Play free FAST stream — channel as published in Xumo Play''s public playlist (https://raw.githubusercontent.com/BuddyChewChew/xumo-playlist-generator/main/playlists/xumo_playlist.m3u), reached via the playlist''s published stream URL (Xumo''s own CloudFront distributions / live-content.xumo.com; 8 CBS channels via Google DAI; 8 channels on the provider''s own host). Spot-checked 2026-11-30: 22 of 23 sampled streams returned HTTP 200 + #EXTM3U directly; Local Now returns a JSON pointer that resolves to a 200 + #EXTM3U manifest.', 'owner', NOW()
FROM streams s JOIN sources src ON src.id = s.source_id
WHERE src.name = 'xumo-play' AND src.type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN sources src ON src.id = s.source_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE src.name = 'xumo-play' AND src.type = 'fast'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO source_approvals (source_id, decision, basis, decided_by, decided_at)
SELECT id, 'approved', 'Xumo Play — free ad-supported FAST service; public playlist published by xumo-playlist-generator from Xumo Play''s published channel list. Stream URLs are the playlist''s published URLs (Xumo''s own CloudFront / live-content.xumo.com; 8 CBS via Google DAI; 8 on provider hosts). This approves the source LISTING so it appears in the app Sources screen; each stream still needs its own stream_approvals row (done above).', 'owner', NOW()
FROM sources WHERE name = 'xumo-play' AND type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM source_approvals sa WHERE sa.source_id = sources.id AND sa.decision = 'approved');

UPDATE sources SET approval_status = 'approved' WHERE name = 'xumo-play' AND type = 'fast' AND approval_status <> 'approved';

-- VERIFICATION — expected: 438 approved+active Xumo streams, 438 channels.
SELECT COUNT(*) AS xumo_approved_active_streams FROM streams s
JOIN sources src ON src.id = s.source_id
WHERE src.name = 'xumo-play' AND s.approval_status = 'approved' AND s.status = 'active';

SELECT COUNT(*) AS xumo_channels FROM channels WHERE network = 'Xumo Play';
