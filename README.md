# AURA Music

**Sound, made immersive.**

AURA Music is a native Android music application: YouTube Music and JioSaavn
integration, a Media3/ExoPlayer playback engine, offline library, parametric EQ
and AutoEQ, and the AURA reactive bubble — a WebGL-free, Vite-built visualiser
driven by real FFT analysis of the audio being played.

> **Status — read this first.** AURA is a working derivative of
> [LastWave Native](https://github.com/Clash-Projects/LastWave-Native). CI now
> **compiles and assembles a debug APK** and runs the test suites
> ([run 52589275061](https://github.com/siddharth7435/AURA/actions/runs/52589275061)
> on `main`, conclusion: success). The APK is published to
> [releases/tag/debug-latest](https://github.com/siddharth7435/AURA/releases/tag/debug-latest)
> (`app-debug.apk`, ~180 MB installed size) as a **prerelease debug build**, and
> also as the `aura-music-debug-apk` workflow artifact. It is unsigned and
> unverified at runtime.
>
> What that does **not** mean: it is a **debug** build, the release job is
> skipped because no signing key exists, and **nothing has been run on a device
> or emulator** — so runtime behaviour of the bubble, the WebView, the media
> session and the provider streams is unverified. The test gate also tolerates
> one known upstream coroutine-isolation defect, which is annotated on every run
> and explained in [docs/LIMITATIONS.md](docs/LIMITATIONS.md). That file is the
> authoritative list of what is not done; nothing here is claimed beyond what the
> pipeline proves.
>
> The authoring environment had no JDK, no Android SDK and no route to
> Gradle/Maven/Google, so the build could only ever be established through CI.
> What *was* executed locally: the visualiser's 14 tests, its production build,
> and a Python port of the spectrum algorithm against synthetic tones.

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
| AURA bubble screen (real transport + live spectrum + synced lyrics) | New; entered from Now Playing; see limitations for what is not wired |
| Debug APK | Built by CI and uploaded per run; **not** a signed production release |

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
