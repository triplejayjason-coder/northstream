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

---

# Phase 5 — EPG import + guide API (2026-11-30)

No cron jobs are created by this repo — the line below is copy-paste
into cPanel → Cron Jobs, and only after the steps in this section.
Nothing in Phase 5 touches migration 004, any approval file, or any
stream/channel approval state.

## Phase 5.1 — Apply migration 005

In phpMyAdmin, open `xdhb2564_northstream` → Import tab → choose
`backend/migrations/005-phase5-epg.sql` → Go. It is idempotent
(re-importing is safe). It creates the `programmes` table and seeds
the 4 FAST `epg_sources` rows (Pluto / Plex / Samsung / Xumo).
The iptv-org grabber source row is NOT seeded here — the grabber
wrapper creates it only when it first runs (see 5.5).

Verify afterwards: `programmes` exists with its
`uq_programmes_channel_source_start` unique key, and
`SELECT COUNT(*) FROM epg_sources` returns 4.

## Phase 5.2 — Copy the new files

```text
backend/migrations/005-phase5-epg.sql
                  → applied via phpMyAdmin (5.1), not copied to the host
backend/src/EpgParser.php
backend/src/Api.php, AdminView.php, bootstrap.php
                  →  /home/xdhb2564/northstream-src/     (alongside the other src/*.php)
backend/jobs/import-epg.php, import-epg-grabber.php
                  →  /home/xdhb2564/northstream-jobs/     (outside web root)
backend/admin/epg.php
                  →  /home/xdhb2564/northstream-admin/   (alongside the other admin/*.php)
backend/public/index.php
                  →  re-copy over the Phase 2/3 file in the docroot
```

`public/index.php` resolves its `src/` and `admin/` paths
layout-agnostically (repo layout first, then host layout), so
re-copying it is safe — no host patching. Do NOT copy `jobs/` or
`src/` into the docroot. The EPG job needs no config of its own —
it uses the host config from step (b).

Also create the cache directory the importer writes into
(outside the web root; the importer creates it if missing):

```sh
mkdir -p /home/xdhb2564/northstream-cache/epg
mkdir -p /home/xdhb2564/northstream-logs
```

## Phase 5.3 — Cron line (ONE line, daily)

Daily at 06:00 — after the source imports (04:00 Pluto, 04:30 Plex,
05:00 Samsung, 05:30 Xumo), so the guide is built from the freshest
catalogue. One invocation imports all four feeds (~55,000
programmes on 2026-11-30 data) and finishes inside a single CLI run;
`--max-chunks` is still honoured and a bounded run resumes from the
`jobs`-table checkpoint on the next invocation.

```text
0 6 * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-epg.php >> /home/xdhb2564/northstream-logs/import-epg.log 2>&1
```

Manual runs: `php import-epg.php --dry-run` (fetch + parse + report,
no DB writes), `php import-epg.php --report` (missing-guide report
from the DB, no fetch, no writes), `php import-epg.php --fresh`
(discard checkpoints and restart), `php import-epg.php --force`
(re-run within 24h), `php import-epg.php --source=plex-ca`
(one source only — note this does NOT rewrite the combined
`guide.xml.gz`; a full run does that).

## Phase 5.4 — What the importer does (for the first-run watch)

1. Per source, fetches the verified FAST XMLTV feed (URLs in the job
   header and in migration 005): Pluto CA, Plex CA, Samsung TV Plus
   CA, Xumo Play. A failed fetch or a suspiciously small file fails
   that source's run WITHOUT touching stored data.
2. Stream-parses with `XMLReader` (never DOM, never a full-file
   array) via the shared `src/EpgParser.php`. Malformed programme
   elements are skipped and counted, never fatal.
3. Builds the coverable set — channels with >=1 approved+active
   stream from that source — and upserts `epg_mappings` ONLY on an
   EXACT `tvg-id` match (`feeds.feed_id` == guide `<channel id>`),
   confidence 1.0. No fuzzy matching. Partial coverage is expected
   and reported honestly in `<slug>-epg-report.json`.
4. Upserts programmes for mapped channels only, prunes programmes
   ended >6h ago, and writes the subset guide
   (`<slug>-guide.xml.gz`) plus the report into
   `/home/xdhb2564/northstream-cache/epg/`. A full run also writes
   the combined `guide.xml.gz` + `epg-report.json` that
   `GET /api/v1/guide.xml` serves.
5. Writes ONLY `epg_mappings`, `programmes`, `epg_sources`
   (last_fetch/status) and `jobs`. It never touches streams/channels
   approval state and never writes `stream_approvals` or
   `source_approvals`. Import never authorizes.

Expected on 2026-11-30 probe data: Pluto 250 guide channels /
6,400 programmes, Plex 465 / 23,978, Samsung 293 / 2,536, Xumo 438 /
22,450 (55,364 total). Mapped counts depend on which streams are
approved at run time — with the full free catalogue approved, expect
Pluto 249, Plex 465, Samsung 293, Xumo 438 mapped.

## Phase 5.5 — iptv-org grabber (SECOND path, optional, NOT default)

The grabber is NOT scheduled by Phase 5 and NOT run by
`import-epg.php`. It is the second path, for later, once the FAST
path is proven live. Do NOT enable it until the FAST import has run
clean at least once.

Prerequisites (all by hand, once): a shallow clone of `iptv-org/epg`
at `/home/xdhb2564/northstream-epg` with `npm install` run under
Node 20 (the Phase 2 test checkout was
`/home/xdhb2564/northstream-epg-test/epg` — a test directory, not
the production path), plus a channels config listing the channels
to grab. VERIFY the grab argv against the Phase 2 test logs in
`/home/xdhb2564/northstream-epg-test/` before the first run.

Optional cron line (only after the prerequisites above exist):

```text
0 6 * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-epg-grabber.php >> /home/xdhb2564/northstream-logs/import-epg-grabber.log 2>&1
```

The wrapper refuses Node 18 (ERR_REQUIRE_ESM — no output), fails
loudly if the repo or the channels file is absent (the grabber
itself logs "found 0 channel(s)" and exits 0 on a missing channels
file), and fails the run when the produced guide has 0 programmes.
An unchanged output is a WARNING, not a failure — the Phase 2 test
proved repeat grabs are byte-identical. A failed grab never touches
stored data. Feeding a validated `guide.xml` into the DB is a
separate step: `php import-epg.php --source=iptv-org-grabber
--guide-file=<output>`.

## Phase 5.6 — Verification queries (run in phpMyAdmin AFTER the first import)

Copy-paste; every count that must be 0 is marked. Run these before
telling anyone the guide is live.

```sql
-- 1. Programmes stored per EPG source (sanity vs 5.4 expectations)
SELECT es.name, COUNT(p.id) AS programmes,
       COUNT(DISTINCT p.channel_id) AS channels_with_guide
FROM epg_sources es LEFT JOIN programmes p ON p.epg_source_id = es.id
GROUP BY es.id, es.name ORDER BY es.name;

-- 2. Mappings per source (exact tvg-id matches only)
SELECT es.name, COUNT(*) AS mappings
FROM epg_mappings m JOIN epg_sources es ON es.id = m.epg_source_id
GROUP BY es.id, es.name ORDER BY es.name;

-- 3. Coverage per source: approved channels (this source) vs mapped.
--    (The grabber row maps to the 'iptv-org' source: its streams live
--    there, not under a source named 'iptv-org-grabber'.)
SELECT es.name,
       (SELECT COUNT(DISTINCT s.channel_id) FROM streams s
         JOIN sources src ON src.id = s.source_id
         AND src.name = CASE WHEN es.name = 'iptv-org-grabber' THEN 'iptv-org' ELSE es.name END
         WHERE s.approval_status = 'approved' AND s.status = 'active') AS approved_channels,
       (SELECT COUNT(*) FROM epg_mappings m WHERE m.epg_source_id = es.id) AS mapped_channels
FROM epg_sources es ORDER BY es.name;

-- 4. Programmes pointing at a channel with no approved+active stream
--    (must be 0 — mappings are built from approved channels only, and
--    stale mappings are removed with their programmes on each run)
SELECT COUNT(*) AS programmes_for_unserved_channels
FROM programmes p
WHERE NOT EXISTS (
  SELECT 1 FROM streams s WHERE s.channel_id = p.channel_id
  AND s.approval_status = 'approved' AND s.status = 'active'
);

-- 5. §3.5 re-check — streams servable without approval. The EPG import
--    must not change this number: it writes no approval state.
--    (Must be 0 until a human approves streams with a documented basis;
--    after the free-catalogue approval it must equal the approved count
--    and nothing more — compare with the pre-Phase-5 value.)
SELECT COUNT(*) AS servable_without_approval FROM streams
WHERE approval_status = 'approved' AND status = 'active';

-- 6. No programme row has an impossible window (must be 0)
SELECT COUNT(*) AS bad_windows FROM programmes WHERE end_at <= start_at;

-- 7. No programme row references a guide channel id that is not its
--    channel's mapping (must be 0)
SELECT COUNT(*) AS orphan_programmes
FROM programmes p
WHERE NOT EXISTS (
  SELECT 1 FROM epg_mappings m WHERE m.channel_id = p.channel_id
  AND m.epg_source_id = p.epg_source_id AND m.epg_channel_id = p.epg_channel_id
);
```

Also check the API honestly serves the guide:
`GET /api/v1/guide?token=<api_token>` → 200 with `channels` (empty
array before the first import, populated after); with no token → 401.
`GET /api/v1/guide.xml?token=<api_token>` → the gzipped subset guide
before the first import → 404 JSON `{"error": "Guide export not
generated yet"}`. `GET /api/v1/guide?from=9999999999&to=1000000000`
→ 400 (to must be after from). `GET /api/v1/channels` gains a
`logo` key per channel (first in_use logo URL, or null) — additive
only; old app versions ignore unknown keys.

## Phase 5.7 — Syntax check on the host (extends step g)

This VM has no PHP binary, so syntax was NOT verified here. On the
host, run `php -l` on every deployed PHP file (step g command now
covers `northstream-jobs/import-epg.php`,
`northstream-jobs/import-epg-grabber.php`, `northstream-src/EpgParser.php`,
`northstream-src/Api.php`, `northstream-admin/epg.php`) before the
first import run. The parse/mapping logic was validated here by
simulating it in Python against the real downloaded feeds — see
PHASE-5-PROGRESS.md — but that is not a substitute for `php -l` and
a live run.
