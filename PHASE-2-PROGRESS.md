# NorthStream — Phase 2 Progress Ledger

Evidence ledger for Phase 2. A milestone counts only when its named
evidence exists. A finished task is not a passed milestone.

## M1 — Phase 1 finalized (COMPLETE)

- **Status:** approved by the owner, 2026-11-28.
- **Evidence:** `NORTHSTREAM-PHASE-1-ARCHITECTURE-AND-PLAN.md` (finalized,
  10 decisions + 7 refinements). Owner approval recorded in chat 2026-11-28.

## M2 — Playback foundation (IN PROGRESS)

Acceptance (from the plan, §18): app installed on the owner's Fire TV;
channel list fetched from the backend API; a test channel plays end-to-end.
EPG grabber test result recorded (pass or fail, §10). Recovery and version
control in place (§16.5): private Git repo, documented build environment
with a verified clean-checkout build, tested database/backend restore,
versioned APK archive started, signing key backed up with written recovery
instructions. Approval boundary enforced: no unapproved stream is served
by the API.

### M2.1 Isolated hosting environment

- **Status:** COMPLETE (2026-11-28 08:16 CST).
- **Evidence:**
  - Subdomain `northstream.goat-tees.ca` created in cPanel, docroot `/home/xdhb2564/northstream.goat-tees.ca` (separate from public_html). cPanel confirmation: "You have successfully created the new 'northstream.goat-tees.ca' domain…". Subdomain count rose from 4 to 5.
  - SSL verified working: `https://northstream.goat-tees.ca` loads with no certificate warning (LiteSpeed, port 443); independently re-verified by curl (HTTP 200, 1,376 bytes — the default empty-directory listing, as expected for the new empty docroot). Certificate shows Active in cPanel.
  - MySQL database `xdhb2564_northstream` created; dedicated user `xdhb2564_northstream` granted ALL PRIVILEGES on that database only (host: localhost, confirmed in phpMyAdmin as "Server: localhost:3306"). MariaDB 10.11.19 (10.11.19-MariaDB-cll-lve), phpMyAdmin 5.2.3.
  - Config file written at `/home/xdhb2564/northstream-config/config.php` (outside the web root, 282 bytes, permissions 0600) containing host, database name, username and password as a PHP return array. The password is stored only there; it was never shown in chat or in any report.
  - Disk: 2,875.98 MB used total (home 2,804.53 MB; public_html 1,194.05 MB; mail 718.10 MB). WHC client area shows 2.81 GB used of 5 GB plan allowance (~2.19 GB free); cPanel Statistics shows quota as unlimited. Practical limit is the 5 GB plan allowance.
  - Nothing else changed: the goat-tees.ca site, its files and settings were not touched; no WordPress or application was installed; nothing else was created. WHC was already signed in as Jason Johnson, so no Google sign-in step was needed.

### M2.2 Git repo, build environment, backup/recovery, keystore

- **Status:** in progress — local repository and documents established; remote + tested restore pending.
- **Evidence (2026-11-28 08:03 CST):**
  - Git repo initialized in `~/workspace/northstream/` (`main` branch), first commit `51fa69d` ("NorthStream Phase 2 start: project docs, build env, backup/recovery, progress ledger"). Keystore and signing properties verified NOT committed (covered by `.gitignore`, 0600 permissions).
  - Documents written: `README.md`, `LICENSE` (proprietary), `SOURCES.md`, `BUILD-ENV.md`, `BACKUP-AND-RECOVERY.md`, `PHASE-2-PROGRESS.md`.
  - Release keystore created: `northstream-release.keystore`, alias `northstream`, RSA 2048, SHA256withRSA, valid 2026-11-28 → 2054-04-15. SHA-256 fingerprint: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA`. Password in `northstream-signing.properties` (0600, not committed).
  - **Daily database backup — SET UP AND TESTED (2026-11-28 08:46 CST):** directory `/home/xdhb2564/northstream-backups/` (outside web root); script `/home/xdhb2564/northstream-config/backup-db.php` (765 bytes, 0600, `php -l` clean) — reads credentials from config.php at runtime (password is in neither the script nor the cron line); mysqldump with escapeshellarg, gzip-compressed dated dumps, 14-day retention, one log line per run. Cron job daily 02:00 server time: `/usr/local/bin/php /home/xdhb2564/northstream-config/backup-db.php` (PHP 8.3.37), confirmed listed in cPanel Cron Jobs. Test run: `SUCCESS northstream-2026-11-28-1440.sql.gz 488 bytes`, `gzip -t` passes, header confirms a real MariaDB mysqldump of xdhb2564_northstream (10.11.19); log line recorded. Dump is small because the database currently has no tables (0 CREATE TABLE statements) — the mechanism is proven. Pre-existing 23:23 system cron job untouched. Note: the script contents were entered via cPanel Terminal (heredoc) because File Manager showed the config folder as empty and its rows would not click — the same File Manager flakiness seen before.
  - Still owed: private Git remote connection (needs owner's GitHub account authorization); encrypted keystore backup in two owner-held locations with verification by test signing; **tested database restore** (required before M2 counts — an untested backup is not a backup); clean-checkout build verification (needs the app, M2.4).

### M2.3 EPG feasibility test (seven acceptance criteria)

- **Status:** COMPLETE — CONDITIONAL PASS (2026-11-28 09:34 CST).
- **Verdict:** the iptv-org EPG grabber works on this account, but NOT on the recommended Node 18.20.8. It works on Node 20.20.2. Production decision: adopt the grabber on Node 20.20.2 only, with a shallow clone, an output-change/non-zero programme check in the production cron wrapper, and a memory measurement to be closed in Phase 5.
- **Evidence:**
  - Repo cloned to `/home/xdhb2564/northstream-epg-test/epg`, commit 3dfc103f9ec2bf5ca0d0839fe5b262d2f46d104b (2026-11-28). Node paths: 18 = `/opt/alt/alt-nodejs18/root/usr/bin/node` (v18.20.8, npm 10.8.2); 20 = `/opt/alt/alt-nodejs20/root/usr/bin/node` (v20.20.2); 22 = v22.23.5 (checked only).
  - Node 18: `npm install` completed (509 entries) but postinstall (`api:load`) failed and the grab crashed immediately with `ERR_REQUIRE_ESM` (require() of ES Module `@freearhey/core`) — no output (logs: install.log, g1.log).
  - Node 20: `api:load` succeeded; 4-channel test (CNN-West, CBC-MCTV, CTV Drama, CTV Life via tvpassport.com grabber, 1 day) produced `guide.xml` (56K, 4 channels, 104 programmes: 22/45/24/13, all Nov 28 2026), xmllint clean, MD5 01c54c175c9c3bcc017afb46debd1709; grab phase 2s, ~15–30s end to end; npm install ~2 min.
  - Repeat run byte-identical (md5sum -c OK). Malformed channels file: EXIT=1, logged XML parse error, good guide preserved. Missing channels file: NOT detected — logs "found 0 channel(s)", finishes in 0s, guide preserved (production cron must check output changed / programme count non-zero).
  - Cron: one-time job fired Sat Nov 28 10:28:01 EST, fetched all 4 channels, updated guide.xml (MD5 unchanged, xmllint clean); test cron removed afterwards (Delete button would not click; line removed from crontab with grep -v, verified with crontab -l). Pre-existing jobs untouched.
  - Resources: test directory 546M (node_modules 273M, .git 80M, epg/temp 56M, guide.xml 56K). Peak memory NOT measured (/usr/bin/time absent; ps sampling missed the short-lived process) — missing, not failed; to be closed in Phase 5.
  - Criteria: (a) CONDITIONAL PASS (selector + cron proven, Node 20 only); (b)(c)(d) PASS Node 20 / FAIL Node 18; (e) PASS; (f) CONDITIONAL PASS (missing-file caveat); (g) PASS with gaps (memory unmeasured, 546M footprint).
  - Evidence logs in `/home/xdhb2564/northstream-epg-test/` (install.log, g1–g7.log, help.log, apiload.log, cron-grab.log, guide.md5).
  - Side note from the task (no action taken): the WHC product page shows "Evaluating site for migration — may take up to 3 business days" for goat-tees.ca.

### M2.4 Android TV playback foundation (app)

- **Status:** COMPLETE (code + signed APK built and verified, 2026-11-28 15:57 CST). Install on the reference TV and the playback demo are M2.5/M2.6 — still owed.
- **Evidence:**
  - App project at `~/workspace/northstream/app/` (package `ca.goattees.northstream`, version 0.1.0, versionCode 1, minSdk 21, targetSdk/compileSdk 34, leanback required). Files: Gradle setup copied from the proven GOAT Launcher v2 project; `MainActivity` (singleTask, state saved on pause/restored on resume, player released on stop); `BootReceiver` (boots only when the startup setting is on, default Off); `PlaybackEngine` (ExoPlayer + Anti-Freeze engine §8.1); `BufferProfiles` (Balanced 30k/50k/2.5k/5k, Stability 60k/120k/5k/10k, Low Latency 10k/15k/1k/2k — values verified in code); `RetryPolicy` (exponential backoff + jitter, 1 s doubling to 30 s cap, max 8 retries, permanent errors never retried); `ApiClient` (OkHttp, graceful offline handling); `ChannelCache` (SQLite); `SettingsStore` (DataStore); Home/Player/Settings screens (Compose for TV, 10-foot UI, D-pad).
  - Build reproduced by the parent: `./gradlew assembleRelease --offline --no-daemon` → **BUILD SUCCESSFUL in 33s** (45 tasks up-to-date) with the documented command.
  - APK: `app/app/build/outputs/apk/release/app-release.apk`, **8,429,261 bytes**, SHA-256 `b101620533afea8455b8e0c4eceb87ec4e382138967d07ea857ef4a2a8eb7f5a`.
  - Token rebuild (2026-11-28 12:48 CST): rebuilt with `-PnorthstreamApiToken=<token>` (the token is compiled into BuildConfig, never hard-coded in source); **8,429,303 bytes**, SHA-256 `fd313c9fc4bbbb02ce81012d87d2a8fc50572c6baf7c499ee1b91543fdfe8a64`. apksigner VERIFIES; badging re-checked (package/version/targetSdk/leanback); token confirmed present in the dex (2 occurrences). This token build supersedes the pre-token APK (b1016205…) for install.
  - `apksigner verify`: **VERIFIES** (v1 true, v2 true, 1 signer). Signer cert SHA-256 `1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea` — matches the recorded keystore fingerprint exactly.
  - `aapt dump badging`: package `ca.goattees.northstream`, versionCode 1, versionName 0.1.0, sdkVersion 21, targetSdkVersion 34, leanback-launchable-activity MainActivity. **No CATEGORY_HOME** (grep count 0 in badging output; the only occurrence in the source manifest is an explanatory comment).
  - `aapt dump xmltree`: `<queries>` block confirmed with both intents (LEANBACK_LAUNCHER + LAUNCHER); BootReceiver with BOOT_COMPLETED confirmed; merged permissions exactly INTERNET, ACCESS_NETWORK_STATE, RECEIVE_BOOT_COMPLETED — no QUERY_ALL_PACKAGES.
  - Test stream hardcoded: `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8` (public Mux player-test HLS). No iptv-org stream anywhere in the app code (the one grep hit is a comment: "NEVER an iptv-org stream — those are unapproved").
  - Deviations from plan §15 (all deliberate, no new dependency): Room → plain SQLite (`SQLiteOpenHelper`) and Retrofit → OkHttp directly — neither is in the offline closure. Gradle is 8.9 (wrapper), not 8.7 — BUILD-ENV.md corrected. No minification in v0.1.0 (no proven R8 rules set for Compose-for-TV + Media3 yet). Closure addition (build tooling only): `kotlin-stdlib:1.9.23` + `kotlin-reflect:1.9.23` fetched into the shared closure. Stability-profile memory gate is a heuristic (memoryClass ≥ 256 MB) — must be confirmed on the Hisense in Phase 6. BootReceiver caveat: starting an activity from a boot receiver may be restricted by Fire OS 14 background-launch rules — needs the real-TV test.
  - `.gitignore` fixed before committing: the original `app/build/` pattern did not cover the module build dir `app/app/build/` — 673 build intermediates would have been committed. Now `**/build/` + `.kotlin/`; verified by dry run (44 source files only, 0 build outputs).
  - Independent verification by the parent (2026-11-28 10:03 CST): APK size + SHA-256 re-checked (match); `apksigner verify` exit 0, signer cert SHA-256 matches the keystore fingerprint; `aapt dump badging` re-checked (package/version/targetSdk/leanback); CATEGORY_HOME count 0 in the merged manifest; git log shows 016aa99/8792183/e04f27f, working tree clean, no keystore or signing properties tracked; schema.sql defaults re-checked (streams unapproved/disabled, signer_cert_sha256 present).
- **Note:** the player includes the Anti-Freeze / Playback Stability Engine (§8.1 of the plan) from the start — buffer profiles (Balanced default), stall detection, recovery ladder, backoff retry, network-change recovery, diagnostics log. No anti-freeze performance is claimed without measurement on the real Fire TV.

### M2 backend skeleton (PHP 8.3)

- **Status:** COMPLETE and DEPLOYED (2026-11-28 12:45 CST). All four smoke tests pass, verified independently by the parent via curl.
- **Evidence (verified by the parent):**
  - `backend/schema.sql`: all 17 tables from plan §5, InnoDB, utf8mb4, FKs; `streams.status` DEFAULT 'disabled', `streams.approval_status` DEFAULT 'unapproved'; `app_versions.signer_cert_sha256` present.
  - `backend/`: front controller (`public/index.php` + `.htaccess`), `src/` (Config with tolerant key aliases, Db PDO wrapper, Auth session auth with throttling, Csrf, Logger to `logs` table, RateLimiter file-based token bucket), `admin/` (login, dashboard with 10 live PDO counts, settings, logout), `config.example.php`, `DEPLOY.md`, `README.md` — 19 files.
  - API v1: `GET /api/v1/channels` serves only approved+active streams (empty array when none — never faked); `GET /api/v1/version` returns the current `app_versions` row or `{"current": null, "message": "No version published yet"}`. Token via Bearer or `?token=`; 401 without it. No credentials in the repo.
  - **Deploy (2026-11-28, browser task, cloud browser via cPanel proxy):** schema imported via phpMyAdmin (19 queries, 17 tables verified); host config uses aliases (host/database/username/password) — loader normalises, no rename needed; api_token generated on the host and added to the host config; files placed (docroot index.php + .htaccess; src/ → northstream-src/; admin/ → northstream-admin/; index.php paths updated); admin route renamed to /admin-d2d08cfcf80f (16 references, zero old /admin references; live: login page renders, old path returns {"error":"Not found."}); php -l passed on all 14 deployed PHP files.
  - **Two pre-existing server problems fixed during deploy (northstream subdomain only):** (i) the subdomain had no PHP version assigned (no phpversion line in cPanel userdata) — every .php request returned a LiteSpeed 404; set to PHP 8.3 (ea-php83) in MultiPHP Manager for northstream.goat-tees.ca only. (ii) docroot mode 770 and deployed files 660 — LiteSpeed could not serve files or read .htaccess ("[HTAccess] Failed to open .../.htaccess: Permission denied"); chmod 755 docroot, 644 files (755 dirs). Diagnostic test files removed afterwards.
  - **Smoke tests (parent-verified via curl, 2026-11-28):** root → {"service":"NorthStream","api":"/api/v1/"}; channels no token → 401; channels with token → {"channels":[]} (HTTP 200); version with token → {"current":null,"message":"No version published yet"} (HTTP 200); admin login page → 200; old /admin/login → {"error":"Not found."}.
  - **Still owed:** admin-user creation (needs a password chosen by the owner — DEPLOY.md step c).

### M2.5 First APK installed on the owner's Fire TV

- **Status:** APK hosted, install FAILED on the TV — package not registered (2026-11-28 ~15:20 CST). Diagnosis in progress.
- **Evidence:** NorthStream-v0.1.0.apk hosted at https://northstream.goat-tees.ca/NorthStream-v0.1.0.apk (8,429,303 bytes, 0644, SHA-256 fd313c9f… — parent-verified via curl: HTTP 200, hash matches the token build). Downloader code 8400824 (aftv.news/8400824). Nothing else changed on the host.
- **Install attempt:** owner reports the APK appears to go through the Downloader install flow but the package is nowhere afterwards — not in GOAT Launcher v2, not in Settings → Applications → Manage Installed Applications.
- **Manifest forensics (parent, 2026-11-28):** package ca.goattees.northstream v0.1.0/1; MainActivity exported=true with BOTH ACTION_MAIN + CATEGORY_LEANBACK_LAUNCHER and ACTION_MAIN + CATEGORY_LAUNCHER; banner present; permissions INTERNET/ACCESS_NETWORK_STATE/RECEIVE_BOOT_COMPLETED; native code all four ABIs (arm64-v8a, armeabi-v7a, x86, x86_64); minSdk 21/targetSdk 34; signing v1+v2 verified. Differential vs GOAT Launcher v2 (installed fine on this TV): identical required features (leanback required=true, touchscreen not-required, screen.landscape), identical SDK range, identical ABI set, same dynamic-receiver permission pattern. The manifest is NOT the cause — whether the installer completed or silently rejected registration can only be settled by the TV's package-manager output.
  - Additional checks (2026-11-28): `zipalign -c 4` exit 0 (aligned); `apksigner verify --verbose` = Verifies (v1 true, v2 true, v3/v4 false — AGP default); signer cert SHA-256 1e955a14… matches the release keystore. The APK file is fully valid — the cause is in the install step on the TV, not the file.
- **Still owed:** owner runs the ADB diagnostics (Bugjaeger: `pm list packages | grep northstream`, `pm path`, `dumpsys package`, and `pm install -r` on the downloaded APK to capture the exact failure reason) and reports the output. No rebuild until the TV's error is known.
- **Bugjaeger results (owner, 2026-11-28 15:39 CST):** (1) `pm list packages | grep northstream` returned NO match (grep exit 1, shown as `1|`) — **the package is confirmed NOT registered**. (2) `pm install -r` did NOT print Success or Failure — it crashed with a Java exception inside the TV's PackageManagerService (exit 255, Binder trace through IPackageManager$Stub.onTransact / PackageManagerService$IPackageManagerImpl.onTransact). (3) `ls -l /sdcard/Download/ | grep -i north` (owner, 15:42 CST) also returned NO match — **no NorthStream file is in the TV's Download folder at all**. That explains (2): `pm install` was pointed at a file that isn't there. The APK itself has still never been tested by the installer. (4) `find /sdcard -iname '*north*'` (owner, 15:44 CST) returned NOTHING — **no NorthStream file exists anywhere on the TV's storage**. The download never landed (or was deleted after a failed install attempt). Parent re-verified 2026-11-28 15:44 CST: the hosted URL still serves HTTP 200, 8,429,303 bytes; the aftv.news code 8400824 still answers (HTTP 301 redirect, as expected). (5) Owner re-ran the Download check three times (15:50 CST) — still no match. Owner: "It doesn't even install."
- **Code verification (parent, 2026-11-28 15:56 CST):** the code page at go.aftvnews.com/8400824 is a "Redirect: 8400824" page containing the correct APK URL (https://northstream.goat-tees.ca/NorthStream-v0.1.0.apk) — the code is correctly configured and the file serves. The failure is on the TV side, between Downloader and the installer. **Pivot: Chromebook `adb install` route** (download the APK on the Chromebook from the direct URL, `adb connect <TV IP>:5555`, `adb install`) — bypasses Downloader and the on-TV shell entirely and prints the definitive Success/failure reason.
- **Fresh code attempt (parent, 2026-11-28 16:01 CST):** re-creating a code for the same URL returned the SAME code 8400824 — the shortener said "Your URL has already been saved." There is no different code for this URL. The direct URL (https://northstream.goat-tees.ca/NorthStream-v0.1.0.apk) typed into Downloader is the bypass.
- **Diagnostic APK BUILT (2026-11-28 16:06 CST):** minimal app, package ca.goattees.northstream, versionCode 1, versionName 0.1.0-diag, single DiagActivity (exported, ACTION_MAIN + CATEGORY_LAUNCHER only — no leanback, no banner, no BootReceiver, no queries, no permissions, no native code). APK: ~/workspace/northstream/diag-app/app/build/outputs/apk/release/app-release.apk, **8,615 bytes**, SHA-256 `aa69b94c153868ac02f465946f0fbd44193aec4e2f9a7be0b1e35456199a5f60`. Verified: aapt badging (one launchable-activity, no leanback feature), apksigner VERIFIES (signer cert 1e955a14… matches the release keystore), zipalign exit 0. Same existing keystore; no new key. Purpose: isolate whether the install blocker is the app's content or the TV's install path. Hosting + Downloader code next.
- **Diagnostic APK HOSTED (2026-11-28 16:13 CST):** NorthStream-diag.apk at https://northstream.goat-tees.ca/NorthStream-diag.apk, Downloader code 7322576 (aftv.news/7322576). Parent-verified via curl: HTTP 200, 8,615 bytes, SHA-256 aa69b94c… matches the build. NorthStream-v0.1.0.apk untouched (still serving, 8,429,303 bytes). Install test on the TV still owed: if the diag installs, the blocker is in the real APK's content; if it also fails, the blocker is the TV's install path.
- **Diagnostic APK TEST — PASSED (owner, 2026-11-28 16:16 CST):** the diag app INSTALLED via code 7322576 and LAUNCHED — TV photo shows "NorthStream Diagnostic — package registered OK", and GOAT Launcher shows "NorthStream Diagno..." in the app grid. The TV's install path, the Downloader code system, the package name and the signing key ALL work. The blocker is in the real v0.1.0 APK's content (or its 8.4MB download).
- **Native-lib check (parent, 2026-11-28):** all 8 .so files in the real APK are valid ELF, correct bitness per ABI (arm64 64-bit, armeabi-v7a 32-bit, x86 32-bit, x86_64 64-bit), stored deflated (fine with extractNativeLibs=true). Native libs are NOT the blocker.
- **Elimination so far:** leanback feature, banner, BootReceiver, queries, permissions, DYNAMIC_RECEIVER permission, appComponentFactory are all shared with GOAT Launcher v2 (installed fine on this TV) — ruled out as sole causes. Remaining suspects in the real APK: the 4 dex files / 12MB primary dex (Compose + Media3 + OkHttp + DataStore code), the baseline profile (assets/dexopt/baseline.prof), or the 8.4MB download itself.
- **Next:** Chromebook `adb install` of the real APK (download on Chromebook → adb connect → adb install) — bypasses the download and prints the exact install error.
  - Diagnostic APK built and verified (2026-11-28 15:39 CST, held ready — not hosted yet): minimal framework-only app, same package ca.goattees.northstream, versionCode 1, versionName 0.1.0-diag, label 'NorthStream Diag', single MainActivity (exported, MAIN + LAUNCHER and MAIN + LEANBACK_LAUNCHER, no CATEGORY_HOME), no leanback feature, no native libs, no permissions, no receivers. File: `diag/NorthStream-diag-v0.1.0.apk`, 8,780 bytes, SHA-256 5c5108b2…. apksigner VERIFIES; signer cert matches the release key. The real app can install over it (same versionCode, same key). Host it only if the owner picks the diagnostic path — needs his WHC sign-in tap for a Downloader code.

### M2.6 Playback demo on an authorized test source + M2 evidence report

- **Status:** not started.
- **Evidence:** (pending)
- **Note:** stability is measured in this demo — buffering frequency, recovery time, memory use — on the real Fire TV (§8.1). Launch, D-pad navigation and channel switching are measured on the reference device (Hisense 55E6SF, §8.2).

## Rules

- One milestone at a time. Results are reported for review before advancing.
- No milestone is claimed complete without its evidence.
- NorthStream stays fully isolated from GOAT-TEES.CA.
