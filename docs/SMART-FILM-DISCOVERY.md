# CINEMORA — Smart Film Discovery

## Status
Planned feature for the 0.8.3 development cycle. This document records the agreed product scope; it does not claim that discovery has already been implemented or that this PR contains the complete feature.

## User flow
1. A dedicated "التتبّع الذكي" screen accepts a film title, alternate titles, actor, or release year.
2. Normalize Arabic, English, and French titles and match candidates using available metadata (year, cast, director, runtime, and poster).
3. Search public web indexes, reviewed provider catalogs, and sources explicitly configured by the user.
4. Present results grouped by availability, language, subtitle options, source type, and verified playback status.
5. Let the user open a result deliberately, retry a provider, compare alternatives, and save trusted entries locally.
6. Keep user-added sources, favorites, and saved library entries when searches or catalog refreshes run.

## Free and legal availability
- Prioritize genuinely free, authorized viewing: public-domain collections, rights-holder uploads, official ad-supported services, broadcaster libraries, and other providers that expressly permit free viewing.
- Show whether a result is free, ad-supported, free with an account, rental/purchase, or unavailable in the user's region. Never describe a paid or region-blocked result as free and playable.
- Do not search for, index, recommend, or link unauthorized copies, pirate streaming sites, torrent releases, or unauthorized cinema recordings. Do not bypass subscriptions, geo-restrictions, authentication, paywalls, or provider controls.
- User-added M3U entries are treated as user-provided sources; the app must not assume that a playlist is licensed or that every listed stream is lawful.

## Copy / quality labels
- Where a reviewed, authorized provider supplies reliable technical metadata, display its source quality label, such as WEB-DL, WEBRip, Blu-ray, or broadcast/SD/HD/4K.
- CAM and TS are cinema-recording release labels commonly associated with unauthorized copies. Do not use them as search targets or as a way to locate pirated copies. If such labels appear in untrusted metadata, do not promote or link the item; mark it unavailable for discovery.
- Never infer quality from a filename alone. Distinguish provider-reported quality from a quality level actually verified by playback.

## Source coverage
- Public web search, public film metadata catalogs, reviewed legal streaming catalogs, and official broadcaster / rights-holder libraries.
- User-added M3U playlists and explicitly configured provider endpoints, subject to the source-handling rules above.
- Dark-web/Onion coverage is not enabled by default. Any future inclusion must be limited to specifically reviewed, lawful, publicly documented services where access is permitted. There is no promise of indexing the whole dark web or discovering private services.

## Safe link handling
- Treat every remote title, URL, playlist, and response as untrusted data.
- Do not automatically open Onion links, download files, execute content, or follow redirect chains without user action.
- Reject malformed URLs and unsupported schemes; allow HTTP(S) and separately approved endpoints only.
- Show source/domain, region, access type, last-checked time, and a clear status: verified playable, reachable but playback unverified, region-restricted, or unavailable.
- Do not label a stream playable based only on a successful HTTP response. Playback verification must use a bounded, non-destructive check and respect provider rules.

## Local persistence and refresh
- Cache metadata and user-approved source entries locally.
- Refresh only on user request or an explicitly enabled schedule; refresh must never clear saved entries, playlists, favorites, or user edits.
- Preserve the catalog across app restarts and recover gracefully from offline use, timeouts, and partial provider failures.

## Phased implementation
1. Provider/result models, multilingual title normalization, local persistence, and tests.
2. Legal-provider catalog and public metadata/search adapters with bounded timeouts, deduplication, and safe URL validation.
3. Result screen with free/legal/region/language/subtitle/quality filters and transparent source status.
4. Optional reviewed provider adapters only after legal, privacy, transport, and reliability review.
5. Integration tests for persistence, duplicate matching, broken links, region restrictions, redirects, and provider failures.

## Acceptance criteria
- Searches do not silently clear the local library or playlists.
- Duplicate films are disambiguated by year and available metadata.
- Every result identifies its source, free/paid access type, region availability, and verification status.
- Quality labels are provider-sourced; CAM/TS metadata is not used to locate unauthorized copies.
- Network errors and timeouts do not crash the app.
- No unreviewed source is opened or downloaded automatically.
- Providers can be enabled or disabled independently.
