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

- **Status:** in progress — cPanel task running (subdomain + database + SSL).
- **Evidence:** (pending browser task report)

### M2.2 Git repo, build environment, backup/recovery, keystore

- **Status:** in progress — local repository and documents being established.
- **Evidence:** (pending)

### M2.3 EPG feasibility test (seven acceptance criteria)

- **Status:** not started — begins after M2.1 (needs the cPanel Node environment).
- **Criteria:** (a) execution through the selector AND cron; (b) retrieval;
  (c) processing; (d) output generation; (e) persistence; (f) recovery;
  (g) acceptable resource use. All seven must be proven.
- **Evidence:** (pending)

### M2.4 Android TV playback foundation (app)

- **Status:** not started — begins after M2.1–M2.3.
- **Evidence:** (pending)

### M2.5 First APK installed on the owner's Fire TV

- **Status:** not started.
- **Evidence:** (pending)

### M2.6 Playback demo on an authorized test source + M2 evidence report

- **Status:** not started.
- **Evidence:** (pending)

## Rules

- One milestone at a time. Results are reported for review before advancing.
- No milestone is claimed complete without its evidence.
- NorthStream stays fully isolated from GOAT-TEES.CA.
