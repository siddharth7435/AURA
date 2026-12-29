# Modifications to LastWave Native

AURA Music is a derivative work of [LastWave Native](https://github.com/Clash-Projects/LastWave-Native)
(GPL-3.0). GPL-3.0 §5 requires a prominent notice of modification and the date.
This file is that record.

Upstream base: `Clash-Projects/LastWave-Native` @ `main`, versionName `5.5.2`,
versionCode `45`, imported 2026-12-29. The full upstream history is in that
repository; AURA's history begins with a single import commit so the provenance
is unambiguous.

## Changed by AURA

| Area | Change | Files |
|---|---|---|
| Identity | `applicationId` → `com.aura.music`; removed the `com.tencent.qqmusic` (vivoOrigin) package spoof so AURA never installs as another app | `app/build.gradle.kts` |
| Versioning | `versionCode` 1, `versionName` `1.0.0` (AURA's own release line) | `app/build.gradle.kts` |
| Telemetry | Sentry DSN defaulted to empty; AURA reports nothing to LastWave's Sentry project. An operator may supply their own `SENTRY_DSN` | `app/build.gradle.kts` |
| Branding | App name, widget names, user-visible strings → AURA; dark surfaces → AMOLED black; lavender accent | `res/values/*strings*.xml`, `res/values/colors.xml` |
| Icon | Supplied AURA sphere emblem replaces the LastWave logo in every launcher variant (adaptive + legacy densities) | `res/mipmap-*`, `res/drawable-nodpi/aura_icon*` |
| New feature | AURA reactive bubble: Vite visualiser bundle, FFT analyser, WebView bridge, bubble screen | `visualiser/`, `app/src/main/assets/aura-visualiser/`, `app/src/main/java/com/lastwave/app/ui/aura/`, `playback/analysis/Aura*` |
| Audio path | `MusicHapticsAnalyzer` now implements the extracted `PcmFrameAnalyzer` interface; the sink's existing analyser loop gained the AURA spectrum tap | `playback/haptics/MusicHapticsAnalyzer.kt`, `playback/NativeProcessingAudioSink.kt`, `playback/analysis/PcmFrameAnalyzer.kt` |
| CI | Upstream workflows (Blacksmith runners, Telegram/Sentry release jobs, TV/wear emulator jobs) removed; replaced with one AURA workflow that builds the visualiser, runs tests and assembles the APK | `.github/workflows/` |

## Deliberately unchanged

The music integrations are untouched: `data/music/InnerTube*` (YouTube Music) and
`data/jiosaavn/JioSaavnService.kt`, including strict recording-version matching.
So are the playback engine, DSP/EQ, AutoEQ, lyrics providers, downloads, local
library, sync and the rest of the 1,400+ upstream Kotlin files. The Kotlin package
namespace stays `com.lastwave.app`: renaming ~350k lines of code without a
compiler to verify it would risk breaking the working integrations, which the
project rules forbid. The package name is an implementation detail; the
distributed application identity is `com.aura.music`.

## Upstream attribution

Every upstream-derived file retains its copyright header. AURA-authored files
carry `Copyright (C) 2026 AURA Music Contributors` and are likewise GPL-3.0-only.
