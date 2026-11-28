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
