# North Streams — TiviMate-Style Rebuild Progress

**Started:** 2026-12-01
**Status:** BUILD DONE 2026-12-01 ~06:32 — v0.4.0 (versionCode 8) built + signed + verified, committed to main. Awaiting the release step (coordinator): host APK + version.json, verify hosted SHA-256.
**Gate:** Migration 004 deployed + approval workflow verified 2026-12-01 — GATE SATISFIED. Rebuild authorized by the owner (2026-11-30 22:13 sequence: migration 004 → verification → rebuild → user playlists).
**Scope:** TV build ONLY (Android TV / Fire TV). Phone app + web version are separate later steps. Repo stays PRIVATE; no licence choice in this pass.
**Base:** v0.3.0 (versionCode 7, commit b981be5 + migration 004 commit 09fd868). Target: **v0.4.0 (versionCode 8)**.

## Owner-confirmed brief

- Rebuild the Android TV / Fire TV UI in the TiviMate style: TiviMate's settings and features (functionality parity — all of them), but our own modern look, NOT square-shaped boxes. GOAT colours: black, red, white.
- NO literal copy: TiviMate's code/assets cannot be lifted. Reference APK `~/workspace/tivimate-reference/tivimate.apk` (5.3.3) is reference only — do NOT decompile, extract from, or copy anything from it.
- Branding: display name **"North Streams"**, credited **"by Triplejay Marketing Solutions, a Goat-tees.ca open source project"**. Owner-supplied assets in `assets/branding/` (use as-is, never redraw/alter): official logo `north-streams-logo.png`, app icon `north-streams-icon.png`, play button `north-streams-play-button.png`. Owner's images only — NO AI-generated images anywhere.
- Keep the backend contract: live API `GET /api/v1/channels`, `/api/v1/guide`, `/api/v1/sources`. Migration 004 is live — parse `access_class` (all `'free'` today) and `playback_method` (all null today) additively; installed v0.3.0 keeps working.
- Keep intact: v0.2.1 HLS mime-type fix, v0.2.2 stream fallback, anti-freeze engine (§8.1), guide batching (250 channels/batch), timezone-proof guide timestamps, favourites, search, channel management, source toggles, diagnostics.
- User-provided playlists (TiviMate model): user enters playlist/login ON THE DEVICE; stays on the device; NEVER goes into the shared backend catalogue. This is how paid subscriptions work in the app.
- Launchable services: ONLY what NorthStream carries (Pluto TV, Plex, Samsung TV Plus, Xumo Play, iptv-org) + subscriptions the user adds himself. Never claim Netflix, Hulu, Prime Video, etc.
- Reference device: Hisense 55E6SF Fire TV (10-foot UI, D-pad throughout, large readable type).
- Do NOT install anything on the TV — the owner installs himself.

## What this pass adds (TiviMate parity, honest scope)

1. Rebuilt home/guide UI in TiviMate style, modern rounded look, GOAT colours, "North Streams" branding + credit line.
2. Full Settings, TiviMate-style sections: Appearance; Playback (audio/subtitle tracks, aspect ratio, speed, buffer profile Balanced/Stability/Low Latency, decode preference where ExoPlayer allows); TV Guide; Playlists (M3U URL + Xtream Codes login, on-device only); Channel management; Sources; Parental controls (on-device PIN); VPN Connection Monitor (§8.3, status only); Startup Behavior (§8.3, default Off, BootReceiver already exists); Backup/restore (single JSON); Updates (in-app update screen §9 — check/download/SHA-256-validate/install; check reads `version.json` on the host, which ships with this release; missing descriptor = honest "couldn't check", never faked); About (branding credit, version); Diagnostics (kept).
3. Player menu with track/aspect/speed options.
4. 2-stream MultiView PROBE (plan Phase 6): separate screen, guarded by a setting default Off, labelled experimental — ONLY if it can be done without touching the single-stream playback path. Cut it (don't fake it) if it can't be sustained; record the decision here.
5. Services row on home filtering by source (Pluto/Plex/Samsung/Xumo/iptv-org + user playlists).

## Explicitly NOT in this pass

- Recording, catch-up, VOD, series (gated later phases — no menu entries, no fakes).
- Phone app, web version.
- Repo made public; licence choice.
- Backend changes (none needed). No host deploys by the builder.
- Any claim about anti-freeze performance without measurement.

## Work log

| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 00:17 | Coordinator | Ledger created; brief written; builder subagent dispatched. Base verified: v0.3.0 versionCode 7, HEAD 09fd868 (migration 004). Confirmed missing in v0.3.0: no access_class/playback_method parsing, no in-app update screen, no VPN monitor, no backup/restore, no parental controls, no playlists. |
| 2026-12-01 ~00:40 | Builder | v0.4.0 code committed as `181f972` (38 files): models (+access_class/playback_method), SettingsStore extensions, ChannelCache v4 (user playlists), PlaylistStore (M3U + Xtream), VpnMonitor, UpdateManager, BackupManager, PlaybackEngine (speed/aspect/decoder fallback/tracks), rebuilt Home + settings hub + 11 sections, Search, PIN gate, player menu, MultiView probe, branding (official logo/icon/play-button as-is), versionCode 8, backend/public/version.json (sha256 placeholder). |
| 2026-12-01 ~06:32 | Builder | **BUILD SUCCESSFUL** — `./gradlew assembleRelease` (offline, no-daemon) in 2m 28s after 3 compile fixes (Media3 SelectionOverride API, Flow.first() call form, duplicate import). APK: `app/build/outputs/apk/release/app-release.apk` (11,234,491 bytes). SHA-256: `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a`. Signer cert SHA-256 `1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea` — MATCHES the required release key. aapt2: versionCode 8, versionName 0.4.0, label "North Streams". `apksigner verify` exit 0 (only the standard Gradle META-INF .version warnings). APK left in the build output dir (gitignored, NOT committed, NOT copied to host, NOT installed anywhere). |

## Decisions recorded (v0.4.0 build)

- **MultiView: SHIPPED as an experimental probe, not cut.** Separate screen with two independent PlaybackEngine instances (the single-stream path is untouched), guarded by a Settings → Playback toggle default Off, labelled "experimental". Only the audio-focused pane has sound. Engines are stopped in MainActivity.onStop (no decoder held in background). No on-TV evidence yet — the reference-device test is still the owner's step.
- **Decode preference = decoder fallback toggle.** ExoPlayer in this build ships no extension decoders, so "hardware vs software" is not a real choice; the setting honestly exposes what the player can honour — `DefaultRenderersFactory.setEnableDecoderFallback` — and says so in the UI.
- **Backup excludes the parental PIN hash and all playlist definitions/credentials.** A restored forgotten PIN would lock the user out; Xtream passwords must never leave the device in a file. The Backup screen says both exclusions plainly.
- **Updates: no fake checks.** A missing/unreachable version.json shows "couldn't check for updates" with the reason. A descriptor with no usable SHA-256 (e.g. the release-time placeholder) is never downloaded. Download is SHA-256-checked against the descriptor AND signer-checked against the installed app before install is offered.
- **Track selection uses the deprecated `DefaultTrackSelector.SelectionOverride` APIs** (Media3 1.4.1 deprecates them in favour of the `TrackSelectionOverride`-based API). They are functional in 1.4.1; migrate on the next Media3 bump. Recorded as tech debt, not a silent workaround.
- **Appearance: GOAT dark theme is fixed; accent is Red (default) or White only.** Clock format 12h/24h drives the header clock and guide times.
- **Guide hours ahead: 6h (default) / 12h / 24h.** The 250-channel batching and timezone-proof timestamps from v0.3.0 are unchanged; playlist channels are never sent to the guide endpoint (they have no guide).
- **Services row labels verified against the live API 2026-12-01** (source ids `plex-ca`, `xumo-play`, `samsungtvplus-ca`, `iptv-org`, `pluto-tv-ca` mapped to Plex / Xumo Play / Samsung TV Plus / iptv-org / Pluto TV). No other service is named anywhere in the app.
- **Nothing from the brief was cut.** Recording / catch-up / VOD / series have no menu entries (as briefed).

## Build evidence (v0.4.0, for the release step)

- APK (build output, gitignored): `~/workspace/northstream/app/build/outputs/apk/release/app-release.apk`
- SHA-256: `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a`
- Signer cert SHA-256: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key
- versionCode 8, versionName 0.4.0, package `ca.goattees.northstream`, label "North Streams"
- `backend/public/version.json` ships in the repo with sha256 `"<filled in at release time>"` — the release step must fill in the hosted APK's real SHA-256 before the update screen can download anything.

## Release checklist (coordinator, after build)

- [x] Release build from clean tree with `-PnorthstreamApiToken=...` (token in build brief), same release keystore (signer SHA-256 must match `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA`) — **DONE 2026-12-01 ~06:32, SHA-256 `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a`**
- [ ] APK copied to `~/workspace/northstream/NorthStream-v0.4.0.apk`; SHA-256 recorded here
- [ ] APK + `version.json` hosted at `https://northstream.goat-tees.ca/` — upload route: BROWSER TASK via parent (checked 2026-12-01: no SSH config, no known_hosts entry, no authorized key for srv49.swhc.ca in ~/.ssh; do NOT attempt blind SSH logins against the owner's hosting). Parent to upload NorthStream-v0.4.0.apk to /home/xdhb2564/northstream.goat-tees.ca/ and version.json to the same docroot (builder writes it to backend/public/version.json in the repo).
- [ ] Hosted APK SHA-256 verified by own download (curl)
- [ ] Everything committed to main; pre-existing untracked work files reviewed + committed (importers, approval SQLs, reports, assets — NOT keystore/signing props, which are gitignored)
- [ ] Report to parent: version + SHA-256 + what changed + what could not be verified. No install on the TV.
