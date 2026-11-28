# NorthStream

A standalone Android TV application with a PHP/MySQL backend, for free, legally accessible live television and video-on-demand content for Canada and the United States.

- **Product:** native Android TV app (Kotlin, Jetpack Compose for TV, Media3 ExoPlayer). Target: Fire OS 14 (Android 14, API 34) first, standard Android TV second.
- **Backend:** PHP 8.3 + MySQL/MariaDB on WHC shared hosting, subdomain `northstream.goat-tees.ca`, fully isolated from GOAT-TEES.CA.
- **Benchmark:** TiviMate Premium defines the feature bar. NorthStream does not depend on, include, or modify TiviMate.
- **Licence:** proprietary — NorthStream's original code belongs to the project owner. See `LICENSE`. Third-party components keep their own licences; see `LICENSES.md` (created in Phase 2).

## Status

Phase 1 finalized and approved (2026-11-28). Phase 2 in progress — milestone M2 (playback foundation). See `PHASE-2-PROGRESS.md` for the evidence ledger.

## Documents

- `NORTHSTREAM-PHASE-1-ARCHITECTURE-AND-PLAN.md` — finalized architecture and implementation plan (Phase 1 + 7 refinements).
- `PHASE-2-PROGRESS.md` — milestone evidence ledger for Phase 2.
- `BUILD-ENV.md` — documented build environment.
- `BACKUP-AND-RECOVERY.md` — backup and recovery procedures (created in Phase 2).
- `SOURCES.md` — upstream sources, licences and approval status.
- `LICENSE` — proprietary licence for NorthStream's own code.
- `LICENSES.md` — third-party licence record (created in Phase 2).

## Layout (Phase 2)

- `backend/` — PHP 8.3 application (API, admin, importers, generators, cron jobs).
- `app/` — Android TV application (Kotlin, Compose for TV, Media3).
- `docs/` — project documentation.
- `scripts/` — maintenance and deployment scripts.

## Rules (standing)

- No coding or installation beyond what the approved plan authorizes, milestone by milestone.
- Imported streams are unapproved and disabled until a documented authorization basis exists. Import never authorizes.
- No FFmpeg dependency. No scraping, no DRM bypass, no unauthorized redistribution.
- Evidence proves a milestone passed. A finished task is not a passed milestone.
