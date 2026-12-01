-- ============================================================================
-- NorthStream — add + approve CBC News Explore (single channel)
-- Created 2026-11-30. Owner approved adding it 2026-11-30 ~15:39 CST.
--
-- BACKGROUND: CBC Television's 14 iptv-org URLs are all dead (404 from
-- Calgary; CBC now enforces a signed ?hdnts= token). A deep-research hunt
-- for a fresh CBC Television link found none. The closest working CBC
-- channel is CBC News Explore (FAST news channel) — its tokenless URL is
-- returned by CBC's own official validation API and listed in iptv-org
-- streams.json. Report:
-- ~/workspace/research_notes/cbc-television-fresh-stream-url-20261130-2050/report.md
--
-- WHY THIS IS A MANUAL INSERT: iptv-org lists this stream with
-- channel: null, and channels.json has no 'CBC News Explore' channel at
-- all — so the iptv-org importer can never bring it in. The channel row
-- is created here with iptv_org_id NULL (no iptv-org channel exists).
--
-- VERIFICATION 2026-11-30 from the VM:
--   master playlist  HTTP 200, application/x-mpegURL, #EXTM3U, 5 renditions
--   (240p/360p/480p/720p/1080p) — live and healthy.
--   1080p + 720p variants HTTP 200 with current media sequences.
--   media segments HTTP 403 from the VM (Canada-only geo-block; iptv-org
--   labels this stream Geo-blocked) — same caveat as the other geo-blocked
--   CBC streams in the free catalogue. Playback must be confirmed on the
--   TV in Calgary. A Referer header does not change the 403.
--   Independent curl run 2026-11-16 verified 200/200/206 for this URL.
--
-- AUTHORIZATION BASIS: CBC's own free FAST news channel; tokenless URL
-- returned by CBC's official validation API
-- (services.radio-canada.ca/media/validation/v2); listed in iptv-org
-- streams.json; free without login on Samsung TV Plus / Pluto TV.
--
-- APPROVAL BOUNDARY: the stream is inserted unapproved + disabled first
-- (import never authorizes), then approved in the same pattern as
-- approve-free-catalogue.sql — an 'approved' decision with its basis in
-- stream_approvals, plus approval_status='approved' + status='active' on
-- the stream row. The API serves only approved + active streams.
--
-- SAFE TO RE-RUN: every statement is guarded (channel by name, stream by
-- URL, approval only where no 'approved' decision exists, skips streams
-- with a 'rejected' decision, updates only rows not already approved).
--
-- APPLY IN phpMyAdmin (Import tab) on xdhb2564_northstream.
-- Expected result: approved+active stream count 1,545 -> 1,546.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

-- --- Part 1: channel row (only if not already present) ---
INSERT INTO channels (iptv_org_id, name, network, country, categories, is_nsfw, website, status)
SELECT NULL, 'CBC News Explore', 'CBC', 'CA', '["news"]', 0, 'https://gem.cbc.ca/', 'active'
WHERE NOT EXISTS (SELECT 1 FROM channels WHERE name = 'CBC News Explore');

-- --- Part 2: stream row, unapproved + disabled (import never authorizes) ---
INSERT INTO streams (channel_id, title, url, quality, labels, source_id, status, approval_status)
SELECT c.id, 'CBC News Explore',
  'https://amagi-streams.akamaized.net/hls/live/2110962/cbcexplore/master.m3u8',
  '1080p', '["Geo-blocked"]', 1, 'disabled', 'unapproved'
FROM channels c
WHERE c.name = 'CBC News Explore'
  AND NOT EXISTS (
    SELECT 1 FROM streams s
    WHERE s.channel_id = c.id
      AND s.url = 'https://amagi-streams.akamaized.net/hls/live/2110962/cbcexplore/master.m3u8'
  );

-- --- Part 3: approval (same pattern as approve-free-catalogue.sql) ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own free FAST news channel. Stream URL is the tokenless URL returned by CBC''s official validation API (services.radio-canada.ca/media/validation/v2) and listed in iptv-org streams.json (title ''CBC News Explore'', labels Geo-blocked). Free without login on Samsung TV Plus / Pluto TV. Verified 2026-11-30 from VM: master playlist HTTP 200 + #EXTM3U, 5 renditions to 1080p; media segments return 403 from the VM (Canada-only geo-block) — playback to be confirmed on the TV in Calgary.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.name = 'CBC News Explore'
  AND s.url = 'https://amagi-streams.akamaized.net/hls/live/2110962/cbcexplore/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.name = 'CBC News Explore'
  AND s.url = 'https://amagi-streams.akamaized.net/hls/live/2110962/cbcexplore/master.m3u8'
  AND s.approval_status <> 'approved';
