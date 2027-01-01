# Build Breeze

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` or configure the SDK in Android Studio. The repository includes Gradle 8.14. The first build downloads dependencies from Google, Maven Central and JitPack.

## Local debug build

From the repository root on Linux or macOS, run

```sh
cp app/google-services.example.json app/google-services.json
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On Windows, use PowerShell

```powershell
Copy-Item app/google-services.example.json app/google-services.json
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Skip the copy if you already have a local configuration. The example contains dummy values for compilation and guest development. It cannot authenticate users or connect to a working Breeze backend. Use [your own Firebase project](../firebase/README.md) to test those features.

The APK is under `app/build/outputs/apk/debug/`. The configured split is `arm64-v8a`. Use an ARM64 phone or emulator. Debug builds skip official update checks and omit the update row in Settings. They share the application ID `com.dpx.breeze` with releases and use a different signing key. Use a separate test device or profile with no conflicting install. Back up your library before removing an existing installation.

## Where to work

- `app/src/main/java/com/dpx/breeze/data` contains catalog queries, matching, storage and cloud repositories.
- `audio/` contains the equalizer, Vibes filters and audio processing.
- `service/MediaService.kt` manages Media3 playback. `MainViewModel.kt` coordinates the queue and user actions.
- `ui/components` and `ui/screens` contain Compose controls and screens.
- `app/src/main/res/values*/strings.xml` contains localized interface text.
- `app/src/test` contains local tests for Breeze Flow, stream selection, queue ordering, audio filters, startup timing and playback controls.

Lint reports are written to `app/build/reports/`. Firestore access tests run separately. See the [release checklist](RELEASING.md) for signing a build with your own key.
