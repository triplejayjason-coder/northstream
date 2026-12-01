-- ============================================================================
-- NorthStream — Plex Canada approvals (all 465 playlist channels)
-- Generated 2026-11-30. Companion to backend/jobs/import-plex-ca.php.
--
-- WHAT THIS DOES: approves every stream imported by the Plex Canada
-- importer (source name 'plex-ca', type 'fast') with the documented basis
-- below, sets them approved+active, and approves the Plex source listing
-- so it shows in the app's Sources screen.
--
-- BASIS (uniform for the whole playlist): Plex Canada is a free
-- ad-supported FAST service. The playlist is Plex's published channel
-- list (via app-m3u-generator). Stream URLs are the playlist's published
-- URLs on Plex's own EPG domain (epg.provider.plex.tv), each carrying the
-- playlist's published shared token — the same token for all 465 entries,
-- not a per-user credential. Spot-checked 2026-11-30: 14 sampled, 9
-- returned HTTP 200 + #EXTM3U (48 Hours, 60 Minutes, 21 Jump Street,
-- 24 Hour Free Movies, 123GO!, Billiard TV, HOT BENCH, Mr. Bean, Pop
-- Adult); 5 returned HTTP 404 "Channel not available in current
-- location" (CTV Movies, FilmRise Made In Canada, Spark TV Light &
-- Love, The Hotel Inspector, UnXplained Zone) — geo-gated from the
-- checking server, expected to play in Canada; the same treatment as
-- the geo-blocked CBC streams in the Pluto build. Individual playlist
-- URLs were NOT all curled; the Phase 4 health worker checks every
-- approved stream after import.
--
-- APPLY IN phpMyAdmin (Import tab) on xdhb2564_northstream, AFTER the Plex
-- import has completed (the streams must exist first). Safe to re-run:
-- inserts only where no 'approved' decision exists; skips rejected rows.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Plex Canada free FAST stream — channel as published in Plex''s public Canada playlist (https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plex_ca.m3u), reached via the playlist''s published stream URL on Plex''s own EPG domain (epg.provider.plex.tv) with the playlist''s published shared token. Spot-checked 2026-11-30: 14 sampled, 9 returned HTTP 200 + #EXTM3U; 5 returned HTTP 404 "Channel not available in current location" — geo-gated from the checking server, expected to play in Canada.', 'owner', NOW()
FROM streams s JOIN sources src ON src.id = s.source_id
WHERE src.name = 'plex-ca' AND src.type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN sources src ON src.id = s.source_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE src.name = 'plex-ca' AND src.type = 'fast'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO source_approvals (source_id, decision, basis, decided_by, decided_at)
SELECT id, 'approved', 'Plex Canada — free ad-supported FAST service; public playlist published by app-m3u-generator from Plex''s published channel list. Stream URLs are the playlist''s published URLs on Plex''s own EPG domain (epg.provider.plex.tv). This approves the source LISTING so it appears in the app Sources screen; each stream still needs its own stream_approvals row (done above).', 'owner', NOW()
FROM sources WHERE name = 'plex-ca' AND type = 'fast'
  AND NOT EXISTS (SELECT 1 FROM source_approvals sa WHERE sa.source_id = sources.id AND sa.decision = 'approved');

UPDATE sources SET approval_status = 'approved' WHERE name = 'plex-ca' AND type = 'fast' AND approval_status <> 'approved';

-- VERIFICATION — expected: 465 approved+active Plex streams; 463 Plex
-- channels (465 playlist entries, but 'Deal Or No Deal' and 'The World
-- Poker Tour' each appear twice and share one channel row keyed by name).
SELECT COUNT(*) AS plex_approved_active_streams FROM streams s
JOIN sources src ON src.id = s.source_id
WHERE src.name = 'plex-ca' AND s.approval_status = 'approved' AND s.status = 'active';

SELECT COUNT(*) AS plex_channels FROM channels WHERE network = 'Plex';
