# Current limitations and verification boundary

This is a living engineering report, not a claim that every requested feature is complete.

## Verified locally

- Vite/TypeScript production build succeeds and produces one self-contained HTML file.
- Visualiser protocol unit tests pass locally.

## Verified in CI

- Android compilation, unit tests, debug APK assembly, release APK assembly, and Room schema JSON generation are delegated to GitHub Actions because this sandbox has no JDK or Android SDK.
- The manual provider catalog smoke suite passes two tests. For the query `Adele`, it returned 20 JioSaavn results and 14 YouTube Music results. These are catalog checks, not evidence of stream playback.
- A manual release build without signing secrets produces an explicitly unsigned release APK. A signed release has not been built or verified because signing credentials are not configured.

## Requires device or account verification

- No physical-device or emulator playback test has been performed. Media session notification controls, Bluetooth routing, WebView rendering, local-file playback, and real provider streams remain unverified until a device run is recorded.
- Local device-music import is implemented with the SAF `audio/*` picker. Selected audio is copied into app-private storage, metadata is read when available, and a local track is saved. Device import, metadata, Room migration, and playback still require verification; no broad storage permission is used.
- Real JioSaavn and YouTube Music responses are network-dependent. InnerTube is undocumented; NewPipe can reject tracks because of provider protections or unavailable formats. A catalog result is never treated as proof of playback.

## Feature boundary

- YouTube Music account/library synchronisation, remote playlist editing, and unrestricted streaming through OAuth are not implemented. Google sign-in is only the official account connection flow.
- Advanced native DSP, AutoEQ, virtual surround, certified spatial audio, Android Auto, casting, widgets, yearly recap, sleep timer, and provider-permitted download management are not yet implemented.
- Resumable downloads are not yet implemented; the download database is schema-ready but no fake download control is shown.
- Playlist reordering currently uses explicit up/down controls. Drag-and-drop and collaborative playlists remain incomplete.
- Word-level lyric timing and AI-assisted lyrics are not implemented. Untimed and timed LRCLIB results are cached; missing lyrics are reported as unavailable.
- Automatic normalisation is fixed off. Basic bass/treble EQ is present; advanced parametric EQ and output-profile automation remain incomplete.

Device test evidence, real-provider stream playback, a signed release, and Drive delivery must be added only when their artifacts and results actually exist.
