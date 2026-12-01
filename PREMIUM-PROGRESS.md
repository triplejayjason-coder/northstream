# North Streams Premium (v0.8.0) — progress ledger

Owner decisions 2026-12-01: open-core Premium. Everything in v0.7.0 stays
FREE forever. Pro = new features only + a licence server. Price decided:
**C$19.99/year + C$59.99 lifetime, 5 devices per licence** (per-licence
configurable, default 5), Canadian dollars, **Square Canada** (same Square
account as 3G invoicing). First Pro feature: **cloud sync** (favourites,
playlists, settings, VOD watch positions). Background recording is NOT in
scope — it joins Pro later, when proven. Trial length, refund policy and
the exact device limit are still open.

**Build-only.** Nothing below was deployed to the live host, nothing was
created in Square, nothing was submitted to any store. The hosted v0.7.0
APK and version.json were not touched by this build (version.json in the
repo now says 0.8.0 — that is the *next* release manifest, for the deploy
step, not the live file).

## What was built

### Backend (repo `backend/`, files only)

- `backend/migrations/006-premium.sql` — `licences` (key_hash CHAR(64),
  SHA-256 only, the key itself is NEVER stored; key_hint last 4; plan
  yearly/lifetime; status active/cancelled/expired/revoked; device_limit
  default 5; buyer_email; square_customer_id/subscription_id/invoice_id;
  created_at; expires_at NULL = lifetime), `licence_devices`
  (licence_id, device_id random UUID per install — NOT a hardware/Android
  ID, device_label, first_seen, last_seen; unique licence+device),
  `sync_data` (licence_id, data_type ENUM
  favourites/playlists/settings/vod_positions, payload MEDIUMTEXT JSON,
  updated_at BIGINT Unix ms; unique licence+type). Idempotent
  (IF NOT EXISTS). No rows touched; no approval state changes.
- `backend/src/LicenceApi.php` — GET /api/v1/licence/config
  ({checkout_url}); POST /api/v1/licence/validate (licence key +
  device_id + device_label → valid, plan, status, devices used/limit,
  expires_at, devices[] with 8-char short id + label + last_seen);
  POST /api/v1/sync/upload and /api/v1/sync/download per data type.
  Last-write-wins by updated_at (upload applies only when newer than
  stored; download returns the stored copy). Rate-limited per IP.
  Key format NSP-XXXX-XXXX-XXXX-XXXX, alphabet without I/L/O/0/1.
  Licence validity: active always valid; cancelled valid until
  expires_at; expired when expires_at passed; revoked invalid.
  First-seen device registers while a slot is free; a full licence
  refuses new devices with reason device_limit. Max body 512 KB.
  POST (not GET) for sync/download so the key never lands in a URL/log.
- `backend/src/SquareWebhook.php` — POST /api/v1/square/webhook.
  Verifies `x-square-hmacsha256-signature` =
  base64(HMAC-SHA256(secret, notification_url + body)); secret from
  config `square_webhook_secret` (empty → 500; bad signature → 401).
  Handles `invoice.payment_made` (with subscription_id: first payment
  creates a yearly licence expires_at now+365d, renewal extends by 1y
  from current expiry or now; without subscription_id: lifetime licence
  expires_at NULL; dedupes by invoice id; emails the key ONCE to the
  buyer address Square provides via PHP mail() from info@goat-tees.ca;
  no email → licence still created + logged without the key) and
  `subscription.updated`/`subscription.canceled` (CANCELED → status
  cancelled, honoured to stored expires_at; ACTIVE → back to active).
  Other events acknowledged + ignored. Failures → 500 so Square retries.
- `backend/src/Config.php` — canonical keys `square_webhook_secret`
  (aliases square_webhook_signature_key, square_signature_key) +
  `square_checkout_url` (alias square_checkout), with accessors.
  `backend/config.example.php` — both keys added, empty values.
- `backend/src/bootstrap.php` — requires LicenceApi.php +
  SquareWebhook.php. `backend/public/index.php` — routes
  /api/v1/licence/* and /api/v1/sync/* to LicenceApi and
  /api/v1/square/webhook to SquareWebhook BEFORE Api::handle (the
  read-only token check never applies to them). `backend/src/Api.php` —
  docblock note that the Premium write endpoints are documented
  exceptions to the read-only API.
- `backend/DEPLOY.md` — new section "Premium (v0.8.0)" (§6.1–6.8):
  migration 006 via phpMyAdmin + verify queries; file copy list; host
  config keys + Square setup steps (yearly C$19.99 subscription +
  lifetime C$59.99 one-time products; webhook subscription;
  signature key → config; mail deliverability check); php -l on host;
  smoke tests; verification queries; one-time licence-issue script
  /tmp/ns-issue-licence.php; rollback (DROP the 3 tables only if all
  counts are 0 + revert PHP files from git).
- `backend/public/version.json` — 0.8.0, versionCode 15, real SHA-256,
  apkUrl https://northstream.goat-tees.ca/NorthStream-v0.8.0.apk.

### App — public repo (open-core)

- New module `app/proapi/` (contract only, public): build.gradle.kts,
  AndroidManifest.xml, `proapi/ProContract.kt` — SyncType enum
  (FAVOURITES/PLAYLISTS/SETTINGS/VOD_POSITIONS, each with the server's
  lowercase `id`); payload models (ChannelPrefSync, FavouritesPayload,
  PlaylistSyncItem = name/kind/url/sort_order ONLY — no credentials,
  PlaylistsPayload, VodPositionSync, VodPositionsPayload);
  **SettingsSnapshot** (moved here from SettingsStore, same
  fields/defaults; PIN hash, companion token, playlist credentials
  deliberately excluded); LicenceDevice, LicenceState (licensed,
  hasKey, plan, status, devicesUsed, deviceLimit, expiresAtMs,
  devices, checkoutUrl, lastSyncText, lastSyncMs, lastError; planLabel
  Yearly/Lifetime); EnterKeyResult (Accepted carries state /
  Rejected / Offline / Error), SyncResult (Done(downloaded, uploaded)
  / NotLicensed / Offline / Failed); SyncLocalData interface (read/apply
  per type; playlists matched by (kind, url), local credentials/channel
  data kept, M3U refreshed, Xtream/Stalker wait for re-sign-in, local
  rows absent from server removed — last-write-wins;
  localUpdatedAt(type) is the dirty timestamp); ProProvider interface
  (isProBuild, state, isLicensed, initialize, enterKey, removeLicence,
  refreshLicence, syncNow, requestSync, startupSync, TV PremiumScreen,
  PhonePremiumSection); FreeProProvider fallback (all no-ops; screens
  say "Premium is not included in this build."). **Reminders are NOT
  a sync type in v1** (stay on-device only).
- `app/settings.gradle.kts` — include(":proapi") always; include(":pro")
  only if file("pro").exists() (private repo cloned into app/pro at
  release-build time).
- `app/app/build.gradle.kts` — versionCode 14 → **15**, versionName
  "0.7.0" → **"0.8.0"**; implementation(project(":proapi")) always;
  implementation(project(":pro")) only when findProject(":pro") != null.
- `app/app/src/main/java/ca/goattees/northstream/data/ProBridge.kt` —
  loads `ca.goattees.northstream.pro.ProProviderImpl` by reflection
  (ctor Context + SyncLocalData) once; falls back to FreeProProvider
  when absent (R8/minify off, so the class name survives).
- `SettingsStore.kt` — imports SettingsSnapshot from proapi; nested
  class removed; sync-dirty keys (per type, long prefs) +
  markSyncDirty(type)/syncDirtyMs(type); dirty-mark added to all
  snapshot-affecting setters and to restoreSettings(); NOT marked:
  parental PIN hash, companion token, recent searches, recordApiFetch.
  restoreSettings gained a `markDirty` parameter (default true) — the
  sync adapter passes false when applying a DOWNLOADED copy, so it
  doesn't bounce straight back to the server as a newer local edit.
- `ChannelCache.kt` — added setPlaylistOrder(id, order) (sync apply)
  and replaceVodPositions(positions) (delete + re-insert in one
  transaction, for sync apply).
- `BackupManager.kt` — SettingsSnapshot references changed to the
  proapi import.
- `SettingsScreen.kt` — PREMIUM_SECTION ("premium", "Premium",
  "Licence, cloud sync and upgrade") + settingsSections(includePremium)
  helper: Premium sits second (after Appearance) when the Pro module
  is present, absent entirely from the free build. SettingsScreen takes
  includePremium and uses the computed list.
- `GuideScreen.kt` — right drawer uses the same computed list
  (computed once, focus list sized from it).
- `MainActivity.kt` — Screen.SET_PREMIUM; "premium" mapped in
  screenForSettingsSection; SettingsScreen called with
  includePremium = ProBridge.hasPro; SET_PREMIUM branch renders
  ProBridge.current.PremiumScreen; ProBridge.init() in onCreate with
  the TV SyncLocalData adapter + lifecycleScope initialize() +
  startupSync(); localDataChanged(type) helper (markSyncDirty +
  ProBridge.requestSync()) called from every mutation point:
  toggleFavorite, toggleHidden, renameChannel, moveChannel,
  moveFavorite, addM3u/addXtream/addStalkerPlaylist,
  removePlaylist, renamePlaylist, movePlaylist, saveVodPosition,
  backup-restore path.
- `PhoneMainActivity.kt` + `PhoneSettings.kt` — same wiring on the
  phone: PhoneScreen.SET_PREMIUM; Premium entry first in the Settings
  hub when ProBridge.hasPro; SET_PREMIUM branch renders
  ProBridge.current.PhonePremiumSection(); back handler returns to
  SETTINGS; ProBridge.init with the phone adapter + startup sync in
  onCreate; localDataChanged at the phone mutation points (same list
  as TV, plus the phone's own add/delete/rename/move playlist and
  toggle/hide/rename/move channel functions).

### App — private module (`:pro`, northstream-pro repo)

- `app/pro/` in this workspace (gitignored in the public repo —
  see below): build.gradle.kts (com.android.library, namespace
  ca.goattees.northstream.pro, compileSdk 34, minSdk 21; deps:
  proapi, compose BOM + ui + foundation, tv-material 1.0.0,
  datastore-preferences 1.1.1, okhttp 4.12.0,
  kotlinx-serialization-json 1.7.1 — all in the offline closure),
  AndroidManifest.xml, README.md, `pro/ProProviderImpl.kt`,
  `pro/PremiumScreens.kt`.
- ProProviderImpl: own DataStore `northstream_premium` (licence key,
  device UUID generated once, cached LicenceState JSON, per-type
  lastServerMs/lastUploadMs, lastSyncMs); OkHttp client (15s connect
  / 30s read+write); LicenceClient (POST validate + GET config);
  SyncClient (upload/download per type with the LWW rules: download
  applied only when server updated_at > lastServerMs AND > local
  dirty stamp; upload only when local dirty > lastServerMs AND >
  lastUploadMs; a stale upload (server moved on) re-downloads and
  applies instead of overwriting); debounced requestSync (~15s);
  startupSync download-then-upload; offline = cached licence keeps
  Pro enabled, re-validate when online; never locks the user out for
  no network. Key normalisation (upper-case, strip spaces/hyphens,
  bare 16 chars get NSP- added, re-grouped with hyphens); format +
  alphabet checks before any network call.
- PremiumScreens: TV PremiumScreen (tv-material3 + local GOAT colour
  constants — :pro cannot import :app classes): upgrade card
  (C$19.99/yr / C$59.99 lifetime, 5 devices, what sync covers),
  checkout button or the plain "checkout link isn't set up yet"
  state, on-screen D-pad keypad entry (same pattern as the parental
  PIN pad; alphabet only, 16 chars after NSP-), licence status
  (plan, status, expiry, devices used/limit), device list, Sync now
  + last-sync text, Check licence again, two-tap Remove licence.
  PhonePremiumSection (foundation primitives only, BasicTextField
  for the key with auto-formatting): same content, phone styling.
  Both screens state the honest limits: reminders never sync; if two
  devices change the same thing, the newest change wins.

## Sync algorithm (as built)

Per type the provider stores lastServerMs + lastUploadMs in its own
DataStore. Download: apply the server copy only when server
updated_at > lastServerMs AND > local dirty time. Upload: when local
dirty time > lastServerMs and > lastUploadMs, upload with updated_at =
dirty time; applied=true → lastUploadMs = lastServerMs = dirty time;
applied=false → download again and apply if newer. Settings uses the
same dirty-timestamp path (setters mark dirty). Favourites payload =
full channel_prefs table (wholesale replace); playlists merge by
(kind, url) preserving local credentials; VOD positions wholesale
replace; settings wholesale via restoreSettings(markDirty=false).
Offline edits keep working because dirty timestamps are marked
whether licensed or not. If two devices edit the same thing, the
newer timestamp wins and the older edit is discarded — that is the
documented v1 behaviour, stated in the Premium screens.

## Verification (all done by Muse, 2026-12-01)

- **Release APK (with Pro): BUILD SUCCESSFUL** in 3m 37s.
  `~/workspace/northstream/NorthStream-v0.8.0.apk` — **11,680,455 B**,
  **SHA-256 89690937cdfbdef583cf26935e877d6d49608c21acfa30094e662f78bd96fa51**,
  versionCode 15, versionName 0.8.0, package ca.goattees.northstream,
  label "North Streams". apksigner verify passes; signer cert
  SHA-256 1e955a1488a74975569385d81b056f9a268bb40496ff613a0f154b73219661ea
  (matches the release key). aapt2: leanback MainActivity + phone
  PhoneMainActivity both launchable. Pro classes present in
  classes3.dex (ProProviderImpl + DTOs + screens, 93 refs).
- **Clean-checkout build (public repo alone): BUILD SUCCESSFUL** in
  2m 27s (worktree at commit 5256a4c, app/pro absent, unsigned).
  APK 11,602,711 B, versionCode 15, versionName 0.8.0, both launchers.
  **Zero references to `ca/goattees/northstream/pro/` in any dex**;
  FreeProProvider present. The free app builds alone, as designed.
  (Two clean-build attempts first failed with D8 OutOfMemoryError in
  dex merging — the D8 worker heap is independent of GRADLE_OPTS, so
  raising -Xmx to 2048m did NOT help; `--max-workers=1` fixed it.
  Recorded in BUILD-ENV.md. Incremental release builds from the
  working tree do not need it.)
- **php -l clean** on all 7 new/changed PHP files (LicenceApi,
  SquareWebhook, Config, bootstrap, index, Api, config.example).
  version.json is valid JSON with 0.8.0 / 15 / real SHA / correct
  apkUrl. (Note: php-cli 8.3 was gone from this VM after a service
  restart — reinstalled from the Ubuntu archive via curl-fetched
  .debs + dpkg, since apt-get update stalls on the egress proxy.)
- **Key generation test:** 5 keys, all NSP-XXXX-XXXX-XXXX-XXXX,
  alphabet excludes I/L/O/0/1, unique, SHA-256 hash stable 64-hex.
- **Secret grep (public repo):** clean. No keystore, signing
  properties, local.properties or Square secrets tracked; the API
  token appears in exactly one tracked file — web/watch.html:146,
  the allowed public-knowledge block (plan §14). `app/pro/` is
  gitignored (verified: `git check-ignore` matches it) and was NOT
  staged or committed.
- **Build fixes found along the way (all in-repo, committed):**
  :proapi needed the Compose Compiler plugin (it declares @Composable
  interface members) + foundation + lifecycle-runtime-compose 2.8.6
  + activity-compose 1.9.2 pins (compose-ui's transitive 2.8.3 /
  activity 1.7.0 are not in the offline closure); library modules
  needed the lint block + a `createEmptyTypedefs` task because
  extractReleaseAnnotations resolves lint-gradle (absent from the
  closure) yet syncReleaseLibJars expects its typedefs output
  (empty file is correct — neither library declares @IntDef
  typedefs); SyncType entries are UPPER-CASE with a lowercase `id`
  property (the server's data_type); VodPositionSync needs
  `updated_ms`; decodeFromJsonElement/decodeFromString need explicit
  imports. MainActivity + PhoneMainActivity were missing all proapi
  imports (added).

## Commits

- Public repo `triplejayjason-coder/northstream`, main:
  **5256a4c** "v0.8.0 Premium foundation (open-core): licence server +
  Pro gating + cloud sync" (backend, proapi, app wiring, version.json,
  PREMIUM-PLAN.md, robots.txt, sitemap.xml, .gitignore). Pushed.
  (A second commit follows with this ledger + the BUILD-ENV.md note.)
- Private repo `triplejayjason-coder/northstream-pro` (created
  2026-12-01, PRIVATE, empty on GitHub): **NOT YET PUSHED — blocked,
  see below.** The module source lives only at
  `~/workspace/northstream/app/pro/` (gitignored) until the push
  lands.

## BLOCKED — private repo push (needs the owner / parent agent)

The private repo was created on GitHub, and an empty clone of it at
`~/workspace/northstream-pro/` triggered an execution-risk check on
the clone result. Per that check I did NOT run any git or build
commands inside `~/workspace/northstream-pro/` and did not touch
that directory again. The :pro module was therefore authored
directly in the build location `~/workspace/northstream/app/pro/`
(my own code, not fetched content) and the release APK was built
from there — that part is verified above. What is still owed: copy
`app/pro/` into the northstream-pro checkout and push it (README,
build.gradle.kts, AndroidManifest.xml,
src/main/java/ca/goattees/northstream/pro/ProProviderImpl.kt,
src/main/java/ca/goattees/northstream/pro/PremiumScreens.kt).
The parent agent should ask the owner whether to go ahead with
processing that cloned private repo despite the execution-risk
check, then push it.

## Honest limits / what is NOT verified

- No on-TV or on-phone behaviour is proven: the Premium screens,
  keypad/keyboard entry, licence validation against the live backend,
  sync between two real devices, offline-cache behaviour, device
  limit refusal, and the upgrade/checkout button have NOT been tried
  on any device. Only the owner on the Hisense + his phone can prove
  those.
- The backend was never deployed: migration 006 was never applied to
  the live DB, LicenceApi/SquareWebhook were never copied to the
  host, the Square webhook secret + checkout URL were never put in
  the host config, and no Square products/subscriptions exist yet.
  The live Square webhook is entirely unproven (signature check,
  licence issue/renewal, key email, cancellation).
- The hosted APK is still v0.7.0; version.json on the host still says
  0.7.0. The v0.8.0 APK + version.json in this repo are staged for
  the deploy step, not live.
- The in-app updater will offer 0.8.0 once version.json is deployed —
  installing it on the TV is itself unproven until the owner does it.
- Trial length, refund policy and the exact device limit are still
  open owner decisions (built as per-licence configurable, default 5).
- The two v0.6.0 deferrals (background recording while the app is
  closed, user-picked recording folder) remain outstanding and are NOT
  in this build. Do not retry that scope (blocked twice before).

## Deploy steps (next stage)

`backend/DEPLOY.md` §6.1–6.8, in order: (1) apply migration 006 via
phpMyAdmin + run the verify queries; (2) copy the backend files to
the host paths (LicenceApi.php + SquareWebhook.php to
/home/xdhb2564/northstream-src/, index.php + bootstrap.php + Config.php
+ config.example.php to their host paths); (3) Square setup — create
the yearly C$19.99 subscription + lifetime C$59.99 one-time products,
subscribe the webhook to invoice.payment_made +
subscription.updated, put the signature key + checkout URL into the
host config.php; (4) php -l on the host; (5) smoke tests (config →
{"checkout_url":""}; validate bogus key → valid:false unknown_key;
sync download bogus key → valid:false; webhook no signature → 401;
free catalogue counts unchanged 1,481/1,546); (6) verification
queries (licences by plan/status; over-limit count must be 0; sync
rows per type; §3.5 re-check); (7) upload NorthStream-v0.8.0.apk +
version.json to the docroot and verify by own download + hash;
(8) new Downloader code + splash page update. Rollback: DROP the 3
tables only if all counts are 0 + revert PHP files from git.
