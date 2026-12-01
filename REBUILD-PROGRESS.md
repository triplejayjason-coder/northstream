# North Streams — TiviMate-Style Rebuild Progress

**Started:** 2026-12-01
**Status:** v0.5.0 BUILT + BUILDER-VERIFIED 2026-12-01 ~07:50 — v0.5.0 (versionCode 11) built + signed + verified by builder, committed to main (see v0.5.0 section below). Awaiting coordinator verification + the release step: host APK + version.json (parent browser task), verify hosted SHA-256. NOT installed on the TV. (v0.4.1 revised remains the last coordinator-verified release; its status lines below are unchanged history.)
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

## v0.5.0 — TiviMate parity build (owner direction, 2026-12-01)

**Base:** v0.4.2, versionCode 10, HEAD `7b0b475`. **Target: v0.5.0 (versionCode 11).**

### Scope (owner: "add this" — the missing TiviMate features; confirmed "keep going with the rest")
1. Full 4-way MultiView (grow the 2-stream probe; 2-pane stays default, 4-pane selectable; same default-Off gate + experimental label).
2. Show reminders (on-device; foreground check is the guaranteed path; background delivery labelled best-effort, never claimed beyond what the code can deliver).
3. Stalker Portal support for user playlists (new kind "stalker"; portal URL + username/password on-device only, never logged, excluded from backup).
4. Catch-up TV, honest: only where provider data says it exists (Xtream tv_archive, M3U catchup attributes); never invented; backend FAST catalogue has none, so the option does not appear there.
5. VOD movies & series, Internet Archive only, app-side direct access (advancedsearch.php + metadata API, direct MP4s, prefer h.264/MPEG4); NO backend changes, NO host deploys this round. Series only if Archive metadata supports real episode structure — otherwise movies properly, series deferred, never faked.
**NOT in this round:** recording/DVR (separate hardware-tested milestone) and the Companion phone app (separate build). If the five items don't fit one clean version, ship what fits and record deferrals to v0.6.0.

### Work log (v0.5.0)
| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 ~07:36 | Coordinator | Ledger section opened; base verified (HEAD 7b0b475, tree clean); builder subagent dispatched with the full brief. |
| 2026-12-01 ~07:50 | Builder | v0.5.0 built + verified + committed as `bb46612`, pushed to origin main. APK SHA-256 `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4` (11,346,715 B). Build 2m 56s after 2 compile fixes. All five items shipped except series (deferred to v0.6.0, honestly recorded). |
| 2026-12-01 ~07:52 | Coordinator | **INDEPENDENT VERIFICATION — all passed.** (1) SHA-256 re-computed on the release copy AND the build-output APK — identical, matches the builder's exactly. (2) apksigner: signer cert SHA-256 `1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea` matches the release key, verify exit 0; aapt2: package ca.goattees.northstream, versionCode 11, versionName 0.5.0, label "North Streams", leanback-launchable. (3) Diff reviewed (23 files, +2,802/−217): MultiView generalized to 2 or 4 panes (`paneCount`, 2×2 grid, "4 panes UNPROVEN on the real Fire TV hardware" labelled in code); reminders in SQLite v6 (`TABLE_REMINDERS`, `createReminders`, onUpgrade chain intact); Stalker kind `"stalker"` in Models/PlaylistStore with `tv_archive` flags and `stalkerCmd` resolved per playback, never persisted; Catchup.kt with Xtream timeshift / M3U catchup attributes / Stalker archive forms, spec-referenced (uniplayer.net catchup spec, 2026-12-01); ArchiveClient talks to archive.org directly (advancedsearch + metadata + services/img + direct download URLs), no backend changes. (4) Must-not-regress confirmed in source: HLS mime fix (:737 `currentMimeType ?: APPLICATION_M3U8`), stream fallback (:407), BufferProfiles exact per §8.1, keepScreenOn assignments only in PlaybackEngine (PlayerScreen mentions it only in comments), 5 s controls auto-hide, guide batching 250, v5→v6 migration. (5) API token not hard-coded (grep clean); no keystore/signing files in the commit; the only Netflix/Hulu/Prime Video mention is the pre-existing "does not carry" disclaimer in About. (6) Manifest diff is only the non-exported ReminderAlarmReceiver (no notification posted, explicit intents only). (7) `backend/public/version.json` carries the real SHA-256, version 0.5.0, versionCode 11. (8) HEAD bb46612 == origin main; working tree clean apart from this ledger edit. |

### Build evidence (v0.5.0, for the release step)
- APK (build output, gitignored): `~/workspace/northstream/app/app/build/outputs/apk/release/app-release.apk`
- Release copy (gitignored): `~/workspace/northstream/NorthStream-v0.5.0.apk` — 11,346,715 bytes, SHA-256 `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4` (re-verified after copy, coordinator re-computed on both copies)
- Signer cert SHA-256: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key (coordinator re-verified with build-tools apksigner)
- versionCode 11, versionName 0.5.0, package `ca.goattees.northstream`, label "North Streams"
- `backend/public/version.json` in the repo now carries the real sha256 `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4` — the hosted copy must be byte-identical to this file.

### Decisions recorded (v0.5.0)
- **Series deferred to v0.6.0, not faked.** Archive titles aren't grouped into seasons/episodes in a form the app can use reliably; the Movies screen says so plainly.
- **MultiView toggle wired for the first time.** The setting existed since v0.4.0 but no screen ever called `setMultiViewEnabled`; v0.5.0 wires it to Settings → Playback alongside the new 2/4-pane layout choice. 2 panes stays the default; 4 panes is selectable, experimental, and labelled unproven on the hardware.
- **Reminders: foreground alert is the guaranteed path.** A 15 s checker alerts while the app runs; `AlarmManager.setAndAllowWhileIdle` + `ReminderAlarmReceiver` only marks it fired while closed, shown as missed next time the app opens; alarms re-scheduled at boot. No notification is posted while closed. Labelled best-effort in the UI and here.
- **Stalker `cmd` is never persisted.** The portal hands out a temporary link per playback via `create_link`; only the raw cmd is stored, resolved at play time.
- **Catch-up URL forms verified against the published UniPlayer catch-up spec (2026-12-01), not a live provider.** Unknown modes → no offer, never a fabricated URL.
- **VOD is app-side Internet Archive only.** No backend changes, no host deploys in this round; feature-films collection, h.264/MPEG4 MP4s, direct archive.org playback.

### Not verified — only the owner on the Hisense 55E6SF can prove these
No on-TV test was possible. Unproven on a real device: 4-pane MultiView sustaining (memory/decoders); the reminder alert firing at programme start and the missed-reminder flow; the v5→v6 SQLite migration on an existing install with real playlists; an Archive film playing end-to-end; the 14-item right drawer scrolling to the focused section; long-press programme actions (reminder / watch from start). No live Stalker portal was available to test against — handshake/channel parsing follows the documented Ministra shapes and fails honestly. Catch-up playback is unverified against a live provider (URL forms spec-verified only).

## v0.5.0 — MultiView 4-way, reminders, Stalker Portal, catch-up, VOD movies (2026-12-01)

**Base:** v0.4.2, versionCode 10, HEAD `7b0b475`. **Target: v0.5.0 (versionCode 11).**

### What this build adds (all five items shipped; series deferred, see below)

1. **Full 4-way MultiView.** `MultiViewScreen.kt` generalized from 2 fixed panes to N panes (2 or 4): 2 panes side by side (unchanged default), 4 panes in a 2×2 grid. Each pane has its own independent `PlaybackEngine`; only the audio-focused pane has sound; D-pad moves focus between panes' Prev/Next/Audio buttons; each pane steps channels independently. Settings → Playback now has the MultiView on/off toggle AND the layout choice (2 panes / 4 panes) — **the toggle existed as a setting since v0.4.0 but no screen ever called `setMultiViewEnabled`; it is wired for the first time in this build** (found by grep during the build). The single-stream playback path is untouched; probe engines are still stopped in `MainActivity.onStop`. **4 panes is UNPROVEN on the real Fire TV hardware** — the plan calls four streams "a stretch"; the setting screen, the MultiView screen and this ledger all say so, and 2 panes is the honest fallback if four stutters.
2. **Show reminders.** From a guide programme (long-press OK → "Set reminder for this programme"), stored on-device in SQLite (new `reminders` table, cache v5→v6 migration; fresh installs get it from `onCreate`). While the app is running, a 15-second checker fires due reminders as an in-app alert dialog ("Watch now" / "Dismiss"). Background delivery is best-effort and labelled so everywhere it appears: an `AlarmManager.setAndAllowWhileIdle` alarm + `ReminderAlarmReceiver` marks the reminder fired while the app is closed, and the app shows it as missed next time it opens (also surfaced once on resume). Fire OS background limits mean the alarm may be delayed or may not fire at all; the UI says so plainly, and no reminder is ever claimed to have alerted when it did not. Alarms are re-scheduled at boot (`BootReceiver`) because alarms do not survive a reboot. Reminders list/manage (view, cancel, dismiss missed, watch now) in Settings → Reminders. A reminder that fired while away shows "started while you were away".
3. **Stalker Portal support.** New playlist kind `"stalker"` alongside `"m3u"`/`"xtream"`. Portal URL + MAC address (username) + optional password, entered on the device. Protocol implemented from the Ministra/Stalker flow (verified against public references 2026-12-01, no decompilation, no copied code): `portal.php?type=stalker&action=handshake` → token (MAC sent as `Mac` header + `mac` cookie, password as HTTP Basic auth), best-effort `get_profile`, then `get_all_channels` with a `get_genres` + `get_ordered_list` fallback. Live TV only. The channel `cmd` is NOT a playable URL — a temporary link is resolved per playback via `create_link` (live, or with `series=<start>` for catch-up) and never persisted, exactly like the MAG-box model. Credentials stored on-device only, never logged, never in a backup export (backups exclude all playlist definitions already). Playlist editing (rename/reorder/remove) works for Stalker playlists — same `renamePlaylist`/`swapPlaylistOrder` plumbing, no kind-specific code. **Unverified against a real portal** — no Stalker portal was available to test against; handshake/channel parsing is written to the documented shapes and fails honestly ("Portal handshake failed…", "Portal answered but gave no channel list…") rather than faking a list.
4. **Catch-up TV — honest implementation.** Offered only where the provider's own data says it exists: Xtream (`tv_archive`/`tv_archive_duration` from `get_live_streams` → `/timeshift/USER/PASS/DURATION/START/STREAM_ID.m3u8`, DURATION minutes, START UTC Unix seconds); Stalker (`tv_archive` → `create_link` with `series=<start>`); M3U (`catchup`/`catchup-source`/`catchup-days`/`timeshift`/`tvg-rec` attributes — `shift` appends `?utc=<start>&lutc=<now>`, `flussonic` rewrites to `timeshift_abs-`/`timeshift_rel-`, `default`/`append` substitute the provider's own template, `xc` rebuilds an Xtream live URL as a timeshift URL). URL forms verified against the UniPlayer catch-up spec 2026-12-01. Where the mode is unknown or the template cannot be resolved, no offer is built — no archive URL is ever fabricated. A guide programme offers "Watch from start" (long-press OK on the programme) only when it has already started and is inside the provider's archive window; the shared backend FAST catalogue has no catch-up data, so the option never appears for it, and the TV Guide settings screen says so plainly. Playback uses the engine's new `playUrl(url, mimeType)` path (HLS default, MP4, or MPEG-TS for `timeshift_abs-*.ts`).
5. **VOD movies — Internet Archive only, app-side.** Plan §12, no backend changes, no host deploys. `ArchiveClient` talks to archive.org directly: `advancedsearch.php` over the **feature films** collection only (public-domain; the §6.4 hard gate still stands — this is the only VOD source), `metadata/{identifier}` to pick the playable MP4 (h.264/MPEG4 preferred), poster via `services/img/{identifier}` (fetched on demand, in-memory cache only — there is no image loader in the offline closure), direct playback from `https://archive.org/download/{identifier}/{file}`. Movies browser (browse most-downloaded + title search) with posters, details and playback, reachable from the Home screen "Movies" button by D-pad; Back from a film returns to Movies. **Series DEFERRED to v0.6.0:** Archive titles are not grouped into seasons and episodes in a form the app can use reliably, so no episode structure is faked — movies only, and the Movies screen says so plainly.

### Also changed in this build
- **SettingsScreen comment updated** (it said recording/catch-up/VOD/series are "NOT here"): recording is still not here; catch-up and VOD arrived in v0.5.0; reminders have their own section (14 sections now — the guide's right side drawer is a scrolling LazyColumn so the last sections stay reachable, and the focus effect scrolls the focused section into view).
- **PlayerScreen return screen:** Back from the player now returns to where playback started (guide for channels/catch-up, Movies for VOD) instead of always the guide.
- **PlaybackEngine:** new `playUrl(url, mimeType)` entry point; the HLS mime-type default (`currentMimeType ?: APPLICATION_M3U8`) is unchanged for every existing path — `play()`/`playChannel()` pass null, and a rebuild (buffer profile / decoder fallback / restore after stop) reuses the session's mime type so a playing MP4 is never rebuilt as HLS.
- **ChannelCache v5→v6:** reminders table only; all earlier migrations untouched.
- **Settings snapshot:** gains `multiViewLayout` (default 2, so old backup files still restore).

### What was NOT built (deferred)
- **Series browser** → v0.6.0 (see item 5 above).
- **Recording/DVR** and the **Companion phone app** — not in this round, per the brief.

### Work log (v0.5.0)
| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 ~07:37 | Builder | Catch-up URL forms verified against the UniPlayer catch-up spec + Stalker handshake/create_link flow against public references. No real Stalker portal available to test against. |
| 2026-12-01 ~07:50 | Builder | **BUILD SUCCESSFUL** — `./gradlew assembleRelease` (offline, no-daemon) in 2m 56s after 2 compile fixes (ArchiveClient `firstString` call form; missing `Arrangement` import in GuideScreen). Only warnings are the pre-existing deprecated Media3 `SelectionOverride` APIs (v0.4.0 tech debt, untouched). APK: `app/app/build/outputs/apk/release/app-release.apk` (11,346,715 bytes). SHA-256: `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4`. Signer cert SHA-256 `1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea` — MATCHES the required release key. aapt2: versionCode 11, versionName 0.5.0, label "North Streams", leanback-launchable. `apksigner verify` exit 0 (only the standard Gradle META-INF `.version` warnings). APK left in the build output dir (gitignored, NOT committed, NOT copied to host, NOT installed anywhere). |

### Build evidence (v0.5.0, for the release step)
- APK (build output, gitignored): `~/workspace/northstream/app/app/build/outputs/apk/release/app-release.apk`
- Release copy (gitignored): `~/workspace/northstream/NorthStream-v0.5.0.apk` — 11,346,715 bytes, SHA-256 `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4` (re-verified after copy)
- Signer cert SHA-256: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key (builder-verified with build-tools apksigner)
- versionCode 11, versionName 0.5.0, package `ca.goattees.northstream`, label "North Streams"
- Must-not-regress confirmed in source: HLS mime-type fix present (PlaybackEngine.kt:737 `val mimeType = currentMimeType ?: MimeTypes.APPLICATION_M3U8` — HLS default unchanged for all existing paths), stream fallback present (:407 "trying stream N of M"), BufferProfiles exact per §8.1 (Balanced 30k/50k/2.5k/5k, Stability 60k/120k/5k/10k, Low Latency 10k/15k/1k/2k), keepScreenOn assignments only in PlaybackEngine, controls auto-hide 5 s (PlayerScreen.kt:51), guide batching 250/batch (MainActivity.kt:914), timezone-proof guide timestamps unchanged, side menus / favourites / playlist editing intact, ChannelCache v5→v6 migration (reminders table only)
- API token NOT hard-coded anywhere in source (grep clean); no TiviMate code/assets; no AI images; no new service names
- `backend/public/version.json` in the repo now carries the real sha256 `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4` — the hosted copy must be byte-identical to this file.

### Release checklist (coordinator, after build)
- [x] Release build from clean tree with `-PnorthstreamApiToken=...` (token in build brief), same release keystore (signer SHA-256 must match `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA`) — **DONE 2026-12-01 ~07:50, SHA-256 `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4`**
- [x] APK copied to `~/workspace/northstream/NorthStream-v0.5.0.apk`; SHA-256 recorded here — **DONE 2026-12-01 ~07:50, SHA-256 `2ee4eb3461b1282f64f2a6c0aa3caf9b510bd0013bd934a73de9605c59753cd4` (re-verified after copy)**; `backend/public/version.json` sha256 filled with the real SHA-256
- [ ] APK + `version.json` hosted at `https://northstream.goat-tees.ca/` — upload route: BROWSER TASK via parent (no SSH config for srv49.swhc.ca; do NOT attempt blind SSH logins against the owner's hosting). Parent to upload NorthStream-v0.5.0.apk to /home/xdhb2564/northstream.goat-tees.ca/ and version.json to the same docroot.
- [ ] Hosted APK SHA-256 verified by own download (curl)
- [ ] Everything committed to main; coordinator independent verification. APK, keystore, signing properties confirmed gitignored and NOT committed.
- [ ] Report to parent: version + SHA-256 + what changed + what could not be verified. No install on the TV.

### Not verified — only the owner on the Hisense 55E6SF can prove these
No on-TV test was possible. Unproven on a real device: 4-pane MultiView sustaining (the plan calls four a stretch — if it stutters, 2 panes or off is the fallback); the reminder alert actually appearing at programme start time while the app is running, and the missed-reminder path after the app was closed; the v5→v6 SQLite migration running cleanly on an existing install; the Stalker handshake/channel list against a real portal (no portal was available to test — the flow is written to the documented shapes and fails honestly); Xtream/Stalker/M3U catch-up actually playing a past programme (URL forms verified against the published spec, not against a live provider); an Archive film playing end-to-end on the TV (MP4 direct URL + poster fetch are untested on hardware); the right side drawer scrolling to the focused section among 14 entries; long-press OK on a programme opening the dialog with its programme actions.

## v0.6.0 — Series for VOD + Recording/DVR (2026-12-01)

**Base:** v0.5.0, versionCode 11, HEAD `0fe14a3`. **Target: v0.6.0 (versionCode 12).**

### Scope (both items shipped in full; nothing deferred to v0.7.0)

1. **Series for VOD** (the v0.5.0 deferral). Internet Archive only, app-side, no backend changes. Titles from the classic TV collection are grouped into series with seasons and episodes ONLY where the uploader-written title carries an explicit marker — "S01E03", "S01 E01", "Season 1 Episode 3", "Ep03". The Archive carries no series/season/episode metadata fields on these items (verified against archive.org 2026-12-01: a real item's metadata has title/creator/date/description/collection only; the `series` metadata field that does exist in the index is dominated by community-TV meeting recordings with no season/episode at all, and no classic_tv item carries it — so that field is deliberately NOT used). A title with no marker is never forced into a series: it shows under "Single titles — the Archive gives no season/episode structure for these". Grouping is per search page (50 rows); when the Archive matched more, the screen says more episodes may exist and to narrow the search. Continue-watching: position per film and per episode (SQLite `vod_positions`), "Resume from 12:34" on the detail card and the rows, "Play from start" alongside; a position under 10 s is not kept, within 30 s of the end counts as finished.
2. **Recording / DVR.** Segment-level HLS capture with the existing OkHttp stack — no FFmpeg anywhere, nothing transcoded, nothing uploaded. The recorder fetches the stream's own .ts segments and writes them with a local .m3u8 playlist (temp-file + rename writes, so a reader never sees a half-written playlist; `#EXT-X-MAP` init segments supported, discontinuity passed through). Manual recording from the player (● Record / ■ Stop recording); scheduled recording from the guide (long-press a programme → "Record this programme" — starts now for a live programme, schedules a future one); series recording (long-press → "Record series" — a subscription that schedules every future showing of that exact title on that channel within the guide, picked up on each guide refresh); time-shift / pause-live-TV (a ring buffer, 15/30/60 min, runs while a live channel plays; pausing longer than 60 s resumes from the paused point in the local buffer, with a "Go live" button; short pauses stay on the proven live path). Recordings list with playback of completed recordings, delete, retention-based cleanup. Storage: app-private external storage by default, app-internal as the setting's other choice (no custom folder — Fire TV has no reliable folder picker); free-space checks before starting (200 MB) and while recording (stops below 100 MB); a per-recording length cap (1/2/4 h, default 2 h); max 2 concurrent recordings.

### Honest limits (in the code, the UI and here — this is a hardware-tested milestone)

- **ONLY unencrypted HLS can be recorded.** The recorder probes the playlist first and refuses encrypted (`#EXT-X-KEY` / `#EXT-X-SESSION-KEY`), non-HLS and unreachable streams with the reason; a key appearing mid-recording stops it. VOD films and catch-up never show a Record button, and the Recordings screen states the rule.
- **A scheduled recording starts ONLY while North Streams is open.** Fire OS background limits mean the app cannot reliably start itself; the 15 s foreground poll starts due recordings, and a programme whose whole slot passed while the app was closed is marked "missed", never claimed recorded. No alarm, no background service is shipped for this — a foreground-service-based background recording is a possible v0.7.0 step, unproven on Fire OS.
- **A recording STOPS when the app leaves the foreground** (onStop finalizes the capture with what was recorded; the row says the app went to the background). It does NOT keep recording while backgrounded.
- **Series recording covers only the showings the guide knows about** (the fetched 6/12/24 h window); matching is exact on the normalized title.
- **Time-shift is best-effort and unproven on hardware**: the local-playlist resume, the 60 s switch threshold, and ExoPlayer following a growing local playlist are all written to the player's documented behaviour and labelled as the hardware-test items. If the paused point has been pruned from the ring, the player resumes live and says so.
- **The build ships the feature, but it is NOT complete until the owner proves it on the real Hisense 55E6SF** (storage permissions, recording, scheduling, interruptions, storage management, playback of recordings) — recorded here and on the Recordings screen.

### What changed (16 files, +2,150/−123)

- **Models.kt:** `ArchiveEpisode` / `ArchiveSeriesGroup` / `SeriesSearchResult`, `VodPosition`, `Recording` / `ScheduledRecording` / `SeriesSubscription`.
- **ChannelCache v6→v7:** `recordings`, `scheduled_recordings`, `series_subscriptions`, `vod_positions` tables; migration chain intact (fresh installs get everything from `onCreate`); full CRUD for all four.
- **ArchiveClient:** `searchSeries` (classic_tv + mediatype:movies, title search or most-downloaded browse) + `groupSeriesEpisodes` (marker parsing + series-name extraction for both title shapes, normalization that merges "The Beverly Hillbillies" with "Beverly Hillbillies" but not "The Legend Of The Beverly Hillbillies"; duplicates from different uploads are kept as separate rows).
- **HlsRecorder.kt (new):** probe, variant selection (highest BANDWIDTH), segment capture loop, ring pruning, free-space guard, max-duration cap, ENDLIST finalization, encryption refusal.
- **RecordingManager.kt (new):** recording orchestration, storage roots + info, scheduled sweep (missed / stop-at-end / tidy), series-subscription application, time-shift buffer, delete + retention cleanup, `formatRecordingDuration` / `formatBytes`.
- **SettingsStore:** recording storage location, time-shift on/off + ring minutes, retention days, max recording minutes — all in the backup snapshot with defaults (old backups still restore).
- **PlaybackEngine:** `playLocalHls` (local HLS via DefaultDataSource — a separate builder, the remote OkHttp path untouched), `playUrl(..., startPositionMs)` for VOD resume, `seekTo`, `currentDurationMs`, `currentLiveOffsetMs`, `isLocalPlayback` (local playback is never saved/restored across onStop).
- **VodScreen:** Movies / Series tabs; series group cards, season sections, episode rows with resume labels; detail card with Resume / Play-from-start; partial-result warning.
- **PlayerScreen:** Record button (live channels only), recording status line, time-shifted status, "Go live", timeshift-aware play/pause callback.
- **RecordingsScreen.kt (new):** recordings, scheduled, series subscriptions, storage + settings, cleanup, hardware-test note.
- **ChannelOptionsDialog / GuideScreen:** "Record this programme" / "Record series" items (with scheduled/subscribed states), hint line updated.
- **HomeScreen:** "Series" and "Recordings" buttons. **SettingsScreen:** new "Recordings" section (15 sections now).
- **MainActivity:** full wiring — recording manager + event callback, 15 s poll extended to scheduled recordings, guide record actions, VOD series state + positions, player record / time-shift logic, `saveVodPosition` on player Back + onPause, `stopAll` on onStop, local-playback guard in `savePlaybackState`, series-subscription application on guide refresh.

### Work log (v0.6.0)
| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 ~08:00 | Builder | Archive grouping verified against live archive.org: `series:*` field exists (1,007,693 items) but is dominated by meeting recordings and absent from classic_tv; real classic-TV items carry no series/season/episode fields — the title markers (S01E16, S01 E01, Ep01) are the only real grouping signal. Beverly Hillbillies probe confirmed both title shapes + ungrouped singles. |
| 2026-12-01 ~08:19 | Builder | **BUILD SUCCESSFUL** — `./gradlew assembleRelease` (offline, no-daemon) in 2m 35s after 1 compile fix (Kotlin 2.0 rejects `continue` inside an inline `run {}` lambda in HlsRecorder) + 1 warning cleanup (redundant null check in GuideScreen). Only warnings are the pre-existing deprecated Media3 `SelectionOverride` APIs (v0.4.0 tech debt, untouched). APK: `app/app/build/outputs/apk/release/app-release.apk` (11,446,305 bytes). SHA-256: `c0edde8e8b2e4095474741dc93dc5a2abab79547e41371a38e53d816abd73603`. Signer cert SHA-256 `1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea` — MATCHES the required release key. aapt2: versionCode 12, versionName 0.6.0, label "North Streams", leanback-launchable. `apksigner verify` exit 0 (only the standard Gradle META-INF `.version` warnings). APK left in the build output dir (gitignored, NOT committed, NOT copied to host, NOT installed anywhere). |

### Build evidence (v0.6.0, for the release step)
- APK (build output, gitignored): `~/workspace/northstream/app/app/build/outputs/apk/release/app-release.apk`
- Release copy (gitignored): `~/workspace/northstream/NorthStream-v0.6.0.apk` — 11,446,305 bytes, SHA-256 `c0edde8e8b2e4095474741dc93dc5a2abab79547e41371a38e53d816abd73603` (re-verified after copy)
- Signer cert SHA-256: `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key (builder-verified with build-tools apksigner)
- versionCode 12, versionName 0.6.0, package `ca.goattees.northstream`, label "North Streams"
- Must-not-regress confirmed in source: HLS mime-type fix present (PlaybackEngine.kt:816 `currentMimeType ?: APPLICATION_M3U8`), stream fallback present (:485 "trying stream N of M"), BufferProfiles exact per §8.1 (Balanced 30k/50k/2.5k/5k, Stability 60k/120k/5k/10k, Low Latency 10k/15k/1k/2k), keepScreenOn assignments only in PlaybackEngine (PlayerScreen mentions it only in comments), 5 s controls auto-hide, guide batching 250/batch, v6→v7 migration (fresh installs from onCreate)
- API token NOT hard-coded anywhere in source (grep clean); no TiviMate code/assets; no AI images; no new service names; no backend changes (version.json only)
- `backend/public/version.json` in the repo now carries the real sha256 `c0edde8e8b2e4095474741dc93dc5a2abab79547e41371a38e53d816abd73603` — the hosted copy must be byte-identical to this file.

### Deferred to v0.7.0 (cut with reasons, not shipped half-working)
- **Background recording while the app is closed** (foreground service + notification): Fire OS background behaviour for a recording service is unproven; shipping it without a device test would fake a guarantee. The foreground-only rule is the honest v0.6.0 behaviour.
- **User-picked recording folder (SAF):** Fire TV has no reliable folder picker; the two app-private locations are the real, testable choices in this build.

### Release checklist (coordinator, after build)
- [x] Release build from clean tree with `-PnorthstreamApiToken=...` (token in build brief), same release keystore (signer SHA-256 must match `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA`) — **DONE 2026-12-01 ~08:19, SHA-256 `c0edde8e8b2e4095474741dc93dc5a2abab79547e41371a38e53d816abd73603`**
- [x] APK copied to `~/workspace/northstream/NorthStream-v0.6.0.apk`; SHA-256 recorded here — **DONE 2026-12-01 ~08:20, SHA-256 `c0edde8e8b2e4095474741dc93dc5a2abab79547e41371a38e53d816abd73603` (re-verified after copy)**; `backend/public/version.json` sha256 filled with the real SHA-256
- [ ] APK + `version.json` hosted at `https://northstream.goat-tees.ca/` — upload route: BROWSER TASK via parent (no SSH config for srv49.swhc.ca; do NOT attempt blind SSH logins against the owner's hosting). Parent to upload NorthStream-v0.6.0.apk to /home/xdhb2564/northstream.goat-tees.ca/ and version.json to the same docroot.
- [ ] Hosted APK SHA-256 verified by own download (curl)
- [ ] Everything committed to main; coordinator independent verification. APK, keystore, signing properties confirmed gitignored and NOT committed.
- [ ] Report to parent: version + SHA-256 + what changed + what could not be verified. No install on the TV.

### Not verified — only the owner on the Hisense 55E6SF can prove these
No on-TV test was possible. Unproven on a real device: **the whole recording/DVR milestone** — a real HLS channel recording end-to-end (segments + local playlist + playback of the finished recording), the v6→v7 SQLite migration on an existing install, scheduled recording starting while the app is open and being marked missed when it was closed, series recording scheduling from the guide and on refresh, time-shift pause/resume from the paused point (including the 60 s switch to the local buffer and "Go live"), the storage-full and length-cap stops, storage-location switching, and retention cleanup; series grouping against the live Archive (the marker parsing was verified against real Archive titles via the API, not in the app on the TV); an episode playing end-to-end with resume; the Recordings screen and the 15-section right drawer on the TV's actual output resolution.

### Coordinator independent verification (v0.6.0) — all passed
| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 ~08:22 | Coordinator | **INDEPENDENT VERIFICATION — all passed.** (1) SHA-256 re-computed by coordinator on the release copy AND the build-output APK — identical, matches the builder's exactly: `c0edde8e8b2e4095474741dc93dc5a2abab79547e41371a38e53d816abd73603` (11,446,305 B both copies). (2) apksigner re-run (exit 0; only the standard Gradle META-INF `.version` warnings): signer cert SHA-256 `1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea` matches the release key; aapt2: package ca.goattees.northstream, versionCode 12, versionName 0.6.0, label "North Streams", leanback-launchable. (3) Diff reviewed (18 files, +3,582/−124 — CORRECTION: the builder's ledger line says "16 files, +2,150/−123"; the actual `git diff --stat` is 18 files, +3,582/−124): HlsRecorder probes first and refuses encrypted (`#EXT-X-KEY`/`#EXT-X-SESSION-KEY`), non-HLS and unreachable streams with the reason, and stops a running recording if a key appears later; series grouping is title-marker parsing only (`S01E03` / `Season 1 Episode 3` / `Ep03`) with the `series` metadata field deliberately unused and ungrouped titles under "Single titles" with that said plainly; caps confirmed in source (MIN_FREE_TO_START 200 MB, MIN_FREE_TO_CONTINUE 100 MB, default max 120 min, max 2 concurrent recordings); time-shift ring buffer + `timeshift.m3u8` present; honest limits in the UI (scheduled starts only while the app is open, recording stops when it leaves the foreground, hardware-tested milestone wording on the Recordings screen). (4) Must-not-regress confirmed in source: HLS mime fix (:816 `currentMimeType ?: APPLICATION_M3U8`, :842 `setMimeType`), stream fallback (:485 "trying stream N of M"), BufferProfiles untouched (diff empty), keepScreenOn assignments only in PlaybackEngine (PlayerScreen mentions it only in a comment), 5 s controls auto-hide, guide batching 250, ChannelCache DATABASE_VERSION 7 with the v6→v7 migration (recordings, scheduled_recordings, series_subscriptions, vod_positions). (5) API token not hard-coded (grep clean); no keystore/signing files in the commit; no manifest diff (no new permissions — consistent with the deferred foreground service); no TiviMate code/assets; no AI images; no new service names. (6) `backend/public/version.json` carries the real SHA-256, version 0.6.0, versionCode 12. (7) HEAD c6ae390 == origin main; working tree clean apart from this ledger edit. |

### Decisions recorded (v0.6.0, coordinator)
- **Both items shipped in full; the only cuts are the two honest deferrals** (background recording while closed, user-picked folder via SAF) — recorded as v0.7.0 candidates, not silently dropped.
- **Recording is a shipped feature, not a completed milestone.** The code, the UI and this ledger all say it is NOT complete until the owner proves it on the Hisense 55E6SF (storage permissions, recording, scheduling, interruptions, storage management, playback). If the hardware test fails, the feature is cut with the reason recorded — per the plan's Phase 10 gate.
- **Series grouping trusts only uploader-written title markers.** The Archive carries no series/season/episode metadata fields on classic-TV items (verified against live archive.org by the builder); the `series` metadata field is dominated by meeting recordings and is deliberately unused. Grouping is per search page (50 rows) with a partial-result warning — a series may legitimately span pages, and the UI says so.

## Companion app — North Streams Remote 1.0.0 + TV v0.6.1 (2026-12-01)

**Base:** v0.6.0, versionCode 12, HEAD `d660a15`. **Targets: TV v0.6.1 (versionCode 13) + Companion v1.0.0 (versionCode 1), one version, one delivery — nothing split, nothing deferred.**

### What was built

**Companion phone app — new Gradle module `:companion`** (`app/companion/`, included in `app/settings.gradle.kts`). Package `ca.goattees.northstream.companion`, label "North Streams Remote", version 1.0.0 / versionCode 1. Touch UI (phone), NOT leanback, NOT a TV app. minSdk 24, targetSdk 34. Plain Compose from foundation/ui primitives — there is NO Material3 in the offline closure, so every control (buttons, text fields, bottom nav) is built from foundation primitives in `ui/Theme.kt`, never faked as a Material component. GOAT colours (black, red, white), rounded look, "North Streams Remote" branding. Owner's images only — the launcher icon and the Pair-screen logo are byte-identical copies of `assets/branding/north-streams-icon.png` and `north-streams-logo.png` (md5-verified); NO AI-generated images; no TiviMate code/assets. Signed with the SAME release keystore as the TV module (signing properties resolved via `rootProject.file("../northstream-signing.properties")`, exactly like the TV module).

Five tabs: **(a) Pair** — enter the TV's IP address + the 6-digit code the TV shows; **(b) Remote** — D-pad pad + OK, Back, Home, Play/Pause, Stop, Volume up/down/mute, with a live "now playing" line refreshed every 5 s; **(c) Channels** — channel list with search, favourites filter, tap to play on the TV; **(d) Guide** — the TV guide browsed on the phone (now − 1 h to now + 6 h), tap a channel to play it (reminder is out of scope and is not offered); **(e) Type** — phone keyboard sends typed text to the TV's search field.

**Data:** the phone fetches the channel catalogue + guide + sources from the SAME backend API as the TV (`GET /api/v1/channels`, `/api/v1/guide`, `/api/v1/sources`) with the same public read-only API token — build-time property `-PnorthstreamApiToken=...`, NEVER hard-coded in source (grep clean). Guide requests are batched 250/batch, like the TV. The socket to the TV is used ONLY for commands and current-state queries (current channel, favourites list).

**TV-side support — minimal, additive (v0.6.1).** One new file, `data/CompanionServer.kt`: a raw TCP `ServerSocket` on fixed port **8091**, newline-delimited JSON, NO new dependencies. It runs ONLY while North Streams is open (started in `MainActivity.onStart`, stopped in `onStop`). No background service, no foreground service. A bind failure is recorded and shown in Settings → Companion — it never crashes the app.

### Protocol (port 8091, one JSON object per line, one response per request)

```
Pair (no token yet):
  phone -> {"type":"pair","code":"123456"}
  tv    -> {"type":"paired","ok":true,"token":"<hex>"}
         | {"type":"error","ok":false,"error":"..."}

Command (token required):
  phone -> {"type":"command","token":"<hex>","command":"dpad_up"}
  phone -> {"type":"command","token":"<hex>","command":"play_channel","channelId":123}
  phone -> {"type":"command","token":"<hex>","command":"set_search_text","text":"cbc"}
  tv    -> {"type":"result","ok":true[, ...data]}
         | {"type":"error","ok":false,"error":"..."}
```

Commands: `dpad_up`, `dpad_down`, `dpad_left`, `dpad_right`, `ok`, `back`, `home`, `play_pause`, `stop`, `volume_up`, `volume_down`, `mute`, `play_channel`, `set_search_text`, `current_channel`, `favourites`, `unpair`. Queries return data in the result object: `current_channel` → `playing` / `channelId` / `channelName` / `kind`; `favourites` → `favourites: [{id, name}]`.

**Pairing flow:** TV generates a 6-digit code (single-use, expires after 5 minutes) from the new Settings section **"Companion"** (16th section, after Recordings — it also appears in the guide's right side drawer, which iterates the same section list). The section shows the TV's Wi-Fi IP address, the server status (running on port 8091 / bind error), the code with its expiry time, paired status, and Unpair. A correct code issues a random 32-byte hex token, stored on the TV in SettingsStore (`companion_token` — never logged, deliberately NOT in the backup snapshot, like the parental PIN hash) and on the phone in its own DataStore. Every later message carries the token; a bad/missing token is refused with "Not paired — pair this phone from Settings → Companion on the TV." Unpair (TV section or the phone's `unpair` command) revokes the token.

**Command mapping (all onto the TV app's EXISTING internal actions — playback/navigation were not re-implemented):** D-pad/OK inject real key events via `dispatchKeyEvent` (ACTION_DOWN + ACTION_UP) on the main thread, so the TV's own focus system moves. `back` = leave the player / step out of a settings page / go home — already on the home screen fails honestly ("Already on the home screen"), never silently. `home` = stop playback if playing, then the guide. `play_pause` = the existing `togglePlayPause()`; fails honestly ("Nothing is playing.") when nothing is loaded. `stop` = the player's own Back path, extracted into one shared `exitPlayer()` used by both. `volume_up/down/mute` = `AudioManager.adjustStreamVolume(STREAM_MUSIC, …)` — the TV's own volume. `play_channel` = the same lookup + parental-PIN gate as a tap on the TV — a locked channel fails honestly instead of opening a PIN screen the phone cannot answer. `set_search_text` fills the TV's search field and opens the search screen. A command the TV cannot honour fails with its reason string, never silently.

**Honest limits, stated in the TV Settings section AND the phone app:** the remote works only while North Streams is open on the TV. If the app is closed, the port is closed and the phone says "North Streams isn't open on the TV" — it never pretends to connect.

**Untouched as required:** playback, guide, menus, settings (except the one new section), recording, MultiView, reminders, VOD — all untouched except the additive server + the one Settings section. ChannelCache stays at v7 (no migration); the player Back path is one shared `exitPlayer()` with identical behaviour.

### Work log (Companion)
| Date (CST) | Who | What |
|---|---|---|
| 2026-12-01 ~08:30 | Builder | TV server + Companion module written (new module `:companion`, 12 new files; TV: 5 edited + 1 new). Branding copied byte-identical (md5-verified). |
| 2026-12-01 ~08:36 | Builder | **FIRST BUILD FAILED** — one compile error only: `unresolved reference 'sp'` (missing `androidx.compose.ui.unit.sp` import in companion `ui/Screens.kt`). The TV module compiled clean in that same pass. Fixed with the one import; rebuilt. |
| 2026-12-01 ~08:40 | Builder | **BUILD SUCCESSFUL** — `./gradlew :app:assembleRelease :companion:assembleRelease` (offline, no-daemon) in 2m 33s. Both APKs signed with the release key (signer cert SHA-256 matches `1e955a…61ea` on both; `apksigner verify` exit 0 on both — only the standard Gradle META-INF `.version` warnings on the TV APK). Only warnings are the pre-existing deprecated Media3 `SelectionOverride` APIs (v0.4.0 tech debt, untouched) plus the known Kotlin-daemon-connect failure that falls back to compiling without the daemon (VM quirk, same as past builds). |

### Build evidence (v0.6.1 + Companion v1.0.0, for the release step)
- TV APK (build output, gitignored): `~/workspace/northstream/app/app/build/outputs/apk/release/app-release.apk`
- TV release copy (gitignored): `~/workspace/northstream/NorthStream-v0.6.1.apk` — 11,467,460 bytes, SHA-256 `8bf3031fe1bc009ad3b5b0b3345a9627b3f70a813a345176af0c2332a95c712f` (re-verified after copy; build output and release copy identical)
- Companion APK (build output, gitignored): `~/workspace/northstream/app/companion/build/outputs/apk/release/companion-release.apk`
- Companion release copy (gitignored): `~/workspace/northstream/NorthStream-Companion-v1.0.0.apk` — 7,099,898 bytes, SHA-256 `439c3d465f6a748122b1daeb2891d2342eb797081459806918b014629322b8c7` (re-verified after copy; build output and release copy identical)
- Signer cert SHA-256 (both APKs): `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA` — matches the release key
- TV: versionCode 13, versionName 0.6.1, package `ca.goattees.northstream`, label "North Streams", leanback-launchable (aapt2)
- Companion: versionCode 1, versionName 1.0.0, package `ca.goattees.northstream.companion`, label "North Streams Remote", minSdk 24, targetSdk 34, NO leanback feature (aapt2)
- Must-not-regress confirmed in source: HLS mime-type fix present (PlaybackEngine.kt:816 `currentMimeType ?: APPLICATION_M3U8`), stream fallback present (:485 "trying stream N of M"), BufferProfiles exact per §8.1 (Balanced 30k/50k/2.5k/5k, Stability 60k/120k/5k/10k, Low Latency 10k/15k/1k/2k), keepScreenOn assignments only in PlaybackEngine, 5 s controls auto-hide, guide batching 250 (TV + phone), ChannelCache DATABASE_VERSION 7 unchanged
- API token NOT hard-coded anywhere in source (grep clean on both modules); no keystore/signing files in the commit; no TiviMate code/assets; no AI images; no new service names (only the pre-existing "does not carry Netflix/Hulu/Prime Video" disclaimer in About)
- `backend/public/version.json` in the repo now carries the real sha256 `8bf3031fe1bc009ad3b5b0b3345a9627b3f70a813a345176af0c2332a95c712f`, version 0.6.1, versionCode 13 — the hosted copy must be byte-identical to this file. The phone APK has NO version.json entry (the parent hosts it as a separate file).

### Release checklist (coordinator, after build)
- [x] Release build of BOTH modules from clean tree with `-PnorthstreamApiToken=...` (token in build brief), same release keystore (signer SHA-256 must match `1E:95:5A:14:88:A7:49:75:56:93:85:D8:1B:05:6F:9A:26:8B:B4:04:96:FF:61:3A:0F:15:4B:73:21:96:61:EA`) — **DONE 2026-12-01 ~08:40**
- [x] APKs copied to `~/workspace/northstream/NorthStream-v0.6.1.apk` and `~/workspace/northstream/NorthStream-Companion-v1.0.0.apk`; SHA-256s recorded here (re-verified after copy); `backend/public/version.json` sha256 filled with the real TV SHA-256 — **DONE 2026-12-01 ~08:40**
- [ ] TV APK + `version.json` hosted at `https://northstream.goat-tees.ca/` — upload route: BROWSER TASK via parent (no SSH config for srv49.swhc.ca; do NOT attempt blind SSH logins against the owner's hosting). Parent to upload NorthStream-v0.6.1.apk to /home/xdhb2564/northstream.goat-tees.ca/ and version.json to the same docroot.
- [ ] Companion APK hosted as a separate file (same docroot, or the parent's chosen route) — it has NO version.json entry.
- [ ] Hosted APK SHA-256s verified by own download (curl), both files
- [ ] Everything committed to main; coordinator independent verification. APKs, keystore, signing properties confirmed gitignored and NOT committed.
- [ ] Report to parent: versions + SHA-256s + what changed + what could not be verified. No install on the TV or the phone.

### Not verified — only the owner on his phone + the Hisense 55E6SF can prove these
No on-device test was possible. Unproven on real hardware: **the whole companion milestone** — pairing with a real 6-digit code (code shown on the TV, entered on the phone), the token surviving an app restart on both sides, D-pad/OK key injection actually moving focus in the TV UI (the injection path is the standard `dispatchKeyEvent` route, but only a real remote session proves the TV's Compose focus responds to it), play/pause/stop/volume doing what they should from the phone, play_channel starting the right channel (including the honest failure for a PIN-locked channel), set_search_text landing in the TV's search field, the current-channel line and favourites list matching the TV, the "isn't open on the TV" message when the app is closed, the 5-minute code expiry and single-use behaviour, unpair from both sides, and the phone app's catalogue/guide loading over the live backend. Also unproven: the companion app installing and running on the owner's phone at all (minSdk 24, portrait, touch UI — no phone was available here), and the TV's Wi-Fi IP address being the one the phone can reach (both must be on the same Wi-Fi network; the TV reports its first non-loopback IPv4 address).

### Decisions recorded (Companion)
- **One version, one delivery — nothing split.** The phone app + TV support shipped together as v0.6.1 / v1.0.0 in a single build pass, per the brief. The only build failure was a missing import, fixed in the same pass.
- **No Material3 — built from foundation primitives.** The offline closure has no Material3 (and no Material2 components, only material-icons-core), so the phone UI is hand-built from `foundation`/`ui` primitives. This is a deliberate, recorded constraint of the offline build, not a design choice against Material.
- **One short socket connection per request.** No persistent connection, no heartbeat, no reconnection logic — the phone connects, sends one line, reads one reply, closes. On a LAN this keeps the protocol and the failure modes small; a refused connection is the honest "isn't open" signal.
- **Volume is the TV's own volume.** The remote's volume keys adjust `STREAM_MUSIC` on the TV via AudioManager (mute toggles via `ADJUST_MUTE`). It does not scale the player's internal volume — that would silently do nothing on a Fire TV whose volume is the TV's.
- **The pairing token is deliberately excluded from backups**, like the parental PIN hash. A restored token would pair a phone the owner may have unpaired; pairing again with a fresh code is the safe path.
- **The phone app has no version.json entry and no in-app update check.** The parent hosts it as a separate file; the TV's updater only knows about the TV APK.
