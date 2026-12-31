# Current limitations and verification boundary

This is a living engineering report, not a claim that every requested feature is complete.

## Verified locally

- Vite/TypeScript production build succeeds and produces one self-contained HTML file.
- Visualiser protocol unit tests pass locally.

## Verified in CI

- Android compilation, unit tests, debug APK assembly, release APK assembly, and Room schema JSON generation are delegated to GitHub Actions because this sandbox has no JDK or Android SDK.
- The opt-in provider smoke suite checks the YouTube Music catalog and verifies that JioSaavn automation is blocked without authorization. Earlier historical JioSaavn catalog observations (including 20 results for `Adele`) are not current authorization or playback evidence. See [provider research](PROVIDER-RESEARCH.md).
- A manual release build without signing secrets produces an explicitly unsigned release APK. A signed release has not been built or verified because signing credentials are not configured.

## Requires device or account verification

- No physical-device or emulator playback test has been performed. Media session notification controls, Bluetooth routing, WebView rendering, local-file playback, and real provider streams remain unverified until a device run is recorded.
- Local device-music import is implemented with the SAF `audio/*` picker. Selected audio is copied into app-private storage, metadata is read when available, and a local track is saved. Device import, metadata, Room migration, and playback still require verification; no broad storage permission is used.
- YouTube Music responses are network-dependent. InnerTube is undocumented; NewPipe can reject tracks because of provider protections or unavailable formats. A catalog result is never treated as proof of playback. JioSaavn makes no automated request without valid authorization; see [provider research](PROVIDER-RESEARCH.md).

## Feature boundary

- YouTube Music account/library synchronisation, remote playlist editing, and unrestricted streaming through OAuth are not implemented. Google sign-in is only the official account connection flow.
- Advanced native DSP, AutoEQ, virtual surround, certified spatial audio, Android Auto, casting, widgets, yearly recap, sleep timer, and provider-permitted download management are not yet implemented.
- Resumable downloads are not yet implemented; the download database is schema-ready but no fake download control is shown.
- Playlist reordering currently uses explicit up/down controls. Drag-and-drop and collaborative playlists remain incomplete.
- Word-level lyric timing is not implemented. Untimed and timed LRCLIB results are cached; missing lyrics use an explicitly labeled AI-generated original fallback and show the provider error. Most requested third-party lyric sources are listed as not integrated rather than simulated.
- Automatic normalisation is fixed off. Basic bass/treble EQ with continuous per-track bass adaptation is present; the enhanced preset defaults to maximum sub-bass and +10 dB treble. Advanced parametric EQ and output-profile automation remain incomplete.
- The native liquid-glass theme and playback-driven floating/wave bubbles are implemented, but 60 fps and visual behavior still require mid-range-device testing. No installation or device playback claim is made without a device run.

Device test evidence, real-provider stream playback, a signed release, and Drive delivery must be added only when their artifacts and results actually exist.
