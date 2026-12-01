# NorthStream — Plex Canada + Samsung TV Plus Canada (2026-11-30)

Owner approved "Add Plex and Samsung TV Plus". Same job as the Pluto
build: two new FAST sources, same pattern (importer + blanket approval
SQL + source registry row each). Catalogue only — watch history and other
features are a separate, unapproved plan addition and were NOT built.
Nothing here touched the live database, the host, or the app.

## Deliverables

| File | What it is |
|---|---|
| `backend/jobs/import-plex-ca.php` | Plex Canada importer (CLI, chunked + checkpointed, `--dry-run`) |
| `backend/jobs/import-samsungtvplus-ca.php` | Samsung TV Plus Canada importer (same pattern) |
| `approve-plex-canada.sql` | Approval SQL — all 465 Plex streams + Plex source |
| `approve-samsungtvplus-canada.sql` | Approval SQL — all 293 Samsung streams + Samsung source |
| `SOURCES.md` (updated) | Plex Canada + Samsung TV Plus Canada rows added |
| This report | Playlist evidence, verification, and the parent's remaining steps |

## Part 1 — Plex Canada playlist

- **Source**: https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plex_ca.m3u
  (re-downloaded fresh 2026-11-30; 219,729 bytes).
- **Counts (measured)**: **465 channels, 465 streams, 465 logos**.
  No duplicate channel-ids or URLs. Two channel names appear twice
  ('Deal Or No Deal', 'The World Poker Tour') — both entries share one
  channel row (keyed by name) with two feeds/streams, so the import
  yields **463 channel rows and 465 streams**. Every entry has a
  channel-id and a logo. All groups are "Canada" (465).
- **Playlist shape**: `#EXTINF:-1 channel-id="<uuid>" tvg-id="<uuid>"
  tvg-chno="" tvg-name="<name>" tvg-logo="<https://provider-static.plex.tv/...>"
  group-title="Canada",<display name>` — same shape the Pluto parser
  handles; no importer adaptation was needed.
- **Stream URL domain (the key fact)**: every one of the 465 stream
  URLs is on **Plex's own EPG domain, `epg.provider.plex.tv`**
  (`/library/parts/<uuid>/?X-Plex-Token=<token>`). This is NOT a proxy
  relay — it is Plex's own domain. Each URL carries the same single
  shared 20-character token published in the playlist (one distinct
  token value across all 465 entries). That token is the playlist's
  published token, NOT a per-user credential. If Plex rotates it, the
  next daily re-import picks up the new playlist — but all 465 streams
  would break until then, so the Phase 4 health worker must watch it.
- **EPG**: the playlist header names
  `https://github.com/matthuisman/i.mjh.nz/raw/master/Plex/ca.xml.gz`
  — recorded in the importer header for Phase 5; not fetched.

## Part 2 — Samsung TV Plus Canada playlist

- **Source**: https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/samsungtvplus_ca.m3u
  (re-downloaded fresh 2026-11-30; 87,831 bytes).
- **Counts (measured)**: **293 channels, 293 streams, 293 logos**.
  No duplicate names, channel-ids or URLs; every entry has a
  channel-id, a channel number and a logo. Groups: Music 42, Sports &
  Outdoors 26, Home & Food 24, Comedy 22, Reality TV 21, News &
  Opinion 21, Entertainment 20, Kids 19, plus smaller groups.
- **Playlist shape**: `#EXTINF:-1 channel-id="<id>" tvg-id="<id>"
  tvg-chno="<n>" tvg-name="<name>"
  tvg-logo="<https://tvpnlogopus.samsungcloud.tv/...>"
  group-title="<group>",<display name>` — same shape as Pluto.
- **Stream URL domain (the key fact)**: all 293 stream URLs are
  `https://jmp2.uk/stvp-<id>` — the same jmp2.uk proxy as Pluto, but
  in redirector form (no `.m3u8` suffix). Verified live 2026-11-30:
  the URL 302-redirects to **Samsung's own stream domain,
  `sis-global.prod.samsungtv.plus`** (`/v1/tvpprd/sc-....m3u8` with
  SSAI ad-insertion placeholders `{PSID}`, `{APP_DOMAIN}` etc.). So
  the content IS Samsung's own stream, reached via the playlist's
  published redirect form — the same basis the owner already accepted
  for Pluto's jmp2.uk URLs.
- **EPG**: the playlist header names
  `https://github.com/matthuisman/i.mjh.nz/raw/master/SamsungTVPlus/ca.xml.gz`
  — recorded in the importer header for Phase 5; not fetched.

## Part 3 — Sample verification (curl from this VM, 2026-11-30)

### Plex — 14 sampled, 9 working, 5 geo-gated

| Channel | Result |
|---|---|
| 48 Hours | HTTP 200 + #EXTM3U |
| 60 Minutes | HTTP 200 + #EXTM3U |
| 21 Jump Street | HTTP 200 + #EXTM3U |
| 24 Hour Free Movies | HTTP 200 + #EXTM3U |
| 123GO! | HTTP 200 + #EXTM3U |
| Billiard TV | HTTP 200 + #EXTM3U |
| HOT BENCH | HTTP 200 + #EXTM3U |
| Mr. Bean | HTTP 200 + #EXTM3U |
| Pop Adult | HTTP 200 + #EXTM3U |
| CTV Movies | HTTP 404 — "Channel not available in current location" (stable on retry) |
| FilmRise Made In Canada | HTTP 404 — same message (stable on retry) |
| Spark TV Light & Love | HTTP 404 — same message |
| The Hotel Inspector | HTTP 404 — same message |
| UnXplained Zone | HTTP 404 — same message |

The 5 failures are Plex's own explicit geo/availability gate ("Channel
not available in current location") — the VM is outside Canada. Same
treatment as the 27 geo-blocked CBC/Radio-Canada streams in the Pluto
build: approved on basis, NOT proven to play; the TV in Calgary is the
proof.

### Samsung — 14 sampled, 7 working, 7 failing with 403 (retried, stable)

| Channel | Result |
|---|---|
| Baywatch | HTTP 200 + #EXTM3U |
| 21 Jump Street | HTTP 200 + #EXTM3U |
| CBC Comedy | HTTP 200 + #EXTM3U |
| Hagerty | HTTP 200 + #EXTM3U |
| Luxe Fireplace Vibes | HTTP 200 + #EXTM3U |
| Ocean Vibes | HTTP 200 + #EXTM3U |
| Stingray Spa | HTTP 200 + #EXTM3U |
| American Pickers | HTTP 403 at Samsung's origin (stable on retry) |
| 48 Hours | HTTP 403 at Samsung's origin (stable on retry) |
| Conan O'Brien TV | HTTP 403 at Samsung's origin (stable on retry) |
| Duck Dynasty | HTTP 403 at Samsung's origin (stable on retry) |
| Silent Witness & New Tricks | HTTP 403 at Samsung's origin (stable on retry) |
| Triton Poker | HTTP 403 at Samsung's origin (stable on retry) |
| Z Nation | HTTP 403 at Samsung's origin (stable on retry) |

The 7 failures are NOT dead streams and NOT third-party relays: the
jmp2.uk URL resolves, 302-redirects to Samsung's own
`sis-global.prod.samsungtv.plus`, and Samsung's origin answers 403.
The split (7 work, 7 fail through the identical redirect path with the
identical SSAI placeholders) is consistent with **per-channel
geo/rights gating from the checking server's location** — the failing
channels are the ones whose licensing does not cover this VM's region.
They are expected to play in Canada, and the blanket approval stands
on that basis, stated plainly here. The on-TV test MUST include one of
the seven (e.g. 48 Hours) to prove or disprove the geo theory — if it
also fails on the TV in Calgary, the cause is not geo and the Samsung
approval needs revisiting.

### Nothing rejected

No playlist entry in either service turned out to be a third-party
relay of unknown provenance or a login-gated broadcaster stream, so
nothing was excluded from the blanket approvals. (The Plex "CTV
Movies" entry is Plex's own FAST channel of that name, not Bell's CTV
— it is geo-gated, not a premium-channel stream.)

## Part 4 — Importers

Both files clone `import-pluto-tv.php` exactly (CLI, flock,
jobs-table checkpoint, 500-record chunks, `--fresh` / `--force` /
`--max-chunks` / `--cache-dir` / `--playlist-url` / `--dry-run` /
`--help`):

- `backend/jobs/import-plex-ca.php` — source row `plex-ca` (type
  `fast`, approval stays `pending`); channels keyed by (name,
  network='Plex'); one feed per channel (feed_id = Plex channel-id);
  one stream per entry; logos stored with in_use=1. Streams land
  unapproved + disabled. Min playlist size 200 (465 expected).
  Cache dir `/home/xdhb2564/northstream-cache/plex-ca`.
- `backend/jobs/import-samsungtvplus-ca.php` — source row
  `samsungtvplus-ca` (type `fast`, approval stays `pending`); channels
  keyed by (name, network='Samsung TV Plus'); same shape. Min playlist
  size 100 (293 expected). Cache dir
  `/home/xdhb2564/northstream-cache/samsungtvplus-ca`.

Both importers never write approvals and never touch any other
source's rows. Same-url duplicates are flagged by the end-of-run
duplicate detection — never merged or deleted.

**Checks done here**: PHP-aware brace/paren/bracket balance scan
passed on both files (an early whole-file scan falsely flagged the
Samsung file — the naive stripper choked on apostrophes inside
comments; a line-local depth scan confirms both files end at depth
0). No PHP binary exists on this VM, so `php -l` was NOT run here —
it is owed on the host (see parent steps).

## Part 5 — Approval SQL files

- **`approve-plex-canada.sql`**: one blanket INSERT + UPDATE by
  source (`plex-ca`, type `fast`) approving all 465 Plex streams with
  the uniform Plex basis, plus the Plex source listing approval.
  Idempotent. Ends with verification queries (expected: 465 approved
  Plex streams, **463 Plex channels** — the two duplicate names share
  a channel row).
- **`approve-samsungtvplus-canada.sql`**: same shape for
  `samsungtvplus-ca` (expected: 293 approved Samsung streams, 293
  Samsung channels).

Combined catalogue after both files (if no import skips): **1,107
approved streams** (349 already approved + 465 Plex + 293 Samsung).
If an import skips playlist streams whose URLs already exist under
another channel (the Pluto import skipped 7 this way), the per-source
approved count will be lower by that many — those URLs are already
approved under their other channel, so nothing is lost from playback.

## Open questions / things to watch

1. **Plex shared token**: one 20-character token covers all 465
   streams. If Plex rotates it, every Plex stream breaks until the
   next daily re-import refreshes the playlist. The health worker
   must watch Plex stream health as a group, not one by one.
2. **Samsung 403s (7/14)**: the geo theory is the best explanation
   available from the VM, but it is a theory — the on-TV test of
   48 Hours (or another of the seven) in Calgary is the proof. If it
   fails there too, the Samsung approval needs revisiting.
3. **Plex geo-gated 5**: same as the CBC geo-blocked streams —
   approved on basis, unproven until the TV test.
4. **Overlap**: Plex, Samsung and Pluto share many channels (48 Hours,
   21 Jump Street, etc.). The importers flag same-URL duplicates and
   never merge; the catalogue grows by unique streams, not by the raw
   465 + 293.

## What the parent still has to do (in order)

1. **Deploy both importers**: copy `backend/jobs/import-plex-ca.php`
   → `/home/xdhb2564/northstream-jobs/import-plex-ca.php` and
   `backend/jobs/import-samsungtvplus-ca.php` →
   `/home/xdhb2564/northstream-jobs/import-samsungtvplus-ca.php`.
   Run `php -l` on both (and re-run the DEPLOY.md step-g lint over
   `northstream-jobs/*.php`). Create the cache dirs
   `/home/xdhb2564/northstream-cache/plex-ca` and
   `/home/xdhb2564/northstream-cache/samsungtvplus-ca`.
2. **Dry-run each first** (writes nothing):
   `/usr/local/bin/php /home/xdhb2564/northstream-jobs/import-plex-ca.php --dry-run`
   (expect 465 channels, 463 new channel rows, 465 streams) and
   `/usr/local/bin/php /home/xdhb2564/northstream-jobs/import-samsungtvplus-ca.php --dry-run`
   (expect 293 channels, 293 streams).
3. **Run both imports** (manual first run so they can be watched):
   same commands without `--dry-run`. Confirm each `jobs` row
   (`import-plex-ca`, `import-samsungtvplus-ca`) is `done` with the
   counts above (Plex: 465 processed / 463 channels / 465 streams /
   465 logos; Samsung: 293 / 293 / 293 / 293).
4. **Add two cron lines** (daily, staggered so they do not clash with
   the Pluto 04:00 line or each other; the existing lines are
   import-iptv-org every minute, detect-duplicates 03:00, backup
   02:00, Pluto 04:00, Softaculous 23:23 — do NOT touch them):
   `30 4 * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-plex-ca.php >> /home/xdhb2564/northstream-logs/import-plex-ca.log 2>&1`
   `0 5 * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-samsungtvplus-ca.php >> /home/xdhb2564/northstream-logs/import-samsungtvplus-ca.log 2>&1`
5. **Apply `approve-plex-canada.sql`** via phpMyAdmin Import on
   `xdhb2564_northstream` (after step 3).
6. **Apply `approve-samsungtvplus-canada.sql`** the same way (after
   step 3).
7. **Run the verification queries** at the end of each SQL file.
   Expected: 465 approved Plex streams / 463 Plex channels; 293
   approved Samsung streams / 293 Samsung channels;
   servable-without-approval = 0 (re-check the total from the
   free-catalogue file: 349 + 465 + 293 = 1,107 approved streams if
   no import skips). Also re-run the DEPLOY.md §3.5 verification
   queries (NSFW 0, blocklisted 0, servable-without-approval 0).
8. **Check the API**: `GET /api/v1/sources` should list `iptv-org`,
   `pluto-tv-ca`, `plex-ca` and `samsungtvplus-ca`;
   `GET /api/v1/channels` should include Plex and Samsung channels.
9. **On-TV test** (v0.2.0): confirm the catalogue shows, play a
   stream in Calgary — especially one Plex geo-gated channel (e.g.
   CTV Movies) and one Samsung 403 channel (e.g. 48 Hours), plus one
   stream from each service that verified 200 here. This is the proof
   the geo theory holds, not the SQL output.

## Failures / limits (stated plainly)

- No PHP binary on this VM: `php -l` not run here; owed on the host.
- No live DB access in this task: the SQL was generated against the
  playlist data. If the live DB differs (e.g. same-URL skips), the
  verification queries will show it.
- Only 14 streams per service were curled; the blanket approvals rest
  on the services' uniform basis (Plex's own domain / Samsung's own
  domain via its published redirect) plus the sample. The Phase 4
  health worker checks every approved stream after import.
- The Samsung 403 explanation (per-channel geo/rights gating) is
  inferred from the evidence (redirect resolves, Samsung origin
  answers, 7/14 split on identical request shape) — it is not proven
  until the TV test.
- The Plex token value was never printed or stored in any deliverable
  (only its length and a hash prefix were recorded during analysis).
