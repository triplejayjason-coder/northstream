-- ============================================================================
-- NorthStream — migration 005 (Phase 5: EPG import + guide API)
-- Applied via phpMyAdmin Import into xdhb2564_northstream, AFTER 003-phase3.sql.
-- Idempotent: re-importing is safe (IF NOT EXISTS / INSERT ... SELECT
-- WHERE NOT EXISTS). See backend/DEPLOY.md, Phase 5 section.
--
-- 1. `programmes` — stored guide programmes, one row per (channel,
--    epg_source, start). Populated ONLY by jobs/import-epg.php (FAST
--    XMLTV feeds) and, later, by the grabber path. Programmes are
--    guide data, never authorization: this table has no link to
--    streams/stream_approvals, and nothing here makes a stream servable.
--    Times are DATETIME in UTC (all four FAST feeds publish +0000).
-- 2. Seeds the 4 FAST epg_sources rows (Pluto / Plex / Samsung / Xumo).
--    epg_sources has no unique key on name, so the seed uses
--    INSERT ... SELECT WHERE NOT EXISTS — re-importing adds nothing.
--    The iptv-org grabber source row is NOT seeded here: the grabber is
--    the second path (jobs/import-epg-grabber.php) and its epg_sources
--    row is created by that wrapper only when it first runs.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS `programmes` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `channel_id`     BIGINT UNSIGNED NOT NULL,
  `epg_source_id`  BIGINT UNSIGNED NOT NULL,
  `epg_channel_id` VARCHAR(255)    NOT NULL COMMENT 'Guide channel id (== feeds.feed_id for FAST sources)',
  `title`          VARCHAR(512)    NOT NULL,
  `description`    TEXT            NULL,
  `start_at`       DATETIME        NOT NULL COMMENT 'UTC',
  `end_at`         DATETIME        NOT NULL COMMENT 'UTC',
  `icon_url`       VARCHAR(1024)   NULL,
  `categories`     JSON            NULL,
  `created_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_programmes_channel_source_start` (`channel_id`, `epg_source_id`, `start_at`),
  KEY `idx_programmes_channel_start` (`channel_id`, `start_at`),
  KEY `idx_programmes_window` (`start_at`, `end_at`),
  CONSTRAINT `fk_programmes_channel` FOREIGN KEY (`channel_id`)
    REFERENCES `channels` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_programmes_epg_source` FOREIGN KEY (`epg_source_id`)
    REFERENCES `epg_sources` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- Seed the four FAST EPG sources (verified live 2026-11-30; see
-- PHASE-5-PROGRESS.md for the probe numbers). INSERT ... SELECT WHERE
-- NOT EXISTS because epg_sources has no unique key on name.
-- ----------------------------------------------------------------------------
INSERT INTO `epg_sources` (`name`, `url`, `country`, `format`, `enabled`)
SELECT 'pluto-tv-ca',
       'https://github.com/matthuisman/i.mjh.nz/raw/master/PlutoTV/ca.xml.gz',
       'CA', 'xmltv', 1
WHERE NOT EXISTS (SELECT 1 FROM `epg_sources` WHERE `name` = 'pluto-tv-ca');

INSERT INTO `epg_sources` (`name`, `url`, `country`, `format`, `enabled`)
SELECT 'plex-ca',
       'https://github.com/matthuisman/i.mjh.nz/raw/master/Plex/ca.xml.gz',
       'CA', 'xmltv', 1
WHERE NOT EXISTS (SELECT 1 FROM `epg_sources` WHERE `name` = 'plex-ca');

INSERT INTO `epg_sources` (`name`, `url`, `country`, `format`, `enabled`)
SELECT 'samsungtvplus-ca',
       'https://github.com/matthuisman/i.mjh.nz/raw/master/SamsungTVPlus/ca.xml.gz',
       'CA', 'xmltv', 1
WHERE NOT EXISTS (SELECT 1 FROM `epg_sources` WHERE `name` = 'samsungtvplus-ca');

INSERT INTO `epg_sources` (`name`, `url`, `country`, `format`, `enabled`)
SELECT 'xumo-play',
       'https://raw.githubusercontent.com/BuddyChewChew/xumo-playlist-generator/main/playlists/xumo_epg.xml.gz',
       'CA', 'xmltv', 1
WHERE NOT EXISTS (SELECT 1 FROM `epg_sources` WHERE `name` = 'xumo-play');
