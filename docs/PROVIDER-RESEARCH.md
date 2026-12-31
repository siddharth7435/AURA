# Provider research and authorization boundary

Research date: 2026-12-31. This is an engineering record, not a claim that a provider is authorized or playable.

## JioSaavn

The requested investigation covered catalog results, playable tracks, lyrics, and third-party wrappers.

- JioSaavn's [API policy](https://www.jiosaavn.com/corporate/api-policy) says the API is a private, restricted interface for JioSaavn and licensed affiliates. It does not grant public access merely because an endpoint is observable or undocumented, and it restricts automated/content integrations without valid authorization.
- The [ShnwazDev JioSaavn API repository](https://github.com/shnwazdev/shnwazdev-jiosaavn-api) and other GitHub wrappers describe unofficial search, lyrics, and stream functionality. A repository's MIT license covers that repository's code; it does not grant JioSaavn authorization or playback rights.
- Reddit discussion of JioSaavn-based apps includes reports that such APIs can break terms of service. The searched discussion is not evidence of authorization: [r/foss discussion](https://www.reddit.com/r/foss/comments/1rzi9oz/spotify_like_web_app_total_ad_free_open_sourced/).
- Quora results about copying JioSaavn downloads describe encrypted/DRM-wrapped files and do not provide a legitimate third-party playback route: [Quora discussion](https://www.quora.com/How-do-I-save-Saavn-songs-on-a-memory-card).
- An earlier direct `Adele` request returned an empty result, while an earlier opt-in catalog smoke run reported 20 results. Those are inconsistent historical catalog observations, not proof that every search fails and not playback evidence.
- No JioSaavn lyrics integration was established. No device playback test or playable-stream verification has been performed.

**Decision:** AURA's live JioSaavn network path is disabled. Search/resolve operations return an explicit `ProviderErrorKind.UNSUPPORTED` error and make no request. YouTube Music or another authorized source may still be tried as a fallback by the existing repository. A future JioSaavn integration requires valid JioSaavn affiliation/credentials and an agreed scope; an unofficial wrapper is not a substitute.

## Lyrics sources

The requested inventory is represented in the Lyrics source picker, excluding LastWave branding and LastWave Originals. Only sources with a verified integration are selectable:

- **Auto / LRCLIB:** LRCLIB's [official API documentation](https://lrclib.net/docs) provides anonymous, keyless lyric lookups and requires client identification and rate-limit compliance. AURA uses the real `/api/get` endpoint, caches real results, and reports failures.
- **Unison:** its [documentation](https://unison.betterlyrics.org/docs) describes a public read API but also eligibility restrictions and attribution requirements. AURA has not established that those terms permit this app's use, so it is listed as not integrated rather than silently scraped.
- **BetterLyrics, Irc.red, Apple Music, QQ/OO Karaoke, Megalobiz, Spotify, Genius, YouLyPlus, NetEase, LyricsPlus, YouTube Captions, YouTube Music, Kugou, and Syllable-Sync:** no verified public/licensed integration was established in this pass. They are labeled “Not integrated”; no fake lyrics or provider results are returned.
- When no real lyric is available, AURA shows an explicitly labeled **AURA Original · AI-generated** fallback and displays the provider error. Generated lyrics are never cached as sourced lyrics.

Catalog smoke results are not playback evidence. Device installation/playback and real-provider stream validation remain separate verification steps.
