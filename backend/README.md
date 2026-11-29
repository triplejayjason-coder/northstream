# NorthStream — Backend Skeleton (Phase 2, M2)

PHP 8.3 + MariaDB backend for the standalone NorthStream Android TV app.
Subdomain `northstream.goat-tees.ca`, fully isolated from GOAT-TEES.CA
(own database, config, files, security boundaries — plan §16).

## Layout

```text
backend/
├── schema.sql          # All 17 tables (plan §5). Applied via phpMyAdmin import only.
├── config.example.php  # Canonical config format. No real credentials.
├── DEPLOY.md           # Deploy steps (import, config keys, admin user, copy, rename admin path).
├── README.md           # This file.
├── public/             # Subdomain docroot.
│   ├── index.php       # Front controller: /api/v1/*, /admin/*, HTTPS forcing.
│   └── .htaccess       # HTTPS, routing, deny direct .php access outside index.php.
├── src/                # Outside the web root. Loaded only via the front controller.
│   ├── bootstrap.php   # Defines NS_BOOT, loads classes, display_errors off.
│   ├── Config.php      # Loads the host config (or dev-local config.php).
│   ├── Db.php          # PDO wrapper (prepared statements everywhere).
│   ├── Auth.php        # Session admin auth, idle timeout, login throttling.
│   ├── Csrf.php        # CSRF tokens for every state-changing admin form.
│   ├── Logger.php      # Structured logging to the `logs` table.
│   ├── RateLimiter.php # Per-IP token-bucket limiter for the public API.
│   ├── Api.php         # Read-only API v1: channels + sources + version.
│   ├── DuplicateDetector.php # Same-url / same-id / name duplicate detection (Phase 3).
│   └── AdminView.php   # Shared admin layout + output escaping.
├── jobs/               # CLI cron scripts (outside the web root on the host).
│   ├── import-iptv-org.php  # Chunked/resumable iptv-org importer (Phase 3).
│   └── detect-duplicates.php # Standalone duplicate-detection runner (Phase 3).
├── migrations/         # Idempotent SQL migrations (phpMyAdmin import, Phase 3+).
│   └── 003-phase3.sql  # blocklist table + duplicates prioritise columns.
└── admin/              # Outside the web root. Included via the front controller.
    ├── login.php       # Admin login (throttled, CSRF-protected).
    ├── index.php       # Dashboard — real counts, queried live (zeros at first).
    ├── sources.php     # Source management + approval workflow (Phase 3).
    ├── channels.php    # Manual channel add/edit (Phase 3).
    ├── duplicates.php  # Duplicate queue: merge / exclude / prioritise (Phase 3).
    ├── settings.php    # Reads/writes the `settings` table; every change logged.
    └── logout.php      # Session destroy.
```

## How config loading works

`src/Config.php` loads, in order:

1. **Host config** `/home/xdhb2564/northstream-config/config.php`
   (absolute host path, outside the web root, 0600) — the live config.
2. **Local config** `backend/config.php` next to the code — dev only,
   never committed (`*config.php` is in `.gitignore`).
3. Neither exists → a clean error (no detail shown to visitors).

The loader tolerates plausible key aliases (`host` for `db_host`,
`database` for `db_name`, `username` for `db_user`, `password` for
`db_pass`, `token` for `api_token`) because the exact keys in the host
file are unknown from this repo. **Verify the host file's keys against
`config.example.php` at deploy time** (DEPLOY.md step b). No credential,
password or token is stored anywhere in this repo.

## API v1 (read-only)

- `GET /api/v1/channels` — channels with at least one stream that is
  both `approved` and `active`. Empty array when nothing is approved —
  honest, never faked. Each stream entry also carries `source_id` and
  `source_name` (null when no source).
- `GET /api/v1/sources` — sources that are enabled AND approved, as
  `{"sources":[{"id","name","type","attribution"}]}`. Empty array until
  a source is approved in the admin.
- `GET /api/v1/version` — the `app_versions` row where `is_current = 1`
  (`version_name`, `version_code`, `apk_url`, `sha256`,
  `signer_cert_sha256`, `changelog`, `min_version_code`, `released_at`).
  No version published → `{"current": null, "message": "No version
  published yet"}` with HTTP 200.

Auth: read-only token from config, as `Authorization: Bearer <token>` or
`?token=`. Missing/wrong token → 401. Per plan §14 the token is treated
as **public knowledge** — it grants read-only access to public data only.
Rate limiting (per-IP token bucket, generous) is the real protection;
hits are logged. The admin never accepts the app token, and the API
never touches admin code paths.

## Admin

Session auth at `/admin/` (**rename to a non-obvious path at deploy
time** — DEPLOY.md step e). `password_hash()`/`password_verify()`,
httponly + secure cookies, session ID regenerated on login, 30-minute
idle timeout, 5 failed attempts → 15-minute lock (file-based, flock),
CSRF token on every state-changing form. Dashboard counts are queried
live with PDO prepared statements. Every admin action is logged to the
`logs` table.

## How to deploy

See `DEPLOY.md`: (a) import `schema.sql` via phpMyAdmin,
(b) verify host config keys, (c) create the one admin user with the
one-time CLI snippet (password owner-chosen at deploy time, snippet
deleted afterwards), (d) copy `public/` to the docroot and `src/` +
`admin/` alongside it outside the web root, (e) rename `/admin/`,
(f) set the API token, (g) run `php -l` on the host (this VM has no
PHP binary, so syntax is verified at deploy time).

## Intentionally NOT built yet (later phases)

- **Stream approvals UI** — approving individual streams with a
  documented basis (Phase 3 built the boundary and the source
  approvals; per-stream approval is the next step before anything
  is servable).
- **Health-check worker** — Phase 4.
- **EPG** (grabber output / XMLTV processing, `epg_mappings` UI) — Phase 5.
- **M3U/XMLTV static export** — Phase 6.
- **VOD import / series browsing** — Phases 7–8.
- **Jobs/cron runners** — Phase 3 added the iptv-org importer and
  duplicate detector (both chunked/resumable via the `jobs` table);
  see DEPLOY.md Phase 3 for the cron lines.
- **Log rotation, migrations table** — Phase 10.
- **App** (Kotlin/Android TV) — separate workstream; it consumes only
  this API, never the database.
