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

- **Status:** not started — begins after M2.1–M2.3.
- **Evidence:** (pending)
- **Note:** the player includes the Anti-Freeze / Playback Stability Engine (§8.1 of the plan) from the start — buffer profiles (Balanced default), stall detection, recovery ladder, backoff retry, network-change recovery, diagnostics log. No anti-freeze performance is claimed without measurement on the real Fire TV.

### M2.5 First APK installed on the owner's Fire TV

- **Status:** not started.
- **Evidence:** (pending)
- **Note:** install is tested on the reference device — Hisense 55E6SF Fire TV, Fire OS 14, device ID AFTCU9343B (§8.2). First install via Downloader, per the plan. Launch is from the custom launcher (GOAT Launcher v2) and Home returns to it (§8.4).

### M2.6 Playback demo on an authorized test source + M2 evidence report

- **Status:** not started.
- **Evidence:** (pending)
- **Note:** stability is measured in this demo — buffering frequency, recovery time, memory use — on the real Fire TV (§8.1). Launch, D-pad navigation and channel switching are measured on the reference device (Hisense 55E6SF, §8.2).

## Rules

- One milestone at a time. Results are reported for review before advancing.
- No milestone is claimed complete without its evidence.
- NorthStream stays fully isolated from GOAT-TEES.CA.
