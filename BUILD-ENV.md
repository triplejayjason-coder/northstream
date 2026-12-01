# NorthStream — Build Environment

Documented toolchain so a build is reproducible from this repository alone.
Verified by a clean-checkout build before the first production milestone (M2).

## Android TV application

| Tool | Version | Notes |
|---|---|---|
| JDK | 17 | Same as GOAT Launcher v2 (JDK at `~/workspace/fire-tv-launcher/jdk17`) |
| Gradle | 8.9 (wrapper) | Proven by the GOAT Launcher v2 build and the NorthStream v0.1.0 build. Earlier notes said 8.7; the wrapper file is ground truth — 8.9. Gradle daemon IPC fails in this VM; builds must use `--no-daemon` with `GRADLE_OPTS` matching `gradle.properties` exactly (see below). |
| Android Gradle Plugin | 8.5.2 | As used by GOAT Launcher v2 |
| Kotlin | 2.0.20 | Gradle 8.9's embedded Kotlin is 1.9.23 — the closure was extended with `kotlin-stdlib:1.9.23` + `kotlin-reflect:1.9.23` on 2026-11-28 (it previously held only 1.9.22) |
| Android SDK | (as installed for GOAT Launcher v2) | `compileSdk` / `targetSdk` 34 (Android 14, Fire OS 14) |
| Android Studio | current stable | |
| Dependency closure | `~/workspace/goat-launcher-v2/local-maven-repo/` | Offline closure from the GOAT Launcher v2 build; reuse it rather than re-resolving |

Build command (from the `app/` directory — the plain form does NOT work in this VM; use exactly this):

```sh
export JAVA_HOME=~/workspace/fire-tv-launcher/jdk17
export GRADLE_OPTS="-Xmx1024m -XX:MaxMetaspaceSize=256m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true"
export GRADLE_USER_HOME=~/workspace/fire-tv-launcher/gradle-home
./gradlew assembleRelease --offline --no-daemon --console=plain
```

Notes: `--offline` (Java HTTPS stalls through the sandbox egress proxy, so every dependency must come from the local closure); `--no-daemon` (the Gradle daemon's IPC fails in this VM); `GRADLE_OPTS` must match `gradle.properties` `org.gradle.jvmargs` exactly or the launcher forks a single-use daemon anyway. The Gradle 8.9 distribution itself was seeded into the wrapper cache with curl. **From-scratch builds (clean checkout, everything compiling at once) OOM in D8 dex merging at the default worker count — even at -Xmx2048m, because the D8 worker heap is independent of GRADLE_OPTS. Add `--max-workers=1` for a clean build (proven 2026-12-01 for the v0.8.0 public-only build: BUILD SUCCESSFUL in 2m 27s). Incremental release builds from the working tree do not need it.**

Release signing uses the NorthStream release keystore
(`northstream-release.keystore`, 0600, in this directory — never committed,
never uploaded to the host). Signing properties live in
`northstream-signing.properties` (0600). See `BACKUP-AND-RECOVERY.md` for the
keystore backup and recovery procedure.

Clean checkout: `app/local.properties`
(`sdk.dir=/home/hatch/workspace/fire-tv-launcher/android-sdk`) is gitignored,
so a fresh clone lacks it and the build fails with no SDK location. Copy it
in as a build-environment input alongside the signing files, or set
`ANDROID_HOME` to that SDK path.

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
