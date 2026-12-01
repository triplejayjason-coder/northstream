-- ============================================================================
-- NorthStream — migration 004 (plan §6.4: access classification)
-- Applied via phpMyAdmin Import into xdhb2564_northstream, AFTER 003-phase3.sql.
-- Independent of 005-phase5-epg.sql (different tables/columns; either
-- order works). Idempotent: re-importing is safe (IF NOT EXISTS /
-- re-running the same MODIFY is a no-op). See backend/DEPLOY.md,
-- Migration 004 section.
--
-- 1. `sources.type` gains 'premium', 'subscription', 'custom'. No source
--    rows change; the new values exist only so a future non-free source
--    CAN be registered — none is created here.
-- 2. `channels.access_class` — the classification label (plan §6.4):
--    'free' (default; every existing row), 'premium',
--    'subscription', 'custom'. A filter/reporting field, never a
--    bypass of the approval boundary: the API still serves a stream
--    only when approval_status='approved' AND status='active'.
-- 3. `streams.playback_method` — how the stream is played. Vocabulary
--    is DOCUMENTED, not enforced (values: 'hls-direct', 'dash',
--    'official-app', 'authenticated'). NULL = not stated (every
--    existing row; the app plays them as before).
-- No rows are inserted, updated, or deleted. No approval state changes.
-- No index is added on access_class: the channels table is ~1,500 rows;
-- add one if the catalogue grows and the field is filtered on heavily.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

ALTER TABLE `sources`
  MODIFY COLUMN `type`
    ENUM('iptv-org','m3u','fast','manual','premium','subscription','custom')
    NOT NULL DEFAULT 'manual';

ALTER TABLE `channels`
  ADD COLUMN IF NOT EXISTS `access_class`
    ENUM('free','premium','subscription','custom')
    NOT NULL DEFAULT 'free'
    COMMENT 'plan §6.4: free / premium / subscription-authorized / user-provided-custom';

ALTER TABLE `streams`
  ADD COLUMN IF NOT EXISTS `playback_method`
    VARCHAR(32) NULL
    COMMENT 'hls-direct / dash / official-app / authenticated; NULL = not stated';
