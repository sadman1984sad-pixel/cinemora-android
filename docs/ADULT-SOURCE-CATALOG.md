# CINEMORA adult and mature-source catalogue

## Current source feed

The app consumes the public metadata-only JSON feed at:
- https://adultwebcensus.com/data/sites.json

The publisher's current download page describes this as **884 profiled sites**. Its overview separately reports **1,698 sites in the expanding census**, but only 884 are currently included in the published site-census JSON. CINEMORA must not present the 1,698 figure as imported records.

Attribution: Adult Web Census (adultwebcensus.com). The publisher states that the CSV/JSON datasets are free to use with attribution; keep this attribution in the UI and documentation.

## Additional candidate-domain feed

The app also downloads the **NetAPI strict adult-domain list**:
- https://netapi.com/api2/netapi-adult-strict.txt
- Source and license page: https://netapi.com/list-of-adult-websites/
- License: Creative Commons Attribution 4.0 (CC BY 4.0); display an active source link and attribution in the app.

The publisher currently reports 81,488 domains in its strict list. These are **adult-classified candidate domains**, not 77,257 verified video websites. The app keeps them in a separate `candidate` category and labels them as unverified. It does not claim that they host video, are active, provide legal playback, or are available in the user's region.

The raw feed is stored in app-private storage and refreshed no more than once per 24 hours. If download fails, the last cached copy is used. It is parsed as one public domain per line, deduplicated and validated. It is not treated as a collection of media URLs or scraped page content.

As of the publisher's 2026-12-20 22:52 UTC update, the same page also reports **407,955 domains** in its extended list (326,467 beyond the strict list). CINEMORA deliberately imports the strict list only; the wider set carries weaker evidence and a higher false-positive rate.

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
- Links open only after a user action, through Android's external browser chooser.
- No login, paywall, provider API restriction, age check, regional restriction or other access control is bypassed.
- Adult content remains behind the app's age-confirmation notice. A self-attestation is not a legal age-verification solution where stronger assurance is required.

## Permissions

The source catalogue requires only the app's existing `INTERNET` permission. It does not need contacts, location, microphone, camera, media-library or phone-state permissions.
