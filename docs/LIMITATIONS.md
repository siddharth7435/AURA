# Limitations and unverified work

This file exists so that nothing in AURA is presented as finished when it is not.
It is the authoritative list of what is incomplete, what has not been executed,
and why.

## 1. The Android build is being established through CI, not locally

The environment where this tree was written had:

- no JDK (`java` not installed, no JDK on disk; `deb.debian.org` and
  `adoptium.net` unreachable, so none could be installed),
- no Android SDK,
- no network route to `services.gradle.org`, `repo1.maven.org`, `dl.google.com`
  or `plugins.gradle.org` — only GitHub, npm and PyPI were reachable.

Gradle therefore could not resolve a distribution or a single dependency, so
**the Kotlin has never been through a compiler locally**. Compilation happens in
`.github/workflows/build.yml` on GitHub's runners, and this file is updated from
what that pipeline reports. Where CI has not yet gone green, that is stated
plainly rather than assumed.

Verified *in this environment*:

- visualiser: `tsc --noEmit` clean, Vite build produces one self-contained
  13.7 KB HTML file, **14/14 unit tests pass**.
- the spectrum algorithm: ported line-for-line to Python and driven with
  synthetic tones — 60 Hz, 200 Hz, 1 kHz, 3 kHz and 10 kHz each land in their
  own band, silence measures exactly zero, and a louder tone in the same band
  reads higher.

## 2. Nothing has been verified on a device or emulator

No emulator, no physical device, no headless browser in the authoring
environment. Therefore not yet observed:

- the bubble's appearance and frame rate on real hardware,
- WebView behaviour across API 29–37,
- that the `MediaBrowser` connection to `MusicPlaybackService` succeeds at
  runtime (the platform browser API is correct for a `MediaBrowserServiceCompat`,
  but it has not been executed),
- spectrum accuracy against real music rather than synthetic tones,
- every UI screen inherited from upstream.

## 3. Lyrics in the bubble depend on the player host having run

The chain is: `PlayerHost` publishes `LyricsUiState` → `AuraLyricsFeed` →
`AuraBubbleActivity` → bridge → renderer. That means the bubble shows lyrics for
tracks whose lyrics were already loaded by the player.

Consequence: if a track's lyrics load only *after* the bubble is opened (the
player host is stopped while the bubble Activity is foreground), the bubble will
not pick them up until the track changes or the player is revisited. Fixing this
properly means giving the bubble its own lyric load path rather than a snapshot
feed.

Deliberate behaviour: only *synced* lyrics are published. Unsynced text is
dropped rather than distributed invented timestamps.

## 4. Release signing

No keystore exists, and the Gradle build deliberately throws instead of signing a
release with a debug key. To produce a distributable build, add CI secrets
`SIGNING_KEY` (base64 PKCS12), `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
`RELEASE_KEY_PASSWORD`, then run the workflow with `workflow_dispatch`.

## 5. Rebranding was textual, not a package rename

`LastWave` → `AURA` was applied to user-visible string resources and to brand
text inside Kotlin string *literals* only — never to identifiers, packages or
class names such as `LastWaveApplication`. The Kotlin namespace stays
`com.lastwave.app`; the distributed identity is `com.aura.music`.

Known cosmetic residue: some comments and a few upstream feature names (for
example LastWave Desktop casting) still use the upstream name. No functional
impact, but the wording has not been re-audited screen by screen.

## 6. Provider reality

YouTube Music and JioSaavn behaviour is exactly upstream's, preserved
unmodified. AURA adds no provider capability, does not bypass DRM, subscriptions
or access controls, offers no "YouTube Music API" via OAuth, and cannot guarantee
any provider stream remains available.

## 7. Drive / repository delivery

Delivery locations and their state are reported in the handover message. If an
artifact could not be produced (for example a signed APK), it is absent rather
than substituted with a placeholder.
