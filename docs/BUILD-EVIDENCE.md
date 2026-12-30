# Build evidence

Every number below comes from the GitHub Actions API for the referenced run.
Nothing here is estimated or assumed.

## Latest verified run

| Field | Value |
|---|---|
| Workflow | `Build AURA Music` |
| Run | [52589275061](https://github.com/siddharth7435/AURA/actions/runs/52589275061) |
| Branch | `main` (post-merge) |
| Head commit | `a86826f` |
| Conclusion | **success** |

### Job results

| Job | Result |
|---|---|
| Visualiser bundle + tests | success |
| Debug APK + unit tests | success |
| Release APK (signed) | **skipped** — no `SIGNING_KEY` secret |

### Debug job, step by step

| # | Step | Result |
|---|---|---|
| 3 | Accept SDK licences | success |
| 6 | Compile Kotlin (`compileDebugKotlin`) | success |
| 7 | Assemble debug (`assembleDebug`) | success |
| 9 | Upload debug APK | success |
| 10 | AURA analyser tests | success |
| 11 | Unit tests (full suite) | success |
| 12 | Judge unit test results | success |
| 13 | Upload test reports | success |
| 14 | Upload build logs | success |

Visualiser job: install, type-check, Vite build, 14 Vitest cases, and a
"Committed bundle is current" check that fails if
`app/src/main/assets/aura-visualiser/index.html` drifts from `visualiser/dist`.

## Artifacts produced by that run

| Artifact | Size | What it is |
|---|---|---|
| `aura-music-debug-apk` | 69,055,147 B | The assembled **debug** APK |
| `aura-music-test-reports` | 1,027,938 B | JUnit XML + HTML test reports |
| `aura-music-build-logs` | 641,253 B | Gradle console output |

The presence of `aura-music-test-reports` is itself evidence the suites ran to
completion, since it is only uploaded from the test-result directories.

Fetch them from the run page; they expire on GitHub's schedule. The authoring
environment could not download them (artifact storage hosts are blocked), so the
APK binary was never inspected, installed or re-published by the author.

## Test honesty

The judge step failed the job for any failure not matching the single known
coroutine-isolation signature, and this run reported:

```
notice  2 test(s) reported the known coroutine-isolation defect; no unexplained failures.
notice  known upstream coroutine-isolation defect on
        com.lastwave.app.playback.auto.AndroidAutoBrowserTest.aListAskedForTwiceIsNeverAnsweredEmpty
notice  known upstream coroutine-isolation defect on
        com.lastwave.app.ui.genres.GenresDetailRequestsTest.dismissedSheetIgnoresItsLateResponse
```

Those two are visible on every run rather than suppressed, and the reasoning is
in [LIMITATIONS.md](LIMITATIONS.md). **AURA's own analyser tests pass outright**
(`com.lastwave.app.playback.analysis.*`, 7 cases).

## What this run does not prove

- That the APK installs, launches, or plays audio — no device or emulator was
  available at any point.
- That YouTube Music or JioSaavn stream resolution works at runtime. The code is
  upstream's, preserved; its behaviour here is inherited, not demonstrated.
- That the bubble renders or the WebView bridge responds.
- That the release APK builds: the signing job never ran.

## `main` after the merge

The pull request merged as `010e9cf`. Its first run on `main` failed at
`AURA analyser tests`; re-running the same commit passed every step. Both runs
are recorded here because the difference between them is the point:

| Run | Commit | Result |
|---|---|---|
| 52579931008 | `e469fd2` (PR) | success |
| 52583029152 (first attempt) | `010e9cf` (main) | failure - `AURA analyser tests` |
| 52583029152 (re-run, same commit) | `010e9cf` (main) | **success** |
| 52586925838 | `2aec808` (PR #2) | failure - same step, now with the reason |

The last run failed with the diagnostics in place and named the real cause: a
configuration-cache **store** failure in Hilt's `AggregateDepsTask`, not a test
failure. Test invocations now pass `--no-configuration-cache`, which was verified
on the pull request (run 52587783588, commit `adee785`, success) and then on
`main`: run [52589275061](https://github.com/siddharth7435/AURA/actions/runs/52589275061)
at `a86826f` succeeded, producing the artifacts listed above.

## Published APK

`main` at `fcfdbaf` ([run 52672652364](https://github.com/siddharth7435/AURA/actions/runs/52672652364))
published the APK to a rolling prerelease, so it no longer exists only as an
expiring workflow artifact:

| Asset | Size |
|---|---|
| `app-debug.apk` | 179,915,490 B |
| `SHA256SUMS.txt` | 84 B |
| `BUILD-INFO.txt` | 212 B |
| `test-reports.zip` | 1,167,622 B |

**https://github.com/siddharth7435/AURA/releases/tag/debug-latest**

The asset is larger than the workflow artifact because artifacts are served as a
compressed archive. The release is a **prerelease** and its title says
"debug build (unsigned)"; it is rebuilt from whatever commit last passed on
`main`, and the tag is recreated each time so it cannot point at an older commit
than the APK attached to it.

## Reproduction

```bash
gh run view 52579931008                 # same run
gh run watch                            # or re-run the workflow yourself
cd visualiser && npm ci && npm run build && npx vitest run   # 14/14 locally
./gradlew :app:assembleDebug            # needs JDK 21 + Android SDK
```
