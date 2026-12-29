# Building AURA Music

## Requirements

| Tool | Version | Why |
|---|---|---|
| JDK | 21 (17 minimum) | AGP 9.1.1 / Gradle 9.3.1 |
| Android SDK | API 37 platform | `compileSdk = 37` |
| NDK | 26 or newer | native audio engine, DSD, USB driver |
| CMake | 3.22.1 | pinned in `app/build.gradle.kts` |
| Node.js | 22 | builds the visualiser bundle |

`minSdk = 29`, `targetSdk = 35`.

## 1. Visualiser bundle (must exist before Gradle builds)

The APK packages `app/src/main/assets/aura-visualiser/index.html`, which is
generated. It is committed, so a plain clone builds; regenerate it whenever
`visualiser/` changes.

```bash
cd visualiser
npm ci
npm run build      # tsc --noEmit && vite build  → single inlined index.html
npx vitest run     # 14 unit tests
cp dist/index.html ../app/src/main/assets/aura-visualiser/index.html
```

`npm run build` writes to `visualiser/dist/` (git-ignored). The committed asset is
what ships. CI fails if the two disagree, so the bundle can never go stale
silently.

## 2. Android build

```bash
# local.properties (not committed)
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## 3. Unit tests

```bash
./gradlew :app:testDebugUnitTest :core:testDebugUnitTest
```

Reports: `app/build/reports/tests/testDebugUnitTest/index.html`.

## 4. Release build (signed)

The build refuses to sign a release with the debug key. Provide a keystore:

```bash
# either a base64 keystore (CI style)
export SIGNING_KEY=$(base64 -w0 my-release.keystore)
export RELEASE_STORE_PASSWORD=...
export RELEASE_KEY_ALIAS=release_key
export RELEASE_KEY_PASSWORD=...

./gradlew :app:assembleRelease
```

Creating a keystore (do this once and back it up — losing it ends your ability to
ship updates):

```bash
keytool -genkeypair -v -keystore aura-release.keystore -alias release_key \
  -keyalg RSA -keysize 4096 -validity 10950 -storetype PKCS12
```

## 5. CI

`.github/workflows/build.yml`:

1. visualiser: `npm ci`, build, tests, staleness check against the committed bundle
2. debug: JDK 21, Android SDK, `assembleDebug`, unit tests, uploads APK + reports + logs
3. release: only on `workflow_dispatch` **and** when `SIGNING_KEY` exists; verifies
   the signature with `apksigner --print-certs`

Required repository secrets for a signed build: `SIGNING_KEY`,
`RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

## 6. Troubleshooting

- **`Could not resolve com.android.tools:r8`** — the project adds Google's
  `storage.googleapis.com/r8-releases/raw` repository; it must be reachable.
- **NDK/CMake missing** — install them through SDK Manager; the build does not
  vendor a toolchain.
- **Visualiser missing in APK** — build `visualiser/` first; the asset is
  generated, not hand-written.
