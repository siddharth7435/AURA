# Handover

AURA Music. Package `com.aura.music`. Branch `main`, last code build
`a86826f` ([run 52589275061](https://github.com/siddharth7435/AURA/actions/runs/52589275061), success).

## 1. Links

| What | Where |
|---|---|
| Repository | https://github.com/siddharth7435/AURA (public, GPL-3.0) |
| Actions | https://github.com/siddharth7435/AURA/actions |
| Drive folder | https://drive.google.com/drive/folders/16yZaM-Nr_IUWHN4QPNEtkEF_5cAjOQEI |
| Pull requests | #1 app + rebrand, #2 CI root-cause fix, #3 evidence - all merged |

## 2. Build status

| Job | Result on `main` (`a86826f`) |
|---|---|
| Visualiser bundle + tests | success |
| Debug APK + unit tests | success |
| Release APK (signed) | **skipped** - no `SIGNING_KEY` secret |

`compileDebugKotlin` and `assembleDebug` succeed. Artifacts from that run:

| Artifact | Size |
|---|---|
| `aura-music-debug-apk` | 69,055,147 B |
| `aura-music-test-reports` | 1,027,938 B |
| `aura-music-build-logs` | 641,253 B |

**Download the APK here:** https://github.com/siddharth7435/AURA/releases/tag/debug-latest
(`app-debug.apk`, 179,915,490 B, with `SHA256SUMS.txt`, `BUILD-INFO.txt` and
`test-reports.zip`).

That release is published automatically by CI on every green `main` build, is
marked as a prerelease, and is titled "debug build (unsigned)". It is still not in
Drive: the authoring environment cannot reach GitHub's download hosts, so the
binary was never in hand and was not re-uploaded. Nothing was fabricated.

## 3. Test results

- AURA spectrum analyser tests: **7/7 pass** (gating step).
- Visualiser: `tsc --noEmit` clean, Vite build, **14/14 Vitest**, plus a check
  that the committed bundle matches `visualiser/dist`.
- Full app + core unit suite: passes, with one case per run carrying a known
  upstream coroutine-isolation defect, annotated on the run every time and
  documented in [LIMITATIONS.md](LIMITATIONS.md).
- A Gradle configuration-cache store failure in Hilt's `AggregateDepsTask` was
  the cause of a `main` failure on 2026-12-29. Fixed by running tests with
  `--no-configuration-cache`; verified on the PR and then on `main`.

## 4. Which providers actually work

YouTube Music (InnerTube) and JioSaavn are **upstream LastWave 5.5.2 code,
preserved**: real stream resolution, strict song/version matching, position
preservation on fallback. Their behaviour in this build is **inherited, not
demonstrated** - no device or emulator existed to play a stream, so this handover
does not claim they were verified end to end. What was verified is that the code
compiles into an APK with them intact.

## 5. Done

- Native Kotlin/Compose app vendored from LastWave Native, GPL-3.0 preserved with
  upstream attribution and a §5 modification notice in
  [MODIFICATIONS.md](MODIFICATIONS.md).
- Rebrand to AURA across UI strings, theme, notifications, Android Auto, scrobbler
  user-agents; upstream resource *names* deliberately untouched.
- AURA reactive bubble: Vite/TypeScript, one 13.7 KB offline HTML file bundled in
  the APK, WebView plus `@JavascriptInterface` bridge, reduced-motion support,
  pauses when hidden.
- Real spectrum analysis: radix-2 FFT on decoded PCM, nine log-spaced bands,
  exact zeros on silence, no randomness.
- Timed lyrics fed from the player into the bubble; synced lines only.
- Entry point to the bubble from the Now Playing header.
- Numerical analyser tests, CI gates, and documentation that states what is not
  proven.

## 6. Not done, with the exact reason

| Gap | Why |
|---|---|
| No runtime verification at all | No device, emulator or headless browser in the authoring environment. Compilation is proven; behaviour is not. |
| No signed release APK | No `SIGNING_KEY`, keystore or password exists. A debug build is not presented as a release. |
| Bubble lyrics after track change while the bubble is foreground | The feed is a snapshot published by the player host; fixing it means giving the bubble its own lyric load path. |
| APK not in Drive | GitHub's download hosts are unreachable from the authoring environment; the APK is on the GitHub release instead, see §2. |
| Screenshots | Nothing could be rendered or captured. The Drive `Screenshots` folder is empty by necessity. |
| Package id residue | Code lives under `com.lastwave.app` packages while the application id is `com.aura.music`; renaming packages would churn every file for no functional gain. |
| One tolerated test signature | Upstream defect, not AURA's; annotated every run. |

Everything above is expanded in [LIMITATIONS.md](LIMITATIONS.md), which is the
authoritative list.

## 7. Reproducing

```bash
git clone https://github.com/siddharth7435/AURA && cd AURA
cd visualiser && npm ci && npm run build && npx vitest run   # 14/14
cd .. && ./gradlew :app:assembleDebug                        # JDK 21 + Android SDK
./gradlew :app:testDebugUnitTest --no-configuration-cache    # see §3
```

CI runs the same steps on every push to `main` and every pull request.
