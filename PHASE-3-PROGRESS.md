# NorthStream — Phase 3 Progress Ledger (M3: Catalogue live)

Evidence ledger for Phase 3 (plan §17). A milestone counts only when its
named evidence exists. Backend built and verified in-repo 2026-11-29;
deployment + first import + app half still owed (see below).

## Scope (plan §17 Phase 3)

- **Backend:** iptv-org API importer (cron, chunked); imported streams
  default unapproved/disabled and require a documented basis in
  `stream_approvals` before the API serves them (§6); source management
  (add/disable/enable, status, attribution, approval workflow in
  `source_approvals`); manual channel add/edit; duplicate detection queue;
  merge/exclude/prioritise in the admin. FAST sources stay out until
  individually approved (§6.3).
- **App:** channel rows by category/source; favorites (add/remove,
  favorites row); channel management (hide, reorder, local display
  rename); source enable/disable in settings.
- **Exit test (M3):** import completes across cron runs; CA/US counts are
  real; duplicates are flagged, not silently merged; blocklisted and NSFW
  channels are absent; the app shows the catalogue with working favorites
  and hiding.

## Backend — BUILT, verified in-repo (2026-11-29)

Worker report + coordinator independent verification (read the code;
no PHP binary exists on this VM, so `php -l` is owed on the host at
deploy time — DEPLOY.md step g covers it).

### Files created

- `backend/jobs/import-iptv-org.php` (894 lines) — iptv-org importer (CLI).
- `backend/jobs/detect-duplicates.php` (78 lines) — standalone duplicate
  runner (CLI).
- `backend/src/DuplicateDetector.php` (141 lines) — SQL-driven duplicate
  detection.
- `backend/admin/sources.php` — source management + approval workflow.
- `backend/admin/channels.php` — manual channel add/edit.
- `backend/admin/duplicates.php` — duplicate queue (merge / exclude /
  prioritise).
- `backend/migrations/003-phase3.sql` — idempotent Phase 3 migration.

### Files changed

- `backend/src/Api.php` — `GET /api/v1/sources` + `source_id` /
  `source_name` on channel streams.
- `backend/public/index.php` — 3 new admin routes
  (`/admin/sources`, `/admin/channels`, `/admin/duplicates`).
- `backend/src/bootstrap.php` — loads `DuplicateDetector`.
- `backend/src/AdminView.php` — nav links + select/textarea styling.
- `backend/DEPLOY.md` — full Phase 3 section (migration, copy map, cron
  lines, verification queries). `backend/README.md` — layout/API updated.

### Importer design (verified in code)

- **Fetch URLs — confirmed live 2026-11-29, all HTTP 200, no key:**
  `https://iptv-org.github.io/api/{channels,feeds,streams,logos,blocklist}.json`
  (8.0 / 8.1 / 4.1 / 5.8 MB / 80 KB; 31,976 / 45,570 / 19,426 / 35,811 /
  776 rows). **feeds.json is also fetched** (not in the task's 4-file
  list) because it is the only source of language data — `channels.json`
  has no language field — and because the `feeds` table must be
  populated. A failed fetch or suspiciously small file (minimum-bytes
  map in the script) fails the run without touching stored data.
- **Filter:** country CA/US, `is_nsfw` false, not in `blocklist.json`,
  not closed upstream, and ≥1 feed with language `eng`. Measured on
  2026-11-29 data: 5,898 CA/US channels (CA 652 / US 5,246) →
  ~4,700 eligible channels, ~2,709 streams, ~5,700 logos. Streams with
  null/unknown channel are skipped; only `in_use` logos are stored;
  `channels.languages` is the union of the channel's feed languages.
  Joins are on iptv-org ID via the DB channel map, feeds resolved via
  the `feeds` table.
- **Chunking + checkpoint:** stages fetch → channels → feeds → streams
  → logos → enforce → duplicates → done; 500 records/chunk, each chunk
  its own transaction, checkpoint saved to the `jobs` table
  (`job_name='import-iptv-org'`, JSON payload: stage, offset, counts,
  cache dir) immediately after each chunk. Default max 20 chunks per
  invocation, then exit 0; next cron run resumes from the checkpoint,
  never from zero. Single-instance flock; a run finished <24h ago is
  skipped unless `--force`; `--fresh` discards the checkpoint.
  Upstream files are downloaded once per run into
  `/home/xdhb2564/northstream-cache/iptv-org/`.

### Approval boundary + blocklist/NSFW (verified in code)

- Stream INSERTs omit `status`/`approval_status` entirely, so schema
  defaults apply (`unapproved` + `disabled`). The importer never writes
  `stream_approvals` and never sets a stream approved/active. The
  channel upsert deliberately never updates `status`, so an
  admin-excluded/merged channel is never silently reactivated;
  closed-upstream channels are set `excluded` instead.
- Blocklist: every run stores `blocklist.json` in the new `blocklist`
  table, never inserts blocklisted IDs, and an `enforce` stage excludes
  any stored channel that became blocklisted or NSFW (nothing deleted).
- Verification queries are copy-paste ready in DEPLOY.md §3.5 (all must
  return 0): NSFW channels stored; blocklisted channels stored (JOIN vs
  `blocklist`); blocklisted still active; servable-without-approval
  streams; plus import totals.

### Admin pages + routes

All require `Auth::requireLogin()` + `Csrf::field()/validate()`,
prepared statements, `AdminView` escaping, and log to `logs`.

- **Sources:** list/add/enable-disable/edit-attribution; approve/reject
  requires a basis, writes `source_approvals` (decision + basis +
  decided_by + decided_at) in a transaction with
  `sources.approval_status`. Page states approving a source does not
  approve its streams; FAST stays out until individually approved.
- **Channels:** add/edit name, network, country, categories, languages,
  website, status; search + status filter + 100/page pagination;
  iptv-org ID uniqueness checked; streams explicitly not editable here.
- **Duplicates:** pending queue (max 200) + recently resolved. Merge
  re-points the loser's streams to the survivor and marks loser
  `merged`; Exclude marks loser `excluded`; Prioritise records
  `preferred_channel_id` with status `prioritised` and changes no
  channel status. Nothing is deleted; feeds/logos of a merged channel
  stay attached to its kept row.

### Duplicate detection

`DuplicateDetector::detect()` (SQL-driven, no PHP pairwise scan):
same-url (shared stream URL across channels), same-id (shared
`iptv_org_id`, kept as a safety check despite the UNIQUE key), name
(normalised `LOWER(REGEXP_REPLACE(name,'[^a-z0-9]',''))` + same
country, active channels only, ≥3 chars). Pairs already in `duplicates`
(either order, same type) are never re-inserted. Called at the end of
every successful import and by the standalone daily cron script.

### API changes (exact contract, verified in code)

- `GET /api/v1/sources` — same token auth + rate limiting as other
  endpoints; returns
  `{"sources":[{"id":int,"name":string,"type":string,"attribution":string|null}]}`
  for enabled AND approved sources only, ordered by name.
- `GET /api/v1/channels` — each stream entry now also carries
  `source_id` (int or null) and `source_name` (string or null) via
  `LEFT JOIN sources`; every other part of the response shape is
  unchanged, including the approved+active-only filter.

### Migration

`backend/migrations/003-phase3.sql` (idempotent, phpMyAdmin import
after `schema.sql`): `CREATE TABLE IF NOT EXISTS blocklist`
(channel_id PK, reason, ref, imported_at) and `duplicates` gains
`preferred_channel_id`, `resolution_note`, `resolved_by`, `resolved_at`
plus `'prioritised'` in the status enum. No other schema change — the 17
Phase 2 tables already cover everything else. Documented in DEPLOY.md
§3.1.

### Cron lines (for cPanel — NOT created; deployment is a separate step)

```text
* * * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-iptv-org.php >> /home/xdhb2564/northstream-logs/import-iptv-org.log 2>&1
0 3 * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/detect-duplicates.php >> /home/xdhb2564/northstream-logs/detect-duplicates.log 2>&1
```

Host paths: jobs → `/home/xdhb2564/northstream-jobs/`,
`DuplicateDetector.php` → `/home/xdhb2564/northstream-src/`, new admin
pages → `/home/xdhb2564/northstream-admin/`, cache dir
`/home/xdhb2564/northstream-cache/iptv-org/`, logs dir
`/home/xdhb2564/northstream-logs/` (create first or drop the redirect).

### php -l

No PHP binary exists on this VM (confirmed), so `php -l` could not run
here — as DEPLOY.md already anticipated. Mitigation by the worker:
re-checked every touched file with a PHP-aware tokenizer (strings /
comments stripped, only `<?php…?>` segments counted) — all files
balance on `{}`, `()`, `[]` and end in code state. The host `php -l`
step in DEPLOY.md step (g) now covers `northstream-jobs/*.php` too and
must run before the first import. One real bug caught by review and
fixed: the channels list bound LIMIT/OFFSET as PDO parameters, which
native prepares reject — those ints are now embedded after casting.

### Still needs the host (deploy step, not done here)

1. `php -l` on every deployed file (DEPLOY.md step g).
2. Import migration 003 via phpMyAdmin, then copy files per DEPLOY.md
   §3.2, create cache/logs dirs, add the two cron lines.
3. First import run (many 1-minute runs to complete) + watch the
   log/dashboard; then run the §3.5 verification queries — counts must
   be 0 — before calling the catalogue live.
4. Per-stream approval UI is not part of this task, so after import the
   API will still honestly return `{"channels":[]}` /
   `{"sources":[]}` until streams are approved with a documented basis
   — that is the intended state, not a failure.

## App — BUILT (v0.2.0, 2026-11-29)

Built fresh from the current repo state (the previous attempt's work
never landed — no `app/` files had changed). Version bumped to
versionCode 4 / versionName 0.2.0.

### Files changed

- `app/app/src/main/java/ca/goattees/northstream/data/Models.kt` —
  real API model: `Channel.id` is an Int, `streams` is a
  `List<StreamInfo>` (id/title/url/quality/referrer/user_agent/
  source_id/source_name); new `SourceInfo` model for
  `GET /api/v1/sources`.
- `app/app/src/main/java/ca/goattees/northstream/data/ApiClient.kt` —
  `fetchSources()` + `parseSources()`; per-element tolerant parsing
  (one malformed entry is skipped, not the whole catalogue; all-failed
  is still a parse error, not an empty list).
- `app/app/src/main/java/ca/goattees/northstream/data/ChannelCache.kt`
  — DB v2: `channels.id` INTEGER, full channel JSON blob (streams
  included) so cached channels can still play; new `channel_prefs`
  table (favorite / hidden / display_name / sort_order); v1 cache is
  dropped on upgrade (it held the unusable Phase 2 model) and rebuilt
  from the API; diagnostics preserved.
- `app/app/src/main/java/ca/goattees/northstream/data/SettingsStore.kt`
  — disabled-source ids (DataStore, comma-separated).
- `app/app/src/main/java/ca/goattees/northstream/playback/PlaybackEngine.kt`
  — `play(url, referrer, userAgent)`; per-stream `Referer` /
  `User-Agent` headers via a fresh OkHttp data source factory per
  MediaSource (no header leaks between streams); headers survive
  buffer-profile rebuilds, recovery-ladder steps and stop/restore
  (saved in playback prefs with the URL).
- `app/app/src/main/java/ca/goattees/northstream/ui/HomeScreen.kt` —
  Favorites row first, then one row per category (channels in user
  order), cards show display name + country + source.
- `app/app/src/main/java/ca/goattees/northstream/ui/ManageChannelsScreen.kt`
  (new) — whole catalogue in user order, hidden channels marked:
  favorite toggle, hide/unhide, local rename (inline text field,
  on-screen keyboard), move up/down.
- `app/app/src/main/java/ca/goattees/northstream/ui/SettingsScreen.kt`
  — Sources section (enabled/approved sources from the backend, each
  switchable on/off).
- `app/app/src/main/java/ca/goattees/northstream/MainActivity.kt` —
  sources fetch; prefs state; derived visible/favorite/category lists;
  source filter (a channel shows if it has a stream from an enabled
  source, or from no source at all); header-aware play + restore;
  MANAGE screen wiring.
- `app/app/build.gradle.kts` — versionCode 4, versionName 0.2.0.

### Build + verification (independent)

- `BUILD SUCCESSFUL in 1m 56s` (offline closure, Gradle 8.9, JDK 17).
  First build failed on a compile error the worker introduced
  (HomeScreen referenced `backendStatus`/`isCachedData`/`cacheAgeText`
  without declaring them as parameters) — fixed, rebuilt clean.
- APK: `app/app/build/outputs/apk/release/app-release.apk`,
  **8,637,994 bytes, SHA-256
  7646ff5b604cecbebdd5a91d316f7abce2b77ec6d34e0796824f1e78350ff46d**.
- apksigner VERIFIES (known benign META-INF warnings only); signer
  cert SHA-256 `1e955a14…` matches the release key exactly.
- aapt: `ca.goattees.northstream`, versionCode 4, versionName 0.2.0,
  sdkVersion 21, targetSdkVersion 34, INTERNET permission.
- zipalign -c 4: exit 0. HLS in dex: 98 refs (classes3.dex, same as
  v0.1.2). API token in dex: count 2 (same as v0.1.2).
  CATEGORY_HOME count: 0.
- Empty catalogue is handled honestly everywhere (Home shows "No
  channels yet", sources show "No sources approved yet"); the API
  currently serves none, so v0.2.0 will show the empty state until
  streams are approved — that is the intended state, not a failure.

## M3 exit-test status

- Import completes across cron runs: **NOT PROVEN** — importer built
  and code-verified; first run still needs the host deploy + cron.
- CA/US counts real: **NOT PROVEN** — no import has run; counts are
  measured on 2026-11-29 upstream data only (~4,700 eligible channels).
- Duplicates flagged, not silently merged: **CODE-PROVEN ONLY** —
  detection + admin actions built and code-verified; no real duplicates
  processed yet.
- Blocklist/NSFW absent: **CODE-PROVEN ONLY** — exclusion enforced in
  the importer + enforce stage; the §3.5 verification queries still
  need to run on the host after the first import.
- App shows the catalogue with working favorites and hiding:
  **BUILT, NOT YET TESTED ON THE TV** — v0.2.0 APK built and verified
  (see App section above); favorites/hide/reorder/rename/sources all
  implemented. Real-TV test still owed after deploy + host + install.

M3 does NOT count yet. What remains: host deploy + first import +
verification queries (backend), and the v0.2.0 install + on-TV test
(app). The app half itself is built and pushed.

## Deploy defects found 2026-11-29 — FIXED in repo (redeploy owed)

The Phase 3 deploy browser task landed steps 1–4 and 6, but step 5
(first import) and step 7 (API check) failed. Both defects are fixed
in the repo (this commit); what remains is re-copying the two
corrected files to the host, `php -l`, and re-running the checks.

1. **Importer died on a duplicate blocklist entry (Defect A).**
   Upstream `blocklist.json` repeats `AstroPremierLeague.my`. The
   blocklist store used a plain `INSERT` against the `blocklist`
   PRIMARY KEY, so the first import failed deterministically with
   1062 at the fetch stage; the every-minute cron retried and failed
   identically, and the `jobs` checkpoint stuck at stage `fetch`,
   offset 0, state `failed`. Fix
   (`backend/jobs/import-iptv-org.php`): dedupe entries in PHP
   (first occurrence wins) AND `INSERT ... ON DUPLICATE KEY UPDATE`
   as a backstop. The other INSERTs were audited: channels/feeds
   already use `ON DUPLICATE KEY UPDATE`; streams/logos use
   find-then-insert/update and their tables have no unique key on
   the looked-up columns; jobs has no unique key on `job_name`;
   sources is SELECT-guarded under the single-instance lock — none
   can raise a 1062. **Resume needs no manual DB edit:** the next
   cron run picks up the failed checkpoint and re-runs fetch with
   the fixed store. (`--fresh` is the safe manual reset if a
   checkpoint ever needs clearing; never hand-edit the `jobs` row.)
2. **API 500 — `index.php` used repo-layout paths (Defect B).**
   The Phase 3 re-copy overwrote the Phase 2 host patch, so the
   docroot `index.php` required `../src/bootstrap.php`, which does
   not exist on the host (host layout is `northstream-src/` /
   `northstream-admin/`). Fix (`backend/public/index.php`):
   bootstrap and admin paths are now resolved
   layout-agnostically — repo layout first, then host layout, the
   same pattern the job scripts already used. All other backend
   files were grepped for `../src`, `../admin` and absolute
   host-path assumptions: `src/Config.php` already tries the host
   config then a local one; `src/bootstrap.php` requires siblings
   via `__DIR__`; admin pages carry no path assumptions. Re-copying
   `index.php` is safe from now on; no host patching.

**Redeploy file list:** `backend/public/index.php` →
`/home/xdhb2564/northstream.goat-tees.ca/index.php`;
`backend/jobs/import-iptv-org.php` →
`/home/xdhb2564/northstream-jobs/import-iptv-org.php`. Then
`php -l` both, API smoke check (step 7), watch the import resume
from the stuck checkpoint, and run the §3.5 verification queries
after the first import completes.
