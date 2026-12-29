# AURA Music - 0.1.0 (debug)

**Sound, made immersive.** Package `com.aura.music`. Build `20556f0`.
Status: **debug build, CI-verified, unverified at runtime.**

## In this build

- Native Android app derived from LastWave Native 5.5.2 (GPL-3.0), rebranded to
  AURA across UI strings, theme, notifications, Android Auto and scrobbler
  user-agents. Upstream resource *names* were left untouched so behaviour and
  settings survive intact.
- YouTube Music (InnerTube) and JioSaavn integrations preserved, including strict
  song/version matching and real stream resolution.
- Playback engine, MediaSessionService, background playback, DSP, parametric EQ,
  AutoEQ and headphone profiles preserved from upstream.
- New: AURA reactive bubble - a Vite/TypeScript visualiser built to a single
  13.7 KB offline HTML file, bundled in the APK and hosted in a WebView behind a
  `@JavascriptInterface` bridge.
- New: real spectrum analysis. A radix-2 FFT taps the decoded PCM at the audio
  sink and feeds nine log-spaced bands to the bubble; nothing is random or
  invented. Silence measures exactly zero.
- New: timed lyrics flow into the bubble from the player (synced lines only).
- New: an entry point to the bubble from the Now Playing header.
- New: 7 numerical analyser tests, plus a CI gate that fails on drift between
  `visualiser/dist` and the committed bundle.

## Verified

- `compileDebugKotlin` and `assembleDebug` succeed on GitHub's runners; the debug
  APK is 69,055,152 bytes and is uploaded as a workflow artifact.
- AURA analyser tests 7/7; visualiser 14/14 plus a clean `tsc --noEmit`.

## Not verified, do not assume

- Not installed, launched or played on any device or emulator. Bubble rendering,
  WebView behaviour across API levels, media-session connection and provider
  streaming are all unproven at runtime.
- Not signed for release; the release job is skipped without a `SIGNING_KEY`.
- Bubble lyrics depend on the player having loaded them already.
- One known upstream coroutine-isolation defect is tolerated by the test gate and
  annotated on every run; see `docs/LIMITATIONS.md`.

## Licence

GPL-3.0. Upstream LastWave Native is by Clash-Projects; modifications are
recorded in `docs/MODIFICATIONS.md` in accordance with section 5. Full
corresponding source is in this repository and in the Source Backups folder.
