# boredom

boredom is an Android app that gradually covers selected apps with a black overlay as you use them. The overlay grows over three minutes by default. You can change its duration and opacity or snooze monitoring.

## Prerequisites

- **JDK 17** for running Gradle. In Android Studio, select JDK 17 as the Gradle JDK. From a terminal, point `JAVA_HOME` at that JDK and check it with `java -version`.
- **Android SDK Platform 32** and **Android SDK Build-Tools**. Install them through Android Studio’s SDK Manager or the Android SDK command-line tools.
- **Android SDK Platform-Tools** for `adb` when installing the app or running device tests. Use a phone or emulator running Android 5.0 (API 21) or later.

The project uses Kotlin 1.7.10, Android Gradle Plugin 7.4.2, and the included Gradle 7.5 wrapper. The app uses AndroidX and Material Components, with JUnit and Espresso for tests. The first build downloads Gradle and resolves dependencies from the Gradle Plugin Portal, Google Maven, and Maven Central. [Build plugins](build.gradle) · [App dependencies](app/build.gradle)

## Set up and build

1. Open the repository root in Android Studio and sync Gradle. For command-line setup, create `local.properties` in the repository root with your SDK location. Git ignores this file.

   ```properties
   sdk.dir=/path/to/Android/sdk
   ```

2. Run the build from the repository root. On Windows, use `gradlew.bat` in place of `./gradlew`.

   ```sh
   ./gradlew :app:assembleDebug
   ```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Install and launch

Start an emulator or connect a phone with USB debugging enabled and accept its debugging prompt. Run `adb devices` to find the device serial and check that its status is `device`. If `adb` is unavailable in your terminal, add the SDK’s `platform-tools` directory to your `PATH`.

From a Bash shell, build and install the debug app while preserving its data.

```sh
./install.sh
./install.sh --launch
./install.sh SERIAL --launch
```

The installer uses the first ready device listed by ADB. To choose another, pass its serial as a positional argument, use `--serial SERIAL`, or set `ANDROID_SERIAL`. An explicit argument takes precedence over the environment variable. Use `--launch` to open the app after installing.

To install an APK you already built, use `adb -s SERIAL install -r -t app/build/outputs/apk/debug/app-debug.apk`.

## First launch

1. Grant **Usage access** so boredom can identify the foreground app.
2. Grant **Display over other apps** so boredom can draw the overlay. Enable notifications when prompted to see monitoring and snooze status.
3. Tap **Add apps** and select the apps you want to track.
4. Open **⋮ → Settings** to adjust the time to full coverage and opacity. Settings shows the opacity above which the covered area intercepts taps.

Usage accumulates separately for each tracked app. A break of up to five minutes preserves progress. Use **Snooze monitoring** to pause tracking and hide the overlay, or **Resume now** to end a snooze early.

## Run tests

```sh
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

The second command needs a connected phone or running emulator. The overlay screenshot test requires an unlocked device with overlay access already granted.

If Gradle’s device runner fails with a protobuf `IllegalAccessError`, build the APKs and run instrumentation directly.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s SERIAL install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL shell am instrument -w -r com.punk.boredom.test/androidx.test.runner.AndroidJUnitRunner
```
