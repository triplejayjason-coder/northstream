# NorthStream — Build Environment

Documented toolchain so a build is reproducible from this repository alone.
Verified by a clean-checkout build before the first production milestone (M2).

## Android TV application

| Tool | Version | Notes |
|---|---|---|
| JDK | 17 | Same as GOAT Launcher v2 (JDK at `~/workspace/fire-tv-launcher/jdk17`) |
| Gradle | 8.7 | Gradle daemon needs 1024m heap with matching `GRADLE_OPTS` |
| Android Gradle Plugin | 8.5.2 | As used by GOAT Launcher v2 |
| Kotlin | 2.0.20 | |
| Android SDK | (as installed for GOAT Launcher v2) | `compileSdk` / `targetSdk` 34 (Android 14, Fire OS 14) |
| Android Studio | current stable | |
| Dependency closure | `~/workspace/goat-launcher-v2/local-maven-repo/` | Offline closure from the GOAT Launcher v2 build; reuse it rather than re-resolving |

Build command (from the `app/` directory):

```sh
export JAVA_HOME=~/workspace/fire-tv-launcher/jdk17
export GRADLE_OPTS="-Xmx1024m"
./gradlew assembleRelease
```

Release signing uses the NorthStream release keystore
(`northstream-release.keystore`, 0600, in this directory — never committed,
never uploaded to the host). Signing properties live in
`northstream-signing.properties` (0600). See `BACKUP-AND-RECOVERY.md` for the
keystore backup and recovery procedure.

## Backend (PHP 8.3, WHC shared hosting)

| Tool | Version | Notes |
|---|---|---|
| PHP | 8.3.37 (verified in cPanel 2026-11-28) | `memory_limit` 512M; `max_execution_time` 90 web / 0 (unlimited) CLI |
| MySQL / MariaDB | (check in Phase 2) | NorthStream database, own user |
| Node.js (cPanel selector) | 20.20.2 (for the EPG grabber); 18.20.8 is the selector's recommended version but the grabber FAILS on it (`ERR_REQUIRE_ESM` — proven 2026-11-28) | iptv-org EPG grabber only; `node` is NOT on the plain shell PATH; selector paths are `/opt/alt/alt-nodejs{18,20,22}/root/usr/bin/node` |
| Python | 3.6.8 (old) | Available; not a foundation choice |
| ffmpeg | NOT installed | No transcoding, no decode-based validation |

## Notes

- Lint on release builds: GOAT Launcher v2 disabled release lint
  (`lint { checkReleaseBuilds = false }`) because `lint-gradle:31.5.2` was
  missing from the offline closure. Revisit if the closure changes.
- The Gradle resolver does not follow `.module` `available-at` references;
  keep the offline closure intact.
