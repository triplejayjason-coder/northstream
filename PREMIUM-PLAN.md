# NORTHSTREAM — Premium Plan (open-core)

**Date:** 2026-12-01
**Status:** DRAFT — price decided 2026-12-01 (C$19.99/yr + C$59.99 lifetime); other owner decisions pending (see §9). No building, no charging, no store submission until approved.
**Benchmarks:** TiviMate Premium, 2026 pricing ~US$9.99/year or ~US$33.99 lifetime, up to 5 devices, bought through the Companion app via Google Play Billing. (Older $4.99/yr / $19.99 lifetime figures are outdated.) IMPlayer (HzApps), ~US$20/year or ~US$35 lifetime — player-only, no channels; its headline Premium feature is cloud sync across devices. Beware copycat sites called "iMPlayer IPTV" selling channel subscriptions — they are not the app.

## 1. The hard truth: open-core, not a paywall on the current app

The repo went public on 2026-12-01 under the MIT licence with **all** the code in it — including recording, 4-way MultiView, the Companion remote, catch-up, reminders and Stalker support. MIT means anyone can build the full app free, forever, from the public code. That cannot be undone.

So Premium cannot be "the same code with a lock." The Pro value has to be something the public code alone does not give:

1. **A licence server + convenience** — one-tap unlock, no building it yourself.
2. **New Pro-only features built in a CLOSED module** going forward, never in the public repo.
3. **A service** — cloud sync, multi-device management, support.
4. **Store builds** — the easy install path (Play / Amazon) is itself the product for most users.

## 2. What stays free — forever

Everything in v0.7.0, already public under MIT. It cannot be taken back, and taking it back would break trust anyway:

- Live TV (the full free catalogue), full TV guide, favourites, search.
- Your own playlists: M3U, Xtream Codes, Stalker Portal (on-device only).
- Movies + Series from the Internet Archive, continue-watching, reminders.
- Catch-up where the provider supports it; parental PIN; local backup & restore.
- Recording while the app is open, 2- and 4-way MultiView, the Companion remote.

## 3. What is Pro — new, closed, and genuinely extra

Pro features are built in a private module, never committed to the public repo. The public repo must always build a working free app on its own.

| Pro feature | Why it is Pro | Status |
|---|---|---|
| Background recording | Recordings finish while the app is closed (foreground service) | NOT BUILDABLE right now — the v0.8.0 build was blocked twice; do not promise or sell it until it is proven on the Hisense |
| Cloud sync | Favourites, playlists, settings and watch state across devices | Buildable now — the honest first Pro feature |
| Multi-device licence | One licence, up to 5 devices (TiviMate parity) | Part of the licence model (§5) |
| Network-storage recording | Record to SMB/NAS instead of local storage only (TiviMate has this) | Future Pro feature, after background recording works |
| Priority support + early access | Direct support line and early builds | Service, not code |

Note: Pro is NOT a copy of TiviMate or IMPlayer Premium's feature lists — most of those lists (recording while open, MultiView, Companion, backup & restore, multiple playlists, favourites, catch-up) is already free in North Streams; a few items don't apply (no ads to remove; the free guide feeds only cover ~2 days). IMPlayer's headline Premium feature — cloud sync — is North Streams' first Pro feature.

## 4. The rule that protects the catalogue

**Charge for the app's features, never for the channels.** The free FAST sources are free for a free app. Selling access to their streams is a different deal with those providers and is not covered by the authorization basis in plan §6. Premium is a player licence, exactly like TiviMate Premium: the channels are not included and are not being sold.

## 5. Payments + licence model (sideloaded first)

- **Square (owner decision 2026-12-01)** — the same Square Canada account he already uses for 3G invoicing. Checkout API / payment links for one-time payments; Subscriptions API for the yearly plan (ANNUAL cadence supported; works in Canada). No Play billing until there is a Play listing; no Amazon IAP until there is an Appstore listing. Square's per-transaction fee applies (confirm the rate in his Square dashboard); Play/Amazon take 15–30% later.
- **Square caveats (verified 2026-12-01)** — the Subscriptions API needs a customer profile with a valid email (Square sends the invoices and receipts to it); subscription checkout is invoice-based (charges the card on file or sends an invoice); there is no hosted customer portal like Stripe's, so cancellations and plan changes go through the API. No Square connector exists in Muse — API access has to be set up when the build starts (custom connector, credentials in the Secure Vault).
- **Keep the money separate** — Premium products live as their own Square items, apart from the 3G invoicing, so the two income streams never mix.
- **Licence keys, no accounts at first** — the buyer gets a key, enters it in Settings → Premium, the app validates it against the NorthStream backend (new `licences` table + validation endpoint + Square webhook on `invoice.payment_made`), caches the result on device. One key covers up to 5 devices.
- **The licence server is the Pro moat** — the public code cannot validate against his server without a key.
- **Refunds** — Square handles them (Refunds API); policy to be decided (§7). Proposal: 7-day refund on the yearly plan, no refunds on lifetime after activation.

## 6. Pricing (decided 2026-12-01)

**Canadian dollars (owner decision 2026-12-01).** TiviMate is the wrong price anchor: it is only a player — the buyer still has to pay a provider separately for channels and a guide. North Streams is the whole setup: the player plus a 1,500+ channel free catalogue, a 2-day guide, Movies + Series, the phone app, the web version and the Companion remote, with no subscription needed. TiviMate's price (~US$9.99/yr, ~US$33.99 lifetime — roughly C$14/year and C$49 lifetime) is the floor, not the target. Same for IMPlayer (~US$20/yr or ~US$35 lifetime, player-only): its headline Premium feature is cloud sync — the first Pro feature North Streams is building. Against both, the decided price (C$19.99/yr) undercuts on yearly and sits above on lifetime (C$59.99 vs ~US$34–35).

| Plan | Proposed price | Notes |
|---|---|---|
| Yearly | C$19.99/year | 7-day free trial; renews until cancelled |
| Lifetime | C$59.99 once | Pays for itself in 3 years |
| Devices | 5 per licence | TiviMate parity |

Prices in Canadian dollars; Square Canada settles in CAD, so there is no currency conversion on his payouts; taxes extra where applicable. The free app stays free — no forced upgrade, no ads in the free tier (ads are a separate decision, not part of this plan).

## 7. Store distribution — the prerequisite

Sideloading only reaches people he sends the link to. Premium earns nothing without users.

1. **Amazon Appstore first** — Fire TV is the audience; free to publish. Needs a privacy policy (the app sends a device ID + licence key to his server for validation — disclose it), store assets (screenshots, feature graphic, description), and review.
2. **Google Play second** — US$25 one-time developer account; Play Billing becomes an option then.
3. IPTV player apps are allowed on both stores if they do not provide infringing content. NorthStream only plays free, legal streams — but review can be strict, so the listing must be honest: a player only, no channels included.

## 8. Sequence

1. **Owner decisions (§9)** — price, trial, device limit, refund policy, first Pro feature.
2. **Licence server** — `licences` table, key generation, validation endpoint, Square webhook + subscription plans. No app changes yet.
3. **Pro gating in the app** — Settings → Premium screen, licence entry, locks for NEW Pro features only. Nothing already free gets locked.
4. **First Pro feature** — cloud sync (buildable now). Background recording joins Pro only when it is proven on the Hisense.
5. **Private Pro module** — Pro code lives outside the public repo; release APKs are built from public + private together; the public repo still builds the free app alone.
6. **Store listings** — Amazon first, then Play, with the free app as the funnel and Pro as the in-app upgrade.
7. **Launch** — Pro section on the splash page, README update, announcement.

## 9. Decisions needed from the owner

1. Price: DECIDED 2026-12-01 — C$19.99/yr + C$59.99 lifetime.
2. Trial: 7 days on yearly, or none?
3. Device limit: 5 per licence, or another number?
4. Refund policy: the §5 proposal, or another?
5. First Pro feature: DECIDED 2026-12-01 — cloud sync first (owner tapped 'Build cloud sync first'). Build started as v0.8.0 (versionCode 15): licence server + Pro gating + sync client in a private Pro module. Background recording joins Pro later, when it is proven.
6. Store order: Amazon first, or Play first?

## 10. What not to do

- Do not paywall anything already free in v0.7.0 — it is public MIT code and anyone can build it free.
- Do not sell or promise background recording until it is proven on the Hisense 55E6SF.
- Do not charge for the channels or the catalogue.
- Do not put Pro code, licence keys, or Stripe secrets in the public repo.
