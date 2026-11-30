# NorthStream — Phase 5 Progress (EPG import + guide API)

**Date:** 2026-11-30
**Status:** BUILT, NOT DEPLOYED. All files below are written in the repo,
uncommitted, for coordinator review. Nothing was uploaded to the host,
no cron line was created, no SQL was run against the live DB, and no
approval state was touched. Migration 004, `approve-cbc-news-explore.sql`
and all stream/channel approval state were left alone.

## What was built

| File | What it is |
|---|---|
| `backend/migrations/005-phase5-epg.sql` | Idempotent. Creates `programmes` (unique key `(channel_id, epg_source_id, start_at)`, indexes on `(channel_id, start_at)` and `(start_at, end_at)`, FKs to `channels`/`epg_sources` with `ON DELETE CASCADE`) and seeds the 4 FAST `epg_sources` rows via `INSERT ... SELECT WHERE NOT EXISTS` (no unique key on `name`). The grabber source row is deliberately NOT seeded — the wrapper creates it. |
| `backend/src/EpgParser.php` | Shared streaming XMLTV parser (XMLReader only, never DOM, never a full-file array). Accepts `.xml` or `.xml.gz` (streamed via `compress.zlib://`), yields channels then programmes in batches via callback, parses XMLTV datetimes to UTC, skips + counts malformed programme elements, supports resume-skip and early stop (chunk budget). Also `countOnly()` and streaming `gunzip()`. |
| `backend/jobs/import-epg.php` | CLI job for the four FAST feeds. Clones the pluto-job conventions (flock, per-source `jobs` checkpoint, `--fresh/--force/--dry-run/--max-chunks/--report/--help`, plus `--source` and `--guide-file`). Per source: fetch → map → programmes → prune → export. |
| `backend/jobs/import-epg-grabber.php` | Wrapper for the iptv-org Node grabber, SECOND path only. Node 20 gate (refuses 18), fails loudly if the repo/channels file is absent, checks the output is non-zero via `EpgParser`, records the run. Does NOT import into the DB and is NOT scheduled by default. |
| `backend/src/Api.php` | `GET /api/v1/guide` (frozen contract, implemented exactly) and `GET /api/v1/guide.xml` (streams the combined `guide.xml.gz`, 404 JSON when not generated). `GET /api/v1/channels` gains additive `logo` (first `in_use` logo URL or null). Same token auth + rate limiting as existing endpoints. |
| `backend/admin/epg.php` | Admin page: epg_sources status (last fetch, status, stored programme count), per-source missing-guide lists, manual mapping form (insert-or-update `epg_mappings`, CSRF-protected), recent mappings. |
| `backend/public/index.php` | Route `/admin/epg` added (layout-agnostic, same pattern as the other admin routes). |
| `backend/src/AdminView.php` | Nav link "EPG" next to Sources/Channels/Duplicates/Settings. |
| `backend/src/bootstrap.php` | Requires `EpgParser.php` (jobs + grabber wrapper load it through the bootstrap). |
| `backend/DEPLOY.md` | Phase 5 section appended: migration, file-copy map, cache dir, ONE daily cron line (06:00), optional grabber line, verification queries (coverage, programme counts, §3.5 re-check), `php -l` note. |
| `PHASE-5-PROGRESS.md` | This ledger. |

`NORTHSTREAM-PHASE-1-ARCHITECTURE-AND-PLAN.md` was NOT edited (owner-approved uncommitted changes in it).

## Verified feed numbers (probed 2026-11-30, Python simulation against the real downloaded guides in `/tmp/epg-probe/`)

| Feed | Guide channels | Programmes | Gz bytes | Window covered |
|---|---|---|---|---|
| Pluto TV Canada | 250 | 6,400 | 547,641 | ~1.06 days |
| Plex Canada | 465 | 23,978 | 1,221,384 | ~2.54 days |
| Samsung TV Plus Canada | 293 | 2,536 | 241,134 | ~0.59 days (~14 h — shortest) |
| Xumo Play | 438 | 22,450 | 1,667,678 | ~2.43 days |
| **Total** | **1,446** | **55,364** | | |

- **Exact-match mapping verified:** guide `<channel id>` == playlist `tvg-id` for every playlist entry — Pluto 249/249, Plex 465/465, Samsung 293/293, Xumo 438/438. Playlist ids with no guide entry: 0 for all four. One Pluto guide channel (`6712256349c4060008e9e0f0`) has no playlist entry — harmless, it simply never maps.
- **Programme data quality (all four feeds):** 0 malformed (stop ≤ start), 0 bad/missing datetimes, 0 missing titles, 0 programmes referencing a guide channel that does not exist, 0 duplicate (channel, start) pairs. All 55,364 `start`/`stop` values end in ` +0000` (UTC).
- **Field coverage:** `title` everywhere; `desc` on 6,400/6,400 Pluto, 23,765/23,978 Plex, 2,536/2,536 Samsung, 22,282/22,450 Xumo; `icon` on Pluto (6,400) and Samsung (2,536) only, none on Plex/Xumo; `category` on Pluto only (top: Series 6,216, Comedy 1,354); `sub-title` on Pluto/Samsung/Xumo, never on Plex. Max title length 118 chars (fits `VARCHAR(512)`), max description 1,877 chars (fits `TEXT`).
- **Guide API window check** (window now−2h → now+24h at 2026-11-30 15:46 CST): 34,470 programmes overlap the default window across 1,384 channels — **over the 10,000 cap, so an unfiltered default `GET /api/v1/guide` call returns `truncated=true`**. That is the frozen contract working as specified; the app should request per-channel (`channel_ids`) for the grid. Flagged for the app build, not changed here.
- **Sub-title / episode-num:** parsed by `EpgParser` and yielded, but NOT stored — the frozen Phase 5 schema and guide contract have no field for them. A later phase can persist them without re-parsing.

## Mapping basis (exact match only)

All four FAST importers store one feed per channel with `feed_id` = playlist channel-id / `tvg-id`, `is_main=1`. The mapping is therefore `feeds.feed_id == guide <channel id>`, verbatim string equality, confidence 1.0. No fuzzy matching anywhere — not in the importer, not in the admin form (which requires the exact `tvg-id`).

**Coverable set (deliberate, documented choice):** per source, the channels that can be mapped are those with ≥1 approved+active stream *from that source*. This keeps every reported number coherent (mapped ≤ approved, mapped + unmapped = approved) in the job report, `--report`, and the admin page, all of which use the same definition. A channel whose Pluto feed exists but whose only approved stream is from Plex therefore does not get Pluto guide data — the mapping is per (channel, epg_source), and the source is the unit of coverage.

## Deliberate deviations / judgement calls (for coordinator review)

1. **`--max-chunks` defaults to 0 (unlimited), not 20.** The pluto job defaults to 20 chunks because its imports are huge. The four EPG feeds total ~55k small upserts and a single CLI run (no web time limit) finishes them; the daily 06:00 cron is a single line, so a 20-chunk default would leave each source half-imported every day. Chunking + resume is fully retained (`--max-chunks=N` bounds a run; a bounded run resumes from the `jobs` checkpoint).
2. **Grabber "output changed" check is a WARNING, not a failure.** The task and §10 say to check the output changed AND the programme count is non-zero. But the Phase 2 test proved a repeat grab is byte-identical — so "changed" as a pass condition would fail a legitimately identical guide every day. The wrapper fails on the real failure mode (0 programmes / missing output / non-zero exit) and warns on unchanged output, with the reasoning in the file.
3. **Guide API has no approval filter.** The frozen contract says "all channels with guide data in the window". Programmes only ever enter the table for channels that were approved at import time, and the map stage removes stale mappings + their programmes when a channel stops being served by a source. No extra filter was added to the API.
4. **Grabber argv is the upstream documented form, not re-proven here.** No exact grab command survives in the repo — the Phase 2 evidence is the host test logs in `/home/xdhb2564/northstream-epg-test/`. The wrapper defaults to `npm run grab -- --config=… --channels=… --output=…` with a `--grab-args` override, and the file + DEPLOY.md both say to verify it against those logs before the first run.
5. **Samsung's guide window is short (~14 h).** Its 2,536 programmes cover less than a day, so "now/next" works but "tomorrow" will be thin for Samsung channels. Reported, not worked around.

## What is NOT verified (host steps at deploy)

- **No `php -l`.** This VM has no PHP binary (`which php` returns nothing). Syntax of all six PHP files must be checked on the host before the first run (DEPLOY.md §5.7 lists the exact command).
- **No live DB run.** No migration applied, no import run, no API call against the live DB. The numbers above come from simulating the parse/mapping/window logic in Python against the real downloaded feeds — that validates the logic and the data, not the PHP code paths or the live data (approved-channel counts at run time will differ from the probe if approvals changed).
- **No grabber run.** The wrapper was not executed (no deploy allowed, no Node here). Its Node-20 gate, repo checks and output validation are code-reviewed only.
- **No on-TV check.** The app side (Phase 6) is being built in parallel against the frozen guide contract in `Api.php`.

## Coordinator review fixes (2026-11-30, pre-commit)

Two issues found in coordinator review and fixed before commit:

1. **App guide fetch now batches by channel (250 per call).** The frozen 10,000-programme cap is real for the app's own window: measured against the live guides, the 7-hour grid window (now−1h → now+6h) holds **11,585 programmes** across all guide channels — over the cap, so one unfiltered call would return `truncated=true` and drop late-alphabet channels. `MainActivity.refreshGuide()` now fetches in 250-channel batches and replaces the EPG cache once, only after every batch succeeds; a failed batch falls back to the cached guide. (The 26-hour default-window figure, 34,470 programmes, is the same effect at the API default.)
2. **Guide API timestamps are now timezone-proof.** `Api::guide()` used bare `strtotime()` on the stored UTC DATETIMEs, which parses in the host PHP default timezone (WHC server time is not UTC) and would have shifted every programme by hours. It now uses `Api::utcTimestamp()`, which appends `' UTC'` before parsing.

## Deploy checklist

1. `php -l` every deployed PHP file on the host (DEPLOY.md §5.7).
2. phpMyAdmin: import `backend/migrations/005-phase5-epg.sql`; verify `programmes` exists and `epg_sources` has 4 rows.
3. Copy files per DEPLOY.md §5.2; `mkdir -p /home/xdhb2564/northstream-cache/epg /home/xdhb2564/northstream-logs`.
4. Dry run: `php /home/xdhb2564/northstream-jobs/import-epg.php --dry-run` — expect the probe counts above (guide channels/programmes) and would-map counts matching the approved catalogue.
5. First real run (manual, watch the log): `php .../import-epg.php --fresh`; then `php .../import-epg.php --report`.
6. Run the §5.6 verification queries (coverage per source, programme counts, §3.5 re-check — the servable-without-approval count must be unchanged by the EPG import).
7. API smoke tests: `/api/v1/guide` (401 without token; 200 with token), `/api/v1/guide.xml` (404 before first import, gzipped guide after), `from`/`to` 400 case, `logo` key present in `/api/v1/channels`.
8. Add the ONE cron line (daily 06:00, DEPLOY.md §5.3). Do NOT add the grabber cron line yet (§5.5 prerequisites).
9. Admin: open `/admin/epg`, confirm sources/status/missing-guide lists render and the manual mapping form saves.
