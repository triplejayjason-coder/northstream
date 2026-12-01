# NorthStream — Free Catalogue Build (2026-11-30)

Owner approved "Build the free catalogue into NorthStream" (catalogue only —
watch history and other features are a separate, unapproved plan addition
and were NOT built). This report is the evidence for what was done and what
is still owed. Nothing here touched the live database, the host, or the app.

## Deliverables

| File | What it is |
|---|---|
| `backend/jobs/import-pluto-tv.php` | Pluto TV Canada importer (CLI, chunked + checkpointed, `--dry-run`) |
| `approve-free-catalogue.sql` | Approval SQL — 108 streams / 45 channels (iptv-org + Global News Calgary) |
| `approve-pluto-canada.sql` | Approval SQL — all 249 Pluto TV Canada streams + Pluto source |
| `SOURCES.md` (updated) | Pluto TV Canada row added to the source registry |
| This report | Audit evidence, rejections, and the parent's remaining steps |

## Part 1 — Audit of the 2,694 imported streams

Method: re-downloaded the upstream API files (the parent's /tmp copies were
gone when this task started; re-fetched sizes match: channels 8.0 MB /
31,976, feeds 8.1 MB / 45,570, streams 4.1 MB / 19,426, blocklist 80 KB /
776), replicated the importer's eligibility filter (CA/US, not NSFW, not
blocklisted, not closed, ≥1 English feed) → 4,528 eligible channels,
2,694 streams — the same totals as the live import. Then 133 curl checks
from this VM (93 + 35 retries/re-checks + 5 CMAF variants), each recorded
with HTTP code and first bytes.

### Approved — 108 streams / 45 channels (all with a documented basis)

Every stream below was verified by curl in this task (HTTP 200 + #EXTM3U),
except the 27 geo-blocked ones marked (G) — those returned HTTP 403 from
Akamai because this VM's egress IP is outside Canada; they are the
broadcasters' own Canada-only streams and are expected to play in Calgary,
but that is NOT verified yet and must be confirmed on the TV.

| Channels | Streams | Basis (one line) | Verified |
|---|---|---|---|
| CBC News Network | 4 | CBC's own public free stream (CloudFront intl; CBC linear CDN geo_allow_ca; Roku + Xumo FAST distribution) | 3× 200, 1× 403 (G) |
| CBC Television | 14 | CBC's own public free streams on CBC's linear CDN (cbcrclinear-tor.akamaized.net); CBC Gem free tier | 14× 403 (G) |
| Ici Radio-Canada Télé | 14 | Radio-Canada's own public free streams on its CDN (rcavlive / rcavlive-dai / amdici) | 2× 200, 12× 403 (G) |
| ABC News Live | 1 | ABC/Disney's own Akamai CDN; ABC News Live is free | 200 |
| ABC News Live 1–10 | 16 | ABC/Disney's own Akamai CDN (720p + 1080p CMAF variants) | 16× 200 |
| CBS News 24/7 | 2 | CBS's own streaming CDN (cbsnstream.cbsnews.com); free | 2× 200 |
| CBS News locals (13 cities) | 13 | CBS's own streaming CDN (cbsnstream / lineup.cbsivideo.com); free local news | 13× 200 |
| NBC News NOW | 3 | NBCUniversal's own FAST feeds (fast.nbcuni.com / Xumo CloudFront) | 3× 200 |
| Bloomberg TV | 13 | Bloomberg's own streams (bloomberg.com) + Bloomberg FAST feeds (Wurl / Samsung headend) | 13× 200 |
| Bloomberg Originals | 7 | Bloomberg's own streams (bloomberg.com) + FAST feeds (Wurl / Google DAI / Samsung) | 7× 200 |
| CityNews Calgary / Toronto / Vancouver / Edmonton | 4 | Rogers' own CityNews CDN (citynewsregional.akamaized.net); free local news | 4× 200 |
| Knowledge Network | 1 | BC public broadcaster's own stream (CloudFront) | 200 |
| PBS | 7 | PBS's own live-streaming CDN (lls.pbs.org) + PBS FAST feed (Google DAI) | 7× 200 |
| PBS Kids (+ Alaska / Hawaii / Mountain / Pacific) | 5 | PBS Kids' own CDN (livestream.pbskids.org) | 5× 200 |
| World Channel | 2 | PBS's own live-streaming CDN (lls.pbs.org) | 2× 200 (gzip manifest) |
| TVOKids | 1 | TVO's own Brightcove Fastly live stream | 200 (see caveat) |
| Global News Calgary (Pluto) | 1 | Pluto TV Canada free FAST, playlist's published URL (jmp2.uk proxy) | 200 on retry (see flaky note) |

Caveats on approved streams:
- **TVOKids**: the approved URL carries a signed JWT token that may expire.
  The non-token Brightcove URL is dead (HTTP 400). Health checks will catch
  it if the token dies; the URL would then need replacing via the admin.
- **CityNews Edmonton**: its URL is a variant rendition of the same Rogers
  live event as Calgary (Regional_Live_8). Verified #EXTM3U; it is on
  Rogers' own CDN, so the basis holds.
- **Bloomberg Originals #335** needs Referer `https://www.bloomberg.com/originals`
  + the Edge UA — both are already stored on the stream row from the import.
- **Geo-blocked (27 streams)**: CBC Television 14, CBC News Network
  geo_allow_ca 1, ICI Télé 12. Approved on basis, NOT proven playable —
  the on-TV test in Calgary is the proof.
- **jmp2.uk proxy is flaky from this VM**: Global News Calgary returned
  HTTP 000 on the first attempt, then HTTP 200 + #EXTM3U on retry. Same
  proxy serves all 249 Pluto streams; expect intermittent failures and
  let the Phase 4 health worker watch them.

### Checked and REJECTED (with reason)

| Stream | Reason |
|---|---|
| CTV (CTV.ca) — `stream.cammonitorplus.net/1712` | Third-party relay, not Bell's stream. HTTP 000 (dead). No basis. |
| CTV Life Channel — `185.246.209.113/ANIMALPLANETHD` | Bare-IP restream server; path says ANIMALPLANETHD (mislabeled). HTTP 000 (dead). No basis. |
| CTV 2 Atlantic — `stream.cammonitorplus.net/1731` | Third-party relay, not Bell's stream. HTTP 000 (dead). No basis. |
| BNN Bloomberg — DASH `.mpd` on Bell's 9c9media CDN | HTTP 400 Invalid URL (dead). BNN is a paid cable channel; no evidence of a free stream. No basis. |
| CPAC English — CloudFront `groupa/live/...` | Basis would be fine (free public affairs) but the URL returns HTTP 503 on all 3 checks. Excluded pending re-check. |
| PBS KETS / KHET / KUON / WNJT | HTTP 204 No Content twice — manifest empty. Excluded. |
| TVOKids Brightcove (`bcovlive-a.akamaihd.net/...`) | HTTP 400 Invalid URL (dead). Excluded; Fastly JWT variant approved instead. |
| NBC News NOW (`livehub-voidnet.onrender.com`) | HTTP 200 (works) but a third-party relay on a free hosting platform, unknown operator. Rejected on provenance. |
| Bloomberg TV bare-IP / skygo.mn / smartplaytv.in / aynaott.com | Third-party relays. Not verified; rejected on provenance. |
| PBS Kids Eastern/Central (streamhoster) + PBS Kids (tvsen7.aynascope.net) | Provenance unconfirmed (commercial streaming platform / relay). Rejected. |
| All other jmp2.uk streams in the DB (618 total) | Not individually verified in this task. Pluto Canada ones are covered by the Pluto importer + `approve-pluto-canada.sql`; US Pluto variants are redundant with the broadcaster-owned streams already approved. Left unapproved. |
| NASA, NHK, DW, France 24, Sky News, Al Jazeera, Euronews, CPAC French, Savoir Média, Télé-Québec, C-SPAN, CBC Kids, APTN, TVO (main) | No streams in the imported set at all (0 streams or channel absent). Nothing to approve. |
| Premium/cable — Citytv, Crave 1–4, Discovery CA, Disney CA, Bravo CA, Global main | No playable stream exists in iptv-org's data (0 streams each; Disney CA / Global News not in the DB at all). Stated plainly: there is nothing to approve for these from iptv-org. |

## Part 2 — Pluto TV Canada importer

`backend/jobs/import-pluto-tv.php` — same style/location as
`import-iptv-org.php` (CLI, flock, jobs-table checkpoint, 500-record chunks,
`--fresh` / `--force` / `--max-chunks` / `--cache-dir` / `--playlist-url` /
`--dry-run` / `--help`).

- **Source**: `https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plutotv_ca.m3u`
  (verified live 2026-11-30).
- **Counts (measured from the playlist)**: **249 channels, 249 streams,
  249 logos**. No duplicate names, channel-ids or URLs; every entry has a
  channel-id and a logo; all 249 stream URLs are on jmp2.uk. Groups: Local
  News 27, Comedy 24, Reality 20, Sports 16, Drama 12, True Crime 11,
  Movies 11, Home + Food 10, Kids 10, Classic TV Comedy 10, Crime Drama 10,
  plus 14 smaller groups.
- **Import shape**: source row `pluto-tv-ca` (type `fast`, approval stays
  `pending`); channels keyed by (name, network='Pluto TV') so iptv-org
  channels with the same display name are never touched; one feed per
  channel (feed_id = Pluto channel-id); one stream per entry; logos stored
  with in_use=1. Streams are inserted WITHOUT status/approval_status, so
  they land unapproved + disabled. The importer never writes approvals.
- **Expected duplicates**: some Pluto URLs already exist in the DB under
  iptv-org's Pluto-branded channels (e.g. CBS News 24/7). Duplicate
  detection runs at the end and flags them as same-url pairs — never merges.
- **Not fetched**: the playlist header names an EPG
  (`i.mjh.nz/.../PlutoTV/ca.xml.gz`) — recorded in the file header for
  Phase 5; this importer does not fetch it.
- **Checks done here**: PHP-aware brace/paren/bracket balance scan passed.
  No PHP binary exists on this VM, so `php -l` was NOT run here — it is
  owed on the host (see parent steps).

## Part 3 — Approval SQL files

- **`approve-free-catalogue.sql`** (1,518 lines): 108 INSERTs into
  `stream_approvals` + 108 UPDATEs setting streams approved+active, each
  matched by (channel `iptv_org_id`, stream URL) so a URL not in the DB
  matches 0 rows instead of erroring. Section A = the 107 iptv-org streams
  above; Section B = Global News Calgary (applies only after the Pluto
  import has run); Section C = iptv-org source listing approval (needed
  only for the app's Sources screen — channels play without it). Every
  statement is idempotent (skips already-approved and rejected rows).
  Ends with verification queries (expected: 108 approved+active streams /
  45 channels; servable-without-approval must be 0).
- **`approve-pluto-canada.sql`** (53 lines): one blanket INSERT + UPDATE
  by source (`pluto-tv-ca`, type `fast`) approving all 249 Pluto streams
  with the uniform Pluto basis, plus the Pluto source listing approval.
  Idempotent. Ends with verification queries (expected: 249 approved
  Pluto streams, 249 Pluto channels).

Combined catalogue after both files: **357 approved streams** (108 + 249).

## Open questions / things to watch

1. **CBC Television 14 vs 7.** The parent's earlier DB check suggested only
   7 CBC Television streams in the live DB, but the upstream API holds 14
   and the importer should have imported all 14. The SQL resolves by URL,
   so only rows that exist get approved. The verification query at the end
   of `approve-free-catalogue.sql` will show the real number — if it is 7,
   check the import log and the `streams` table for the other 7 URLs before
   assuming they are missing.
2. **Geo-blocked streams (27)** are approved on basis but unproven in
   Calgary. If they do not play on the TV, they are not a basis problem —
   they are a geo/DRM problem to investigate then.
3. **jmp2.uk flakiness** (000 then 200) — watch the Pluto streams' health
   after import; if the proxy is unreliable, the Pluto catalogue will look
   broken even though the basis is sound.
4. **TVOKids JWT expiry** — the approved URL carries a signed token; if it
   stops working, replace the URL via the admin (the basis stays valid).
5. **CPAC English (503) and the four PBS 204 stations** — re-check in a
   later pass; they were excluded only because they could not be verified
   as playable, not because the basis failed.

## What the parent still has to do (in order)

1. **Deploy the Pluto importer**: copy
   `backend/jobs/import-pluto-tv.php` →
   `/home/xdhb2564/northstream-jobs/import-pluto-tv.php`. Run `php -l` on
   it (and re-run the DEPLOY.md step-g lint over `northstream-jobs/*.php`).
   Create the cache dir `/home/xdhb2564/northstream-cache/pluto-tv`
   (the importer creates it, but the cron user must be able to write it).
2. **Dry-run first** (writes nothing):
   `/usr/local/bin/php /home/xdhb2564/northstream-jobs/import-pluto-tv.php --dry-run`
   Expect: 249 channels, 249 new streams (minus any URLs already in the
   DB, which it reports as same-url duplicates-to-be-flagged).
3. **Run the import** (manual first run so it can be watched; the whole
   249-channel playlist fits in one invocation at 500/chunk):
   `/usr/local/bin/php /home/xdhb2564/northstream-jobs/import-pluto-tv.php`
   Confirm the `jobs` row for `import-pluto-tv` is `done` and the counts
   (249 channels / 249 streams / 249 logos).
4. **Add the cron line** (daily is proportionate — the playlist changes
   rarely; the iptv-org importer already runs every minute):
   `0 4 * * * /usr/local/bin/php /home/xdhb2564/northstream-jobs/import-pluto-tv.php >> /home/xdhb2564/northstream-logs/import-pluto-tv.log 2>&1`
5. **Apply `approve-free-catalogue.sql`** via phpMyAdmin Import on
   `xdhb2564_northstream` (Sections A + C now; Section B matches 0 rows
   until step 3 is done — re-apply the file after step 3, it is idempotent).
6. **Apply `approve-pluto-canada.sql`** via phpMyAdmin Import (after step 3).
7. **Run the verification queries** at the end of each SQL file. Expected:
   108 approved+active streams / 45 channels (main file); 249 Pluto
   streams / 249 Pluto channels (Pluto file); servable-without-approval = 0.
   Also re-run the DEPLOY.md §3.5 verification queries.
8. **Check the API**: `GET /api/v1/channels` should now return the
   catalogue (was `{"channels":[]}`); `GET /api/v1/sources` should list
   `iptv-org` and `pluto-tv-ca`.
9. **On-TV test** (v0.2.0): confirm the catalogue shows, play a stream in
   Calgary — especially one geo-blocked CBC/Radio-Canada stream and one
   Pluto stream. This is the proof the catalogue works, not the SQL output.

## Failures / limits (stated plainly)

- No PHP binary on this VM: `php -l` not run here; owed on the host.
- No live DB access in this task: the SQL was generated against the
  imported set computed from the upstream API with the importer's own
  filter. If the live DB differs (see the CBC Television 14-vs-7 note),
  the verification queries will show it.
- The /tmp source files from the parent's session were gone at task start;
  all upstream data was re-downloaded (sizes match the parent's).
- The geo-blocked streams (27) are approved on basis but NOT proven to play
  — that proof can only come from the TV in Calgary.
- No premium/cable channel (CTV, Citytv, Crave, Discovery, Disney, Bravo,
  Global main) has an approvable stream from any source checked. The
  catalogue is the biggest legal free one available from these sources.
