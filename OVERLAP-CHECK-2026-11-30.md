# Overlap check — verification notes (NOT part of the frozen tracker)

**Status:** verification notes only. Prepared 2026-11-30, while the Discovery & Licensing Tracker
workflow was being frozen by the owner ("complete for now, no further action on Discovery Tracking").
These findings were **NOT** applied to `DISCOVERY-TRACKING.md` or the plan (§6.5) — both were
reverted to exactly the state the owner accepted. One exception, outside my control: the edit to the
North American report page had already been dispatched before the freeze was known, and no cancel
route was available — it completed 2026-11-30, so the page now carries the corrections below while
the frozen tracker does not. Apply the tracker/plan corrections below only when the owner reopens
licensing outreach, after the core NorthStream milestones are complete.

**Method (2026-11-30):** the four public playlist files were fetched fresh; their counts matched
the deployed catalogue exactly (Pluto TV Canada 249, Plex Canada 465, Samsung TV Plus Canada 293,
Xumo Play 438). Every shortlist name was matched by display name / tvg-name, with whole-word
matching for ambiguous terms (ION, AMI, Family — plain substring matching gives false positives:
"AMI" matches "Family"/"Dynamics", "ION" matches "Action"/"Animation"). The iptv-org approved set
(107 streams, FREE-CATALOGUE-REPORT.md) was checked alongside. Caveat: the database holds 242 of
the 249 Pluto playlist streams (7 skipped as duplicate URLs), so a name present in a playlist is in
the catalogue, possibly under a different channel row for those few.

## Findings

**Already in the catalogue (OVERLAP — remove from any "new" claim):**
- Global News BC, Toronto, Edmonton, National — all in Pluto TV Canada (all 14 Global News feeds
  are in the playlist). The Amazon shortlist's headline is overlap, not new.
- Bell FAST suite — CTV News, TSN The Ocho, Corner Gas, Noovo Cinéma/Crime/Ça c'est drôle, and
  CTV @Home/Laughs/Gets Real/Gridlock/Movies/Crime — all in Plex and/or Samsung TV Plus.
- Gusto TV — Samsung TV Plus + Xumo Play.
- Blue Ant core — Love Nature (Xumo), HauntTV (Plex/Pluto), Homeful (all four), Love Pets
  (Samsung). CrimeTime and HistoryTime are genuinely absent.
- Stingray core — Naturescape, Qello, Classica, DJAZZ (Plex/Samsung/Xumo/Pluto). CMusic is
  genuinely absent; the 6 new Roku channels (Aug 2025) are Roku-only, not in these lists.
- Scripps News + ION suite — Scripps News, ION, ION Mystery, ION Plus, Bounce XL, Grit Xtra,
  Laff More — all in Xumo Play.
- FOX Local (17 cities), LiveNOW from FOX, FOX Weather — all in Xumo Play.
- CNN Headlines/Originals, News 12 New York, AccuWeather NOW, APTN Beyond (Pluto) — overlap.
- Degrassi, Teletubbies, Bob Ross, Screambox, RetroCrush — Plex/Samsung/Xumo. PBS Genealogy and
  PBS Nature — Xumo. CBC local news feeds — Pluto (CBC News BC/Calgary/Edmonton/Manitoba/NL/NB/
  North/Nova Scotia/Ottawa). CBS city locals — 13 in the iptv-org approved set, 5+ cities in Xumo.
- CityNews 24/7 West — probable overlap: iptv-org approved set holds CityNews Vancouver (same
  market); feed identity unverified.

**Genuinely absent from all four FAST lists and the iptv-org approved set (the real new core):**
CPAC (iptv-org stream was rejected HTTP 503, never approved), CHCH, CHEK, AMI-tv/télé/AMI+,
CBC News Explore, Uvagut TV, BNN Bloomberg (weak — paid cable, no free-stream evidence),
CP24 (free/subscriber boundary still open), Télé-Québec, TVA+, TFO, NFB (collection, not linear),
Blue Ant CrimeTime/HistoryTime, Stingray CMusic, Caillou, Family FAST channel (no exact match,
Roku-only), HISTORIAN, Docurama, PBS Retro, FOX SOUL, Very Local, WeatherNation, NBC/ABC city
locals, The Weather Channel (free status still unverified). Zeam/NewsON, Local Now and DistroTV
remain partnership/platform targets, not channels; Haystack remains an aggregator target.

**Tubi corollary:** the Bell suite Tubi Canada carries is already in Plex/Samsung, so Tubi creates
no new catalogue value beyond those sources — even though the earlier "Tubi 0 Canada" finding was
superseded by the Oct 2026 Channel Canada list.
