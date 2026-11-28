# NorthStream — Backup and Recovery Procedures

Established in Phase 2, before the first production milestone (M2).
A restore is tested before the milestone counts — an untested backup is
not a backup.

## What is backed up

| Item | Method | Schedule | Location |
|---|---|---|---|
| Full hosting account (files + databases + email) | JetBackup 5 (cPanel) | Automatic (WHC) + on-demand before releases | WHC S3 / JetBackup storage |
| NorthStream MySQL database | `mysqldump` via cron to a location outside the web root | Daily 02:00 server time (set up 2026-11-28) | `/home/xdhb2564/northstream-backups/` (outside any web root) |
| Backend code + app source | Private Git repository | Every change committed; releases tagged | Private Git remote (to be connected — see below) |
| Release APKs | Versioned archive | Every release | Host archive (outside web root) + owner's local archive |
| Release keystore | Encrypted backup, two owner-held locations | On creation + after any key change | Owner-held (never in Git, never on the host) |

## Restore procedures

- **Database:** `mysql <database> < <latest dump>` after creating the empty
  database; verify row counts against the pre-restore log. **Restore test
  still owed before M2 counts** — the backup mechanism is proven (test dump
  verified 2026-11-28), the restore itself has not been tested yet.
- **Backend files:** restore from JetBackup or from Git (`git checkout <tag>`).
- **App:** reinstall the archived APK for the required version; restore
  settings/favorites from the user's backup/restore file.
- **Signing key:** restore the encrypted keystore backup to the build
  machine, verify with a test signing (`apksigner verify` on a test build),
  and record the restore in the progress ledger.

## Database backup — as set up (2026-11-28)

- Script: `/home/xdhb2564/northstream-config/backup-db.php` (765 bytes, 0600,
  `php -l` clean). Reads credentials from `config.php` at runtime — the
  password is in neither the script nor the cron line.
- Cron: daily 02:00 server time,
  `/usr/local/bin/php /home/xdhb2564/northstream-config/backup-db.php`
  (PHP 8.3.37), confirmed listed in cPanel Cron Jobs.
- Retention: 14 days. Log: one line per run in
  `/home/xdhb2564/northstream-backups/backup-db.log`.
- Test run 2026-11-28 14:40 UTC: `SUCCESS
  northstream-2026-11-28-1440.sql.gz 488 bytes`; `gzip -t` passes; header
  confirms a real MariaDB mysqldump of `xdhb2564_northstream` (10.11.19).
  Small because the database has no tables yet (0 CREATE TABLE statements).

## Signing key — handling and recovery

- The release keystore (`northstream-release.keystore`) is created once,
  stored 0600 on the build machine only, never committed, never uploaded
  to the hosting account.
- The keystore password is held by the owner separately from the keystore
  file, in `northstream-signing.properties` (0600).
- An encrypted backup exists in two owner-held locations. If the key is
  lost, no update can ever install over the existing app — users must
  uninstall and reinstall. That is why the backup is verified (test signing
  with the restored keystore) before M2 counts.

## Git remote — pending

The local repository is initialized in this directory. The private remote
(GitHub private repository) is connected once the owner authorizes the
account access. Until then, the local repository plus the file backups
above are the version control. No code is pushed anywhere public.
