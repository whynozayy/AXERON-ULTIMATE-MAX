# AXERON ULTIMATE APK 5.0.0

A native Android application project for Android 12+ (minSdk 31). It is a standalone app; AxManager is optional and supported through a documented offline JSON exchange contract.

## What is included

- Kotlin + Jetpack Compose application.
- Universal Android identity and capability detection using Android `Build`, `ActivityManager`, `/proc`, and readable sysfs paths.
- Read-only telemetry: CPU utilization (sampled from `/proc/stat`), per-core utilization, memory, storage, battery, thermal status, and device RX/TX counters when Android exposes them.
- Game session tracker for Roblox (`com.roblox.client`) and Mobile Legends (`com.mobile.legends`, `com.mobile.legends.mi`).
- Usage Access setup flow and a user-started foreground service with a persistent notification and Stop action.
- SQLite session history, interrupted-session recovery, CSV export, and JSON device report export.
- Optional AxManager file bridge: import an AxManager JSON snapshot and export the APK's `axeron.snapshot.v1` report. This is file exchange, not live AxManager IPC.
- No `INTERNET` permission, no telemetry upload, no root requirement, and no game-file changes.

## Build requirements

- Android Studio with Android SDK Platform 36 and Build Tools 36.0.0.
- JDK 17.
- Gradle 8.13 (the included `gradlew` bootstraps it when neither a local Gradle nor `GRADLE_HOME` exists).
- Network access on the build machine the first time, to download Gradle and Maven dependencies.

Build a debug APK:

```bash
./gradlew testDebugUnitTest assembleDebug
```

Output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

On Windows:

```bat
gradlew.bat testDebugUnitTest assembleDebug
```

You can also open this folder in Android Studio, allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## APK build status in this delivery

The current packaging environment has Java and Kotlin compiler, but does not have Android SDK / `android.jar`, Gradle, or network access to download the Android build toolchain. Therefore no APK binary is included or claimed as built. The complete Android Studio project and a GitHub Actions workflow are included so the debug APK can be compiled on a machine or CI runner with the Android SDK.

## First-run setup on a phone

1. Install the debug APK after it has been built and signed by the build system.
2. Open AXERON and review the Device screen.
3. Go to **Settings > Open Usage Access settings** and enable AXERON.
4. Return to AXERON and tap **Start tracking**.
5. Keep the persistent AXERON tracking notification visible, then launch Roblox or Mobile Legends.
6. Return to AXERON > Games to inspect saved sessions and export CSV.
7. Stop tracking from the app or notification when finished.

Usage Access is a special app access setting, not an ordinary runtime permission. The user must grant it manually in Android Settings. Android may restrict Usage Access events or background execution on some vendor builds. The app reports limitations rather than inventing missing data.

## Game tracking behavior and limits

- Tracking only begins after the user starts the foreground service.
- The app reads `UsageStatsManager` foreground/background events for the explicitly declared game package IDs.
- A 24-hour event lookback on first start can reconstruct recent sessions retained by Android, and an idempotent SQLite key avoids duplicate rows when the service restarts.
- Android may retain usage events only for a limited period; availability and timestamps can vary by OEM.
- Sessions are not guaranteed while the user has denied Usage Access, force-stopped AXERON, stopped the foreground service, or the OS/OEM prevents the service from running.
- This does not read another app's private memory, internal files, or exact per-game FPS. App-specific process memory and frame metrics are not guaranteed for ordinary apps.

## Foreground service note

The tracker is user-started, shows an ongoing notification, and uses the `specialUse` foreground-service type on Android 14+ because it does not fit the standard media, location, or data-transfer categories. Android 14+ requires a declared service type and type-specific permission. For Google Play distribution, the `specialUse` foreground-service use case must be reviewed against current Play policy; this source project does not claim Play approval. Sideloaded debug testing is the initial target.

## AxManager optional integration

The app deliberately does not guess AxManager's private package name, undocumented IPC action, or plugin runtime path. It supports JSON file exchange from **Settings > AxManager Optional Integration**. The exported schema is `axeron.snapshot.v1`. A live bridge can be added only against a documented, stable AxManager API.

## Universal compatibility

The app is designed for Android 12+ and common ARM32/ARM64 devices. Device identity detection uses Android platform APIs. Optional values can be `Not exposed` if a kernel, vendor build, or application sandbox blocks access. The same APK is not guaranteed to expose every sensor on every device.

## Privacy and permissions

- `PACKAGE_USAGE_STATS`: detects selected game foreground sessions after the user enables Usage Access.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`: keep the user-started tracker visible while active.
- `POST_NOTIFICATIONS`: allows the tracker notification on Android 13+.
- No Internet permission is declared. No account, analytics endpoint, or remote telemetry is implemented.

## Version

- App: AXERON ULTIMATE 5.0.0
- Application ID: `com.axeron.ultimate`
- Minimum Android: 12 / API 31
- Compile SDK / Target SDK: 36
- AxManager: optional file-based interoperability only
