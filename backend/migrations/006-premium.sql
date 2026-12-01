-- ============================================================================
-- NorthStream — migration 006 (v0.8.0 Premium foundation, 2026-12-01)
-- Applied via phpMyAdmin Import into xdhb2564_northstream, AFTER 005.
-- Idempotent: re-importing is safe (IF NOT EXISTS / INSERT ... SELECT
-- WHERE NOT EXISTS). See backend/DEPLOY.md, "Premium (v0.8.0)" section.
--
-- 1. `licences` — one row per Premium licence. The licence KEY itself is
--    NEVER stored: only its SHA-256 hash (`key_hash`) plus the last 4
--    characters (`key_hint`, for the owner to identify a licence).
--    `plan` is 'yearly' (renews through Square; `expires_at` is the end
--    of the paid period) or 'lifetime' (`expires_at` NULL).
--    `status`: 'active' | 'cancelled' (still valid until `expires_at`) |
--    'expired' | 'revoked'. A licence is valid for sync/Pro while
--    status='active', or status='cancelled' with expires_at in the
--    future. `device_limit` is per-licence and configurable (default 5);
--    changing it never needs an app rebuild.
--    Square references (`square_customer_id`, `square_subscription_id`,
--    `square_invoice_id`) are how the webhook finds the licence again
--    and how duplicate webhook deliveries are ignored.
-- 2. `licence_devices` — devices registered against a licence
--    (device_id is a random UUID generated once per app install; it is
--    NOT a hardware id and NOT the Android ID). A device is registered
--    on first successful validation while a slot is free; `last_seen`
--    updates on every validation. No device is ever removed by the
--    server — the owner removes one by hand if a licence runs out of
--    slots (DELETE the row; the device re-registers on next validate
--    if a slot is free).
-- 3. `sync_data` — one row per licence per data type. `payload` is the
--    JSON the app uploaded; `updated_at` is Unix milliseconds of the
--    last write. Last-write-wins: an upload is applied only when its
--    updated_at is NEWER than the stored one, and a download is
--    applied by the app only when the server's updated_at is newer
--    than the device's. Nothing here ever holds a playlist password,
--    a PIN hash, or any other credential (the app never uploads them
--    and the server never asks for them).
-- No rows are inserted, updated, or deleted by this migration. No
-- approval state changes. No cron lines. The free catalogue, guide
-- and playback behaviour are untouched.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS `licences` (
  `id`                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `key_hash`              CHAR(64)        NOT NULL COMMENT 'SHA-256 hex of the licence key; the key itself is never stored',
  `key_hint`              CHAR(4)         NOT NULL COMMENT 'Last 4 characters of the key, for the owner to identify it',
  `plan`                  ENUM('yearly','lifetime') NOT NULL,
  `status`                ENUM('active','cancelled','expired','revoked') NOT NULL DEFAULT 'active',
  `device_limit`          INT UNSIGNED    NOT NULL DEFAULT 5,
  `buyer_email`           VARCHAR(255)    NULL COMMENT 'Buyer email from Square (may be NULL when Square did not supply one)',
  `square_customer_id`   VARCHAR(64)     NULL,
  `square_subscription_id` VARCHAR(64)    NULL,
  `square_invoice_id`     VARCHAR(64)     NULL COMMENT 'Last invoice processed by the webhook (duplicate-delivery guard)',
  `created_at`            DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `expires_at`            DATETIME        NULL COMMENT 'End of the paid period (yearly); NULL = lifetime, never expires',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_licences_key_hash` (`key_hash`),
  KEY `idx_licences_square_subscription` (`square_subscription_id`),
  KEY `idx_licences_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `licence_devices` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `licence_id`  BIGINT UNSIGNED NOT NULL,
  `device_id`   VARCHAR(64)     NOT NULL COMMENT 'Random UUID generated once per app install (not a hardware id)',
  `device_label` VARCHAR(128)   NULL COMMENT 'e.g. "Hisense 55E6SF" — whatever the app reports',
  `first_seen`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `last_seen`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_licence_devices_licence_device` (`licence_id`, `device_id`),
  KEY `idx_licence_devices_licence` (`licence_id`),
  CONSTRAINT `fk_licence_devices_licence`
    FOREIGN KEY (`licence_id`) REFERENCES `licences` (`id`)
    ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `sync_data` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `licence_id`  BIGINT UNSIGNED NOT NULL,
  `data_type`   ENUM('favourites','playlists','settings','vod_positions') NOT NULL,
  `payload`     MEDIUMTEXT      NOT NULL COMMENT 'JSON uploaded by the app (never holds passwords, PIN hashes or credentials)',
  `updated_at`  BIGINT UNSIGNED NOT NULL COMMENT 'Unix milliseconds of the last write (last-write-wins marker)',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_sync_data_licence_type` (`licence_id`, `data_type`),
  CONSTRAINT `fk_sync_data_licence`
    FOREIGN KEY (`licence_id`) REFERENCES `licences` (`id`)
    ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
