-- ============================================================================
-- NorthStream — migration 003 (Phase 3)
-- Applied via phpMyAdmin Import into xdhb2564_northstream, AFTER schema.sql.
-- Idempotent: re-importing is safe (IF NOT EXISTS / re-running the same
-- MODIFY is a no-op). See backend/DEPLOY.md, Phase 3 section.
--
-- 1. `blocklist` — the iptv-org blocklist as imported by
--    jobs/import-iptv-org.php (one row per blocklisted iptv-org channel
--    id, replaced on every import). Exists so the blocklist exclusion
--    can be VERIFIED BY QUERY, not by claim:
--      SELECT COUNT(*) FROM channels c
--        JOIN blocklist b ON b.channel_id = c.iptv_org_id;  -- must be 0
-- 2. `duplicates` gains the columns the Phase 3 admin queue needs to
--    record a "prioritise" decision (preferred channel + who/when/why)
--    and a 'prioritised' status value. Nothing is deleted by these.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS `blocklist` (
  `channel_id`  VARCHAR(191) NOT NULL COMMENT 'iptv-org channel id, e.g. ABCSpark.ca',
  `reason`      VARCHAR(64)  NULL COMMENT 'nsfw / dmca / ... as published by iptv-org',
  `ref`         VARCHAR(1024) NULL COMMENT 'Evidence link published by iptv-org',
  `imported_at` TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`channel_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `duplicates`
  ADD COLUMN IF NOT EXISTS `preferred_channel_id` BIGINT UNSIGNED NULL
    COMMENT 'Channel the admin prioritised for this duplicate pair',
  ADD COLUMN IF NOT EXISTS `resolution_note` TEXT NULL
    COMMENT 'What was decided and why (merge target, exclude reason, ...)',
  ADD COLUMN IF NOT EXISTS `resolved_by` VARCHAR(191) NULL,
  ADD COLUMN IF NOT EXISTS `resolved_at` DATETIME NULL;

ALTER TABLE `duplicates`
  MODIFY COLUMN `status`
    ENUM('pending','merged','ignored','prioritised') NOT NULL DEFAULT 'pending';
