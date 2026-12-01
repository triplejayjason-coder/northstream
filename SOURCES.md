# NorthStream — Upstream Sources

Every upstream source, its URL, its licence, and its approval status.
A source listed here is **not** authorized for playback until its approval
status is `approved` with a documented basis. Importing data from a source
never authorizes it.

## Data sources

| Source | URL | Licence | Approval status |
|---|---|---|---|
| iptv-org (database / API / playlists) | https://github.com/iptv-org/iptv, https://github.com/iptv-org/database, https://github.com/iptv-org/api | Unlicense (code) / CC0 badge (data) — public-domain dedication | Discovery and metadata only. Streams imported from iptv-org are unapproved and disabled until a per-stream or per-source authorization basis is documented in `stream_approvals` / `source_approvals`. |
| iptv-org EPG grabber | https://github.com/iptv-org/epg | Unlicense | Tool under feasibility test (§10 of the plan). Not a production dependency until the test passes. |
| Pluto TV Canada (FAST) | https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plutotv_ca.m3u (playlist generated from Pluto TV's published channel list) | Pluto TV is a free ad-supported service; the playlist is a third-party aggregation of Pluto TV's published channels — a permissive licence on the playlist does not licence the video content itself | Importer built 2026-11-30 (`backend/jobs/import-pluto-tv.php`); source row stays `pending` until individually approved with a documented basis in `source_approvals` (§6.3). Streams stay unapproved/disabled until per-stream approval (see `approve-pluto-canada.sql`). |
| Plex Canada (FAST) | https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plex_ca.m3u (playlist generated from Plex's published channel list) | Plex is a free ad-supported service; the playlist is a third-party aggregation of Plex's published channels — a permissive licence on the playlist does not licence the video content itself | Importer built 2026-11-30 (`backend/jobs/import-plex-ca.php`); source row stays `pending` until individually approved with a documented basis in `source_approvals` (§6.3). Streams stay unapproved/disabled until per-stream approval (see `approve-plex-canada.sql`). |
| Samsung TV Plus Canada (FAST) | https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/samsungtvplus_ca.m3u (playlist generated from Samsung TV Plus's published channel list) | Samsung TV Plus is a free ad-supported service; the playlist is a third-party aggregation of Samsung TV Plus's published channels — a permissive licence on the playlist does not licence the video content itself | Importer built 2026-11-30 (`backend/jobs/import-samsungtvplus-ca.php`); source row stays `pending` until individually approved with a documented basis in `source_approvals` (§6.3). Streams stay unapproved/disabled until per-stream approval (see `approve-samsungtvplus-canada.sql`). |
| Xumo Play (FAST) | https://raw.githubusercontent.com/BuddyChewChew/xumo-playlist-generator/main/playlists/xumo_playlist.m3u (playlist generated from Xumo Play's published channel list) | Xumo Play is a free ad-supported service; the playlist is a third-party aggregation of Xumo Play's published channels — a permissive licence on the playlist does not licence the video content itself | Importer built 2026-11-30 (`backend/jobs/import-xumo-play.php`); source row stays `pending` until individually approved with a documented basis in `source_approvals` (§6.3). Streams stay unapproved/disabled until per-stream approval (see `approve-xumo-play.sql`). US service — zero Canada-tagged entries. |
| Free-TV/IPTV curated playlist | https://github.com/Free-TV/IPTV | Not verified — check before use | Not approved. Licence must be verified before any use. |
| Internet Archive (VOD) | https://archive.org | Per-item (Public Domain Mark / CC, uploader-asserted) | Per-title licence check required. US public domain ≠ Canadian public domain. |
| Library of Congress National Screening Room | https://www.loc.gov/programs/national-screening-room/ | Per-item rights statements | Per-title check required. |
| epgshare01 (XMLTV fallback) | https://epgshare01.online/ | Not stated — pass-through only | Not approved as a production source until evaluated. |
| epg.pw (XMLTV fallback) | https://epg.pw/ | Not stated — pass-through only | Not approved as a production source until evaluated. |
| open-epg (XMLTV fallback) | https://www.open-epg.com/ | Not stated — pass-through only | Not approved as a production source until evaluated. |
| i.mjh.nz (FAST XMLTV) | https://github.com/matthuisman/i.mjh.nz | Not verified | Not approved. |

## FAST sources

FAST sources (Pluto TV, Plex, Samsung TV Plus, Roku, Tubi, Xumo, or any
other) are **individually evaluated and approved**. There is no blanket FAST
approval. Each approval is recorded in the backend `source_approvals` table
with basis, evidence link, decider and date. None is approved at project start.

## Notes

- A permissive licence on a playlist or database does **not** licence the
  video content itself.
- The iptv-org `blocklist.json` is honoured on every import; blocklisted and
  `is_nsfw` channels are always excluded.
- Takedown path: a removal request disables the channel and is logged.
  See the plan (§6).
