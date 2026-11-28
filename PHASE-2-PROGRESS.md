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
  - Still owed: private Git remote connection (needs owner's GitHub account authorization); encrypted keystore backup in two owner-held locations with verification by test signing; database backup cron (being set up now — daily mysqldump via a PHP script that reads the config file, so the password never appears in a cron line); clean-checkout build verification (needs the app, M2.4).

### M2.3 EPG feasibility test (seven acceptance criteria)

- **Status:** not started — begins after M2.1 (needs the cPanel Node environment).
- **Criteria:** (a) execution through the selector AND cron; (b) retrieval;
  (c) processing; (d) output generation; (e) persistence; (f) recovery;
  (g) acceptable resource use. All seven must be proven.
- **Evidence:** (pending)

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
