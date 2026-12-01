# North Streams — TiviMate-Style Rebuild Progress

**Started:** 2026-12-01
**Status:** v0.4.1 REVISED + COORDINATOR-VERIFIED 2026-12-01 ~07:15 — v0.4.1 (versionCode 9) rebuilt with side menus (replacing the top bar), smaller guide grid, Add playlist button, Now line, full favourites + playlist editing — built + signed + verified by builder AND coordinator, committed to main (2d24f59). Awaiting the release step: host APK + version.json (parent browser task), verify hosted SHA-256. NOT installed on the TV. (The first v0.4.1 build, e449003 with the top menu bar, was verified by the coordinator and then superseded before hosting at the owner's direction — its APK SHA-256 e32fb0f4… is void; do not host it.)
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
| 2026-12-01 ~06:32 | Builder | **BUILD SUCCESSFUL** — `./gradlew assembleRelease` (offline, no-daemon) in 2m 28s after 3 compile fixes (Media3 SelectionOverride API, Flow.first() call form, duplicate import). APK: `app/app/build/outputs/apk/release/app-release.apk` (11,234,491 bytes). SHA-256: `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a`. Signer cert SHA-256 `1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea` — MATCHES the required release key. aapt2: versionCode 8, versionName 0.4.0, label "North Streams". `apksigner verify` exit 0 (only the standard Gradle META-INF .version warnings). APK left in the build output dir (gitignored, NOT committed, NOT copied to host, NOT installed anywhere). |
| 2026-12-01 ~06:40 | Coordinator | **INDEPENDENT VERIFICATION — all passed.** (1) APK found at `app/app/build/outputs/apk/release/app-release.apk` — CORRECTION: the builder's reported path was short one level (`app/build/...` does not exist); SHA-256 re-computed by coordinator matches the builder's exactly. (2) Signer re-verified with build-tools apksigner: cert SHA-256 matches the release key; aapt2 confirms package/versionCode 8/versionName 0.4.0/label "North Streams"/leanback-launchable. (3) Must-not-regress items confirmed in source: HLS mime-type fix present (PlaybackEngine.kt:685 `setMimeType(APPLICATION_M3U8)`), stream fallback present ("trying stream N of M"), BufferProfiles exact per §8.1 (Balanced 30k/50k/2.5k/5k, Stability 60k/120k/5k/10k, Low Latency 10k/15k/1k/2k + Stability memory guard). (4) `access_class`/`playback_method` parsed in Models.kt. (5) No TiviMate code/assets: only comments saying "TiviMate model/style". (6) API token NOT hard-coded anywhere in source. (7) No service claims: the only Netflix/Hulu/Prime Video mention is an explicit "does not carry" disclaimer. (8) Branding verified byte-for-byte: res drawables md5-identical to owner assets; launcher icon pixel-identical (max diff 0) to north-streams-icon.png. (9) Backend change is version.json only. (10) APK copied to `~/workspace/northstream/NorthStream-v0.4.0.apk` (SHA re-verified after copy); `backend/public/version.json` sha256 filled with the real SHA-256. (11) Pre-existing untracked files secret-scanned (no token/password) and reviewed: plan diff is only the §6.4 gate-satisfied wording; SOURCES.md diff is only the four FAST source rows. All committed to main (see next row). |
| 2026-12-01 ~06:40 | Coordinator | Committed everything to main in this step: version.json SHA fill, ledger updates, §6.4 gate wording + SOURCES.md FAST rows, pre-existing untracked importers/approval SQLs/reports/assets. APK, keystore, signing properties confirmed gitignored and NOT committed. |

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

- APK (build output, gitignored): `~/workspace/northstream/app/app/build/outputs/apk/release/app-release.apk` (builder's report was short one `app/` level — corrected by coordinator)
- Release copy (gitignored): `~/workspace/northstream/NorthStream-v0.4.0.apk` — SHA-256 re-verified after copy: `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a`
- Signer cert SHA-256: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key (coordinator re-verified with build-tools apksigner)
- versionCode 8, versionName 0.4.0, package `ca.goattees.northstream`, label "North Streams"
- `backend/public/version.json` in the repo now carries the real sha256 `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a` (filled by coordinator at release time) — the hosted copy must be byte-identical to this file.

## Release checklist (coordinator, after build)

- [x] Release build from clean tree with `-PnorthstreamApiToken=...` (token in build brief), same release keystore (signer SHA-256 must match `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA`) — **DONE 2026-12-01 ~06:32, SHA-256 `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a`**
- [x] APK copied to `~/workspace/northstream/NorthStream-v0.4.0.apk`; SHA-256 recorded here — **DONE 2026-12-01 ~06:40, SHA-256 `0c055d19a7ac86368f0ac7740e10b0036e9bc3d666e01dcd4dde0b4c2ac1f69a` (re-verified after copy)**; `backend/public/version.json` sha256 filled with the real SHA-256
- [ ] APK + `version.json` hosted at `https://northstream.goat-tees.ca/` — upload route: BROWSER TASK via parent (checked 2026-12-01: no SSH config, no known_hosts entry, no authorized key for srv49.swhc.ca in ~/.ssh; do NOT attempt blind SSH logins against the owner's hosting). Parent to upload NorthStream-v0.4.0.apk to /home/xdhb2564/northstream.goat-tees.ca/ and version.json to the same docroot (builder writes it to backend/public/version.json in the repo).
- [ ] Hosted APK SHA-256 verified by own download (curl)
- [x] Everything committed to main; pre-existing untracked work files reviewed + committed (importers, approval SQLs, reports, assets — NOT keystore/signing props, which are gitignored) — **DONE 2026-12-01 ~06:42, commit fb4c562, pushed to origin main (09fd868..fb4c562)**
- [x] Report to parent: version + SHA-256 + what changed + what could not be verified. No install on the TV. — **DONE with this report; hosting is the one remaining step (parent browser task)**

## v0.4.1 — revised: side menus replace the top bar (owner refinements, 2026-12-01)

**Base:** e449003 (first v0.4.1 build, top menu bar — verified by coordinator, then SUPERSEDED before hosting at the owner's direction; its APK SHA-256 `e32fb0f4…` is void, do not host it). **Target: v0.4.1 (versionCode 9), commit `2d24f59`.**

### Owner direction (2026-12-01, in order received)
1. Bottom menu too hard to reach → first fix was a persistent top menu bar (e449003). Owner replaced it: D-pad Left pulls up a left side menu (Playlists + Favourites); D-pad Right pulls up a right side menu (all the Settings); both open from the home screen with no scrolling.
2. Correction: NOT the house icon — leave it exactly as it is. The TV GUIDE grid itself is too big — make it just a little smaller.
3. In each channel's box/tile, show the current programme below the channel title (from the guide data already fetched), readable at TV distance.
4. Favourites fully editable from the remote: rename, reorder, add, remove — everything, and changes must stick (saved on the device).
5. Same full editing for ALL other playlists: rename, reorder, add, remove — saved on the device.
6. Top of the home screen needs a visible spot to add your own playlist (M3U URL or Xtream Codes login, on-device only) — obvious, right from the top, not buried in Settings.

### What the revised build does (commit 2d24f59, 8 files)
- **Top bar REMOVED, verified gone** (zero `TOP`/`topIdx`/`topFocusers` remnants; v0.4.0 focus behaviour restored: Up from first grid row → FAV, Down past last channel → BOTTOM).
- **Side menus (GuideScreen.kt):** `FocusZone.LEFT_MENU` / `RIGHT_MENU`, full-height ~380dp panels over a dim scrim, GOAT colours, tv-material3 Buttons. Edge-based opening: Left on the first programme (or a programme-less channel) opens the left drawer; Right on the last programme opens the right drawer (old time-scroll nudges removed — the guide window is fixed at now-60min, so nothing lay beyond the edges). Up/Down moves between items, Enter activates, Back closes the drawer first (then channel list), pressing toward the screen also closes it. Focus returns to the exact grid position. Bottom bar, FAV toggle, BOTTOM zone untouched. Left drawer: "Playlists" → Playlists screen (Back returns to GUIDE via `playlistsOpenedFromGuide`); "Favourites" toggles the favourites-only filter, label reflects state. Right drawer: all 13 Settings sections in hub order/labels (`SETTINGS_SECTIONS`), direct navigation via `onOpenSettingsSection` (same mapping as the hub, extracted to `screenForSettingsSection()`).
- **Smaller guide grid:** ROW_HEIGHT 104→92dp, channel name 26→24sp, programme title 20→18sp, initials tile 64→56dp, inner row padding 12→10dp. Title bar, Favourites/time header, bottom bar untouched. Guide tile "Now: …" / "Next: …" lines intact.
- **"Add playlist" button:** single GOAT-red button in the guide title row, new `FocusZone.ADD_PLAYLIST` — Up from the FAV toggle reaches it, Down returns to FAV, Enter opens the Playlists screen (`onAddPlaylist`). Also fixed a real gap: the Playlists screen's "Add M3U playlist" button carried `firstFocus` but nothing ever requested it — it now gets focus on entry.
- **"Now:" line on channel-list cards (HomeScreen.kt):** ChannelCard shows "Now: \<title\>" at 18sp below the name (subtitle kept), fed by a `(Channel) -> String?` lookup in MainActivity over the already-fetched guide (current programme only; nothing when there is none). Plus a hint line: "Tip: long-press OK on any channel for options…".
- **Favourites editing (new ChannelOptionsDialog.kt):** long-press OK (hold ≥500ms; tv-material3 1.0.0 Card has no `onLongClick`, so key-based detection in a new `onLongPressEnter` modifier — short press still plays) on a guide tile/programme, channel-list card, or favourites-row card opens a "Channel options" dialog: ★ Add to favourites / ☆ Remove from favourites, Move up / Move down, Rename, Close. D-pad navigable, Back closes, focus returns to the opening card. Order storage: favourites order is the stored channel `sort_order`; `MainActivity.moveFavorite()` swaps `sort_order` with the nearest *favourite* neighbour via existing `cache.swapSortOrder`. Rename uses existing `renameChannel` → `ChannelCache.display_name`. All writes DB-first via existing plumbing — visible immediately in the favourites row / guide Favourites view, survives restart. Manage channels untouched.
- **Playlist editing:** ChannelCache v4→v5 — `sort_order` column on `user_playlists`, migration only for v4 DBs (`ALTER TABLE … ADD COLUMN`, backfilled `sort_order = id`, order preserved; fresh installs get it from create), `getPlaylists()` returns `sort_order ASC, id ASC`, new `renamePlaylist()` (display name only — URL/login untouched) and `swapPlaylistOrder()`, `UserPlaylist.sortOrder` field. `allPlaylistChannels()` iterates `getPlaylists()`, so merged channel order and the Home Services row follow the stored order. Playlists screen cards now have Rename (text field, on-screen keyboard, pre-filled, Save/Cancel) and Move up / Move down, alongside unchanged Refresh / Remove. Backup exclusion unchanged — playlist definitions/credentials stay out of backups.
- **Untouched as required:** launcher icon files (no `res/` changes at all), playback, guide data/fetch, Settings hub. No TiviMate code/assets, no AI images, no new service names.

### Work log (v0.4.1 revision)
| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 ~07:00 | Builder | First v0.4.1 (top bar) built + verified + committed as `e449003`, pushed. APK SHA-256 `e32fb0f4c76e35cac3ed400029718c62fac87d5666dea6d5c1945ffb3a681eee` (11,236,035 B). |
| 2026-12-01 ~07:05 | Coordinator | Independently verified e449003 (SHA re-computed, signer + aapt2 match, diff reviewed: TOP zone as specified, regressions intact). Then the owner's refinement arrived replacing the top bar with side menus — e449003 superseded before hosting. |
| 2026-12-01 ~07:15 | Builder | Revised v0.4.1 built + verified + committed as `2d24f59` (on top of e449003), pushed. First build failed with 4 compile errors (wrong `composed` import package; exhaustive `when` on enlarged FocusZone enum) — fixed, rebuilt clean in 2m 50s. |
| 2026-12-01 ~07:15 | Coordinator | **INDEPENDENT VERIFICATION — all passed.** (1) APK SHA-256 re-computed by coordinator matches the builder's exactly (see Build evidence). (2) Signer re-verified with build-tools apksigner: cert SHA-256 matches the release key; aapt2 confirms package/versionCode 9/versionName 0.4.1/label "North Streams"/leanback-launchable. (3) Diff reviewed in full: TOP remnants 0 (grep); drawers + ADD_PLAYLIST zones + edge opening (`moveProgramme` next<0 → left, next>last → right, programme-less channel Left/Right → drawers) + Back-first drawer close present; ROW_HEIGHT 92, name 24sp, prog 18sp, tile 56dp; Now line in HomeScreen; ChannelOptionsDialog with all 4 actions + long-press wiring on guide + home cards; ChannelCache v5 migration (ALTER + backfill `sort_order = id`), renamePlaylist/swapPlaylistOrder, UserPlaylist.sortOrder; moveFavorite swaps with nearest favourite neighbour; no `res/` changes (launcher icon untouched). (4) Must-not-regress confirmed in source: HLS mime-type fix present (PlaybackEngine.kt:685), stream fallback present (:363 "trying stream N of M"), BufferProfiles exact per §8.1 (Balanced 30k/50k, Stability 60k/120k, Low Latency 10k/15k). (5) `backend/public/version.json` sha256 filled with the real SHA-256. (6) APK copied to `~/workspace/northstream/NorthStream-v0.4.1.apk` (overwrote the top-bar build — same version, same filename; SHA re-verified after copy). |

### Build evidence (v0.4.1 revised, for the release step)
- APK (build output, gitignored): `~/workspace/northstream/app/app/build/outputs/apk/release/app-release.apk`
- Release copy (gitignored): `~/workspace/northstream/NorthStream-v0.4.1.apk` — 11,270,258 bytes, SHA-256 `64f8e171edcae2867257aaf7b0aca2ae81cf6a7e96facdee3ecca5cc182806ff` (re-verified after copy)
- Signer cert SHA-256: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key (coordinator re-verified with build-tools apksigner)
- versionCode 9, versionName 0.4.1, package `ca.goattees.northstream`, label "North Streams"
- `backend/public/version.json` in the repo now carries the real sha256 `64f8e171edcae2867257aaf7b0aca2ae81cf6a7e96facdee3ecca5cc182806ff` — the hosted copy must be byte-identical to this file.

### Decisions recorded (v0.4.1 revision)
- **Top bar removed, not kept alongside the drawers.** The owner replaced the interaction; keeping both would leave two ways to reach the same four actions and a redundant bar at the top. The bottom bar stays as the fallback.
- **Drawer opening is edge-based, not from anywhere in the grid.** Left/Right already move between programmes in the grid; the edges are the only free gesture. The old time-scroll nudges at the edges were removed because the guide window is fixed (now-60min) — nothing lay beyond them.
- **Favourites order is the stored channel `sort_order`, swapped with the nearest favourite neighbour.** Swapping with the full-list neighbour could leave the favourites row visibly unchanged (neighbour not a favourite); nearest-favourite swapping guarantees a visible move.
- **Playlist order is a new `sort_order` column with a v4→v5 migration, backfilled from `id`.** Existing playlist order is preserved; fresh installs get the column from creation.
- **Backup scope unchanged.** Playlist definitions/credentials stay out of backup files (v0.4.0 decision); renames/reorders persist in the on-device SQLite.

### Not verified — only the owner on the Hisense 55E6SF can prove these
No on-TV test was possible. Unproven on a real device: Left/Right opening the drawers at the grid edges and Back/toward-screen closing them; the smaller grid still reading well at 10 feet; long-press OK actually opening the options dialog on the Fire TV remote (hold detection is key-event based, untested on hardware); the rename field bringing up the on-screen keyboard from inside the dialog; the v4→v5 SQLite migration running cleanly on an existing install with real playlists; the right drawer fitting all 13 Settings sections without scrolling on the TV's actual output resolution (fits by calculation at 4K UI density — arithmetic, not a device check).

## v0.4.2 — screen saver + controls auto-hide (owner reports, 2026-12-01)

**Base:** v0.4.1, versionCode 9, HEAD `1b4e090`. **Target: v0.4.2 (versionCode 10).**

### Bug 1 — ambient screen saver kicks in while watching
Owner (2026-12-01): "I noticed that when watching something the amdrient screen saver turns on." Confirmed root cause: there was NO keep-screen-on handling anywhere in the app — grep for `KEEP_SCREEN_ON` / `keepScreenOn` / `WakeLock` / `FLAG_KEEP` across all `.kt` files returned nothing. The app never held the screen on during playback.

**Fix — exactly one mechanism, in `PlaybackEngine.kt`:** `keepScreenOn = true` on the player SurfaceView, driven by the engine's real playing state (`Player.Listener.onIsPlayingChanged`). `keepScreenOn` on the view sets `FLAG_KEEP_SCREEN_ON` on the window while the view is visible; no WakeLock, no second mechanism anywhere.
- Set: `onIsPlayingChanged(isPlaying)` → `surfaceView?.keepScreenOn = isPlaying`; `attachSurface` picks up the current state immediately (`player?.isPlaying == true`) so a surface attached mid-playback (e.g. after an onStop/onStart restore) holds the screen at once.
- Released: pause (listener fires false), stop (`stop()` clears explicitly), playback error / fallback exhaustion (player goes IDLE → listener fires false), `releasePlayer()` (called from Activity.onStop — listener is removed first, so cleared explicitly), `detachSurface()`, and automatically when the app backgrounds (view no longer visible). Buffering still counts as playing (ExoPlayer `isPlaying` is true while buffering), so a stalled stream does not let the saver in.
- MultiView probe panes: covered by the same single place — each probe engine owns its own surface, so the screen stays on while ANY pane is playing and releases when the last one stops; MainActivity.onStop stops the probe engines and releases the main player.

### Bug 2 — buttons and options never go away during playback
Owner (2026-12-01, same area): while a video is playing, the buttons and options stay on the screen. **Fix — standard player behaviour, in `PlayerScreen.kt` only:** the controls overlay (title row + status line + Play/Options/Stop buttons) auto-hides after 5 s (`CONTROLS_AUTO_HIDE_MS = 5_000L`) of no remote input while playing, and returns on any D-pad press.
- Timer: a `LaunchedEffect` on (isPlaying, menuOpen, controlsVisible, interactionTick) delays 5 s then hides; any key press bumps `interactionTick`, restarting the timer from the last input. Paused, or with the options menu open, the controls stay visible.
- Return: `Modifier.onPreviewKeyEvent` on the root Box (preview phase, so it runs before the focused button sees the key). While hidden, the first press only brings the controls back and is consumed — it cannot also activate the button that still holds focus underneath. Back while hidden only reveals the controls (BackHandler); Back while visible keeps its existing behaviour (close menu, else stop and exit).
- Focus: when the controls come back, focus is put on Play/Pause (`playPauseFocus`) so the next D-pad press always has somewhere to go — the focused button leaves the composition while the overlay is hidden. The paused play-button image is separate and still shows whenever playback is paused.
- Independence of the two fixes: the auto-hide never touches the SurfaceView or its `keepScreenOn` flag (that lives in PlaybackEngine). The screen stays awake while playing even with the controls hidden, and hiding/showing the overlay cannot clear or reset the screen hold. Verified in source: `keepScreenOn` assignments exist only in PlaybackEngine; PlayerScreen mentions it only in comments.
- MultiView probe panes left unchanged: their Prev/Next/Audio buttons do not auto-hide (experimental probe, out of scope of the reported issue).

### Untouched as required
No changes to playback, guide, menus, settings, or any UI besides the player overlay hide/show. No new settings, no new screens. No TiviMate code/assets, no AI images, no new service names. No `res/` changes (launcher icon untouched). Only 3 files changed: `PlaybackEngine.kt`, `PlayerScreen.kt`, `build.gradle.kts` (version bump) + `backend/public/version.json`.

### Work log (v0.4.2)
| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 ~07:26 | Builder | v0.4.2 built + verified + committed (see Build evidence). First build (screen-awake fix only) succeeded 2m 51s, then superseded in-tree by the controls auto-hide before any copy/commit — the final APK below is the only v0.4.2 build. Final build clean in 2m 22s. |

### Build evidence (v0.4.2, for the release step)
- APK (build output, gitignored): `~/workspace/northstream/app/app/build/outputs/apk/release/app-release.apk`
- Release copy (gitignored): `~/workspace/northstream/NorthStream-v0.4.2.apk` — 11,271,846 bytes, SHA-256 `1c0f27f1719f25f6e87518e403cc3bf530d3c8531cc0adfa636a1df4865d2dab` (re-verified after copy)
- Signer cert SHA-256: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key (`apksigner verify` exit 0; only the standard Gradle META-INF `.version` warnings)
- versionCode 10, versionName 0.4.2, package `ca.goattees.northstream`, label "North Streams" (aapt2)
- Must-not-regress confirmed in source: HLS mime-type fix present (PlaybackEngine.kt:714 `setMimeType(APPLICATION_M3U8)`), stream fallback present (:384 "trying stream N of M"), BufferProfiles exact per §8.1 (Balanced 30k/50k/2.5k/5k, Stability 60k/120k/5k/10k, Low Latency 10k/15k/1k/2k)
- `backend/public/version.json` in the repo now carries the real sha256 `1c0f27f1719f25f6e87518e403cc3bf530d3c8531cc0adfa636a1df4865d2dab` — the hosted copy must be byte-identical to this file.

### Not verified — only the owner on the Hisense 55E6SF can prove these
No on-TV test was possible. Unproven on a real device: the ambient screen saver staying off during a long watch (the fix is the standard mechanism and the code paths are all wired, but only a real long watch on the Hisense 55E6SF proves it); the controls actually hiding after 5 s of no input and returning on the first D-pad press (including that the first press while hidden does not also pause/activate); focus landing on Play/Pause when the controls return; Back revealing the controls instead of exiting on the first press; the screen hold releasing when the app backgrounds (no saver suppression while NorthStream sits in the background).
