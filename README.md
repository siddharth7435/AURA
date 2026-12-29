# AURA Music

**Sound, made immersive.**

AURA Music is a native Android music application: YouTube Music and JioSaavn
integration, a Media3/ExoPlayer playback engine, offline library, parametric EQ
and AutoEQ, and the AURA reactive bubble — a WebGL-free, Vite-built visualiser
driven by real FFT analysis of the audio being played.

> **Status — read this first.** AURA is a working derivative of
> [LastWave Native](https://github.com/Clash-Projects/LastWave-Native). This
> repository contains the complete application source, the visualiser bundle and
> the CI that assembles the APK. **No APK has been compiled yet**: the
> environment used to prepare this tree had no JDK, no Android SDK, and no
> network route to Gradle/Maven/Google. Everything that *could* be executed here
> was executed — the visualiser's 14 tests pass and its bundle is built — and
> everything that could not is listed in [docs/LIMITATIONS.md](docs/LIMITATIONS.md)
> instead of being claimed as done.

## What is real

| Area | State |
|---|---|
| YouTube Music (search, streams, playback, account, sync) | Upstream implementation, preserved and unmodified |
| JioSaavn (search, playback, strict version matching) | Upstream implementation, preserved and unmodified |
| Playback engine, queue, media session, background playback | Upstream implementation, preserved |
| DSP, parametric EQ, AutoEQ, headphone profiles, lossless paths | Upstream implementation, preserved |
| Library, playlists, downloads, lyrics providers, scrobbling | Upstream implementation, preserved |
| AURA bubble visualiser (Vite + TypeScript) | New; builds to one offline HTML file; 14 unit tests pass |
| AURA spectrum analysis (radix-2 FFT on decoded PCM) | New; tapped from the audio sink, no fabricated values |
| AURA bubble screen (real transport + live spectrum) | New; see limitations for what is not wired |

## Architecture

```
app/                     Android app (Kotlin, Compose, Hilt, Room, Media3)
  playback/              player, sinks, DSP, AutoEQ
    analysis/            PcmFrameAnalyzer, AuraSpectrumAnalyser (FFT)
  data/music/            YouTube Music (InnerTube) integration
  data/jiosaavn/         JioSaavn integration
  ui/aura/               bubble screen, WebView host, JS bridge
  src/main/assets/aura-visualiser/index.html   built visualiser (offline)
visualiser/              Vite + TypeScript source for the bubble
core/ audio/ wear/       upstream modules
```

The visualiser is a Vite project compiled into a single self-contained HTML file
(CSS and JS inlined) and shipped inside the APK. Android loads it over
`file:///android_asset/`, so it runs offline with no server, no INTERNET access
and no WebViewAssetLoader.

Data flow for the bubble, all measurements real:

```
decoded PCM → NativeProcessingAudioSink → AuraSpectrumAnalyser (FFT, 5 bands,
RMS, onset) → 30 Hz bridge → window.AURA.post(json) → Canvas2D renderer
```

When analysis stops, the renderer decays to idle. It never invents a beat.

## Build

Requires JDK 21, Android SDK with API 37, CMake 3.22.1 and an NDK. Full steps and
the exact CI configuration: [docs/BUILDING.md](docs/BUILDING.md).

```bash
cd visualiser && npm ci && npm run build && cd ..
./gradlew :app:assembleDebug
```

CI (`.github/workflows/build.yml`) runs the visualiser tests, verifies the
committed bundle is current, assembles the debug APK, runs unit tests, and builds
a signed release when `SIGNING_KEY` is configured.

## Licensing

AURA Music is free software under **GPL-3.0-only**, because it is a derivative of
LastWave Native. See [LICENSE](LICENSE) (GPL-3.0) and
[docs/MODIFICATIONS.md](docs/MODIFICATIONS.md) for the required notice of
modification, the exact upstream baseline, and the attribution of every change.

`AGENTS.md`, `DESIGN.md`, `CHANGELOG.md`, `CONTRIBUTING.md` and `CODE_OF_CONDUCT.md`
are upstream LastWave documents retained for provenance and for the code rules
they describe; they are not AURA policy statements where they conflict with this
README.

## Honest scope

AURA does **not** claim: Dolby Atmos certification, a YouTube Music playback API
via OAuth alone, DRM circumvention, Spotify/Apple catalogue access, or features
that are unreachable in the current build. Provider behaviour is subject to the
providers' own restrictions. See [docs/LIMITATIONS.md](docs/LIMITATIONS.md).
