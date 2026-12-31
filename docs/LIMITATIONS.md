# Current limitations and verification boundary

This is a living engineering report, not a claim that every requested feature is complete.

## Verified locally

- Vite/TypeScript production build succeeds and produces one self-contained HTML file.
- Visualiser protocol unit tests pass locally.

## Requires CI or device verification

- Android compilation, Room schema generation, unit tests, and debug APK assembly are delegated to GitHub Actions because this sandbox has no JDK or Android SDK.
- No physical-device or emulator playback test has been performed. Media session notification controls, Bluetooth routing, WebView rendering, and real provider streams remain unverified until a device run is recorded.
- Real JioSaavn and YouTube Music responses are network-dependent. InnerTube is undocumented; NewPipe can reject tracks because of provider protections or unavailable formats. A catalog result is never treated as proof of playback.

## Feature boundary

- YouTube Music account/library synchronisation, remote playlist editing, and unrestricted streaming through OAuth are not implemented. Google sign-in is only the official account connection flow.
- Advanced native DSP, AutoEQ, virtual surround, certified spatial audio, Android Auto, casting, widgets, yearly recap, sleep timer, and provider-permitted download management are not yet implemented.
- Local device-music import and resumable downloads are not yet implemented; the download database is schema-ready but no fake download control is shown.
- Playlist reordering currently uses explicit up/down controls. Drag-and-drop and collaborative playlists remain incomplete.
- Word-level lyric timing and AI-assisted lyrics are not implemented. Untimed and timed LRCLIB results are cached; missing lyrics are reported as unavailable.
- Automatic normalisation is fixed off. Basic bass/treble EQ is present; advanced parametric EQ and output-profile automation remain incomplete.

Release signing, device test evidence, real-provider test evidence, and Drive delivery must be added only when their artifacts and results actually exist.
