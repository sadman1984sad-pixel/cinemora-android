# Deep Scout — Social, Visual and Natural-Language Extensions

This change extends the existing in-app **التتبّع الذكي / Deep Scout** screen. It does not create a second search engine or claim complete web/social coverage.

## Implemented in this branch

- Natural-language mode selector for a plot, remembered scene, character, or ending. The existing discovery query field changes its prompt/label in this mode; the same query is searched against the app's available public film indexes. Internet Archive discovery now checks both title and description metadata and derives a limited set of non-stopword terms for longer descriptions.
- Selection of one to five film stills from Android's photo picker, local previews, and an explicit multi-image Android share action to a compatible visual-search app (for example, Google Lens where installed). The user then brings the candidate title back to Deep Scout for metadata/source searching.
- Public social-index search for indexed result pages on Telegram, Reddit, Discord, Mastodon, and Lemmy. Results are limited to HTTPS pages on the supported domains and are opened only after a user tap.
- Manual opening of user-supplied HTTPS community links on those supported platforms, allowing the official app/browser to apply the user's own login, invitation, membership, or subscription rights.

## Important capability boundaries

- Image-to-film matching is delegated to an external visual-search app in this build. CINEMORA does not yet run an internal visual-recognition model or guarantee a film identification from a still image.
- Social results come from public search-engine indexes and can be incomplete, stale, or unavailable. This is not a complete search of Telegram, Discord, Reddit, or federated networks.
- Telegram content that requires joining can only be read in Telegram after the user has valid access. Private and paid group messages are not pulled into CINEMORA. No invitation, subscription, authentication, or paywall is bypassed.
- A shared community URL opens its official destination; it does not connect the user's social account to CINEMORA or import message history.
- No arbitrary Tor/Onion crawling or Dark Web indexing is enabled. Unreviewed Onion URLs are not surfaced by the social search adapter.
- Search results are discovery leads, not proof that a film exists in full, is authorized, is available in the user's region, or plays correctly. Existing playback verification remains separate.

## Privacy and local data

- Image selection stays local until the user explicitly shares it through Android's share sheet.
- Social search submits the text query to DuckDuckGo's public HTML search endpoint. Do not put passwords, account tokens, private group messages, or personal data into the search box.
- Search failures and empty results do not clear the saved movie catalog, M3U subscriptions, favorites, or local playback status.

## Age-gated adult-source discovery extension

The existing Deep Scout panel now includes an expandable, separate 18+ source category. It is hidden behind an in-app age self-attestation, shows a distinct warning before opening each result, and uses Android's chooser so the user chooses the external browser. Search results are title/link text only; the app does not load explicit previews in this category.

The initial curated catalogue includes verified-domain entries for TXXX, XNXX, XVideos, xHamster, PornGo, Eporner, Pornhub, Thumbzilla, RedTube, YouPorn, Tube8, Noodlemagazine, SpankBang, Brazzers, Reality Kings, Naughty America, Adult Time, ManyVids, Clips4Sale, OnlyFans and Fansly. The screenshot labels TXXX, DesiGirl, PornGo, Luxe Video and Pornxxx are shown as pending domain verification and are deliberately not searched or opened through guessed domains. In the current seed catalogue there are 32 named entries; 27 have an HTTPS host allowlist entry and five remain unsearchable pending a reliable domain match.

This is not an exhaustive directory of every similar website. The adapter searches public DuckDuckGo HTML results constrained to the curated HTTPS host allowlist. It does not crawl site accounts, private areas, paid/member-only pages, or bypass age checks, subscriptions, or regional restrictions. Some sites may block indexing, change domains, or return no results. A self-attestation UI is not formal age verification and does not replace jurisdiction-specific legal compliance; the app must be configured for any stronger age assurance required in its distribution region. Results are discovery links only, not a guarantee of authorization, availability, or playback.

### Expanded catalogue references

The seed list was broadened with additional free and subscription-based video platforms listed by Adult Site Compass: TNAFlix, Beeg, BangBros, Digital Playground, BANG!, AdultEmpire, TeamSkeet, Adult Time (adulttime.xxx), and Vixen Plus. This third-party directory is used only as a discovery aid for names and domains; it is not an endorsement, a safety assessment, or proof that a source is reachable in every country. See https://adultsitecompass.com/adult-video-sites/.
