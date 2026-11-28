-- ============================================================================
-- NorthStream — database schema (Phase 2, milestone M2)
-- Database: xdhb2564_northstream (MariaDB 10.11.19)
-- Plan reference: NORTHSTREAM-PHASE-1-ARCHITECTURE-AND-PLAN.md §5
--
-- HOW TO APPLY: import this file via phpMyAdmin (Import tab) into the
-- xdhb2564_northstream database. This file is NOT applied by any script.
-- No backend code runs CREATE TABLE; the schema is applied once, by hand,
-- at deploy time. See backend/DEPLOY.md.
--
-- Approval boundary (§5/§6 of the plan): every imported stream starts
-- approval_status = 'unapproved' AND status = 'disabled'. The API serves
-- only streams that are both 'approved' and 'active'. Importing a stream
-- never authorizes it.
--
-- All tables: InnoDB, utf8mb4.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

-- ----------------------------------------------------------------------------
-- channels — canonical channel records (iptv-org is discovery/metadata only)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `channels` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `iptv_org_id`  VARCHAR(191)    NULL     COMMENT 'e.g. CBC.ca — unique where present',
  `name`         VARCHAR(255)    NOT NULL,
  `alt_names`    JSON            NULL,
  `network`      VARCHAR(255)    NULL,
  `country`      CHAR(2)         NULL     COMMENT 'CA / US (ISO 3166-1 alpha-2)',
  `categories`   JSON            NULL,
  `languages`    JSON            NULL,
  `is_nsfw`      TINYINT(1)      NOT NULL DEFAULT 0,
  `website`      VARCHAR(512)    NULL,
  `status`       ENUM('active','excluded','merged') NOT NULL DEFAULT 'active',
  `created_at`   TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`   TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_channels_iptv_org_id` (`iptv_org_id`),
  KEY `idx_channels_country` (`country`),
  KEY `idx_channels_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- feeds — per-channel feeds (main feed, regional/timezone variants)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `feeds` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `channel_id`     BIGINT UNSIGNED NOT NULL,
  `feed_id`        VARCHAR(191)    NULL,
  `name`           VARCHAR(255)    NULL,
  `is_main`        TINYINT(1)      NOT NULL DEFAULT 0,
  `broadcast_area` VARCHAR(255)    NULL,
  `timezones`      JSON            NULL,
  `languages`      JSON            NULL,
  `format`         VARCHAR(64)     NULL,
  `created_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_feeds_channel_feed` (`channel_id`, `feed_id`),
  KEY `idx_feeds_channel` (`channel_id`),
  CONSTRAINT `fk_feeds_channel` FOREIGN KEY (`channel_id`)
    REFERENCES `channels` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- sources — upstream sources (iptv-org / m3u / fast / manual)
-- Each source needs its own approval in source_approvals before it ships.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sources` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `name`            VARCHAR(255)    NOT NULL,
  `type`            ENUM('iptv-org','m3u','fast','manual') NOT NULL DEFAULT 'manual',
  `url`             VARCHAR(1024)   NULL,
  `enabled`         TINYINT(1)      NOT NULL DEFAULT 1,
  `attribution`     TEXT            NULL,
  `approval_status` ENUM('pending','approved','rejected') NOT NULL DEFAULT 'pending',
  `last_import`     DATETIME        NULL,
  `import_status`   VARCHAR(64)     NULL,
  `created_at`      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_sources_type` (`type`),
  KEY `idx_sources_approval` (`approval_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- streams — individual stream URLs. Approval boundary lives here:
-- approval_status defaults to 'unapproved', status defaults to 'disabled'.
-- The API serves ONLY approval_status='approved' AND status='active'.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `streams` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `channel_id`      BIGINT UNSIGNED NOT NULL,
  `feed_id`         BIGINT UNSIGNED NULL,
  `title`           VARCHAR(255)    NULL,
  `url`             TEXT            NOT NULL,
  `referrer`        VARCHAR(512)    NULL,
  `user_agent`      VARCHAR(512)    NULL,
  `quality`         VARCHAR(32)     NULL,
  `labels`          JSON            NULL,
  `source_id`       BIGINT UNSIGNED NULL,
  `status`          ENUM('active','failed','disabled') NOT NULL DEFAULT 'disabled',
  `approval_status` ENUM('unapproved','approved','rejected') NOT NULL DEFAULT 'unapproved',
  `last_checked`    DATETIME        NULL,
  `fail_count`      INT UNSIGNED    NOT NULL DEFAULT 0,
  `health_score`    DECIMAL(5,2)    NULL COMMENT 'Rolling score 0-100; NULL = never checked',
  `created_at`      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_streams_channel` (`channel_id`),
  KEY `idx_streams_feed` (`feed_id`),
  KEY `idx_streams_source` (`source_id`),
  KEY `idx_streams_approval_status` (`approval_status`, `status`),
  CONSTRAINT `fk_streams_channel` FOREIGN KEY (`channel_id`)
    REFERENCES `channels` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_streams_feed` FOREIGN KEY (`feed_id`)
    REFERENCES `feeds` (`id`) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_streams_source` FOREIGN KEY (`source_id`)
    REFERENCES `sources` (`id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- stream_approvals — documented authorization basis per stream (§6).
-- A stream is served only when an 'approved' decision exists AND the
-- stream row itself is approval_status='approved' + status='active'.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `stream_approvals` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `stream_id`  BIGINT UNSIGNED NOT NULL,
  `decision`   ENUM('approved','rejected') NOT NULL,
  `basis`      TEXT            NULL COMMENT 'Authorization/licence note + evidence link',
  `decided_by` VARCHAR(191)    NULL,
  `decided_at` DATETIME        NULL,
  `created_at` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_stream_approvals_stream` (`stream_id`),
  CONSTRAINT `fk_stream_approvals_stream` FOREIGN KEY (`stream_id`)
    REFERENCES `streams` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- source_approvals — documented authorization basis per source (§6.3).
-- FAST sources are individually evaluated and approved here.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `source_approvals` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `source_id`  BIGINT UNSIGNED NOT NULL,
  `decision`   ENUM('approved','rejected') NOT NULL,
  `basis`      TEXT            NULL COMMENT 'Licence/authorization note + evidence link',
  `decided_by` VARCHAR(191)    NULL,
  `decided_at` DATETIME        NULL,
  `created_at` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_source_approvals_source` (`source_id`),
  CONSTRAINT `fk_source_approvals_source` FOREIGN KEY (`source_id`)
    REFERENCES `sources` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- logos — channel/feed logos
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `logos` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `channel_id` BIGINT UNSIGNED NULL,
  `feed_id`    BIGINT UNSIGNED NULL,
  `url`        VARCHAR(1024)   NOT NULL,
  `width`      INT UNSIGNED    NULL,
  `height`     INT UNSIGNED    NULL,
  `format`     VARCHAR(16)     NULL,
  `in_use`     TINYINT(1)      NOT NULL DEFAULT 0,
  `created_at` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_logos_channel` (`channel_id`),
  KEY `idx_logos_feed` (`feed_id`),
  CONSTRAINT `fk_logos_channel` FOREIGN KEY (`channel_id`)
    REFERENCES `channels` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_logos_feed` FOREIGN KEY (`feed_id`)
    REFERENCES `feeds` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- epg_sources — guide sources (iptv-org grabber output, or fallback XMLTV)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `epg_sources` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `name`       VARCHAR(255)    NOT NULL,
  `url`        VARCHAR(1024)   NULL,
  `country`    CHAR(2)         NULL,
  `format`     VARCHAR(32)     NULL COMMENT 'xmltv / grabber / ...',
  `enabled`    TINYINT(1)      NOT NULL DEFAULT 1,
  `last_fetch` DATETIME        NULL,
  `status`     VARCHAR(64)     NULL,
  `created_at` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- epg_mappings — channel <-> EPG source channel id (the tvg-id).
-- The tvg-id must match the XMLTV <channel id> exactly for that source.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `epg_mappings` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `channel_id`     BIGINT UNSIGNED NOT NULL,
  `epg_source_id`  BIGINT UNSIGNED NOT NULL,
  `epg_channel_id` VARCHAR(255)    NOT NULL COMMENT 'The tvg-id for this source',
  `confidence`     DECIMAL(5,4)    NULL COMMENT '0.0000 - 1.0000',
  `created_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_epg_mappings_channel_source` (`channel_id`, `epg_source_id`),
  KEY `idx_epg_mappings_source` (`epg_source_id`),
  CONSTRAINT `fk_epg_mappings_channel` FOREIGN KEY (`channel_id`)
    REFERENCES `channels` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_epg_mappings_source` FOREIGN KEY (`epg_source_id`)
    REFERENCES `epg_sources` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- duplicates — duplicate-detection queue (same-url / same-id / name).
-- Never auto-merge across different networks; admin merges or ignores.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `duplicates` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `channel_id_a` BIGINT UNSIGNED NOT NULL,
  `channel_id_b` BIGINT UNSIGNED NOT NULL,
  `match_type`   ENUM('same-url','same-id','name') NOT NULL,
  `status`       ENUM('pending','merged','ignored') NOT NULL DEFAULT 'pending',
  `created_at`   TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`   TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_duplicates_status` (`status`),
  KEY `idx_duplicates_a` (`channel_id_a`),
  KEY `idx_duplicates_b` (`channel_id_b`),
  CONSTRAINT `fk_duplicates_a` FOREIGN KEY (`channel_id_a`)
    REFERENCES `channels` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_duplicates_b` FOREIGN KEY (`channel_id_b`)
    REFERENCES `channels` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- vod_items — VOD catalogue (Internet Archive titles at launch).
-- Series grouping via series_name / season / episode.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `vod_items` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `title`          VARCHAR(255)    NOT NULL,
  `description`    TEXT            NULL,
  `year`           SMALLINT UNSIGNED NULL,
  `genre`          VARCHAR(255)    NULL,
  `poster`         VARCHAR(1024)   NULL,
  `backdrop`       VARCHAR(1024)   NULL,
  `content_type`   ENUM('movie','series','documentary') NOT NULL DEFAULT 'movie',
  `country`        CHAR(2)         NULL,
  `language`       VARCHAR(16)     NULL,
  `source`         VARCHAR(255)    NULL,
  `playback_url`   TEXT            NULL,
  `runtime`        INT UNSIGNED    NULL COMMENT 'Runtime in minutes',
  `series_name`    VARCHAR(255)    NULL,
  `season`         INT UNSIGNED    NULL,
  `episode`        INT UNSIGNED    NULL,
  `status`         ENUM('active','disabled') NOT NULL DEFAULT 'disabled',
  `last_validated` DATETIME        NULL,
  `created_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`     TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_vod_series` (`series_name`, `season`, `episode`),
  KEY `idx_vod_content_type` (`content_type`),
  KEY `idx_vod_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- app_versions — source of truth for the in-app update manifest (§9.2).
-- Only one row is is_current = 1. signer_cert_sha256 is the release
-- certificate fingerprint the app checks before installing an update.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `app_versions` (
  `id`                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `version_name`       VARCHAR(64)     NOT NULL,
  `version_code`       INT UNSIGNED    NOT NULL,
  `apk_url`            VARCHAR(1024)   NOT NULL,
  `sha256`             CHAR(64)        NOT NULL COMMENT 'SHA-256 of the APK file',
  `signer_cert_sha256` VARCHAR(128)    NOT NULL COMMENT 'Release cert SHA-256 fingerprint (colon-separated hex OK)',
  `changelog`          TEXT            NULL,
  `min_version_code`   INT UNSIGNED    NULL DEFAULT 0,
  `released_at`        DATETIME        NULL,
  `is_current`         TINYINT(1)      NOT NULL DEFAULT 0,
  `created_at`         TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`         TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_app_versions_code` (`version_code`),
  KEY `idx_app_versions_current` (`is_current`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- health_checks — per-check results (§13). No ffmpeg: reachability and
-- playlist shape only — "healthy" means reachable, not proven playable.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `health_checks` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `stream_id`    BIGINT UNSIGNED NOT NULL,
  `checked_at`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `http_status`  SMALLINT        NULL,
  `content_type` VARCHAR(128)    NULL,
  `result`       VARCHAR(32)     NULL COMMENT 'ok / failed / ...',
  `detail`       TEXT            NULL,
  PRIMARY KEY (`id`),
  KEY `idx_health_stream` (`stream_id`),
  KEY `idx_health_checked` (`checked_at`),
  CONSTRAINT `fk_health_stream` FOREIGN KEY (`stream_id`)
    REFERENCES `streams` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- jobs — chunked/resumable cron job state (§4.7). A future remote worker
-- claims jobs through the same table; no job assumes one run to finish.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `jobs` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `job_name`    VARCHAR(191)    NOT NULL,
  `payload`     JSON            NULL,
  `state`       ENUM('pending','running','done','failed') NOT NULL DEFAULT 'pending',
  `attempts`    INT UNSIGNED    NOT NULL DEFAULT 0,
  `started_at`  DATETIME        NULL,
  `finished_at` DATETIME        NULL,
  `message`     TEXT            NULL,
  `created_at`  TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`  TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_jobs_state` (`state`),
  KEY `idx_jobs_name` (`job_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- logs — structured log (admin actions, job runs, API abuse).
-- Written by src/Logger.php. No log rotation in this skeleton (Phase 10).
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `logs` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `level`      VARCHAR(16)     NOT NULL DEFAULT 'info',
  `message`    TEXT            NOT NULL,
  `context`    JSON            NULL,
  `created_at` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_logs_level` (`level`),
  KEY `idx_logs_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- users — admin users only. Passwords hashed with password_hash();
-- never stored or committed in plain text. Created once at deploy time
-- (see DEPLOY.md step c); there is no self-registration.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `users` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `username`      VARCHAR(191)    NOT NULL,
  `password_hash` VARCHAR(255)    NOT NULL,
  `role`          ENUM('admin')   NOT NULL DEFAULT 'admin',
  `created_at`    TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_users_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- settings — key/value configuration edited from the admin settings page.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `settings` (
  `key`        VARCHAR(191) NOT NULL,
  `value`      TEXT         NULL,
  `updated_at` TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
