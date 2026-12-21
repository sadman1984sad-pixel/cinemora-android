# CINEMORA adult and mature-source catalogue

## Current source feed

The app consumes the public metadata-only JSON feed at:
- https://adultwebcensus.com/data/sites.json

The publisher's current download page describes this as **884 profiled sites**. Its overview separately reports **1,703 sites in the expanding census**, but only 884 are currently included in the published site-census JSON. CINEMORA must not present the 1,703 figure as imported records.

Attribution: Adult Web Census (adultwebcensus.com). The publisher states that the CSV/JSON datasets are free to use with attribution; keep this attribution in the UI and documentation.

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
