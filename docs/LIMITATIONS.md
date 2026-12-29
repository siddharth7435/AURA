# Limitations and unverified work

This file exists so that nothing in AURA is presented as finished when it is not.
It is the authoritative list of what is incomplete, what could not be executed in
the preparation environment, and why.

## 1. No APK was compiled during preparation

The environment where this tree was assembled had:

- no JDK (`java` not installed, no JDK on disk, `deb.debian.org` / `adoptium.net`
  unreachable so none could be installed),
- no Android SDK,
- no network route to `services.gradle.org`, `repo1.maven.org`, `dl.google.com` or
  `plugins.gradle.org` (only GitHub, npm and PyPI were reachable).

Gradle therefore could not resolve a distribution or a single dependency. **Any
claim that AURA "builds" is limited to: the source is complete enough to be
handed to a toolchain.** The first real compile happens on the first CI run.
Expect to fix ordinary compile errors there; that is the normal cost of writing
~1,200 lines of new Kotlin without a compiler, and it is not hidden here.

What *was* executed in this environment:

- `visualiser`: `npm run build` (TypeScript type-check + Vite) — passes.
- `visualiser`: `npx vitest run` — **14/14 tests pass** (bridge sanitisation,
  malformed-frame rejection, state merge, accent validation, lyric indexing,
  offset handling, render path, no-`shadowBlur` guard).

## 2. The bubble is not yet part of the Now Playing screen

The bubble ships as its own screen (`AuraBubbleActivity`, launcher entry "AURA
Bubble"). It is not yet embedded in `FullPlayer`, and there is no in-player
toggle.

Reason: wiring it into `FullPlayer.kt` (2,697 lines) or `PlayerHost.kt` (1,173
lines) requires editing deeply nested composables, and with no compiler available
every blind edit risks breaking the entire app — a far worse outcome than an
unfinished integration. The intended landing points are documented in
`app/src/main/java/com/lastwave/app/ui/aura/` so the change is mechanical once a
working build exists.

## 3. Lyrics inside the bubble are not wired

The visualiser, the bridge and the screen all support line-synced lyrics
(`setLines`, per-line timestamps, offset correction, three-line emphasis). **No
lyric source is connected on this screen.** Lyrics live in `LyricsUiState`, which
is not exposed over the media session, so `AuraBubbleActivity` (which observes the
session) cannot read them. Currently the overlay stays empty rather than showing
plausible-looking fake lyrics.

To finish: pass `LyricsUiState` into `AuraVisualiser(...)` from a call site where
it is already in scope, and push `lyrics` frames on the bridge.

## 4. Nothing was verified on a device or emulator

No emulator, no device, no headless browser. Therefore unverified:

- bubble appearance and frame rate on real hardware (logic is tested; the visual
  result has not been seen running),
- WebView behaviour on API 29–37,
- that the `MediaBrowser` connection to `MusicPlaybackService` succeeds at
  runtime,
- spectrum accuracy against known test tones,
- audio-path regression risk from adding a third analyser to the sink loop,
- every UI screen inherited from upstream.

## 5. Release signing

No keystore is present and none was generated. The Gradle build deliberately
throws rather than signing a release with a debug key, so:

- **debug APK**: produced by CI (debug key, not distributable),
- **signed release APK**: requires `SIGNING_KEY` (base64 keystore) plus
  `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` as CI
  secrets, then `workflow_dispatch`. A keystore must be created by the owner;
  losing it means no future updates.

## 6. Functional regressions from rebranding are possible, not verified

`LastWave` → `AURA` was applied to user-visible string resources and to brand
text inside Kotlin string literals only (never to identifiers, packages or class
names such as `LastWaveApplication`). Unavoidable consequences:

- stored preferences keys that embedded "LastWave" inside quoted strings were
  left alone deliberately, so no user data is orphaned;
- some UI copy that referenced LastWave Desktop casting now reads AURA, while the
  underlying desktop feature is still upstream's — the wording was not re-audited
  screen by screen.

## 7. Provider reality

YouTube Music and JioSaavn behaviour is exactly upstream's. AURA does not add
provider capability, does not bypass DRM or subscriptions, does not offer a
YouTube Music "API" via OAuth, and cannot guarantee any provider stream remains
available. Provider failures are handled by upstream's error paths.

## 8. Google Drive and GitHub delivery

Drive uploads and repository creation are reported in the final handover message,
including whether they succeeded. If a connector was unavailable, that is stated
there rather than simulated.
