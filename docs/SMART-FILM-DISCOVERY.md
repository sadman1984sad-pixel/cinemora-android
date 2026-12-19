# CINEMORA — Smart Film Discovery

## Status
Planned feature for the 0.8.3 development cycle. This document records the agreed scope; it does not claim that the feature is implemented or that an APK is ready.

## User flow
1. A dedicated "التتبّع الذكي" screen accepts a film title, alternate titles, actor, or release year.
2. The search normalizes Arabic, English, and French titles and matches candidate films using available metadata (year, cast, director).
3. Search providers return public web results and sources explicitly configured by the user or maintained in a reviewed provider catalog.
4. Results are grouped by source type and language, with subtitles and playback-link availability shown only when verified.
5. The user can open a result deliberately, retry a provider, and save useful sources to the local library.

## Source coverage
- Public web search, public film catalogs, and publicly accessible streaming indexes.
- User-added M3U playlists and explicitly configured provider endpoints.
- Dark-web/Onion coverage is limited to specifically reviewed, lawful, publicly documented services and only where access is permitted. There is no promise of indexing the whole dark web or discovering private services.

## Safe link handling
- Treat every remote title, URL, and response as untrusted data.
- Do not automatically open Onion links, download files, execute content, or follow redirect chains without user action.
- Do not bypass authentication, paywalls, access controls, or provider restrictions.
- Reject malformed URLs and unsupported schemes; restrict network requests to HTTP(S) and explicitly approved Onion endpoints through a separately reviewed transport.
- Show domain/source, last checked time, and a clear status: verified playable, reachable but playback unverified, or unavailable.
- Do not label a stream playable based only on a successful HTTP response.

## Local persistence
- Cache metadata and user-approved source entries locally.
- Refresh on user request; optional scheduled refresh must not clear saved entries or user playlists.
- Preserve user edits and favorites across app restarts and catalog refreshes.

## Phased implementation
1. Provider and result models, title normalization, local persistence, and tests.
2. Public-web/provider search adapter with bounded timeouts, deduplication, and safe URL validation.
3. Result screen with filters, status, source details, and user-controlled open action.
4. Optional reviewed Onion provider adapter only after transport, privacy, and safety review.
5. Integration tests for persistence, duplicate matching, broken links, redirects, and provider failures.

## Acceptance criteria
- A search never silently clears the local library or playlists.
- Duplicate films are disambiguated by year and available metadata.
- Every result identifies its source and verification status.
- Network errors and timeouts do not crash the app.
- No unreviewed source is opened or downloaded automatically.
- Search providers can be enabled or disabled independently.
