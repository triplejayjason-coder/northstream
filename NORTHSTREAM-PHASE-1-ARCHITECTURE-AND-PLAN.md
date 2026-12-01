# PROJECT NORTHSTREAM — Phase 1: Finalized Architecture and Implementation Plan

**Date:** 2026-11-28 (finalized)
**Status:** FINALIZED — incorporating the owner's 10 project decisions (2026-11-28) and the 7 Phase 2 refinements (2026-11-28). **Awaiting approval of the updated Phase 2 plan. No coding or installation until approved.**
**Research base:** `~/workspace/research_notes/northstream-phase-1-research-20261128-1328/report.md` (deep research, 2026-11-28, with source URLs throughout). Hosting capabilities verified live in cPanel 2026-11-28 (§3).
**Supersedes:** the draft Phase 1 plan of 2026-11-28 (M3U-for-TiviMate direction, MIT/Unlicense recommendation, unverified hosting). The draft's research findings stand; the product direction, licensing and hosting sections are replaced by this document.

## Decisions incorporated (owner, 2026-11-28)

1. **Subdomain:** `northstream.goat-tees.ca`. Isolated from the GOAT-TEES website — own database, configuration, files and security boundaries.
2. **Licensing:** NorthStream's original application and project code is **proprietary to the project owner**. All third-party libraries and dependencies retain their appropriate licence compliance. *(Reversed by the owner 2026-11-30 — open source direction; MIT licence chosen 2026-12-01 and the repo made public. See §7.)*
3. **Content sources:** Only sources with a defensible authorization or licensing basis may be included in production playback. No scraping, no circumventing access controls, no DRM bypass, no redistribution of unauthorized streams. FAST sources must be individually evaluated and approved.
4. **EPG:** Evaluate the actual iptv-org Node-based EPG grabber in the verified cPanel Node environment. Build a feasibility test before making it a production dependency. Preserve a modular fallback EPG architecture.
5. **Product direction:** NorthStream is a **standalone Android TV application**, not primarily an M3U project for TiviMate. **TiviMate Premium is the feature benchmark.**
6. **Feature target:** Full feature parity roadmap — EPG, favorites, multiple sources, channel management, search, MultiView, catch-up where supported, recording where technically supported, parental controls, player settings, VOD, series, backup/restore and personalization.
7. **In-app updating:** Mandatory. The application must refresh content independently and check, download, validate and initiate installation of application updates through its own update screen.
8. **Backend:** PHP 8.3, MySQL/MariaDB, verified shared-hosting capabilities. Node.js through the verified cPanel environment. Cron-based processing chunked and resumable.
9. **No FFmpeg dependency:** Do not assume FFmpeg, transcoding or FFmpeg-based stream validation is available.
10. **Development approach:** Build the Android TV application and backend as one coordinated project. Establish a functional playback foundation and test on Fire TV before feature expansion.

## 1. Product direction

**NorthStream is a standalone Android TV application with its own PHP/MySQL backend.** The app is the product; the backend is its content and update service.

- **Primary client:** the NorthStream Android TV app, installed on Fire TV (sideloaded APK, same distribution path proven by GOAT Launcher v2: hosted APK + Downloader code). Target: Fire OS 14 (Android 14, API 34) first, standard Android TV second.
- **Benchmark, not target:** TiviMate Premium defines the feature bar (§8). NorthStream does not depend on TiviMate, does not include it, and does not modify it.
- **M3U/XMLTV is a secondary export**, retained for compatibility and as a fallback output. It is no longer the product's purpose. The app consumes the backend API and its own cached data; it does not need a playlist file to function.
- **Content model:** live TV catalogue + VOD catalogue, both curated from sources with a defensible authorization or licensing basis (§6). No commercial IPTV subscription, no relay, no transcoding.
- **Update model:** the app refreshes its content (channels, EPG, VOD) from the backend independently of app updates, and updates itself through its own update screen (§9).

## 2. Verdict

**The data layer fits shared PHP hosting. The app must be built, not bought or forked.**

- **Foundation data: iptv-org.** Public-domain (Unlicense code, CC0 badge for data), static JSON/M3U/CSV on GitHub Pages, no key, no server. A PHP cron job fetches it, filters to CA/US + English, stores it in MySQL, and serves it to the app via API. That is the only fully shared-hosting-compatible foundation found.
- **No ready-made app fits.** xTeVe / Threadfin / m3u-editor / Dispatcharr are server proxies/managers, not TV apps, and none runs on shared hosting. There is no maintained open-source Android TV player with this feature set to fork. The app is a new build — in the same stack already proven on the owner's Fire TV by GOAT Launcher v2 (Kotlin, Jetpack Compose for TV, targetSdk 34, Fire OS 14).
- **EPG is the hardest gap, and the path changed.** The old prebuilt iptv-org guide URLs are reported dead since 2023. The new primary path is a feasibility test of the actual iptv-org Node grabber in the verified cPanel Node environment (§10). Third-party XMLTV files remain the modular fallback.
- **VOD gets a real UI because there is an app.** M3U VOD is flat by design (no posters, no seasons). In the NorthStream app, VOD and series get proper sections with posters and episode structure, served from the backend catalogue.
- **Health checking without ffmpeg is feasible and PHP-native** (HTTP status, Content-Type, `#EXTM3U` parse, variant/segment Range requests) — but it proves reachability, not playability. A stream can pass every HTTP check and still show black. That limit is stated in the product, not hidden.
- **MIT-licensed code, compliant dependencies.** NorthStream's own code is under the MIT licence (see `LICENSE`). Third-party code and data keep their licences (§7). Nothing AGPL, GPL or CC BY-NC-SA is embedded in the app or backend without a deliberate, recorded decision.

## 3. Hosting — verified 2026-11-28 (cPanel read-only inspection)

Checked live in cPanel on the WHC Web Hosting Pro account (srv49.swhc.ca). Nothing was changed or installed.

| Item | Verified value | What it means |
|---|---|---|
| PHP version | 8.3.37 (CLI); account default 8.3 | Meets the 8.1+ target; backend is PHP 8.3 |
| `memory_limit` | 512M | Comfortable for chunked JSON/XML parsing |
| `max_execution_time` | 90s (web); 0 = unlimited (CLI/cron) | Cron jobs run under CLI PHP with no time limit — chunking is still prudent (CloudLinux CPU limits, fair-use rule), but a single run can do far more than the 30s worst case |
| `allow_url_fopen` | On; `file_uploads` on; `display_errors` off, `log_errors` on | Upstream fetching works |
| `post_max_size` / `upload_max_filesize` | 128M / 32M | Fine for admin uploads |
| Node.js | YES — cPanel "Setup Node.js App" (CloudLinux selector); versions 6.17.1–24.22.3, 18.20.8 recommended; no apps exist yet | The iptv-org/epg Node grabber can be tested via the selector. Note: `node` is NOT on the plain shell PATH; it is provided through the selector/app environment |
| Python | 3.6.8 (old) | Available but dated; not a foundation choice |
| ffmpeg | NO — `which ffmpeg` returns nothing | No transcoding, no decode-based stream checks, on this plan |
| Cron | YES — minimum interval 1 minute; one existing job (daily 23:23 Softaculous auto-backup); no cron email set | Jobs can run as often as every minute; hourly/daily is plenty |
| MySQL/MariaDB version | MariaDB 10.11.19 (10.11.19-MariaDB-cll-lve), via phpMyAdmin 5.2.3 | Verified in Phase 2 (2026-11-28); database `xdhb2564_northstream` created with dedicated user `xdhb2564_northstream` (host: localhost) |
| Outbound HTTP | Not yet directly tested | Assumed allowed (WordPress updates run); verify with the first import |
| Disk quota / subdomain support | Subdomain northstream.goat-tees.ca created (docroot /home/xdhb2564/northstream.goat-tees.ca); SSL verified working (HTTPS 200). Disk: 2,875.98 MB used total; WHC client area shows 2.81 GB used of 5 GB plan allowance (~2.19 GB free); cPanel Statistics shows quota as unlimited | Verified in Phase 2 (2026-11-28). Practical limit is the 5 GB plan allowance — ~2.19 GB free for NorthStream data (EPG, cache, archives) |

### Constraints that shape the design (unchanged)
- No long-running processes, no open ports, no binaries, no Docker, no root. Every backend job must finish inside one cron run or resume from state stored in MySQL.
- Execution time (web) and memory are capped; all imports, health checks and guide parses are chunked (N items per run, state in the database).
- Bandwidth is metered in practice by the fair-use policy. Fetch upstream files once per run, cache them, and never fetch on a client request. Serve API responses and generated files from cache/static files.
- No ffmpeg — no transcoding, no relay, no decode-based validation, ever.

## 4. Architecture

### 4.1 Principles
1. **The app is the product; the backend is its service.** The app plays, the backend curates. Neither contains the other's job.
2. **Static and cached outputs.** The app fetches JSON from a small PHP API and caches it on-device (Room). The backend never generates a response by fetching upstream live; it serves its own database and static files.
3. **Cron-driven batches.** All backend work happens in cron jobs that read a queue/state from MySQL, do a bounded chunk, and stop. CLI PHP has no time limit, but chunking stays (CloudLinux CPU limits, fair-use rule).
4. **Upstream data, not upstream code.** Integrate iptv-org and other sources as data files. Do not install or run third-party IPTV software on the host.
5. **Modular seams.** Every stage (import, validate, EPG, generate, API) is a separate module with a defined input/output, so a VPS or remote worker can take over a stage later without rebuilding the app or the backend.
6. **Honest limits.** The system reports what it cannot prove (playability, DRM, geo from the user's IP) instead of faking it.

### 4.2 Android TV application architecture
Stack: the same stack already proven on the owner's Fire TV by GOAT Launcher v2 (Kotlin, Jetpack Compose for TV, targetSdk 34, Fire OS 14, Android 14 / API 34). No new toolchain.

**Reference device (primary): Hisense 55E6SF Fire TV — the owner's actual TV.** Fire OS 14 (Android 14, API 34), device ID AFTCU9343B, serial GCP5WG0062540571, 22.56 GB free of 26.7 GB storage (measured 2026-11-22). NorthStream is developed, tuned and acceptance-tested on this hardware and operating environment first. Generic Android TV compatibility is a secondary objective and must not compromise performance or usability on the reference device. All acceptance runs happen on this TV unless a milestone says otherwise (§8.2).

| Layer | Technology | Responsibility |
|---|---|---|
| UI | Kotlin + Jetpack Compose for TV, Leanback where Compose for TV lacks a component | Home screen (channel rows, favorites, continue watching), EPG grid, player controls, settings, VOD/series browsers, update screen. D-pad navigation throughout; focus management is a first-class requirement, not an afterthought. |
| Playback | Media3 ExoPlayer | HLS (`.m3u8`) and progressive (MP4) playback; adaptive track selection; error recovery and retry; audio/subtitle track selection where the stream provides them. No transcoding — the player plays what the source serves. |
| Data | OkHttp / Retrofit + Room + DataStore | API client to the backend; on-device cache of channels, EPG and VOD; favorites, settings, parental PIN, personalization stored locally. The app works from cache when the backend is briefly unreachable. |
| Background | WorkManager (constrained) | Periodic content refresh (channels, EPG) within Fire OS background limits. Refresh is best-effort in the background and guaranteed on app launch — the app never depends on a background job having run. |
| Updates | PackageInstaller / install intent + SHA-256 validation | Own update screen (§9). |
| MultiView | Multiple ExoPlayer instances in one layout | Feasibility-gated (§8): 2 views realistic; 4 is a stretch on Fire TV hardware. Performance-tested before it is promised. |

### 4.3 Backend architecture (PHP 8.3 + MySQL)
| Layer | Responsibility |
|---|---|
| Public API (`/api/v1/…`) | Read-only JSON endpoints for the app: channels, EPG, VOD, sources, configuration, version manifest. Token-authenticated, rate-limited, cached. No admin function is exposed here. |
| Administration (`/admin/…`) | Dashboard, channel/source/EPG/VOD management, merge/exclude, source approvals, logs. Behind admin auth, on a non-obvious path, separate from the API. |
| Importers | iptv-org JSON, M3U files, FAST playlists (approved only), Internet Archive API. Cron, chunked. |
| Validation | HTTP health checks (no ffmpeg), chunked queue, rolling scores. |
| EPG processing | Node grabber test (§10) and/or XMLTV file processing; streaming parse; subset; mapping; XMLTV emit. |
| Generators | M3U/XMLTV static export (secondary), API payload caches. |
| Automation | Cron definitions, job state, retries, maintenance, log rotation. |
| Configuration / logging | Settings table, source list, structured logs. |

### 4.4 Data flow

```text
Upstream sources (approved only)
  iptv-org API JSON (channels/feeds/streams/logos/guides/blocklist)
  Free-TV/IPTV curated M3U (licence-checked first)
  FAST playlists (individually approved, §6)
  EPG: iptv-org Node grabber (feasibility test, §10)
       or epgshare01 / epg.pw / open-epg XMLTV files (fallback)
  Internet Archive metadata API (VOD)
        │  cron fetch (once per run, cached to disk)
        ▼
  Importers (chunked, normalised, deduped, approval-checked)
        │  canonical records
        ▼
  MySQL canonical database
  channels · feeds · streams · logos · sources · source_approvals
  epg_sources · epg_mappings · vod_items · app_versions
  health_checks · jobs · logs · users · settings
        │  cron jobs + API
        ▼
  Backend outputs
  JSON API (channels, EPG, VOD, config, version manifest)
  Static M3U / XMLTV export (secondary)
        │  HTTPS
        ▼
  NorthStream Android TV app (Fire TV)
  playback · EPG · favorites · VOD/series · search
  backup/restore · personalization · in-app updates
```

### 4.5 Modules
Backend modules: API, administration, database, source importers, validation, EPG processing, playlist generation, VOD processing, automation, configuration, logging. App modules: UI (home, EPG, player, VOD, settings, update screen), playback, data/cache, background refresh, updates, backup/restore. Each module has a defined input/output; the app and backend communicate only through the versioned API (`/api/v1/`), never through shared files or direct database access.

### 4.6 Isolation — northstream.goat-tees.ca
- **Subdomain** `northstream.goat-tees.ca` with its own document root (separate from `public_html` of goat-tees.ca). No NorthStream file lives in the GOAT-TEES site tree, and no GOAT-TEES content is served from the subdomain.
- **Own database** (name to be set in Phase 2, e.g. `xdhb2564_northstream`) with its own database user. No shared credentials with the WordPress database.
- **Own configuration** (separate config file outside the subdomain web root; separate admin credentials; separate API tokens).
- **Security boundaries:** the admin is not linked from any public page; the API is read-only and token-authenticated; the update manifest is served over HTTPS with SHA-256 hashes; no NorthStream endpoint accepts a write from the app except the app's own authenticated admin actions (none in v1).
- **No shared sessions or cookies** with goat-tees.ca.

### 4.7 The VPS/worker seam (future, no rebuild)
- Every long backend task is a **job row** (`jobs` table: name, payload, state, attempts) claimed by a cron run.
- A future remote worker claims jobs through one authenticated HTTPS endpoint and posts results back. The cron runner and the remote worker share the same job table and module code — only the trigger changes.
- No module may assume it runs to completion in one process. All progress is checkpointed in MySQL.

## 5. Database schema (defined in Phase 1, built in Phase 2)

All tables InnoDB, `utf8mb4`. Keys shown are the important ones; full indexes are a Phase 2 detail.

| Table | Key columns |
|---|---|
| `channels` | `id`, `iptv_org_id` (e.g. `CBC.ca`, unique), `name`, `alt_names`, `network`, `country` (CA/US), `categories` (JSON), `languages`, `is_nsfw`, `website`, `status` (active/excluded/merged), `created_at`, `updated_at` |
| `feeds` | `id`, `channel_id`, `feed_id`, `name`, `is_main`, `broadcast_area`, `timezones`, `languages`, `format` |
| `streams` | `id`, `channel_id`, `feed_id`, `title`, `url`, `referrer`, `user_agent`, `quality`, `labels`, `source_id`, `status` (active/failed/disabled), `approval_status` (unapproved/approved/rejected — default `unapproved`), `last_checked`, `fail_count`, `health_score` |
| `stream_approvals` | `id`, `stream_id`, `decision` (approved/rejected), `basis` (authorization/licence note + evidence link), `decided_by`, `decided_at` |
| `sources` | `id`, `name`, `type` (iptv-org / m3u / fast / manual), `url`, `enabled`, `attribution`, `approval_status` (pending/approved/rejected), `last_import`, `import_status` |
| `source_approvals` | `id`, `source_id`, `decision` (approved/rejected), `basis` (licence/authorization note + evidence link), `decided_by`, `decided_at` |
| `logos` | `id`, `channel_id`, `feed_id`, `url`, `width`, `height`, `format`, `in_use` |
| `epg_sources` | `id`, `name`, `url`, `country`, `format`, `enabled`, `last_fetch`, `status` |
| `epg_mappings` | `id`, `channel_id`, `epg_source_id`, `epg_channel_id` (the `tvg-id`), `confidence` |
| `duplicates` | `id`, `channel_id_a`, `channel_id_b`, `match_type` (same-url / same-id / name), `status` (pending/merged/ignored) |
| `vod_items` | `id`, `title`, `description`, `year`, `genre`, `poster`, `backdrop`, `content_type` (movie/series/documentary), `country`, `language`, `source`, `playback_url`, `runtime`, `series_name`, `season`, `episode`, `status`, `last_validated` |
| `app_versions` | `id`, `version_name`, `version_code` (unique), `apk_url`, `sha256`, `signer_cert_sha256`, `changelog`, `min_version_code`, `released_at`, `is_current` |
| `health_checks` | `id`, `stream_id`, `checked_at`, `http_status`, `content_type`, `result`, `detail` |
| `jobs` | `id`, `job_name`, `payload` (JSON), `state` (pending/running/done/failed), `attempts`, `started_at`, `finished_at`, `message` |
| `logs` | `id`, `level`, `message`, `context` (JSON), `created_at` |
| `users` | `id`, `username` (unique), `password_hash`, `role` (admin), `created_at` |
| `settings` | `key` (unique), `value` |

**Approval boundary:** every imported stream starts `approval_status = unapproved` and `status = disabled`. The API serves only streams that are both `approved` and `active`. Importing a stream never authorizes it (§6).

**On-device data (app, Room/DataStore — not in MySQL):** favorites, recently watched, channel order/hidden state, parental PIN and locked categories, player settings, theme/personalization, backup/restore file. The backend never stores a user's viewing data.

## 6. Source policy — defensible authorization only

1. **Only sources with a defensible authorization or licensing basis** may be included in production playback. If the basis cannot be stated in one sentence with evidence, the source does not ship. **iptv-org is a discovery and metadata source — never an authorization:** imported stream URLs remain **unapproved and disabled for playback** until a defensible authorization basis is documented (per stream in `stream_approvals`, or per source in `source_approvals` where the source itself carries the basis). **Importing a stream must never automatically authorize its inclusion in NorthStream.** The API serves only approved, active streams; unapproved streams are invisible to the app.
2. **No scraping, no circumventing access controls, no DRM bypass, no redistribution of unauthorized streams.** Never bypass DRM, authentication, paywalls or geo-restrictions. Never scrape a protected service against its terms.
3. **FAST sources are individually evaluated and approved.** Each FAST source (Pluto, Plex, Samsung TV Plus, Roku, Tubi, Xumo, or any other) gets its own evaluation and a recorded approval in `source_approvals` (basis + evidence link + decider + date) before it appears in the app. No blanket FAST approval. FAST playlists are unsanctioned by the services and have been DMCA-targeted (Aug 2024 WBD takedown; i.mjh.nz now XMLTV-only). An approved FAST source can still disappear without notice — the app must degrade gracefully (flag, don't crash) and link to the official app as the durable option.
4. **Honour the iptv-org blocklist.** Exclude every channel in `blocklist.json` and every `is_nsfw` channel, re-checked on every import. Implement a takedown path (removal request → channel disabled → logged) the same way iptv-org does.
5. **Per-stream header limitation.** Some iptv-org streams only work with a stated `Referer`/`User-Agent`. The app can send per-stream headers (unlike a plain M3U), so these streams are usable in the app — but only where the header requirement is a documented part of the public stream, not a circumvention. Flag them in the admin.
6. **Attribution file.** Keep `SOURCES.md` listing every upstream source, its URL and licence, even where no attribution is legally required. It documents provenance for takedowns.
7. **Duplicate detection.** Flag same stream URL, same channel ID, and normalised-name matches into the `duplicates` queue for admin merge/ignore. Never auto-merge across different networks.
8. **No mock data.** The catalogue starts empty and is populated only by real imports from approved sources. No decorative entries, no placeholder channels.

### 6.4 Premium channel support — architectural readiness (planning only, owner requirement 2026-11-29)

**Scope:** the architecture must be CAPABLE of carrying premium television channels alongside the free FAST catalogue. This is a planning requirement only. It is NOT authorization to source, scrape, redistribute or activate any premium stream. No premium stream is sourced, imported or activated under this section.

**Access classifications (metadata, not hardcoded limits):** free / FAST, premium, subscription-authorized, user-provided/custom. Classification lives on the channel as metadata (`channels.access_class`), derived from the source type at import and overridable by the admin. It is a filter and reporting field, never a bypass of the approval boundary.

**What already fits (verified 2026-11-29 against `schema.sql`, `Api.php` and the app models):** network/name (`channels.name`, `network`); country (`channels.country`, plus `feeds.broadcast_area` / `timezones` for regional variants); category/genre (`channels.categories` JSON); source/provider (`streams.source_id` → `sources`); authorization status (`streams.approval_status` + `stream_approvals`, `sources.approval_status` + `source_approvals`); provenance (`sources.url`, `sources.attribution`, `SOURCES.md`); EPG mapping (`epg_sources` + `epg_mappings`); logo (`logos`); availability/status (`channels.status`, `streams.status`, `health_score`, `last_checked`, `health_checks`).

**Gaps (status after migration 004, 2026-11-30 — code-complete, pending deploy + verification):**
1. CLOSED by migration 004: `channels.access_class` now states the classification explicitly, and the API carries it on the channel payload.
2. EXTENDED by migration 004: `sources.type` is now `('iptv-org','m3u','fast','manual','premium','subscription','custom')` in the database AND in the admin whitelist (`backend/admin/sources.php`). It remains a hardcoded ENUM by design — the longer-term alternative (VARCHAR + lookup) is still not chosen.
3. CLOSED by migration 004: `streams.playback_method` (VARCHAR(32), NULL) carries the playback method; the vocabulary (`'hls-direct'`, `'dash'`, `'official-app'`, `'authenticated'`) is documented, not enforced, and the API carries it on the stream payload.
4. The public API cannot do per-user entitlement. The token is public knowledge by design (§14) and the API serves the same approved catalogue to every client. Any subscription-authorized integration that must check a specific user's entitlement needs a separate authenticated path (per-user accounts/auth), which does not exist and is not designed here. This is the one structural boundary, not a column.
5. The player has no DRM session handling and no official-app handoff. Media3 supports DRM, but no DRM config exists in the app. Official-app deep-linking is not in the stream model.

**Authorization and access controls (unchanged):** the approval boundary already governs premium exactly as it governs free: an imported premium stream starts unapproved + disabled and is invisible to the app until a documented basis exists in `stream_approvals` (or the source carries the basis in `source_approvals`). A stream URL existing in the database never activates it. No change needed to the control; the classification only labels what the control gates.

**Prohibited, permanently:** DRM circumvention, credential harvesting, paywall bypass, geo-restriction circumvention, unauthorized redistribution, scraping of protected streams. A premium integration is legitimate only through an authorized subscription provider, an official app or supported playback integration, authenticated access where permitted, a licensed distribution partner, or a user-owned/user-authorized custom source — each individually evaluated and approved under §6.1–6.3 before it ships.

**Changes (migration 004 — implemented 2026-11-30, deployed + verified 2026-12-01; see `backend/migrations/004-access-class.sql` and `backend/DEPLOY.md`, Migration 004 section):**
- `sources.type`: extended the ENUM with `'premium'`, `'subscription'`, `'custom'` (minimal change; the longer-term alternative is replacing the ENUM with a VARCHAR + lookup, noted but not chosen).
- `channels.access_class`: ENUM(`'free'`,`'premium'`,`'subscription'`,`'custom'`) NOT NULL DEFAULT `'free'`.
- `streams.playback_method`: VARCHAR(32) NULL (values e.g. `'hls-direct'`, `'dash'`, `'official-app'`, `'authenticated'`).
- API: `access_class` on the channel payload and `playback_method` on the stream payload (additive; the app's lenient JSON parsing ignores unknown keys, so the installed v0.3.0 app keeps working unchanged).
- Admin: type whitelist in `backend/admin/sources.php` extended (validation + add-form select). An access-class display/filter on the channels page is still deferred until the first non-free source lands.
- App (only when the first non-free source lands): add `access_class` to the Channel/StreamInfo models and a classification filter; no UI before then, no placeholders.

**Milestone and debt:** migration 004 was built 2026-11-30 as the approved prerequisite for the TiviMate-style rebuild (owner direction 2026-11-30) — pulled forward from its deferred home (Phase 4) because the rebuild's user-provided playlist support needs the labelling first. Deployed + verified 2026-12-01 (gate test GATE-TEST PASS + CLEANUP PASS; §4.5 checks all pass incl. check 8 = 0); the admin channels-page display/filter and the app model fields remain deferred until the first non-free source lands. No architectural debt: the approval boundary already gates everything, the API change is additive, and no UI is added to the current build.

**Hard production gate (owner decision 2026-11-29):** no premium, subscription-only, or otherwise non-free source records may be ingested, registered, staged for production, or admitted until (1) migration 004 (access-classification + playback-method) is completed AND (2) the authorization/approval workflow has been fully verified. This is a sequencing and enforcement rule, not a roadmap change. Do not modify, bypass, weaken, or reinterpret the existing approval model. A reachable, playable, or technically accessible URL is not evidence of authorization. Migration 004 and approval verification remain prerequisites for any future consideration of non-free sources. Status 2026-12-01: migration 004 is deployed and the approval workflow is verified — GATE SATISFIED. The gate itself is unchanged.

### 6.5 Discovery research pipeline — research-only (owner directive 2026-11-29)

Discovery research (Amazon, North American FAST ecosystems, Canadian/US broadcasters) is a
research-only pipeline, not a source-import pipeline. Findings are preserved as discovery metadata
only, in the research workspace (`DISCOVERY-TRACKING.md`), and never enter production. Every
discovered channel is NOT AUTHORIZED until documented distribution permission is obtained from the
rights holder and independently verified. Research is not authorization; a publicly accessible stream
is not a redistribution licence; platform carriage is not permission. Production eligibility remains
subject to the existing approval model (§6) and, for any non-free source, the §6.4 hard gate.
Licensing outreach shortlist (priority order): CPAC, CHCH, CHEK, AMI, CBC regional/FAST, Corus,
Bell Media, Blue Ant, Stingray, Uvagut/APTN, US local-news rights holders (Zeam/NewsON, Local Now,
Fox/CBS/NBC/ABC locals, Scripps). Tracking fields per candidate: rights holder, market, channel/feed
identity, official viewing platform, licensing contact, authorization status, evidence, overlap,
confidence, follow-up status. Workflow states: discovered → contact identified → outreach sent →
in discussion → authorization documented → verified → eligible for production consideration (via the
§6 approval workflow only). No production changes, migrations, deployments or milestone changes
arise from this pipeline.

## 7. Licensing

- **NorthStream's original application and project code is under the MIT licence** (owner decision 2026-12-01, reversing the 2026-11-28 proprietary decision). Copyright is held by the owner; the MIT `LICENSE` file sits at the project root, with a `NOTICE` file recording third-party components.
- **Third-party libraries and dependencies retain their appropriate licence compliance.** Every dependency's licence is recorded in `LICENSES.md` (name, version, licence, link, and what it is used for). Licence checks are part of the Phase 10 audit.
- **Permitted inputs:** iptv-org data/code (Unlicense / CC0 — public-domain dedication; reuse/redistribution/commercial use without attribution, but the underlying streams are not licensed by it); XMLTV format (free to use for any purpose); MIT-licensed libraries and reference code (freetv, Nexonic, Gazibo-TV, xTeVe/Threadfin as references).
- **Not embedded without a deliberate, recorded decision:** AGPL-3.0 code (Dispatcharr), GPL v2 code (XMLTV Perl grabbers), CC BY-NC-SA 4.0 code (m3u-editor — non-commercial only). Study their features; do not copy their code.
- **No-licence and unlicensed inputs are not treated as licensed:** BuddyChewChew (no licence), epgshare01 / epg.pw / open-epg (no licence stated) — use as upstream data only where the source policy (§6) allows, do not fork or relicence.
- **A permissive licence on a playlist or database does not licence the video content itself.** The blocklist, takedown path, attribution file and per-title VOD licence checks are permanent features.

## 8. Feature parity roadmap — TiviMate Premium is the benchmark

Every feature below is mapped to a build phase with an honest feasibility note. "Benchmark" means the feature must work at least as well as TiviMate Premium's version of it; "where supported" means the feature depends on the source or the device, and the app says so instead of faking it.

| Feature | App behaviour | Phase | Feasibility note |
|---|---|---|---|
| EPG (guide) | Grid guide with now/next, programme details, channel logos; data from the backend EPG service, cached on-device | 5 (backend), 6 (app) | Hardest gap (§10). Coverage is limited by `tvg-id` matching; partial coverage at launch is expected and shown honestly. |
| Favorites | Favorite/unfavorite any channel; favorites row on home; persisted on-device | 3 | Straightforward (Room). |
| Multiple sources | Channels grouped by source; enable/disable sources in settings; per-source status shown | 3 | Backend `sources` table + app setting. |
| Channel management | Reorder, hide, rename (local display name), group management | 3–4 | On-device; backend curation stays canonical. |
| Search | Search channels (and VOD titles) by name; recent searches | 4 | Local search over the cached catalogue. |
| MultiView | 2 (then 3–4) simultaneous streams in one layout | 6 (2-stream feasibility probe), 9 (feature, gated) | Two simultaneous streams are tested **early** (Phase 6 probe): memory, decoder limits, navigation, audio selection and stability on the real Fire TV. Evidence-based limits are set before 3 or 4 streams are ever promised. 4 is a stretch and is not promised without passing its own test. |
| Catch-up | Where a source provides an archive/catch-up URL, offer it; otherwise the option does not appear | 9 (gated) | Catch-up is a **provider** capability, not an app feature. Free public sources essentially never offer it. The app supports it when present and never invents it. |
| Recording | Record an unencrypted live stream to local device storage, scheduled or immediate | 10 (explicit hardware-tested milestone) | Highest-risk feature. Fire OS restricts background execution and device storage is limited (the owner's TV has ~22.5 GB free). Only unencrypted HLS can be recorded; DRM streams cannot. **Recording is not complete until evidence is provided** from the real Fire TV: storage permissions, recording, scheduling, interruptions, storage management and playback (§17 Phase 10). If the device cannot sustain it, recording is cut, not faked. |
| Parental controls | PIN lock on categories/channels; locked content hidden or PIN-gated; PIN set/change in settings | 7 | On-device PIN (never sent to the backend). |
| Player settings | Audio/subtitle track selection, playback speed, aspect ratio, buffer/retry behaviour, hardware vs software decoding preference where ExoPlayer allows | 6 | ExoPlayer-native; expose what the player actually supports. |
| Anti-Freeze / Playback Stability Engine | Buffer profiles, stall detection, automatic recovery, backoff retry, network-change recovery, HLS adaptive bitrate, watchdog, diagnostics | 2 (architecture + Balanced default), 6 (tuning + measurement) | Built into the player from the start, not bolted on. Profiles are real Media3 `DefaultLoadControl` settings (§8.1). Early testing measures buffering frequency, recovery time, memory use and stability on the real Fire TV. No anti-freeze performance is claimed without measurement. |
| VOD | Movies browser with posters, details, playback | 7 | Backend catalogue (§12); app-native UI. |
| Series | Series browser with seasons and episodes, continue-watching position | 8 | Requires the series data model in `vod_items` and a series UI. |
| Backup / restore | Export settings, favorites, channel order and hidden state as one JSON file; import it back | 7 | Same pattern as GOAT Launcher/Couchy backup (single JSON to Downloads). No account, no cloud. |
| Personalization | Themes, home layout (rows/grid), accent, clock/date format, wallpaper | 7 | App-side only. |
| Content refresh | Channels, EPG and VOD refresh from the backend independently of app updates | 6 | API + on-device cache; refresh on launch, best-effort in background. |
| In-app updating | Own update screen: check, download, validate, install (§9) | 6 | Mandatory (§9). |
| VPN Connection Monitor | VPN status indicator (Connected / Not Connected / Unknown) in the UI + detailed VPN/network status page in Settings | 7 | Detected via Android `NetworkCapabilities` transport info (§8.3). Status only — no control of third-party VPN apps. Never claims provider or server location unless reliably available. |
| Startup Behavior | "Start NorthStream automatically at device startup" setting, default Off | 6 | Legitimate `BOOT_COMPLETED` receiver (§8.3). Fire TV OS may restrict it; fallback documented. Preserved across updates. |
| Custom launcher compatibility | Launch, resume, return-to-home and playback lifecycle work from any launcher, including the user's custom launcher | 2 (lifecycle design), 6 (acceptance tests) | No stock-launcher assumptions; no `CATEGORY_HOME` filter — NorthStream is an app, not a launcher (§8.4). Tested from GOAT Launcher v2 on the reference device. |

### 8.1 Anti-Freeze / Playback Stability Engine (mandatory)

Anti-freeze and playback stability are core product requirements, engineered
into the native playback architecture from Phase 2 — not added as a cosmetic
setting later. Every mechanism below is a real Media3/ExoPlayer capability.

- **Buffer configuration (real `DefaultLoadControl`):** profiles are concrete
  `setBufferDurationsMs(minBufferMs, maxBufferMs, bufferForPlaybackMs, bufferForPlaybackAfterRebufferMs)`
  values, plus `setTargetBufferBytes` and `setPrioritizeTimeOverSizeThresholds`
  where they apply. No profile promises anything the LoadControl cannot do.
  - **Balanced (default):** minBuffer 30,000 ms, maxBuffer 50,000 ms,
    bufferForPlayback 2,500 ms, bufferForPlaybackAfterRebuffer 5,000 ms.
    Sensible default for normal use.
  - **Stability:** minBuffer 60,000 ms, maxBuffer 120,000 ms,
    bufferForPlayback 5,000 ms, bufferForPlaybackAfterRebuffer 10,000 ms;
    larger target buffer. Applied only where hardware, stream type and memory
    permit — the app checks available memory and falls back to Balanced if
    the device cannot sustain the larger buffers.
  - **Low Latency:** minBuffer 10,000 ms, maxBuffer 15,000 ms,
    bufferForPlayback 1,000 ms, bufferForPlaybackAfterRebuffer 2,000 ms.
    Only where the stream and playback conditions support it (live edge,
    low-latency HLS); it does not create low latency on a stream that cannot
    provide it.
- **Stall / freeze detection:** `Player.Listener` on playback state
  (`STATE_BUFFERING`), `AnalyticsListener` events, and a position watchdog:
  while the player reports playing, a periodic check compares
  `currentPosition` against its last value; no advancement for a threshold
  (e.g. 5 s) while playing is a freeze. Buffering duration is timed.
- **Automatic recovery — controlled ladder, cheapest first:** (1) seek to the
  live edge / small forward seek; (2) re-prepare the same `MediaSource`;
  (3) build a new `MediaSource` for the same stream; (4) recreate the player —
  last resort only, with a cap. The player is never destroyed and recreated
  as the first response, and repeated recreation is prevented by the cap.
- **Reconnect and retry with backoff:** a custom `LoadErrorHandlingPolicy` —
  exponential backoff with jitter, capped (first retry ~1 s, doubling to a
  30 s cap), with a maximum retry count per error type. Transient errors
  (timeouts, 5xx, connection reset) are retried; permanent errors (404,
  unsupported format, DRM) are not. Retries stop when the user navigates
  away. Total attempts and total retry time are capped so the app never
  hammers a source with excessive retry requests.
- **Network change detection:** `ConnectivityManager.NetworkCallback` — on
  connectivity loss the player stops retrying into a dead network and shows
  a clear state; on connectivity return it resumes (re-prepare if needed)
  instead of spinning.
- **HLS adaptive bitrate:** where the source provides a multi-variant HLS
  playlist, `DefaultTrackSelector` with ExoPlayer's adaptive track selection
  (bandwidth measured by `DefaultBandwidthMeter`) switches variants as
  conditions change. Where the source is a single-variant playlist there is
  nothing to adapt — the app does not claim ABR there.
- **Playback watchdog and controlled player recovery:** a watchdog runs while
  playback is active; if buffering exceeds a threshold (e.g. 15 s) or the
  position stalls, it walks the recovery ladder step by step and logs each
  step. It never loops the ladder without a cap.
- **Transient error handling:** common transient network and stream errors
  (timeouts, resets, 5xx, brief segment failures, HLS playlist fetch
  failures) are handled by the retry policy and the watchdog; permanent
  errors surface to the user with a clear message instead of an endless
  spinner.
- **Diagnostics and logging:** `AnalyticsListener` records rebuffer events
  (with duration), load errors, track changes (ABR switches), retry counts
  and recovery actions, in a bounded on-device diagnostics log viewable in
  Settings. The log is the evidence for stability claims.
- **User settings:** Settings → Playback exposes the buffer profile
  (Balanced / Stability / Low Latency) and stability toggles, persisted in
  DataStore, with Balanced as the default. The Stability profile is offered
  only where the device can sustain it.
- **Testing and claims:** early playback testing (Phase 2 exit + Phase 6
  tuning) measures buffering frequency, recovery time, memory use and
  stability on the owner's actual Fire TV. **No anti-freeze performance is
  claimed without that measurement.** The goal is to minimize unnecessary
  buffering, freezing and manual channel restarts while respecting the
  limitations of the source, network and device.

### 8.2 Reference-device optimization — Hisense 55E6SF (mandatory, LOCKED decision)

- **Primary device (locked, 2026-11-28):** Hisense 55E6SF, 55-inch Smart TV —
  Amazon Fire TV Edition ("Jason's Fire TV"), Fire OS 14 (Android 14,
  API 34), device ID AFTCU9343B, serial GCP5WG0062540571, 22.56 GB free of
  26.7 GB storage (measured 2026-11-22). The owner's Amazon
  device-management screenshots confirm it is registered as a Smart TV –
  Amazon Fire TV Edition. This is the primary reference hardware for
  development, playback optimization, UI design and acceptance testing.
- **Rule:** NorthStream is tuned and validated on this actual hardware and
  operating environment, rather than relying solely on generic Android TV
  compatibility. Broader Android TV compatibility is a secondary objective
  and must not compromise performance or usability on the reference device.
  Other Android TV devices may be supported later, but the Hisense 55E6SF
  Fire TV remains the primary optimization and acceptance target. Do not
  assume capabilities based on generic Android TV specifications.
- **Device-specific testing and optimization areas:**
  1. App launch performance (cold start to usable home screen, measured).
  2. Native Fire TV remote navigation and D-pad focus; responsive 10-foot TV interface designed for viewing from a couch (large type, clear focus, D-pad throughout).
  3. Live TV channel switching (time to picture and audio on a channel change).
  4. EPG scrolling and responsiveness (grid scroll, no stutter, no blank rows).
  5. Hardware-decoded video playback (decoder use, no software fallback where hardware is available; efficient hardware-accelerated playback through supported codecs).
  6. Buffer management and anti-freeze recovery (§8.1).
  7. Memory-efficient playback, artwork caching and background management (peak memory during playback, EPG load and MultiView probe).
  8. Playback recovery after network interruptions (Wi-Fi drop and return).
  9. Audio track selection and supported passthrough (what the TV and its connected soundbar actually pass through).
  10. Resolution and frame-rate behavior where supported (what the TV reports and plays).
  11. Two-stream MultiView feasibility and stability (Phase 6 probe, Phase 9 gate).
  12. DVR feasibility and storage behavior (Phase 10 gate).
  13. App resume, backgrounding and recovery (sleep/wake, backgrounded app, restart).
  14. APK installation and in-app update testing (first install via Downloader, update screen flow, §9.2).
- **Measurements, not claims:** real device measurements wherever possible —
  timings, memory readings and observed behaviour recorded in the progress
  ledger. No arbitrary performance claims or tuning values until they have
  been tested on this device. A tuning value that has not been measured on
  the Hisense is a guess, not a setting.
- **Where it lands:** Phase 2 exit (launch, navigation, channel switching,
  playback on the reference device), Phase 6 (buffering, memory, recovery,
  EPG, resume/backgrounding, update flow), Phase 9 (MultiView), Phase 10
  (DVR). Each phase's acceptance criteria are judged on the reference device.

### 8.3 VPN Connection Monitor and Startup Behavior

**VPN Connection Monitor (Phase 7)**
- A visible VPN status indicator in the app interface (status bar area,
  without cluttering the TV UI) and a detailed VPN/network status page in
  Settings.
- States: Connected, Not Connected, Unknown.
- Detection uses Android-supported network capabilities:
  `ConnectivityManager.getNetworkCapabilities(activeNetwork)` and
  `hasTransport(NetworkCapabilities.TRANSPORT_VPN)`, plus `getAllNetworks()`
  enumeration and a `NetworkCallback` for change detection. A VPN is a
  network whose capabilities include the VPN transport; plain internet
  connectivity is `NET_CAPABILITY_INTERNET` / `VALIDATED` without the VPN
  transport — the two are distinguished, not conflated.
- The indicator refreshes when network conditions change (NetworkCallback),
  when the app resumes, and at appropriate monitoring intervals while the
  status page is open.
- No false claims: the VPN provider name and server location are not
  reliably available from Android's network APIs, so they are never displayed
  as if known. When the status cannot reliably be determined (no active
  network, capabilities unreadable), the indicator shows Unknown with an
  explanation of why.
- Status monitoring only. NorthStream does not control, disconnect or
  manipulate third-party VPN apps, and never issues intents to them. Any VPN
  control or integration beyond status detection requires separate
  feasibility testing and appropriate permissions.

**Startup Behavior Setting (Phase 6)**
- Setting: "Start NorthStream automatically at device startup." Default: Off.
- Implemented with the legitimate Android mechanism: a `BootReceiver` for
  `RECEIVE_BOOT_COMPLETED` (the same mechanism proven by GOAT Launcher v1/v2
  on this TV), launching MainActivity on boot only when the setting is on.
- The setting clearly explains that Fire TV OS may restrict automatic startup
  behavior (Fire OS 14 may not reliably deliver boot completion to
  third-party apps, or may block background activity starts).
- Fallback: if Fire TV OS blocks or restricts automatic launch, the app
  documents the limitation in the setting itself and does not retry
  aggressively or interfere with the system startup, the launcher, or other
  applications. Auto-start is an app launch, not a launcher replacement —
  NorthStream does not become the home screen.
- The setting is stored in DataStore and preserved across app updates
  (app-private data survives updates; it is lost only on uninstall).
- Both features are tested on the Hisense 55E6SF reference device (§8.2).

### 8.4 Custom launcher compatibility (mandatory)

NorthStream must be compatible with third-party/custom launchers used as the
user's primary TV home screen, where Fire TV OS supports it. This is a
usability requirement for the reference device, whose current home screen is
the owner's own custom launcher, GOAT Launcher v2 (`com.goattees.launcher`,
v2.0.0) — Amazon's stock launcher (`com.amazon.tv.launcher`) is disabled on
that TV and the Home button lands on GOAT Launcher.

- **Launch from any launcher:** NorthStream is launched by a standard
  `ACTION_MAIN` + `CATEGORY_LAUNCHER` / `CATEGORY_LEANBACK_LAUNCHER` intent,
  the same way any launcher starts any app. It must launch normally from
  GOAT Launcher or any other launcher, with no special integration.
- **No stock-launcher assumptions:** nothing in the app hard-codes Amazon's
  stock launcher as the active home interface. The app never checks for,
  depends on, or calls into `com.amazon.tv.launcher` (or any launcher).
- **Lifecycle transitions:** `launchMode="singleTask"` so returning to the app
  reuses the existing task; playback state (channel, position, EPG scroll
  position) is saved on pause and restored on resume; `onNewIntent` is
  handled. Leaving via Home and returning must work cleanly.
- **Playback across transitions:** when the user leaves NorthStream with the
  Home button, playback pauses and resources are released correctly (player
  surface/decoder released on stop; no decoder held while in the background);
  on return, playback restores from the saved state. D-pad navigation and
  remote controls keep working after every transition.
- **No interference:** NorthStream declares no `CATEGORY_HOME` intent filter,
  never calls `set-home-activity`, never disables a launcher, and never
  overlays or replaces the user's chosen launcher. It is an app, not a
  launcher.
- **Startup interplay:** the startup behavior setting (§8.3) must remain
  compatible with legitimate launcher and Fire TV startup mechanisms. The
  interaction between the custom launcher, the startup setting and the
  playback lifecycle is tested, not assumed — if auto-start and the custom
  launcher's own boot handling conflict, the fallback is documented.
- **Acceptance tests (reference device, Phase 6):** launch NorthStream from
  GOAT Launcher; press Home and confirm the custom launcher appears; reopen
  NorthStream from the custom launcher and confirm playback recovers;
  repeat with the startup setting on and off. NorthStream must not require
  the Amazon stock launcher to function correctly.

## 9. In-app updating — mandatory architecture requirement

The application must refresh content independently **and** update itself through its own update screen. Both are first-class features, not afterthoughts.

### 9.1 Content refresh (independent of app updates)
- The app fetches channels, EPG and VOD from the backend API on launch and on a schedule (WorkManager, best-effort within Fire OS background limits).
- Data is cached on-device (Room). The app works from cache when the backend is briefly unreachable and shows the last-refresh time honestly.
- Content refresh never requires an app update, and an app update never requires a content refresh. The two are separate paths.

### 9.2 Application self-update (own update screen)
- **Version manifest:** the backend serves `https://northstream.goat-tees.ca/api/v1/version` (JSON: `version_name`, `version_code`, `apk_url`, `sha256`, `signer_cert_sha256`, `changelog`, `min_version_code`, `released_at`). The `app_versions` table is the source of truth; only one version is `is_current`.
- **Check:** the app checks the manifest on launch (quietly) and on demand from Settings → Updates. If a newer `version_code` exists, the update screen shows the version, changelog and size.
- **Download:** the APK downloads to the device's Downloads directory over HTTPS, with progress shown. Download is resumable where the server supports ranges.
- **Validate (SHA-256 + signature):** before install, the app verifies (a) the downloaded file's SHA-256 against the manifest, and (b) the APK's signing certificate fingerprint against the `signer_cert_sha256` recorded in the manifest and the certificate of the currently installed app. A mismatch on either aborts the update and reports it — never install an unverified or wrongly-signed file.
- **HTTPS and manifest integrity:** manifest and APK are served only over HTTPS from the subdomain. The manifest's integrity is protected by TLS; the APK signature check is the trust anchor — even if a manifest were tampered with, a tampered APK fails the SHA-256 and signature checks. The manifest is generated from the `app_versions` table by the backend (never hand-edited on the server); only an admin action can mark a version `is_current`.
- **Signing certificate continuity:** every release is signed with the same release key and certificate. The certificate fingerprint is recorded in `app_versions.signer_cert_sha256` and in the project records. Android itself enforces same-signature for updates; the app's pre-install check enforces it a second time. A new signing key is never introduced silently — it would require a fresh install (uninstall first) and is treated as a migration, not an update.
- **Install:** the app fires the system install flow (PackageInstaller / install intent). On Fire TV this requires the "Install unknown apps" permission for NorthStream; the update screen explains it and links to the setting. The system handles the actual install; the app restarts into the new version.
- **Recovery and rollback:** if a new version fails to install, the update screen reports the failure and offers to retry or stay on the current version. If a new version installs but fails at runtime, the recovery path is a **forward fix** (a new release with a higher `version_code` that reverts the bad change) — Android does not allow installing an older `version_code` over a newer one, so a true downgrade requires uninstalling first (losing on-device data unless a backup/restore file was made). The update screen therefore warns before installing, and backup/restore (§8) is the user's safety net. The previous release APK remains archived with its manifest entry so it can be reinstalled after an uninstall if ever needed.
- **Signing key handling and backup:** the release keystore is created once, stored with 0600 permissions on the build machine only, never committed to Git, never uploaded to the hosting account. The keystore password is held by the owner separately from the keystore file. An encrypted backup of the keystore exists in two owner-held locations, with written recovery instructions (§16.5). **If the key is lost, no update can ever install over the existing app** — users would have to uninstall and reinstall. That is why the backup exists before the first production milestone.
- **Distribution:** the APK is hosted on the subdomain (same proven path as GOAT Launcher: file on the host + Downloader code for first install). In-app updates fetch from the same host — no third-party store, no paid service.

## 10. EPG strategy (revised — grabber feasibility test first)

- **Primary path (to be proven): the iptv-org Node grabber in the cPanel Node environment.** Feasibility test, built before it becomes a production dependency:
  1. Create a Node.js app in cPanel's "Setup Node.js App" (version 18.20.8, the recommended one) in an isolated directory under the subdomain. (Tested 2026-11-28: the grabber FAILS on Node 18 with ERR_REQUIRE_ESM; production uses Node 20.20.2 — see Test result below.)
  2. Clone `iptv-org/epg`, run `npm install`, and run one grab for a small site list (a few channels, 1 day) to prove the grabber executes under the selector's Node.
  3. Schedule it via cron (calling the selector's Node binary, not the plain shell `node`, which is not on the PATH) and confirm a scheduled run completes and writes a guide file.
  4. Measure: runtime, memory, disk used, and whether CloudLinux limits interrupt it.
  5. **Acceptance criteria (all must be proven, not assumed):** (a) actual execution through the cPanel selector **and** through cron (the scheduled run, not just a manual one); (b) successful retrieval of guide data for the test channels; (c) successful processing into the canonical format; (d) output generation (a valid XMLTV file for the test channels); (e) persistence (the guide is stored and served by the backend); (f) recovery (an interrupted or failed run is detected, logged, and retried or resumed without corrupting the stored guide); (g) acceptable hosting resource use (runtime, memory and disk inside the verified limits, with measurements recorded). **Pass criteria:** all seven proven. **Fail criteria:** any one fails — the grabber cannot run under the selector, cannot complete in the limits, cannot be scheduled, or cannot recover — in which case the fallback below becomes the production path and the grabber is dropped, not worked around.
- **Test result (2026-11-28) — CONDITIONAL PASS on Node 20.20.2; FAIL on Node 18.20.8.** Repo cloned at commit 3dfc103f9ec2bf5ca0d0839fe5b262d2f46d104b (2026-11-28). Node paths: 18 = `/opt/alt/alt-nodejs18/root/usr/bin/node` (v18.20.8, npm 10.8.2); 20 = `/opt/alt/alt-nodejs20/root/usr/bin/node` (v20.20.2); 22 = v22.23.5 (checked only). On Node 18, `npm install` completed but postinstall (`api:load`) failed and the grab crashed immediately with `ERR_REQUIRE_ESM` (require() of ES Module `@freearhey/core`) — no output. On Node 20: `api:load` succeeded; a 4-channel test (CNN-West, CBC-MCTV, CTV Drama, CTV Life via the tvpassport.com grabber, 1 day) produced `guide.xml` (56K, 4 channels, 104 programmes, xmllint clean, MD5 01c54c175c9c3bcc017afb46debd1709) in 2s of grab time (~15–30s end to end). Criteria: (a) CONDITIONAL PASS — selector + cron proven, Node 20 only; (b)(c)(d) PASS on Node 20, FAIL on Node 18; (e) PASS — guide stored, byte-identical across manual, repeat and cron runs; (f) CONDITIONAL PASS — repeat run identical, malformed config detected (EXIT=1) with the good guide preserved, retry after failure succeeded via cron; caveat: a missing channels file is NOT detected (logs "found 0 channel(s)", finishes in 0s, guide preserved) — production cron must check that the output changed and the programme count is non-zero; (g) PASS with gaps — runtime light, but the test directory is 546M (node_modules 273M, .git 80M, epg/temp 56M) and peak memory was NOT measured (no /usr/bin/time on the host; sampling missed the short-lived process). **Production decision: the grabber is adopted on Node 20.20.2 only** (never Node 18 as-is), with a shallow clone to trim the footprint, an output-change/non-zero programme check in the production cron wrapper, and a memory measurement to be closed in Phase 5. Evidence logs in `/home/xdhb2564/northstream-epg-test/`. The test cron job was removed afterwards; the two pre-existing cron jobs were untouched.
- **Fallback (modular, preserved regardless): third-party XMLTV files** — epgshare01, epg.pw, open-epg, i.mjh.nz (FAST). The EPG module accepts either a grabber-produced file or a fetched file through the same interface, so swapping the source does not change the app or the API.
- **One EPG source per playlist/guide.** The M3U `tvg-id` (and the app's internal channel ID mapping) must equal the XMLTV `<channel id>` *exactly* for that source. Numeric epg.pw IDs, `.us2`/`.ca2` suffixes and open-epg display-name IDs are mutually incompatible — NorthStream stores the mapping in `epg_mappings` and rewrites IDs to match the chosen source. This matching is the binding constraint on EPG coverage.
- **Recommended fallback files** (measured 22 Sep 2026; re-verify live in Phase 2): open-epg CA (`canada.xml.gz`, 2.5 MB gz, 863 ch); epgshare01 CA2 (6.4 MB gz, 696 ch); epgshare01 US2 (6.4 MB gz, 766 ch); epg.pw US (20.5 MB gz, 161 MB uncompressed — never parse in one PHP request); i.mjh.nz for FAST.
- **Do not use `iptv-org.github.io/epg/guides/…` URLs** as a default. They are reported dead since 2023 (one secondary source, not live-verified). Live-check one such URL in Phase 2 before citing it as fact.
- **Processing:** cron fetch → gunzip to disk → parse with a streaming reader (`XMLReader`, never load a whole guide into DOM) → keep only NorthStream's curated channels → emit a subset XMLTV (`.xml.gz`) and the API EPG payload. Refresh daily; guides cover roughly 3–4 days ahead.
- **Timestamps:** always write full 14-digit timestamps with an explicit offset (`start="20260618200000 +0000"`). Never rely on a player's timezone guess.
- **Missing-guide reporting:** the dashboard reports channels with no EPG mapping, per source, so coverage gaps are visible instead of silent.

## 11. M3U / XMLTV export (secondary)

Retained for compatibility and as a fallback output. It is no longer the product's purpose.

- Static files, generated by cron: `/playlists/ca.m3u`, `/playlists/us.m3u`, `/playlists/all.m3u`; `/epg/ca.xml.gz`, `/epg/us.xml.gz`. Served as files; nothing is generated on a client request.
- Attributes (de facto TiviMate conventions — no official public spec exists): `#EXTM3U url-tvg="…"`, `#EXTINF:-1 tvg-id="…" tvg-name="…" tvg-logo="…" group-title="…"`, stream URL on the next line. `tvg-id` must match the XMLTV `<channel id>` for the chosen EPG source (§10). `group-title` becomes channel groups. `tvg-shift` only where a channel genuinely needs it.
- **No catch-up attributes.** Free public streams essentially never offer catch-up; adding `catchup=` attributes cannot invent an archive.
- **Per-stream headers:** streams requiring a `Referer`/`User-Agent` are usable in the app (which can send headers) but are dropped from the M3U export by default, since a plain M3U cannot convey them.
- **Secure endpoint:** playlist URLs may carry an optional rotatable token (`?token=…`).
- **Stream formats:** HLS `.m3u8` and MPEG-TS `.ts`/extensionless are the norm; plain MP4 also plays (VOD entries). `#EXTVLCOPT` / `#KODIPROP` lines are ignored by most M3U players — DRM-protected streams will not play via plain M3U.

## 12. VOD strategy (revised — app-native)

- **The app gives VOD a real UI.** Movies browser with posters, details and playback; series browser with seasons, episodes and continue-watching. M3U VOD stays flat (no posters, no seasons) and is only the secondary export.
- **Only Internet Archive / Library of Congress direct MP4s** as catalogue entries at launch. Direct URL form: `https://archive.org/download/{identifier}/{filename}` (302 to a storage node, HTTP Range supported). Metadata via the Archive's `advancedsearch.php` and `metadata/{identifier}` APIs; poster via `services/img/{identifier}`. Prefer `h.264`/`MPEG4` `.mp4` first.
- **Per-title licence check.** `licenseurl` is asserted by the uploader, not checked by the Archive. US public domain ≠ Canadian public domain. Do not bulk-assert legality; record the asserted licence per title and exclude anything doubtful.
- **FAST VOD is not available as direct links.** Pluto/Tubi/Plex on-demand is in-app only, Widevine DRM, geo-blocking by IP, session tokens/JWT manifests, dynamic ad insertion. There is no stable, openly linkable per-title URL. Link out to the official apps only.
- **Series data model:** `vod_items` carries `series_name`, `season`, `episode` and `content_type` (movie/series/documentary) so the app can group episodes into seasons without a second catalogue.

## 13. Stream health checking (no FFmpeg)

PHP cURL only — no ffmpeg, no binaries. Each check is cheap and bounded; the queue is chunked across cron runs.

| Check | How | Expected | What failure means |
|---|---|---|---|
| Reachability | `HEAD` or small `GET`, short timeout, follow redirects | HTTP 200 (or 302 → 200) | 403/404 = refused/missing; 451 = geo-blocked |
| Content-Type | Response headers | `.m3u8`: `application/vnd.apple.mpegurl`; `.ts`: `video/mp2t`; `.mp4`: `video/mp4` | `text/html` on a playlist URL = login page, geo-block or error page masquerading as 200 — a 200 with an HTML body is still a failed playlist |
| Playlist syntax | `GET` first KBs, check body | Starts `#EXTM3U`; media playlist has `#EXT-X-VERSION`, `#EXT-X-TARGETDURATION`, `#EXTINF`; VOD has `#EXT-X-ENDLIST` | Not a playlist at all |
| Master vs media | Parse `#EXT-X-STREAM-INF` lines | Master lists variant URLs; fetch the first variant | Dead variant = dead stream even if the master loads |
| Segments | Resolve relative URLs; `HEAD`/Range-GET first 1–2 segments | 200/206, `video/mp2t` or `video/mp4` | Playlist loads but no media |
| Encryption keys | `#EXT-X-KEY` URI reachable | 200, `application/octet-stream` | DRM/encrypted — will not play without a key the player cannot fetch |
| Byte ranges / seeking | `Range: bytes=0-99` | `206 Partial Content` | `200` = server ignores ranges; seeking/startup degraded |
| Redirects / scheme | Final URL after redirects | `https://` | Redirect to login or `http://` |

**Design rules:** chunk the queue (N streams per cron run, state in MySQL); short timeouts (5–10 s); `CURLOPT_RANGE`/HEAD-only where possible; cache results; never check on a client request. Use a **rolling health score**, not a binary live/dead flag — one check is a snapshot and streams flap.

**Honest limits (state these in the product, not just in docs):**
- **No decode:** codec, resolution, frame rate, audio presence, black/frozen frames, A/V sync, actual bitrate — all need ffmpeg/ffprobe or a real player.
- **No DRM verdict:** Widevine/FairPlay/PlayReady streams return valid playlists/segments but will not play via M3U (and may not play in the app without the DRM stack).
- **Geo is vantage-point dependent:** a check from the shared host's (often US datacentre) IP says nothing about playback from a Canadian residential IP, and vice versa. Some services return empty results from cloud IPs while working residentially.
- **Tokens expire:** signed/JWT URLs that work at check time may be dead minutes later; ad-stitched streams change per request.
- **HEAD is often rejected:** many CDNs return 405 or ignore HEAD — use a small Range GET instead, and treat "HEAD failed, Range GET succeeded" as healthy.

## 14. Security requirements

### Backend
- **Admin authentication:** login required for every admin page and endpoint; passwords hashed with `password_hash()` (bcrypt/argon2); sessions with `httponly` + `secure` cookies, session ID regenerated on login; idle timeout; failed-login throttling.
- **CSRF protection:** token on every state-changing form and action.
- **Input validation and SQL injection protection:** PDO prepared statements everywhere; strict validation on every input (URLs, IDs, file names); output escaping on every admin-rendered value.
- **Rate limiting:** on the public API (per-IP, generous) and on login (strict).
- **HTTPS only.** Admin over HTTPS; `Secure` cookies; no mixed content.
- **Protected administration endpoints:** admin lives under a non-obvious path on the subdomain; config and credentials outside the web root; no database credentials in the repository; no public administrative API.
- **Secure configuration:** secrets in a config file outside the web root, never committed; error display off in production; errors logged, not shown.
- **API:** read-only, versioned (`/api/v1/`), served over HTTPS; the app uses a read-only token that is treated as public knowledge (§14, API authentication model); tokens rotatable from the admin; abuse logged and rate-limited. The version manifest is served over HTTPS with SHA-256 hashes and signer fingerprints (§9.2).
- **Logging:** every admin action and every job run is logged with user, action and result.

### API authentication model — secrets in an APK are not confidential
- **Threat model:** anything embedded in an APK (an API token, a key, an endpoint) can be extracted by decompiling the app. **No secret embedded in the APK is treated as confidential.**
- **Consequence for the public API:** the app's token grants read-only access to already-public data only (channel listings, EPG, VOD listings, version manifest). A leaked token buys an attacker nothing more than any user of the app already has: no writes, no admin functions, no user data (there is none), no privileged operations. The API is designed so that full public knowledge of the token is harmless.
- **Rate limiting and abuse controls** (per-IP limits, request caps, abuse logging) are the real protection for the public API — not token secrecy.
- **Strict separation:** administrative functions live on a separate path (`/admin/…`) with session-based admin authentication, CSRF protection and no shared code path with the public API. The app token is never accepted on an admin endpoint, and admin credentials are never embedded in the app. The public API has no write endpoints at all in v1.
- **Secrets outside the document root:** API tokens, admin credentials and any signing material live in configuration outside the public document root, never in the repository and never in the app.

### Application
- **No credentials in the app.** The app holds only a read-only API token, never database credentials, admin passwords or signing keys. The release keystore never leaves the build machine.
- **Update validation:** SHA-256 check before any install (§9.2); updates only over HTTPS, only from the subdomain.
- **Parental PIN:** stored on-device only (hashed), never sent to the backend; a forgotten PIN resets by clearing app data, not by a backend call.
- **No user tracking.** No analytics, no accounts, no viewing data sent to the backend. Backup/restore is a local file the user controls.

## 15. Dependency list

### Backend (PHP 8.3, MySQL/MariaDB, WHC shared hosting)
| Dependency | Version / source | Licence | Purpose |
|---|---|---|---|
| PHP | 8.3 (verified) | PHP License | Application runtime |
| MySQL / MariaDB | (check in Phase 2) | GPL (server) | Canonical database |
| PHP cURL | bundled | — | Upstream fetching, health checks |
| PHP zlib / `gzopen` | bundled | — | Reading `.xml.gz` guides |
| PHP PDO | bundled | — | Database access (prepared statements) |
| PHP `XMLReader` | bundled | — | Streaming XMLTV parsing |
| Node.js (cPanel selector) | 18.20.8 (recommended) | MIT | iptv-org EPG grabber feasibility test only (§10) |
| iptv-org data (API/JSON) | github.com/iptv-org | Unlicense / CC0 | Channel/stream/guide data |
| Internet Archive APIs | archive.org | Per-item | VOD catalogue metadata |
| EPG files (fallback) | epgshare01 / epg.pw / open-epg / i.mjh.nz | Not stated — pass-through only | Fallback guide data |

### Android TV application (Kotlin)
| Dependency | Version / source | Licence | Purpose |
|---|---|---|---|
| Kotlin | (current stable) | Apache-2.0 | App language |
| Jetpack Compose for TV + Leanback | (current stable) | Apache-2.0 | TV UI, D-pad navigation |
| Media3 ExoPlayer | (current stable) | Apache-2.0 | HLS/MP4 playback |
| OkHttp / Retrofit | (current stable) | Apache-2.0 | Backend API client |
| Room | (current stable) | Apache-2.0 | On-device cache (channels, EPG, VOD, favorites) |
| DataStore | (current stable) | Apache-2.0 | Settings, PIN, personalization |
| WorkManager | (current stable) | Apache-2.0 | Background content refresh |
| AndroidX TV libraries | (current stable) | Apache-2.0 | TV components |
| Gradle / Android SDK | Gradle 8.7, JDK 17 (already in use for GOAT Launcher) | Apache-2.0 / GPL+CE | Build toolchain |

### Tools and services
| Item | Notes |
|---|---|
| Android Studio | App development (same toolchain as GOAT Launcher v2) |
| WHC cPanel / Terminal | Hosting management, Node selector, cron |
| Git | Version control for NorthStream code (public GitHub repository — MIT licence) |
| Downloader code | First-install distribution of the APK (same path as GOAT Launcher) |
| No paid services | No recurring paid service is required by this architecture. TiviMate is a benchmark only; the owner does not need to buy it. |

## 16. Hosting-specific implementation strategy

### Subdomain and isolation
1. Create the subdomain `northstream.goat-tees.ca` in cPanel (own document root, e.g. `/home/xdhb2564/northstream.goat-tees.ca/` — separate from `public_html`).
2. Create a dedicated MySQL database and user for NorthStream (name to be set in Phase 2). No shared credentials with WordPress.
3. Install an SSL certificate for the subdomain (WHC provides free SSL; confirm it covers the subdomain).
4. Place the backend config file **outside** the subdomain web root. Admin credentials and API tokens live there, never in the repository.
5. No NorthStream file in the GOAT-TEES site tree; no NorthStream link on any public GOAT-TEES page.

### Node.js (cPanel selector)
1. Use "Setup Node.js App" (CloudLinux selector), version 18.20.8 (recommended), application mode Production, in an isolated directory under the subdomain.
2. The selector's Node binary is used for the EPG grabber test (§10) — cron calls the selector's Node path, not the plain shell `node` (which is not on the PATH).
3. No Node app runs as a web server for NorthStream. Node's only job is the scheduled grabber; everything user-facing is PHP.

### Cron (chunked and resumable)
1. One cron job per task (import, health check, EPG, generate, maintenance), each calling CLI PHP with the job name.
2. Every job reads its queue/state from MySQL, processes a bounded chunk, checkpoints, and exits. A run that is interrupted resumes from the checkpoint — it never restarts from zero.
3. Minimum interval is 1 minute; daily/hourly schedules are plenty. Stagger jobs so they do not overlap (health checks overnight, imports early morning, EPG daily).
4. No cron email is set today — set one (or log to file) so failed jobs are visible.

### Deployment
1. Backend deploys by file copy to the subdomain docroot + database migrations run in order (each migration recorded in a `migrations` table).
2. The app deploys as a signed release APK hosted on the subdomain; first install via Downloader code; later installs via the in-app updater (§9.2).
3. The release keystore is created once, stored with 0600 permissions, backed up by the owner — it is the only way to sign updates that install over the current build (same rule as GOAT Launcher v2).
4. Staging: test backend changes on the subdomain itself behind the admin (no public traffic in v1), and test the app on the owner's Fire TV before any version is marked `is_current`.

### 16.5 Recovery and version control — established before the first production milestone
- **Git repository:** NorthStream code lives in a public GitHub repository under the MIT licence. Every change is committed with a message; releases are tagged (`v1.0.0`, `v1.1.0`, …). The repository contains no secrets, no keystore, no credentials.
- **Documented build environment:** a `BUILD-ENV.md` records the exact toolchain (JDK version, Gradle version, Android Gradle Plugin, Kotlin version, Android SDK packages, Node version for the grabber) so a build is reproducible from the repository alone. The build environment is verified by a clean-checkout build before the first production milestone.
- **Database and backend backup:** scheduled backups (JetBackup full-account backup plus a scheduled `mysqldump` of the NorthStream database to a location outside the web root), with a documented restore procedure. A restore is **tested** before the first production milestone — an untested backup is not a backup.
- **Versioned APK archives:** every release APK is archived with its version name/code, SHA-256, signer fingerprint, changelog and date, in a versioned directory on the host (outside the public web root, except the current release served for updates) and in the owner's local archive. The manifest history in `app_versions` matches the archive.
- **Signing-key backup and recovery:** the release keystore is backed up encrypted in two owner-held locations, with written recovery instructions (where the keystore is, where the password is held, how to restore it to a build machine, and what to do if it is lost — see §9.2). The backup is verified (a test signing with the restored keystore) before the first production milestone.

## 17. Implementation plan — revised Phases 2–10 (one coordinated project)

**Gate rule: do not start Phase 2 until this finalized plan has been approved by the owner.** Each phase has an exit test; do not advance until it passes. The app and backend are built together — a backend feature with no app surface, or an app feature with no backend data, does not count as done.

### Phase 2 — Foundation (backend + app playback foundation)
- **Goal:** working backend skeleton, working app skeleton, and a channel playing on the real Fire TV.
- **Backend deliverables:** subdomain `northstream.goat-tees.ca` created and isolated (§16); database schema (§5) created; admin login (one admin user, hashed password); dashboard shell showing real counts (zeros at first); settings page; structured logging; `SOURCES.md`, `LICENSE` (MIT) and `LICENSES.md` files; read-only API v1 skeleton (channels endpoint, version endpoint) with the authentication model of §14; stream approval boundary implemented (imported streams default unapproved/disabled; API serves approved-only); public GitHub repository created; `BUILD-ENV.md` written and a clean-checkout build verified; database and backend backup procedures in place with a tested restore; release keystore created with encrypted backup in two owner-held locations and written recovery instructions (§16.5).
- **App deliverables:** project created (Kotlin, Compose for TV, Media3, targetSdk 34); home screen skeleton; ExoPlayer playback of a hardcoded test stream; API client fetching the channel list from the backend; on-device cache (Room); player built with the Anti-Freeze / Playback Stability Engine (§8.1) from the start — buffer profiles with Balanced default, stall detection, recovery ladder, backoff retry, network-change recovery, diagnostics log; launcher lifecycle handling (§8.4) — singleTask, state saved on pause and restored on resume, no stock-launcher assumptions, no CATEGORY_HOME filter.
- **EPG feasibility test:** run the §10 grabber test in the cPanel Node environment and record pass/fail. (This test runs in Phase 2; its result decides the production EPG path. It does not block the playback foundation.)
- **Exit test:** the app installs on the reference device (Hisense 55E6SF Fire TV, §8.2), launches from the custom launcher (GOAT Launcher v2) and returns to it via Home, fetches the (initially empty/small) channel list from the backend API, and plays a test channel end-to-end. App launch, D-pad navigation and channel switching are measured on the device and recorded. No channel data is faked. The EPG test result is recorded either way. Recovery and version control (§16.5) are in place before the milestone counts.

### Phase 3 — Channel database, source management, importers, duplicate detection (backend) + favorites, sources, channel management (app)
- **Goal:** a real curated catalogue in the app, manageable in the admin.
- **Backend deliverables:** iptv-org API importer (cron, chunked: fetch `channels.json`/`streams.json`/`logos.json`/`blocklist.json`, filter CA/US + English, join on ID); imported streams default to unapproved/disabled and require a documented basis in `stream_approvals` before the API serves them (§6); source management (add/disable/enable, status, attribution, approval workflow in `source_approvals`); manual channel add/edit; duplicate detection queue; merge/exclude/prioritise in the admin. FAST sources stay out until individually approved (§6.3).
- **App deliverables:** channel rows by category/source; favorites (add/remove, favorites row); channel management (hide, reorder, local display rename); source enable/disable in settings.
- **Exit test:** import completes across cron runs; CA/US counts are real; duplicates are flagged, not silently merged; blocklisted and NSFW channels are absent; the app shows the catalogue with working favorites and hiding.

### Phase 4 — Stream auditing, validation, status tracking (backend) + search (app)
- **Goal:** every stream has a health record; the app can find any channel.
- **Backend deliverables:** health-check worker (§13) with a chunked MySQL queue; per-stream status, last-checked timestamp, fail count, rolling score; failed-check tracking and retry scheduling; manual "test now" per stream; Source Health dashboard.
- **App deliverables:** search across channels (and VOD titles once Phase 7 lands); recent searches.
- **Exit test:** a full pass over the curated set completes across cron runs; known-dead streams are flagged failed; the dashboard numbers match the database; search finds channels by name on the TV.

### Phase 5 — EPG import and guide generation (backend) + EPG grid (app)
- **Goal:** a working guide for the curated channels, in the app.
- **Backend deliverables:** production EPG path per the §10 test result (grabber or fallback files); cron fetch + streaming `XMLReader` parse; subset to curated channels; `epg_mappings` table and admin mapping UI; guide API payload + subset XMLTV (`.xml.gz`) export; missing-guide reporting.
- **App deliverables:** EPG grid (now/next, programme details, logos), fed from the backend EPG API and cached on-device.
- **Exit test:** the guide in the app matches the backend data for the chosen source; `tvg-id` alignment is verified, not assumed; guide refreshes daily without a timeout.

### Phase 6 — Playback hardening, player settings, content refresh, in-app updating
- **Goal:** the app is a reliable daily player that keeps itself current.
- **Backend deliverables:** API caching and rate limiting hardened; version manifest endpoint live (`app_versions`); M3U/XMLTV static export (secondary) live.
- **App deliverables:** player settings (audio/subtitle tracks, aspect, buffer/retry); content refresh on launch + background (WorkManager, best-effort); in-app update screen (§9.2) — check, download, SHA-256 validate, signature validate, install; playback error recovery and retry; playback stability tuning: buffer profiles measured on the real TV (buffering frequency, recovery time, memory use, stability) and the Balanced default confirmed or adjusted on evidence (§8.1); early 2-stream MultiView feasibility probe (§8): two simultaneous ExoPlayer instances on the real Fire TV, measuring memory, decoder behaviour, navigation, audio selection and stability, with the results recorded — this probe sets the evidence-based limit for Phase 9; it does not ship the feature yet. Startup behavior setting (default Off, legitimate BOOT_COMPLETED receiver, fallback documented — §8.3).
- **Exit test:** on the owner's Fire TV — a channel plays, the guide populates, content refreshes, and a test update is detected, downloaded, validated and installed from the update screen. The 2-stream probe results are recorded with measurements. Stability measurements are recorded; no anti-freeze performance is claimed beyond what was measured (§8.1). Custom-launcher transitions are tested: launch from GOAT Launcher, Home returns to it, reopen with playback recovery, and the startup setting interplay (§8.4). Any player behaviour TiviMate has that NorthStream lacks is documented, not assumed.

### Phase 7 — VOD catalogue + parental controls + backup/restore + personalization
- **Goal:** VOD in the app, plus the settings features that make it personal.
- **Backend deliverables:** `vod_items` populated from the Internet Archive API (chunked import); metadata, per-title licence recorded; last-validated tracking.
- **App deliverables:** VOD movies browser (posters, details, playback); parental controls (PIN, locked categories/channels); backup/restore (single JSON file, export/import); personalization (themes, layout, clock/date format); VPN Connection Monitor (status indicator + detailed VPN/network status page in Settings — §8.3).
- **Exit test:** the catalogue contains only titles with a recorded, plausible licence; no FAST VOD entries; no title asserts Canadian public-domain status without a check; PIN locking works; a backup file restores favorites and settings on a fresh install.

### Phase 8 — Series + Xtream-style VOD structure (app) — VOD output decision
- **Goal:** series with seasons and episodes, and a recorded decision on VOD delivery format.
- **Backend deliverables:** series grouping in `vod_items` (series/season/episode); API endpoints for series browsing.
- **App deliverables:** series browser (seasons, episodes, continue-watching position).
- **Exit test:** a series plays episode by episode with position remembered; the VOD delivery format decision is recorded in the plan.

### Phase 9 — MultiView + catch-up (gated)
- **Goal:** the two gated features, only if the gates pass.
- **MultiView gate:** builds on the Phase 6 early probe. 2 simultaneous streams must perform acceptably on the owner's Fire TV (memory within limits, decoders sustain both streams, D-pad navigation works, audio selection works, no stutter or crash over a sustained session). 3–4 streams are tested only after 2 passes, and only promised with their own evidence. If 2 fails, MultiView is cut, not shipped broken.
- **Catch-up gate:** only sources that actually provide an archive/catch-up URL get the feature. If no approved source provides one, catch-up is documented as unavailable, not faked.
- **Exit test:** each feature passes its gate on the real TV with recorded evidence, or is recorded as cut with the reason.

### Phase 10 — Recording (gated) + automation + security audit + performance audit + documentation + deployment
- **Goal:** prove the system is safe, fast enough, documented and deployable — and settle recording honestly.
- **Recording gate (explicit hardware-tested milestone):** on the owner's actual Fire TV, prove each of: storage permissions granted and working; recording an unencrypted HLS stream to local storage; scheduled recording (start/stop on time, including when the app is backgrounded, within Fire OS limits); interruptions (notifications, sleep/wake, app restart mid-recording); storage management (space checks, cleanup of old recordings, behaviour when storage is full); playback of a completed recording. **Recording is not considered complete until this evidence is provided.** If Fire OS background limits or storage make it unsustainable, recording is cut with the reason recorded.
- **Backend deliverables:** cron definitions for all jobs; every job optional and configurable; job state and history visible; failure alerts in the dashboard; a full daily cycle runs unattended.
- **Audit deliverables:** security review against §14 (auth, CSRF, injection, config, API, update validation, PIN storage); performance review (cron run times, memory, guide sizes, API response times, app startup and channel-change latency); licence audit (`LICENSES.md` complete); user documentation (admin guide, source guide, takedown process, app user guide); deployment checklist; the VPS/worker seam (§4.7) documented for future use.
- **Exit test:** clean audit with findings fixed or recorded; docs complete; deployment reproducible from the repository alone; the app's v1.0 is marked `is_current` only after the Fire TV acceptance run (§18).

## 18. Milestone acceptance criteria

The owner's standing principle applies to every milestone: **we do not sign off because the task finished; we sign off because the evidence proves it passed.** Each milestone below needs its named evidence before it counts.

| Milestone | Acceptance evidence |
|---|---|
| M1 — Phase 1 finalized | This document approved by the owner. No code started. |
| M2 — Playback foundation (Phase 2) | App installed on the reference device (Hisense 55E6SF Fire TV, §8.2); launched from the custom launcher (GOAT Launcher v2) and returns to it via Home; channel list fetched from the backend API; a test channel plays end-to-end. Launch, navigation and channel switching measured on the device. Player implements the Anti-Freeze / Playback Stability Engine (§8.1) with the Balanced profile as default; no anti-freeze performance is claimed without measurement. EPG grabber test result recorded (pass or fail, §10). Recovery and version control in place (§16.5): private Git repo, documented build environment with a verified clean-checkout build, tested database/backend restore, versioned APK archive started, signing key backed up with written recovery instructions. Approval boundary enforced: no unapproved stream is served by the API. |
| M3 — Catalogue live (Phase 3) | Real CA/US channel counts in the admin and the app; favorites/hide/reorder working on the TV; blocklist/NSFW exclusion verified by query, not by claim. |
| M4 — Health proven (Phase 4) | A full health pass completed across cron runs; known-dead streams flagged; search works on the TV. |
| M5 — Guide live (Phase 5) | EPG grid on the TV matches the backend guide for the chosen source; daily refresh completes without timeout. Grabber acceptance proven where applicable: execution through the selector and cron, retrieval, processing, output, persistence, recovery, and resource use within limits (§10). |
| M6 — Self-maintaining player (Phase 6) | Content refresh + in-app update (detect → download → validate → install) demonstrated on the real TV. Playback stability measured on the real TV (buffering frequency, recovery time, memory use, stability) with results recorded; buffer profiles confirmed or adjusted on that evidence (§8.1). Startup behavior setting present (default Off), preserved across updates, fallback documented (§8.3). Custom-launcher transitions tested: launch from GOAT Launcher, Home return, reopen with playback recovery, startup interplay (§8.4). |
| M7 — VOD + personal (Phase 7) | VOD browser plays an Archive title; PIN locking works; backup file restores on a fresh install. VPN monitor shows Connected / Not Connected / Unknown correctly on the reference device, with the Settings status page; no provider or location claimed without reliable evidence (§8.3). |
| M8 — Series (Phase 8) | A series plays episode by episode with position remembered. |
| M9 — Gated features (Phase 9) | MultiView and catch-up each pass their gate on the real TV with recorded evidence, or are recorded as cut with reasons. MultiView limits are evidence-based: 2-stream probe results from Phase 6, and 3–4 streams only with their own passing test. |
| M10 — v1.0 (Phase 10) | Recording gate settled with evidence (storage permissions, recording, scheduling, interruptions, storage management, playback on the real Fire TV) or cut with reason; security + performance + licence audits clean or recorded; docs complete; v1.0 marked current after a Fire TV acceptance run. |

**Testing gate (all phases):** install on Fire OS 14? Recognised and launchable? Playback works? D-pad navigation works throughout? App discovery/launch of the app itself? Stability across sleep/wake and reboot? A feature is not done until it has been tested on the owner's real Fire TV — never assumed from documentation.

## 19. Risks and limitations (documented, not hidden)

1. **Upstream fragility.** FAST playlists can be DMCA-removed without notice; volunteer EPG hosts can disappear; iptv-org streams die constantly. The system degrades gracefully (flag, don't crash) and never presents third-party streams as its own.
2. **EPG `tvg-id` matching is the binding constraint.** Guide coverage is limited by ID alignment, not by data availability. Expect partial coverage at launch.
3. **No playability proof.** Without ffmpeg, "healthy" means "reachable and shaped like a playlist", not "plays". Say so in the product.
4. **Geo-blocking is vantage-point dependent.** Host-side checks cannot prove playback from the user's home IP.
5. **Legal exposure is real but bounded.** Licences on data do not licence content. The blocklist, takedown path, attribution file, per-source FAST approvals and per-title VOD licence checks are permanent features. Canadian vs US public-domain status differs per title.
6. **Shared-hosting caps.** Cron granularity, execution time, memory and bandwidth bound job sizes. Large guides (epg.pw US, 161 MB uncompressed) must be chunked or avoided. CloudLinux may interrupt long Node runs — the §10 test exists to find out.
7. **TiviMate is closed-source with no official spec.** All conventions are de facto. TiviMate is a benchmark, not a dependency, so this risk is bounded — but do not quote TiviMate prices (sources disagree).
8. **No ready-made app exists to fork.** The Android TV app must be written. That is the opportunity and the risk: budget phase by phase, and prove playback on the real TV before expanding features.
9. **Fire OS limits.** Background work (WorkManager) is constrained on Fire TV; storage is limited; "Install unknown apps" permission is required for self-updates; MultiView and recording are performance- and policy-gated on the real device. Each is a test, not an assumption.
10. **Recording and catch-up may not survive their gates.** Both are marked gated for a reason. If either fails on the real device or no source supports it, it is cut with the reason recorded — not shipped half-working.
11. **Unverified claims to re-check in Phase 2:** the iptv-org prebuilt-EPG 404 claim; Free-TV/IPTV, epgshare01, epg.pw, open-epg and i.mjh.nz licences; the CA slice channel count; outbound HTTP from cron. (MySQL version, disk quota and subdomain SSL were verified in Phase 2, 2026-11-28 — see §3.)
12. **Signing key loss is irreversible.** If the release key is lost, no update can ever install over the existing app — users must uninstall and reinstall. The §16.5 backup exists for exactly this reason and is verified before the first production milestone.
13. **An APK secret is not a secret.** Any token embedded in the app can be extracted. The API is designed so a leaked token grants nothing beyond read-only access to public data (§14); if that design ever changes, the auth model must be re-reviewed first.

## 20. Decisions recorded

The 10 decisions in the header of this document are the standing decisions for NorthStream. They supersede the draft plan's direction (M3U-first, MIT/Unlicense recommendation, unverified hosting).

**Phase 2 refinements (owner, 2026-11-28) — also standing:**
1. iptv-org is a discovery and metadata source only; imported streams stay unapproved and disabled until a documented authorization basis exists; import never authorizes (§5, §6).
2. Update security: SHA-256 retained, plus HTTPS, signing certificate continuity, Android package signature validation, release manifest integrity, and a recovery/rollback strategy; signing key handled and backed up per §9.2 and §16.5.
3. Recording is an explicit hardware-tested milestone with evidence on the actual Fire TV (§8, §17 Phase 10, M10).
4. MultiView: two simultaneous streams tested early (Phase 6 probe) with evidence-based limits before 3–4 are promised (§8, §17 Phase 9, M9).
5. API security: secrets embedded in an APK are not confidential; public API is read-only public data with rate limiting; admin and public API strictly separated (§14).
6. EPG feasibility acceptance: the Node grabber test must prove execution via selector and cron, retrieval, processing, output, persistence, recovery and acceptable resource use (§10, M5).
7. Recovery and version control (Git, build environment, backups, APK archives, key backup/recovery) established before the first production milestone (§16.5, M2).

**Anti-Freeze / Playback Stability Engine (owner, 2026-11-28) — mandatory, part of the approved architecture and feature roadmap:**
The native playback architecture includes a dedicated stability engine (§8.1): real Media3/ExoPlayer buffer profiles (Balanced default, Stability, Low Latency), stall/freeze detection, automatic recovery on a controlled ladder, reconnect/retry with capped backoff, network-change detection and recovery, HLS adaptive bitrate where the source supports it, a playback watchdog, transient-error handling, and stability diagnostics and logging. User-configurable with sensible defaults. Early playback testing measures buffering frequency, recovery time, memory use and stability on the actual Fire TV. No anti-freeze performance is claimed without testing.

**Reference-device optimization (owner, 2026-11-28) — mandatory:**
The Hisense 55E6SF Fire TV (Fire OS 14, Android 14, API 34, device ID AFTCU9343B) is the primary NorthStream development, optimization and acceptance-testing device (§8.2). NorthStream is tuned and validated on this actual hardware and operating environment, not on generic Android TV compatibility alone. Fourteen device-specific areas are tested and optimized (launch, D-pad navigation, channel switching, EPG scrolling, hardware decoding, buffer/anti-freeze, memory, network-interruption recovery, audio passthrough, resolution/frame rate, MultiView, DVR/storage, resume/backgrounding, APK install and in-app updates). Real device measurements wherever possible; no arbitrary performance claims or tuning values until tested. Broader Android TV compatibility is secondary and must not compromise the reference device.

**Reference hardware — LOCKED decision (owner, 2026-11-28):**
The primary development and testing device is confirmed as his actual television: Hisense 55E6SF, 55-inch Smart TV — Amazon Fire TV Edition, registered as a Smart TV – Amazon Fire TV Edition in his Amazon device management. NorthStream is optimized primarily for this television and its Fire TV operating environment (§8.2). This decision is part of the NorthStream product requirements.

**VPN Connection Monitor + Startup Behavior (owner, 2026-11-28) — part of the feature roadmap (§8.3):**
1. VPN monitor (Phase 7): visible status indicator (Connected / Not Connected / Unknown) plus a detailed VPN/network status page in Settings, detected via Android `NetworkCapabilities` transport info; VPN connectivity distinguished from plain internet connectivity; refreshed on network change, app resume and monitoring intervals; provider/server location never claimed unless reliably available; an explanation when the status cannot be determined; status monitoring only — no control, disconnection or manipulation of third-party VPN apps.
2. Startup behavior (Phase 6): "Start NorthStream automatically at device startup" setting, default Off, via the legitimate `BOOT_COMPLETED` receiver, with a clear explanation that Fire TV OS may restrict it, a documented fallback, no interference with system startup/launcher/other apps, and the setting preserved across app updates. Both tested on the Hisense 55E6SF reference device.

**Custom launcher compatibility (owner, 2026-11-28) — mandatory, part of reference-device acceptance testing (§8.4):**
NorthStream must launch normally from a third-party/custom launcher and must not require the Amazon stock launcher to function. No hard-coded assumptions that Amazon's stock launcher is the active home; correct handling of launch, resume, return-to-home and activity lifecycle transitions; D-pad navigation keeps working; playback behaves correctly when the user leaves via Home and returns; resources released and restored correctly during launcher transitions; no interference with, overriding or replacement of the user's chosen launcher; startup behavior compatible with legitimate launcher and Fire TV startup mechanisms. Tested on the Hisense 55E6SF from the device's actual custom launcher, GOAT Launcher v2 (Amazon's stock launcher is disabled on that TV): launch from it, return to it, reopen with playback recovery, and the startup-setting interplay.

**Still open (to be settled in Phase 2, not blockers for approval):**
- Database name (e.g. `xdhb2564_northstream`) and the subdomain's document root path.
- App package name (e.g. `ca.goattees.northstream`) and the release keystore (create once, 0600, owner-held backup — same rule as GOAT Launcher v2).
- Whether the first EPG production path is the grabber or the fallback (decided by the §10 feasibility test in Phase 2).
- Which FAST sources to evaluate first (each needs its own approval under §6.3).

## 21. Sources

- Research report: `~/workspace/research_notes/northstream-phase-1-research-20261128-1328/report.md` (full source list inside, §Sources).
- Key sources: https://github.com/iptv-org/iptv, https://github.com/iptv-org/database, https://github.com/iptv-org/api, https://github.com/iptv-org/epg, https://github.com/sparkison/m3u-editor, https://github.com/Threadfin/Threadfin, https://github.com/PeiceOfToast/freetv, https://github.com/Shahrukhalid/nexonic-tv-server, https://wiki.xmltv.org/index.php/XMLTVProject, https://uniplayer.net/docs/specs/m3u/, https://onetvconnect.com/blog/usa-canada-epg-xmltv.
- Hosting verification: cPanel read-only inspection, 2026-11-28 (browser task, WHC Web Hosting Pro, srv49.swhc.ca).
- App stack precedent: GOAT Launcher v2 (~/workspace/goat-launcher-v2/BUILD-NOTES.md, GOAT-Launcher-v2-TESTING.md) — Kotlin, Jetpack Compose for TV, targetSdk 34, Fire OS 14, hosted APK + Downloader distribution, release keystore discipline.
