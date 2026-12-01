-- ============================================================================
-- NorthStream — free-catalogue approvals (iptv-org streams)
-- Generated 2026-11-30 from the audit in FREE-CATALOGUE-REPORT.md.
--
-- WHAT THIS DOES: for each listed stream it (1) records an 'approved'
-- decision with its documented authorization basis in stream_approvals,
-- and (2) sets the stream row itself to approval_status='approved' +
-- status='active', so GET /api/v1/channels serves it.
--
-- SAFE TO RE-RUN: every statement matches rows by (channel iptv_org_id,
-- stream URL), inserts only where no 'approved' decision exists, skips
-- streams with a 'rejected' decision, and updates only rows not already
-- approved. A URL that is not in the DB matches 0 rows — no error.
--
-- APPLY IN phpMyAdmin (Import tab) on xdhb2564_northstream, AFTER the first
-- iptv-org import has completed (the streams must exist first).
-- Section B (Global News Calgary) applies only AFTER the Pluto TV import
-- has run — it matches 0 rows before that, and is a no-op if the Pluto
-- approval file already approved it.
--
-- SECTION A — iptv-org streams (108 streams, 44 channels, all verified
-- 2026-11-30 from the VM; geo-blocked CBC/Radio-Canada streams are marked
-- in their basis and must be confirmed on the TV in Calgary).
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

-- --- CBCNewsNetwork.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream (CBC News International) on CBC''s CloudFront distribution. CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://d2ny9lo79ujali.cloudfront.net/CBC_News_International.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://d2ny9lo79ujali.cloudfront.net/CBC_News_International.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042769/geo_allow_ca/CBCRCLINEAR_TOR_15/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042769/geo_allow_ca/CBCRCLINEAR_TOR_15/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC News free FAST distribution (Roku Channel / Xumo via Amagi playout) of CBC''s own free stream. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://aka-live1050.delivery.roku.com/0c24a9ef-e9c3-485c-bf68-3f1ae5ef3e85/t2-origin/out/v1/live.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://aka-live1050.delivery.roku.com/0c24a9ef-e9c3-485c-bf68-3f1ae5ef3e85/t2-origin/out/v1/live.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC News free FAST distribution (Roku Channel / Xumo via Amagi playout) of CBC''s own free stream. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://amg00788-cbc-amg00788c4-xumo-us-3045.playouts.now.amagi.tv/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCNewsNetwork.ca' AND s.url = 'https://amg00788-cbc-amg00788c4-xumo-us-3045.playouts.now.amagi.tv/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBCTelevision.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042755/CBCRCLINEAR_TOR_1/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042755/CBCRCLINEAR_TOR_1/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042756/CBCRCLINEAR_TOR_2/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042756/CBCRCLINEAR_TOR_2/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042757/CBCRCLINEAR_TOR_3/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042757/CBCRCLINEAR_TOR_3/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042758/CBCRCLINEAR_TOR_4/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042758/CBCRCLINEAR_TOR_4/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042759/CBCRCLINEAR_TOR_5/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042759/CBCRCLINEAR_TOR_5/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042760/CBCRCLINEAR_TOR_6/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042760/CBCRCLINEAR_TOR_6/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042761/CBCRCLINEAR_TOR_7/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042761/CBCRCLINEAR_TOR_7/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042762/CBCRCLINEAR_TOR_8/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042762/CBCRCLINEAR_TOR_8/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042763/CBCRCLINEAR_TOR_9/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042763/CBCRCLINEAR_TOR_9/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042764/CBCRCLINEAR_TOR_10/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042764/CBCRCLINEAR_TOR_10/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042765/CBCRCLINEAR_TOR_11/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042765/CBCRCLINEAR_TOR_11/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042766/CBCRCLINEAR_TOR_12/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042766/CBCRCLINEAR_TOR_12/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042767/CBCRCLINEAR_TOR_13/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042767/CBCRCLINEAR_TOR_13/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBC''s own public free live stream on CBC''s linear CDN (cbcrclinear-tor.akamaized.net). CBC Gem free tier streams CBC live in Canada. Verified 2026-11-30 from VM: HTTP 403 = Akamai Canada-only geo gate (VM egress is outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042768/CBCRCLINEAR_TOR_14/master5.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBCTelevision.ca' AND s.url = 'https://cbcrclinear-tor.akamaized.net/hls/live/2042768/CBCRCLINEAR_TOR_14/master5.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- IciRadioCanadaTele.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://amdici.akamaized.net/hls/live/873426/ICI-Live-Stream/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://amdici.akamaized.net/hls/live/873426/ICI-Live-Stream/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive-dai.akamaized.net/hls/live/696614/cancbftprem/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive-dai.akamaized.net/hls/live/696614/cancbftprem/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/664045/cancbvt/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/664045/cancbvt/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/664046/cancboft/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/664046/cancboft/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704014/cancbaft/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704014/cancbaft/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704016/cancksh/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704016/cancksh/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704017/cancbuft/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704017/cancbuft/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704018/cancbwft/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704018/cancbwft/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704019/cancbkft/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704019/cancbkft/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704020/cancbxft/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704020/cancbxft/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704021/cancktm/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704021/cancktm/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704022/cancblft/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704022/cancblft/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704023/cancktv/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704023/cancktv/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Radio-Canada''s own public free live stream on Radio-Canada''s CDN (rcavlive / rcavlive-dai / amdici.akamaized.net). ICI Tele streams free on Radio-Canada''s site. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U, or HTTP 403 = Akamai Canada-only geo gate (VM egress outside Canada); expected to play in Calgary — confirm on the TV.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704024/cancjbr/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'IciRadioCanadaTele.ca' AND s.url = 'https://rcavlive.akamaized.net/hls/live/704024/cancjbr/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive.us' AND s.url = 'https://pb-0n3n2ej0w8pl9.akamaized.net/ABCNewsLive_Disney.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive.us' AND s.url = 'https://pb-0n3n2ej0w8pl9.akamaized.net/ABCNewsLive_Disney.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive1.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive1.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023560/abcnewshudson1/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive1.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023560/abcnewshudson1/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive1.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/42a9b78d0a1f4b6599bbdfb1ae512bc4/abcn-live-01-cmaf-manifest/abcn-live-01-index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive1.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/42a9b78d0a1f4b6599bbdfb1ae512bc4/abcn-live-01-cmaf-manifest/abcn-live-01-index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive2.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive2.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023561/abcnewshudson2/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive2.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023561/abcnewshudson2/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive3.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive3.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023562/abcnewshudson3/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive3.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023562/abcnewshudson3/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive4.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive4.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023563/abcnewshudson4/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive4.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023563/abcnewshudson4/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive5.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive5.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023564/abcnewshudson5/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive5.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023564/abcnewshudson5/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive6.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive6.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023565/abcnewshudson6/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive6.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023565/abcnewshudson6/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive6.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/9a9ee355c85a41139f57059aa69e2dbb/abcn-live-06-cmaf-manifest/abcn-live-06-index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive6.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/9a9ee355c85a41139f57059aa69e2dbb/abcn-live-06-cmaf-manifest/abcn-live-06-index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive7.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive7.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023566/abcnewshudson7/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive7.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023566/abcnewshudson7/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive7.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/154d2c2958f641ebaff682b130320ea5/abcn-live-07-cmaf-manifest/abcn-live-07-index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive7.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/154d2c2958f641ebaff682b130320ea5/abcn-live-07-cmaf-manifest/abcn-live-07-index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive8.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive8.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023567/abcnewshudson8/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive8.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023567/abcnewshudson8/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive8.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/b95119c72ad7477ca49c4d9dfd1271d5/abcn-live-08-cmaf-manifest/abcn-live-08-index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive8.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/b95119c72ad7477ca49c4d9dfd1271d5/abcn-live-08-cmaf-manifest/abcn-live-08-index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive9.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive9.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023568/abcnewshudson9/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive9.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023568/abcnewshudson9/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive9.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/4122fc2fd19e4064861b3c6a096286fb/abcn-live-09-cmaf-manifest/abcn-live-09-index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive9.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/4122fc2fd19e4064861b3c6a096286fb/abcn-live-09-cmaf-manifest/abcn-live-09-index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- ABCNewsLive10.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive10.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023569/abcnewshudson10/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive10.us' AND s.url = 'https://abcnews-streams.akamaized.net/hls/live/2023569/abcnewshudson10/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'ABC''s own public free live stream on ABC/Disney''s Akamai CDN (abcnews-streams / abcnews-livestreams.akamaized.net). ABC News Live is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'ABCNewsLive10.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/6a597119dbd5428a82dc11a2f514a1a2/abcn-live-10-cmaf-manifest/abcn-live-10-index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'ABCNewsLive10.us' AND s.url = 'https://abcnews-livestreams.akamaized.net/out/v1/6a597119dbd5428a82dc11a2f514a1a2/abcn-live-10-cmaf-manifest/abcn-live-10-index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNews247.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNews247.us' AND s.url = 'https://cbsn-us-vtt.cbsnstream.cbsnews.com/out/v1/ef868690d34144509eda696884bf1619/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNews247.us' AND s.url = 'https://cbsn-us-vtt.cbsnstream.cbsnews.com/out/v1/ef868690d34144509eda696884bf1619/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNews247.us' AND s.url = 'https://cbsn-us.cbsnstream.cbsnews.com/out/v1/55a8648e8f134e82a470f83d562deeca/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNews247.us' AND s.url = 'https://cbsn-us.cbsnstream.cbsnews.com/out/v1/55a8648e8f134e82a470f83d562deeca/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsNewYork.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsNewYork.us' AND s.url = 'https://cbsn-ny.cbsnstream.cbsnews.com/out/v1/ec3897d58a9b45129a77d67aa247d136/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsNewYork.us' AND s.url = 'https://cbsn-ny.cbsnstream.cbsnews.com/out/v1/ec3897d58a9b45129a77d67aa247d136/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsLosAngeles.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsLosAngeles.us' AND s.url = 'https://cbsn-la.cbsnstream.cbsnews.com/out/v1/57b6c4534a164accb6b1872b501e0028/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsLosAngeles.us' AND s.url = 'https://cbsn-la.cbsnstream.cbsnews.com/out/v1/57b6c4534a164accb6b1872b501e0028/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsChicago.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsChicago.us' AND s.url = 'https://cbsn-chi.cbsnstream.cbsnews.com/out/v1/b2fc0d5715d54908adf07f97d2616646/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsChicago.us' AND s.url = 'https://cbsn-chi.cbsnstream.cbsnews.com/out/v1/b2fc0d5715d54908adf07f97d2616646/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsBoston.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsBoston.us' AND s.url = 'https://cbsn-bos.cbsnstream.cbsnews.com/out/v1/589d66ec6eb8434c96c28de0370d1326/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsBoston.us' AND s.url = 'https://cbsn-bos.cbsnstream.cbsnews.com/out/v1/589d66ec6eb8434c96c28de0370d1326/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsBayArea.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsBayArea.us' AND s.url = 'https://cbsn-sf.cbsnstream.cbsnews.com/out/v1/dac63c1abb3f4a2dac9f508f44bb072a/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsBayArea.us' AND s.url = 'https://cbsn-sf.cbsnstream.cbsnews.com/out/v1/dac63c1abb3f4a2dac9f508f44bb072a/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsPhilly.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsPhilly.us' AND s.url = 'https://cbsn-phi.cbsnstream.cbsnews.com/out/v1/5c9ad3e215984b0e9ad845b335216b72/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsPhilly.us' AND s.url = 'https://cbsn-phi.cbsnstream.cbsnews.com/out/v1/5c9ad3e215984b0e9ad845b335216b72/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsMiami.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsMiami.us' AND s.url = 'https://cbsn-mia.cbsnstream.cbsnews.com/out/v1/ac174b7938264d24ae27e56f6584bca0/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsMiami.us' AND s.url = 'https://cbsn-mia.cbsnstream.cbsnews.com/out/v1/ac174b7938264d24ae27e56f6584bca0/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsMinnesota.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsMinnesota.us' AND s.url = 'https://cbsn-min.cbsnstream.cbsnews.com/out/v1/76518f06941246ba810c8d175600bf74/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsMinnesota.us' AND s.url = 'https://cbsn-min.cbsnstream.cbsnews.com/out/v1/76518f06941246ba810c8d175600bf74/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsDetroit.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsDetroit.us' AND s.url = 'https://cbsn-det.cbsnstream.cbsnews.com/out/v1/169f5c001bc74fa7a179b19c20fea069/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsDetroit.us' AND s.url = 'https://cbsn-det.cbsnstream.cbsnews.com/out/v1/169f5c001bc74fa7a179b19c20fea069/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsColorado.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsColorado.us' AND s.url = 'https://cbsn-den.cbsnstream.cbsnews.com/out/v1/2e49baf2906244ecb01b07d9885fbe7a/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsColorado.us' AND s.url = 'https://cbsn-den.cbsnstream.cbsnews.com/out/v1/2e49baf2906244ecb01b07d9885fbe7a/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsPittsburgh.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsPittsburgh.us' AND s.url = 'https://cbsn-pit.cbsnstream.cbsnews.com/out/v1/6966dabf8150405ab26f854e3cd6a2b8/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsPittsburgh.us' AND s.url = 'https://cbsn-pit.cbsnstream.cbsnews.com/out/v1/6966dabf8150405ab26f854e3cd6a2b8/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsBaltimore.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsBaltimore.us' AND s.url = 'https://lineup.cbsivideo.com/playout/8877a7d5-b094-4ac8-bc72-75a5fed68e5b/index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsBaltimore.us' AND s.url = 'https://lineup.cbsivideo.com/playout/8877a7d5-b094-4ac8-bc72-75a5fed68e5b/index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CBSNewsSacramento.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'CBS''s own public free live stream on CBS''s streaming CDN (cbsnstream.cbsnews.com / lineup.cbsivideo.com). CBS News 24/7 and CBS News local streams are free. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CBSNewsSacramento.us' AND s.url = 'https://lineup.cbsivideo.com/playout/c1ed69db-6b71-4581-a937-a70ab4089f8a/index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CBSNewsSacramento.us' AND s.url = 'https://lineup.cbsivideo.com/playout/c1ed69db-6b71-4581-a937-a70ab4089f8a/index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- NBCNewsNOW.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'NBCUniversal''s own public free live stream of NBC News NOW (fast.nbcuni.com / Xumo CloudFront playout). NBC News NOW is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'NBCNewsNOW.us' AND s.url = 'https://xumo-drct-nbcnn-ir8ze.fast.nbcuni.com/live/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'NBCNewsNOW.us' AND s.url = 'https://xumo-drct-nbcnn-ir8ze.fast.nbcuni.com/live/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'NBCUniversal''s own public free live stream of NBC News NOW (fast.nbcuni.com / Xumo CloudFront playout). NBC News NOW is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'NBCNewsNOW.us' AND s.url = 'https://d1si3n1st4nkgb.cloudfront.net/10502/88896001/hls/master.m3u8?ads.xumo_channelId=88896001'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'NBCNewsNOW.us' AND s.url = 'https://d1si3n1st4nkgb.cloudfront.net/10502/88896001/hls/master.m3u8?ads.xumo_channelId=88896001'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'NBCUniversal''s own public free live stream of NBC News NOW (fast.nbcuni.com / Xumo CloudFront playout). NBC News NOW is free ad-supported. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'NBCNewsNOW.us' AND s.url = 'https://d1bl6tskrpq9ze.cloudfront.net/hls/master.m3u8?ads.xumo_channelId=99984003'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'NBCNewsNOW.us' AND s.url = 'https://d1bl6tskrpq9ze.cloudfront.net/hls/master.m3u8?ads.xumo_channelId=99984003'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- BloombergTV.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/us.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/us.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/asia.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/asia.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/asia-event.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/asia-event.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/aus.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/aus.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/eu-event.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/eu-event.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/eu.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/eu.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/us-event.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/us-event.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/phoenix-us.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/phoenix-us.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/politics.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/politics.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://d8975dc3.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/U2Ftc3VuZy1nYl9CbG9vbWJlcmdUVlBsdXNfSExT/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://d8975dc3.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/U2Ftc3VuZy1nYl9CbG9vbWJlcmdUVlBsdXNfSExT/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://66e4bbba.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/TEctZ2JfQmxvb21iZXJnVFZQbHVzX0hMUw/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://66e4bbba.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/TEctZ2JfQmxvb21iZXJnVFZQbHVzX0hMUw/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://86ebec83.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/UmFrdXRlblRWLWV1X0Jsb29tYmVyZ1RWUGx1c19ITFM/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://86ebec83.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/UmFrdXRlblRWLWV1X0Jsb29tYmVyZ1RWUGx1c19ITFM/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://d2d98ykcmmhgd4.cloudfront.net/v1/bloomberg_bloombergtv_2/samsungheadend_us/latest/main/hls/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergTV.us' AND s.url = 'https://d2d98ykcmmhgd4.cloudfront.net/v1/bloomberg_bloombergtv_2/samsungheadend_us/latest/main/hls/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- BloombergOriginals.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://www.bloomberg.com/media-manifest/streams/originals-global.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://www.bloomberg.com/media-manifest/streams/originals-global.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/qt.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://bloomberg.com/media-manifest/streams/qt.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://e96a7526.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/UmFrdXRlblRWLWV1X0Jsb29tYmVyZ09yaWdpbmFsc19ITFM/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://e96a7526.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/UmFrdXRlblRWLWV1X0Jsb29tYmVyZ09yaWdpbmFsc19ITFM/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://86fdc85a.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/TEctZ2JfQmxvb21iZXJnT3JpZ2luYWxzX0hMUw/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://86fdc85a.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/TEctZ2JfQmxvb21iZXJnT3JpZ2luYWxzX0hMUw/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://2fa38f3b.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/Vml6aW9fQmxvb21iZXJnT3JpZ2luYWxzLTFfSExT/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://2fa38f3b.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/Vml6aW9fQmxvb21iZXJnT3JpZ2luYWxzLTFfSExT/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://dai.google.com/linear/hls/event/jKwfd4apQcuxQtyRI9Q6-Q/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://dai.google.com/linear/hls/event/jKwfd4apQcuxQtyRI9Q6-Q/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Bloomberg''s own public free live stream (bloomberg.com media-manifest, or Bloomberg FAST feed via Wurl / Google DAI / Samsung headend). Bloomberg TV and Bloomberg Originals stream free on bloomberg.com. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. (Bloomberg Originals #335 needs Referer https://www.bloomberg.com/originals + Edge UA, stored on the stream row.)', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://d3qwwydnxv5vo9.cloudfront.net/v1/bloomberg_quicktake_3/samsungheadend_us/latest/main/hls/playlist.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'BloombergOriginals.us' AND s.url = 'https://d3qwwydnxv5vo9.cloudfront.net/v1/bloomberg_quicktake_3/samsungheadend_us/latest/main/hls/playlist.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CityNewsCalgary.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Rogers'' own public free local-news live stream on Rogers'' CityNews CDN (citynewsregional.akamaized.net). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CityNewsCalgary.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024053/Regional_Live_8/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CityNewsCalgary.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024053/Regional_Live_8/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CityNewsToronto.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Rogers'' own public free local-news live stream on Rogers'' CityNews CDN (citynewsregional.akamaized.net). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CityNewsToronto.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024052/Regional_Live_7/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CityNewsToronto.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024052/Regional_Live_7/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CityNewsVancouver.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Rogers'' own public free local-news live stream on Rogers'' CityNews CDN (citynewsregional.akamaized.net). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CityNewsVancouver.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024054/Regional_Live_9/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CityNewsVancouver.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024054/Regional_Live_9/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- CityNewsEdmonton.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Rogers'' own public free local-news live stream on Rogers'' CityNews CDN (citynewsregional.akamaized.net). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'CityNewsEdmonton.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024053/Regional_Live_8/Video-2Mbps.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'CityNewsEdmonton.ca' AND s.url = 'https://citynewsregional.akamaized.net/hls/live/1024053/Regional_Live_8/Video-2Mbps.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- KnowledgeNetwork.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Knowledge Network''s own public free live stream (BC public broadcaster; CloudFront distribution). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'KnowledgeNetwork.ca' AND s.url = 'https://d1wal6k3d7ssin.cloudfront.net/out/v1/ea91db0906c847a4931b46a9ec36e77b/index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'KnowledgeNetwork.ca' AND s.url = 'https://d1wal6k3d7ssin.cloudfront.net/out/v1/ea91db0906c847a4931b46a9ec36e77b/index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- PBS.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org / lls.cdn.pbs.org) or PBS FAST feed via Google DAI. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://pbs.lls.cdn.pbs.org/est/index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://pbs.lls.cdn.pbs.org/est/index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org / lls.cdn.pbs.org) or PBS FAST feed via Google DAI. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://pbs.lls.cdn.pbs.org/pst/index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://pbs.lls.cdn.pbs.org/pst/index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org / lls.cdn.pbs.org) or PBS FAST feed via Google DAI. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://hls-kmosdt.lls.cdn.pbs.org/hls/live/index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://hls-kmosdt.lls.cdn.pbs.org/hls/live/index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org / lls.cdn.pbs.org) or PBS FAST feed via Google DAI. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://kqeddt2.lls.pbs.org/kqeddt2-hls.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://kqeddt2.lls.pbs.org/kqeddt2-hls.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org / lls.cdn.pbs.org) or PBS FAST feed via Google DAI. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://kviedt2.lls.pbs.org/kviedt2-hls.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://kviedt2.lls.pbs.org/kviedt2-hls.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org / lls.cdn.pbs.org) or PBS FAST feed via Google DAI. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://wedqdt4.lls.pbs.org/wedqdt4-hls.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://wedqdt4.lls.pbs.org/wedqdt4-hls.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org / lls.cdn.pbs.org) or PBS FAST feed via Google DAI. Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://dai.google.com/linear/hls/event/RDmbn03GRCOLNG1eetEKhg/master.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBS.us' AND s.url = 'https://dai.google.com/linear/hls/event/RDmbn03GRCOLNG1eetEKhg/master.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- PBSKids.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS Kids'' own public free live stream (livestream.pbskids.org). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBSKids.us' AND s.url = 'https://livestream.pbskids.org/out/v1/14507d931bbe48a69287e4850e53443c/est.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBSKids.us' AND s.url = 'https://livestream.pbskids.org/out/v1/14507d931bbe48a69287e4850e53443c/est.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- PBSKidsAlaska.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS Kids'' own public free live stream (livestream.pbskids.org). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBSKidsAlaska.us' AND s.url = 'https://livestream.pbskids.org/out/v1/94b88ad58fc14f84a9382341f1c00b82/akst.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBSKidsAlaska.us' AND s.url = 'https://livestream.pbskids.org/out/v1/94b88ad58fc14f84a9382341f1c00b82/akst.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- PBSKidsHawaii.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS Kids'' own public free live stream (livestream.pbskids.org). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBSKidsHawaii.us' AND s.url = 'https://livestream.pbskids.org/out/v1/aa31792fee094b24b09045483f04d150/hast.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBSKidsHawaii.us' AND s.url = 'https://livestream.pbskids.org/out/v1/aa31792fee094b24b09045483f04d150/hast.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- PBSKidsMountain.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS Kids'' own public free live stream (livestream.pbskids.org). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBSKidsMountain.us' AND s.url = 'https://livestream.pbskids.org/out/v1/3fe3030a2c8045a3932f4289d9eba3e6/mst.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBSKidsMountain.us' AND s.url = 'https://livestream.pbskids.org/out/v1/3fe3030a2c8045a3932f4289d9eba3e6/mst.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- PBSKidsPacific.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'PBS Kids'' own public free live stream (livestream.pbskids.org). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'PBSKidsPacific.us' AND s.url = 'https://livestream.pbskids.org/out/v1/11f2e6b73eaa4887b3746cb863960e79/pst.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'PBSKidsPacific.us' AND s.url = 'https://livestream.pbskids.org/out/v1/11f2e6b73eaa4887b3746cb863960e79/pst.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- WorldChannel.us ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'World Channel''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U (gzip-compressed manifest).', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'WorldChannel.us' AND s.url = 'https://world.lls.pbs.org/index.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'WorldChannel.us' AND s.url = 'https://world.lls.pbs.org/index.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'World Channel''s own public free live stream on PBS''s live-streaming CDN (lls.pbs.org). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U (gzip-compressed manifest).', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'WorldChannel.us' AND s.url = 'https://wgtvdt3.lls.pbs.org/wgtvdt3-cmaf-hls.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'WorldChannel.us' AND s.url = 'https://wgtvdt3.lls.pbs.org/wgtvdt3-cmaf-hls.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- --- TVOKids.ca ---
INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'TVO''s own public free live stream (Ontario public broadcaster; Brightcove Fastly live). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U. NOTE: the URL carries a signed JWT token that may expire — health checks will catch it; if it dies, replace the URL via the admin.', 'owner', NOW()
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE c.iptv_org_id = 'TVOKids.ca' AND s.url = 'https://fastly.live.brightcove.com/6369851620112/us-east-1/15364602001/eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJob3N0IjoicGZncmlmLmVncmVzcy50N2M3emwiLCJhY2NvdW50X2lkIjoiMTUzNjQ2MDIwMDEiLCJlaG4iOiJmYXN0bHkubGl2ZS5icmlnaHRjb3ZlLmNvbSIsImlzcyI6ImJsaXZlLXBsYXliYWNrLXNvdXJjZS1hcGkiLCJzdWIiOiJwYXRobWFwdG9rZW4iLCJhdWQiOlsiMTUzNjQ2MDIwMDEiXSwianRpIjoiNjM2OTg1MTYyMDExMiJ9.zRE6fD9JwdbNLUIK5zgvlTAvXCQ3HeeE5p0yH0Pd3-Q/playlist-hls.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s JOIN channels c ON c.id = s.channel_id
SET s.approval_status = 'approved', s.status = 'active'
WHERE c.iptv_org_id = 'TVOKids.ca' AND s.url = 'https://fastly.live.brightcove.com/6369851620112/us-east-1/15364602001/eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJob3N0IjoicGZncmlmLmVncmVzcy50N2M3emwiLCJhY2NvdW50X2lkIjoiMTUzNjQ2MDIwMDEiLCJlaG4iOiJmYXN0bHkubGl2ZS5icmlnaHRjb3ZlLmNvbSIsImlzcyI6ImJsaXZlLXBsYXliYWNrLXNvdXJjZS1hcGkiLCJzdWIiOiJwYXRobWFwdG9rZW4iLCJhdWQiOlsiMTUzNjQ2MDIwMDEiXSwianRpIjoiNjM2OTg1MTYyMDExMiJ9.zRE6fD9JwdbNLUIK5zgvlTAvXCQ3HeeE5p0yH0Pd3-Q/playlist-hls.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- ============================================================================
-- SECTION B — Global News Calgary (Pluto TV). APPLY ONLY AFTER the Pluto TV
-- import (backend/jobs/import-pluto-tv.php) has run and created this stream
-- row. Before that it matches 0 rows. If approve-pluto-canada.sql was
-- already applied, this is a no-op for the same row (idempotent).
-- ============================================================================

INSERT INTO stream_approvals (stream_id, decision, basis, decided_by, decided_at)
SELECT s.id, 'approved', 'Pluto TV Canada free FAST stream — Global News Calgary as published in Pluto TV Canada''s public playlist (https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plutotv_ca.m3u), reached via the playlist''s published stream URL (jmp2.uk proxy relay, not Pluto''s own domain). Verified 2026-11-30 from VM: HTTP 200 + #EXTM3U on retry (first attempt 000 — the jmp2.uk proxy is intermittently unreachable from the VM).', 'owner', NOW()
FROM streams s
WHERE s.url = 'https://jmp2.uk/plu-62cbf23dcfb48300077f8348.m3u8'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'approved')
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

UPDATE streams s
SET s.approval_status = 'approved', s.status = 'active'
WHERE s.url = 'https://jmp2.uk/plu-62cbf23dcfb48300077f8348.m3u8'
  AND s.approval_status <> 'approved'
  AND NOT EXISTS (SELECT 1 FROM stream_approvals sa WHERE sa.stream_id = s.id AND sa.decision = 'rejected');

-- ============================================================================
-- SECTION C — iptv-org source listing. This approves the SOURCE so it shows
-- in the app's Sources screen (GET /api/v1/sources). It does NOT approve any
-- stream — streams are approved individually above. Channels play whether or
-- not this section is applied; only the Sources list needs it. Drop this
-- section if the source is approved through the admin UI instead.
-- ============================================================================

INSERT INTO source_approvals (source_id, decision, basis, decided_by, decided_at)
SELECT id, 'approved', 'iptv-org — CC0 public-domain channel/stream metadata (discovery only). This approves the source LISTING so it appears in the app Sources screen; it does NOT approve any stream — each stream needs its own stream_approvals row with a documented basis.', 'owner', NOW()
FROM sources WHERE name = 'iptv-org' AND type = 'iptv-org'
  AND NOT EXISTS (SELECT 1 FROM source_approvals sa WHERE sa.source_id = sources.id AND sa.decision = 'approved');

UPDATE sources SET approval_status = 'approved' WHERE name = 'iptv-org' AND type = 'iptv-org' AND approval_status <> 'approved';

-- ============================================================================
-- VERIFICATION — run after import; compare with FREE-CATALOGUE-REPORT.md.
-- Expected: 108 approved+active streams across 44 channels from Section A,
-- + 1 (Global News Calgary) from Section B once the Pluto import has run.
-- A lower count means some URLs were not in the DB — see the report's
-- "CBC Television 14 vs 7" note and re-check the import totals first.
-- ============================================================================

SELECT c.name AS channel, COUNT(*) AS approved_streams
FROM streams s JOIN channels c ON c.id = s.channel_id
WHERE s.approval_status = 'approved' AND s.status = 'active'
GROUP BY c.name ORDER BY c.name;

SELECT COUNT(*) AS total_approved_active_streams FROM streams
WHERE approval_status = 'approved' AND status = 'active';

SELECT COUNT(*) AS servable_without_approval FROM streams s
JOIN channels c ON c.id = s.channel_id
WHERE c.status = 'active' AND s.approval_status <> 'approved' AND s.status = 'active';
-- ^ must be 0: no stream may be active without an approved decision.
