# NorthStream — Backend Deploy Notes (Phase 2, M2)

Skeleton deploy. No code runs on this VM and nothing here is applied
automatically — each step is done by hand on the host, in order.

## Prerequisites

- Subdomain `northstream.goat-tees.ca` exists, docroot
  `/home/xdhb2564/northstream.goat-tees.ca/` (already created, SSL verified).
- Database `xdhb2564_northstream` + dedicated user exist (already created).
- Host config exists at `/home/xdhb2564/northstream-config/config.php`
  (outside the web root, 0600). It was written before this skeleton, so its
  exact array keys must be verified — see step (b).
- This VM has NO PHP binary, so `php -l` syntax checks run on the host
  (step g), not here.

## Steps

### (a) Import the schema

In phpMyAdmin, open the `xdhb2564_northstream` database → Import tab →
choose `backend/schema.sql` → Go. It creates all 17 tables from plan §5
(all InnoDB, utf8mb4). The file is applied by phpMyAdmin import only;
**no script applies the schema**. Re-importing is safe (`IF NOT EXISTS`).

Verify afterwards: 17 tables listed, and `streams` has
`approval_status` default `'unapproved'` and `status` default `'disabled'`.

### (b) Verify the host config keys

Open `/home/xdhb2564/northstream-config/config.php` on the host and check
its array keys against the canonical keys in `backend/config.example.php`:

| Canonical key | Aliases the loader also accepts |
|---|---|
| `db_host`   | `host` |
| `db_name`   | `database`, `db` |
| `db_user`   | `username`, `user` |
| `db_pass`   | `password`, `pass` |
| `api_token` | `token` |

- If the host file uses one of the aliases, the loader
  (`src/Config.php`) normalises it — no change needed.
- If it uses a key NOT in either column, either rename the key in the
  host file to the canonical name, or add the alias to `Config::normalise()`.
  Do this check before testing the API — a mismatched key is the most
  likely first-deploy failure.
- The host file must also gain an `api_token` value (any long random
  string) before the app can call the API; see step (f).

### (c) Create the one admin user (one-time, on the host)

Run this snippet once via cPanel Terminal / CLI PHP on the host, with a
password **chosen by the owner at deploy time**. Never commit the
password, and delete the snippet file afterwards.

```php
<?php
// /tmp/ns-create-admin.php — DELETE AFTER RUNNING. Never commit.
$config = require '/home/xdhb2564/northstream-config/config.php';
$pdo = new PDO(
    'mysql:host=' . ($config['db_host'] ?? $config['host']) . ';dbname='
        . ($config['db_name'] ?? $config['database']) . ';charset=utf8mb4',
    $config['db_user'] ?? $config['username'],
    $config['db_pass'] ?? $config['password'],
    [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]
);
$username = readline('Admin username: ');
$password = readline('Admin password (owner-chosen, not echoed in logs): ');
$stmt = $pdo->prepare(
    'INSERT INTO users (username, password_hash, role) VALUES (?, ?, ?)'
);
$stmt->execute([$username, password_hash($password, PASSWORD_DEFAULT), 'admin']);
echo "Admin user created: {$username}\n";
```

Run: `/usr/local/bin/php /tmp/ns-create-admin.php`, then
`rm /tmp/ns-create-admin.php`. There is no self-registration and no
second admin is created by any other route.

### (d) Copy the files

```text
backend/public/*  →  /home/xdhb2564/northstream.goat-tees.ca/   (docroot)
backend/src/      →  /home/xdhb2564/northstream-src/            (outside web root)
backend/admin/    →  /home/xdhb2564/northstream-admin/          (outside web root)
```

The front controller (`public/index.php`) resolves its `src/` and
`admin/` paths layout-agnostically: it tries the repo layout
(`../src`, `../admin`) first, then the host layout
(`/home/xdhb2564/northstream-src/`,
`/home/xdhb2564/northstream-admin/`). It works deployed as-is — no
host-side path patching. (The Phase 2 deploy had hand-patched those
paths on the host; the Phase 3 re-copy overwrote the patch and broke
the API with a 500 on every request. Fixed 2026-11-29 — the file now
carries both layouts, so re-copying it is safe.) Do NOT copy `src/`
or `admin/` into the docroot, and do NOT copy any `config.php` into
the repo or the docroot — the only live config is the host file from
step (b).

### (e) Rename the admin path

The admin lives at `/admin/` in this skeleton. Per plan §14 the admin
must sit on a **non-obvious path**: at deploy time, rename the route —
e.g. in `public/index.php` change the `/admin`, `/admin/login`,
`/admin/logout`, `/admin/settings`, `/admin/sources`, `/admin/channels`,
`/admin/duplicates` route keys (and the matching
redirects in `src/Auth.php` and `admin/login.php`, plus the `/admin/…`
links and form actions in `src/AdminView.php` and the admin pages) to
something unguessable, and do not link the admin from any public page.

### (f) Set the API token

Add `api_token` to the host config file (step b) — a long random string.
Until it is set, the API returns 401 for every request, honestly, and
the app cannot fetch channels. Per plan §14 the token is treated as
public knowledge (it is embedded in the APK); it grants read-only access
to public data only, and per-IP rate limiting is the real protection.
Rotate it by changing the value in the host config (and in the app).

### (g) Syntax check on the host

This VM has no PHP binary, so syntax was NOT verified here. On the host,
run `php -l` on every deployed PHP file before going live:

```sh
/usr/local/bin/php -l /home/xdhb2564/northstream.goat-tees.ca/index.php
for f in /home/xdhb2564/northstream-src/*.php /home/xdhb2564/northstream-admin/*.php /home/xdhb2564/northstream-jobs/*.php; do
  /usr/local/bin/php -l "$f"
done
```

Fix any parse error before testing further.

## Smoke tests (after deploy)

1. `https://northstream.goat-tees.ca/` → `{"service":"NorthStream","api":"/api/v1/"}`.
2. `GET /api/v1/channels` with no token → 401 JSON.
3. `GET /api/v1/channels?token=<api_token>` → `{"channels":[]}` (empty and
   honest — nothing is approved yet).
4. `GET /api/v1/version?token=<api_token>` →
   `{"current":null,"message":"No version published yet"}` with HTTP 200.
5. `GET /admin/login` (or the renamed path) → login form; log in with the
   user from step (c); dashboard shows real counts (zeros at first).
6. Wrong password 5 times → 15-minute lock; correct login after the lock
   clears works and the session regenerates.

---

# Phase 3 — iptv-org importer, source/channel/duplicate admin, API sources (2026-11-29)

No cron jobs are created by this repo — the lines below are copy-paste
into cPanel → Cron Jobs, and only after the steps in this section.

## Phase 3.1 — Apply migration 003

In phpMyAdmin, open `xdhb2564_northstream` → Import tab → choose
`backend/migrations/003-phase3.sql` → Go. It is idempotent
(re-importing is safe). It creates the `blocklist` table and adds
`preferred_channel_id` / `resolution_note` / `resolved_by` /
`resolved_at` plus a `'prioritised'` status value to `duplicates`.
**No other schema change is needed in Phase 3** — the 17 Phase 2
tables already hold everything else (sources, source_approvals,
channels, feeds, streams, logos, duplicates, jobs).

Verify afterwards: `blocklist` exists, and
`SHOW COLUMNS FROM duplicates LIKE 'preferred_channel_id'` returns a row.

## Phase 3.2 — Copy the new files

```text
backend/jobs/     →  /home/xdhb2564/northstream-jobs/     (outside web root, NEW dir)
backend/src/DuplicateDetector.php
                  →  /home/xdhb2564/northstream-src/     (alongside the other src/*.php)
backend/admin/sources.php, channels.php, duplicates.php
                  →  /home/xdhb2564/northstream-admin/   (alongside the other admin/*.php)
backend/src/Api.php, AdminView.php, bootstrap.php
backend/public/index.php
                  →  re-copy over the Phase 2 files in their same locations
```

The job scripts find `bootstrap.php` by trying, in order,
`../src/bootstrap.php` (repo layout) then
`/home/xdhb2564/northstream-src/bootstrap.php` (host layout).
`public/index.php` resolves its bootstrap and admin paths the same
way, so re-copying it over the Phase 2 file is safe — no host
patching. Do NOT copy `jobs/` or `src/` into the docroot. The importer needs
no config of its own — it uses the host config from step (b).

Also create the cache directory the importer downloads into
(outside the web root; the importer creates it if missing):

```sh
mkdir -p /home/xdhb2564/northstream-cache/iptv-org
```

## Phase 3.3 — Cron lines (cPanel → Cron Jobs)

Importer — every minute. Each invocation is bounded (default max 20
chunks of 500 records, then it exits 0) and the next run resumes from
the `jobs`-table checkpoint, so a full import finishes across many
1-minute runs without ever timing out. A run that finished
successfully less than 24h ago is skipped, so the every-minute cron
does NOT re-fetch upstream daily — it resumes in-progress runs and
starts a fresh run at most once a day. (Manual: add `--force` to
re-run sooner, `--fresh` to discard the checkpoint and restart.)

```text
* * * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-iptv-org.php >> /home/xdhb2564/northstream-logs/import-iptv-org.log 2>&1
```

Duplicate detection — daily backstop (the importer already runs the
detector at the end of every successful import; this covers manual
channel adds between imports):

```text
0 3 * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/detect-duplicates.php >> /home/xdhb2564/northstream-logs/detect-duplicates.log 2>&1
```

Create `/home/xdhb2564/northstream-logs/` first, or drop the
`>> …log 2>&1` redirect. Do NOT create any other cron job for Phase 3.

## Phase 3.4 — What the importer does (for the first-run watch)

1. Fetches the five iptv-org JSON files (verified live 2026-11-29,
   all HTTP 200, no key): `channels.json` (~8 MB),
   `feeds.json` (~8 MB), `streams.json` (~4 MB), `logos.json`
   (~6 MB), `blocklist.json` (~80 KB) from
   `https://iptv-org.github.io/api/`. A failed fetch or a
   suspiciously small file fails the run WITHOUT touching stored data.
2. Filters to CA/US + English (English comes from `feeds.json`
   languages containing `eng` — `channels.json` has no language
   field), excludes `is_nsfw` and blocklisted and closed channels.
   Expected on 2026-11-29 data: ~4,700 channels, ~2,709 streams,
   ~5,700 logos.
3. Stores the blocklist in the `blocklist` table and excludes any
   stored channel that is now blocklisted or NSFW (never deletes).
4. Inserts streams WITHOUT status/approval_status columns, so the
   schema defaults apply (`unapproved` + `disabled`). Import never
   authorizes; the importer never writes `stream_approvals`.
5. Runs duplicate detection at the end of a successful run.

Watch the first run in the log file and in the admin dashboard
(`jobs` state, counts in the log). The first full import takes many
1-minute cron runs (hundreds of 500-record chunks across 5 stages).

## Phase 3.5 — Verification queries (run in phpMyAdmin AFTER the first import)

Copy-paste; every count that must be 0 is marked. Run these before
telling anyone the catalogue is live.

```sql
-- 1. NSFW channels stored (must be 0)
SELECT COUNT(*) AS nsfw_channels_stored FROM channels WHERE is_nsfw = 1;

-- 2. Blocklisted channels stored (must be 0; blocklist table is
--    populated by the importer on every run)
SELECT COUNT(*) AS blocklisted_channels_stored
FROM channels c JOIN blocklist b ON b.channel_id = c.iptv_org_id;

-- 3. Blocklisted channels still marked active (must be 0)
SELECT COUNT(*) AS blocklisted_active
FROM channels c JOIN blocklist b ON b.channel_id = c.iptv_org_id
WHERE c.status = 'active';

-- 4. Streams that would be served without approval (must be 0 until
--    a human approves streams with a documented basis)
SELECT COUNT(*) AS servable_without_approval FROM streams
WHERE approval_status = 'approved' AND status = 'active';

-- 5. Import totals (sanity: channels ~4,700, streams ~2,709 on 2026-11-29 data)
SELECT (SELECT COUNT(*) FROM channels) AS channels,
       (SELECT COUNT(*) FROM feeds) AS feeds,
       (SELECT COUNT(*) FROM streams) AS streams,
       (SELECT COUNT(*) FROM streams WHERE approval_status = 'unapproved' AND status = 'disabled') AS streams_unapproved_disabled,
       (SELECT COUNT(*) FROM logos) AS logos,
       (SELECT COUNT(*) FROM blocklist) AS blocklist_entries,
       (SELECT COUNT(*) FROM duplicates WHERE status = 'pending') AS pending_duplicates;
```

Also check the API honestly returns nothing servable yet:
`GET /api/v1/channels?token=<api_token>` → `{"channels":[]}` and
`GET /api/v1/sources?token=<api_token>` → `{"sources":[]}` (iptv-org
is pending approval; approving the source alone does not serve streams).

## Phase 3.6 — Admin pages added

- `/admin/sources` — list/add/enable-disable/edit-attribution, and
  approve/reject with a required basis (recorded in
  `source_approvals`; FAST sources stay out until individually
  approved here).
- `/admin/channels` — manual add/edit (name, network, country,
  categories, languages, website, status). Streams are not
  hand-edited here.
- `/admin/duplicates` — pending queue with Merge (re-points the
  loser's streams to the survivor, loser becomes `merged`), Exclude
  (loser becomes `excluded`), Prioritise (records the preferred
  channel, both kept). Nothing is deleted.
- `/api/v1/sources` (new, same token auth + rate limiting) returns
  `{"sources":[{"id","name","type","attribution"}]}` for enabled AND
  approved sources only. `/api/v1/channels` stream entries now also
  carry `source_id` and `source_name` (null when no source); every
  other part of the response shape is unchanged.

## Phase 3.7 — Syntax check on the host (extends step g)

This VM has no PHP binary, so syntax was NOT verified here. On the
host, run `php -l` on every deployed PHP file (step g command now
covers `northstream-jobs/*.php` too) before the first import run.

## Phase 3.8 — Deploy defects found 2026-11-29 (fixed in repo; redeploy the corrected files)

Two defects broke the first deploy; both are fixed in the repo and
need only a re-copy of the two corrected files (plus `php -l`).

1. **Importer died on a duplicate blocklist entry.** Upstream
   `blocklist.json` repeats a channel id (`AstroPremierLeague.my`
   appears twice). The importer's blocklist store used a plain
   `INSERT` against the `blocklist` PRIMARY KEY, so the first import
   failed deterministically with 1062 at the fetch stage and the
   every-minute cron retried and failed identically. Fix
   (`jobs/import-iptv-org.php`): dedupe entries in PHP (first
   occurrence wins) AND `INSERT ... ON DUPLICATE KEY UPDATE` as a
   backstop. The other INSERTs were audited at the same time:
   channels/feeds already use `ON DUPLICATE KEY UPDATE`;
   streams/logos use find-then-insert/update and their tables have
   no unique key on the looked-up columns; jobs has no unique key
   on `job_name`; sources is SELECT-guarded under the single-instance
   lock — none of those can raise a 1062.
2. **API 500 — `index.php` used repo-layout paths.** The Phase 3
   re-copy overwrote the Phase 2 host patch, so the docroot `index.php`
   required `../src/bootstrap.php`, which does not exist on the host
   (host layout is `northstream-src/` / `northstream-admin/`). Fix
   (`public/index.php`): bootstrap and admin paths are now resolved
   layout-agnostically (repo layout first, then host layout), the
   same pattern the job scripts already used. Re-copying `index.php`
   is safe from now on; no host patching.

**Resuming the stuck import — no manual DB edit needed.** The failed
run left a `jobs` checkpoint at stage `fetch`, offset 0, state
`failed`. The importer resumes a failed job automatically: the next
cron run picks up that checkpoint, re-runs the fetch stage with the
fixed blocklist store, and proceeds through the stages. If a
checkpoint ever does need clearing, the safe step is the `--fresh`
flag (discards the checkpoint and restarts from zero) — never hand-edit
the `jobs` row.
