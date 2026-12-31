# Building AURA Music

Use JDK 17 and Android SDK 35. The Gradle wrapper uses Gradle 8.9.

```bash
cd visualiser && npm ci && npm test && npm run build && cd ..
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. The visualiser bundle is committed so a normal Android build does not need Node or a remote asset server.

For a signed release, supply `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and optionally `RELEASE_KEY_PASSWORD` through a secret manager or local untracked properties. Do not commit the keystore. The release job verifies that signing was actually configured; an unsigned APK is not called a signed release.

Google sign-in additionally requires `GOOGLE_SERVER_CLIENT_ID` (an OAuth **web client ID**, not a secret). Without it, Profile explains the configuration requirement and does not present a nonfunctional sign-in button.
