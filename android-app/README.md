# ReadAlarm for Android (Kotlin)

The ReadAlarm app rewritten in Kotlin with Jetpack Compose. It replaces the
Flutter app in the repository root for Android.

## Installs as an update

It has the Flutter app's application id (`com.readalarm.readalarm`), the
same test signing key (`app/test-signing.p12`) and a higher version code, so
it installs over the Flutter app. It reads the files the Flutter app saved:

- `state.json`: books, alarms, sessions, settings
- `books/<id>.json`: book text
- `events.log`: activity log, for problem reports
- `server_device.json`: this phone's id for readalarm.net

The native alarm engine (`AlarmEngine.kt` and the classes around it) is the
same code and stores alarms in the same place. Alarms set by the Flutter build
keep ringing, and on first start the app sets every alarm again.

## Building

```
./gradlew assembleRelease                     # app/build/outputs/apk/release/
./gradlew assembleRelease -Pdiagnostics=true  # diagnostics APK
./gradlew testReleaseUnitTest                 # unit tests
```

Build settings are Gradle properties: pass them with `-Pname=value` or as
`ORG_GRADLE_PROJECT_name` environment variables. CI fills them from the
repository's Actions secrets.

| Property | Secret | Default |
|---|---|---|
| `readalarmApiUrl` | `READALARM_API_URL` | `https://readalarm.net` |
| `readalarmApiKey` | `READALARM_API_KEY` | none |
| `firebaseAppId`, `firebaseApiKey`, `firebaseProjectId`, `firebaseSenderId` | `FIREBASE_*` | push off |
| `admobAppId`, `admobBannerId`, `admobInterstitialId` | `ADMOB_*` | Google's test ads |

A Play Store build uses the upload key named in `key.properties`, which is
never committed. Without that file, builds use the test key.

## CI

`.github/workflows/android-app.yml` runs the unit tests, then builds
`readalarm.apk` and `readalarm-diagnostics.apk`. Both are uploaded as one
artifact.
