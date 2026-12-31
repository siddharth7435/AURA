# AURA Music

**Sound, made immersive.**

AURA Music is an independent native Android music player written in Kotlin and Jetpack Compose. This repository starts from an AURA-owned application foundation; it does not contain the inherited LastWave application, its package tree, or its screens.

## Current engineering scope

- Compose/Material 3 AMOLED design system and original AURA components.
- Home, unified Search, Library, Profile, Settings, catalog details, Queue, Lyrics, and Now Playing destinations.
- Room persistence for tracks, favourites, history, playlists, search history, lyrics, and downloads; DataStore preferences for audio and visualiser settings.
- JioSaavn authorization boundary: automated catalog/lyrics/playback requests are disabled without valid JioSaavn authorization and return an honest error.
- YouTube Music InnerTube catalog adapter with isolated, versionable parsing and NewPipe Extractor playback resolution.
- Media3 `MediaSessionService` background playback, queue controls, persistent playback state, and a decoded-PCM spectrum analyser.
- Offline Vite + TypeScript Canvas2D bubble with timed lyrics and lifecycle-aware rendering.
- Official Google sign-in intent when a Google OAuth web client ID is configured. AURA never asks for a Google password.

## Build

Requirements: JDK 17, Android SDK 35, and Node 22 for the visualiser.

```bash
cd visualiser
npm ci
npm test
npm run build
cd ..
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The visualiser build writes the single-file offline bundle to `app/src/main/assets/aura-visualiser/index.html`; it is packaged in the APK and does not need a remote website.

CI (`.github/workflows/build.yml`) runs visualiser tests, Android unit tests, Room schema export validation, and a debug APK build. A manual workflow also runs the opt-in provider catalog smoke tests and assembles a release APK: signed when release signing values are configured, otherwise explicitly unsigned. No signing key or credential is committed.

## Provider and feature honesty

InnerTube is an undocumented protocol and may change. Provider catalog and stream availability depend on the provider, region, account, and track. AURA does not decrypt encrypted media references, bypass DRM or subscription controls, or claim that a catalog result is a playable stream. YouTube Music account/library synchronisation is not implemented and is labeled unsupported in Profile. See [provider research](docs/PROVIDER-RESEARCH.md) for the JioSaavn authorization decision and the requested lyric-source inventory.

The application is under active development. See [docs/LIMITATIONS.md](docs/LIMITATIONS.md) for the current verification and feature boundary. It is not represented as a completed replacement for every advanced audio, download, casting, Android Auto, or remote-sync feature.

## License and notices

AURA's original source is distributed under GPL-3.0-only because the permitted NewPipe Extractor dependency is GPL-3.0. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
