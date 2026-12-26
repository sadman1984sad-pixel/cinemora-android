# CINEMORA — Curated Feature-Film Libraries

This catalogue is a provider directory, not a media scraper or a stream-link feed.

## Integrated provider directory

| Provider | Scope | Access | Official entry |
|---|---|---|---|
| BFI Player Classics | Mature narrative cinema and erotic thrillers | Subscription/rental; varies by region | https://www.bfiplayerclassics.com/sex |
| Tubi | Ad-supported full-length erotic thrillers and mature drama | Free with ads; regional availability varies | https://tubitv.com/category/erotic_thrillers |
| Cultpix | Vintage cult, exploitation and genre features | Subscription | https://www.cultpix.com/ |
| Film&Clips | Official full movies alongside clips and shorts | Free with ads | https://www.youtube.com/results?search_query=Film%26Clips+full+movie |
| Redemption TV | Exploitation, sexploitation and Japanese Pink Cinema features | Subscription and selected VOD | https://redemptiontv.net/ |
| Pink Eiga TV | Japanese Pink Cinema feature catalogue | Subscription; selected downloads | https://www.pinkeiga.tv/ |
| Lust Cinema | Narrative erotic cinema | Subscription | https://lustcinema.com/ |
| PinkLabel.TV | Curated independent sexual cinema, narrative and experimental | Subscription/rentals | https://pinklabel.tv/ |
| Dorcel Vision | Adult feature-film VOD catalogue | Pay-per-view | https://www.dorcelvision.com/en |
| Adult Time | Original adult features and series, plus shorter scenes | Subscription | https://www.adulttime.com/ |
| Sssh.com | Adult narrative features | Subscription | https://sssh.com/ |

TXXX remains visible only as an experimental discovery lead, not a curated full-feature catalogue. It contains many short clips; it must not be used to auto-import results or label clips as feature films. Every title would need independent runtime, story, cast and rights checks.

## App behavior

- The dedicated Arabic tab is **مكتبات الأفلام**.
- Mature, non-explicit libraries are visible by default. Explicit providers remain hidden behind an 18+ self-attestation prompt; this does not replace any legally required age assurance.
- A provider card opens its official library in the in-app HTTPS WebView. Provider sign-in, regional access, subscription, DRM and embedding restrictions remain in force. If embedding is blocked, the user may open the official site in the browser.
- Metadata lookups open the official TMDB or IMDb search pages. This first integration does not scrape provider pages, download film files, or silently import metadata. Structured local metadata sync requires a licensed/API-approved provider integration and credentials.
- Short clips, trailers, promos and ads are not promoted as feature films. A title must have reliable runtime and classification data before it can enter the local feature-film catalogue.
- No paywall, login, geographic restriction, DRM, provider age-check, or access control is bypassed.
- Provider pages and playback availability can change; the provider's own information is authoritative.

## Implementation boundary

The base APK contains only this small directory and its WebView entry point; no video assets or large speech/model packages are bundled.
