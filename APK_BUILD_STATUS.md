# APK build status

No APK binary is included in this delivery. The execution container does not contain Android SDK Platform (`android.jar`), Android build-tools (`aapt2`, `d8`, `apksigner`), or an installed Gradle distribution. Attempts to fetch Gradle and Android Maven dependencies failed because DNS/network access is unavailable in this environment.

Available locally: Java 21 and Kotlin compiler 1.9. The pure Kotlin regression suite can run with `./tools-test.sh`. This does not compile the Android app or replace Gradle/Android SDK verification.

The complete Android Studio project and `.github/workflows/android-build.yml` are included. On a GitHub repository with Actions enabled, the workflow installs JDK 17 and Android SDK Platform 36 / Build Tools 36.0.0, runs `./gradlew testDebugUnitTest assembleDebug`, and uploads `app-debug.apk` as the `axeron-ultimate-5.0.0-debug-apk` workflow artifact.

A successful Android build and physical-device install test are still required before calling the APK install-ready.
