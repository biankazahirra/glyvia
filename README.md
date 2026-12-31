# Glyvia

An Android glucose journal built with Kotlin, Jetpack Compose and Room. The app keeps readings on the device and supports optional syncing and sharing with a linked viewer.

## Why I built Glyvia

I wanted to make a glucose log easier to review. A number alone tells only part of the story, so I designed the journal to keep readings alongside notes and insulin records. I also wanted the journal to work without a cloud account.

## How a reading moves through the app

1. Record a reading manually or import one from a compatible Bluetooth Low Energy meter.
2. Review the reading in history alongside notes and insulin records. The import logic checks for duplicate measurements.
3. Explore trends on the chart or export a report. Optional sharing uses Supabase and Firebase messaging.

The [meter notes](docs/BLE.md) cover the Bluetooth protocol. The [data model](docs/DATA.md) and [Room schemas](app/schemas) document persistence.

## Build and test

Use JDK 17, Android SDK 36 and an Android 12 or newer device or emulator. From the repository root, run

```sh
./gradlew testDebugUnitTest assembleDebug
```

On Windows, use `gradlew.bat`. The debug APK is written to `app/build/outputs/apk/debug/`. Use fictional entries for a first run.

The [Android workflow](.github/workflows/ci.yml) runs unit tests and builds a debug APK. Tests cover meter parsing, duplicate detection, sync merges, report export and chart data. Hardware pairing, background reconnection and push delivery require separate device checks.

## Optional cloud features

The debug build accepts empty cloud settings. To test synchronization, use a separate development backend and the [Supabase migrations](supabase/migrations). The [app build configuration](app/build.gradle.kts) reads client settings from environment variables or an untracked `local.properties` file. Keep privileged backend credentials out of the app.

## Scope

Personal software project for record keeping. It has not been clinically validated. Bluetooth compatibility and notification delivery can vary by device. Keep private readings, exports and pairing information out of issues and commits.
