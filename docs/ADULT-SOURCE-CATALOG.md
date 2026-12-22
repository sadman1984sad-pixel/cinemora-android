# CINEMORA adult and mature-source catalogue

## Current source feed

The app consumes the public metadata-only JSON feed at:
- https://adultwebcensus.com/data/sites.json

The publisher's current download page describes this as **884 profiled sites**. Its overview separately reports **1,698 sites in the expanding census**, but only 884 are currently included in the published site-census JSON. CINEMORA must not present the 1,698 figure as imported records.

Attribution: Adult Web Census (adultwebcensus.com). The publisher states that the CSV/JSON datasets are free to use with attribution; keep this attribution in the UI and documentation.

## Additional candidate-domain feed

The app downloads the **NetAPI extended adult-domain list**:
- https://netapi.com/api2/netapi-adult-extended.txt
- Source and license page: https://netapi.com/list-of-adult-websites/
- License: Creative Commons Attribution 4.0 (CC BY 4.0); keep an active source link and attribution in the app.

NetAPI's published snapshot on 2026-12-20 06:29 UTC reported **390,594 extended-list domains** and **77,257 strict-list domains**. Counts change with the publisher's daily rebuild. These are **adult-classified candidate domains**, not verified video websites. The extended set includes the strict set and a broader, lower-confidence group, so false positives are expected. CINEMORA keeps feed-derived records in a separate `candidate` category and labels them as unverified; a domain match is not proof that it hosts a film, is reachable, permits playback, is licensed, or is available in the user's region.

The raw feed is stored in app-private storage and refreshed no more than once per 24 hours. If download fails, the last cached copy is used. It is parsed as one public domain per line, deduplicated and validated. It is not treated as a collection of media URLs or scraped page content.

CINEMORA also has three locally curated routing entries: **TXXX** (`txxx.com`) is listed as an adult video destination; its inclusion confirms only the site/domain entry, not the availability or playability of any specific title. **CineDirecto** (`cinedirecto.com`) is labelled as an external-link directory, while **HotMovs** (`hotmovs.com`) is labelled as an age-restricted video destination. Their presence allows indexed result links to be recognised; it does not guarantee that any specific title or player remains available.

## Import and cache rules

- Refresh the metadata feed at most once per 24 hours when the 18+ source panel is opened.
- Keep the last successfully parsed feed in SharedPreferences for offline use.
- Merge the remote feed with locally curated adult and mature-film providers by canonical domain.
- Accept only valid public HTTPS domains, records marked `live`, and the supported source categories.
- Reject local, IP-literal and .onion domains.
- Filter records whose public name/domain contains age-ambiguous or child-coded signals; rejected records are not searched or opened.
- Do not infer video availability from a domain's `live` status.

## Search and access boundaries

- Search uses public search-engine indexes and can be incomplete, rate-limited, blocked, region-limited or stale.
- Search results are discovery links, not playback verification or a claim that the media is licensed.
- The year range is applied to reliable year metadata when present; unknown-year results remain visible and are labelled as unconfirmed.
- A result page can be tried in CINEMORA's embedded WebView or opened in the external browser after a user action.
- Embedded playback depends on the provider's own player, cookies, DRM, network and regional availability. If it refuses embedding, use the external-browser option.
- No login, paywall, provider API restriction, age check, regional restriction or other access control is bypassed.
- Adult content remains behind the app's age-confirmation notice. A self-attestation is not a legal age-verification solution where stronger assurance is required.

## Permissions

The source catalogue requires only the app's existing `INTERNET` permission. It does not need contacts, location, microphone, camera, media-library or phone-state permissions.


## Curated tube-video destinations

The locally curated catalogue also includes these adult video platforms: **XNXX** (`xnxx.com`), **XVideos** (`xvideos.com`), **xHamster** (`xhamster.com`), **SpankBang** (`spankbang.com`), **Eporner** (`eporner.com`), **YouPorn** (`youporn.com`), **RedTube** (`redtube.com`) and **TNAFlix** (`tnaflix.com`). These entries were already present in `AdultSourceScout.kt`; this section makes their curated status explicit in the source catalogue documentation. Their inclusion is not a live availability, title-match, licensing or playback check. Search results remain subject to provider, network, regional, age and account restrictions.
