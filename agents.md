# The project so far

This is an Android app called `boredom`, written in Kotlin with a single `app` module and View Binding enabled. The app currently monitors foreground app usage through `UsageStatsManager`, using a foreground monitoring service that polls the active app and keeps an ongoing notification alive.

The main screen shows tracked apps, lets the user remove them directly, and uses a popup picker to add available installed apps. Both lists support case-insensitive search by app name or package name and are sorted alphabetically. App names use larger, bold text, with package names shown underneath. Selected package names are stored in shared preferences.

The main screen includes a persistent monitoring toggle and reports missing usage access, notification access, or overlay access. Buttons open usage-access and draw-over-other-apps settings, and the app includes notification permission handling and a test-notification menu action. Turning monitoring off pauses the active session, stops the service, and removes the overlay and tracking notification.

While monitoring is enabled, the service polls approximately once per second. It uses the most recently used package reported by `UsageStatsManager` to estimate the foreground app. The persistent notification shows the tracked app's name and accumulated usage time, or a general monitoring message when no tracked app is active. Monitoring starts on app resume when enabled; the boot receiver also requests a service start, and the service checks the saved monitoring setting.

Usage time is tracked separately for each selected app. Switching away or turning the screen off pauses the active session. Returning after a break of up to five minutes resumes the accumulated time; returning after more than five minutes resets that app's timer.

The overlay is implemented in `MonitoringService` using `WindowManager`. With overlay permission granted, a black bar appears at the top while a tracked app is active. It starts at a minimum height of one pixel and grows with accumulated usage time, reaching the height reported by display metrics at three minutes. The overlay uses non-focusable and non-touchable window flags. It is removed when no tracked app is detected, the screen turns off, overlay permission is missing, or the service stops.

The core selection, search, tracking, and overlay flows are implemented. Full-screen coverage and lifecycle behavior still need device validation; implementation status does not imply those checks have passed.

# Project Goal

The goal of this app is to occlude the screen incrementally while the user keeps using selected apps. It should draw over only the chosen apps, starting as a small black bar and growing until it covers the full screen in three minutes of tracked usage.

# Next Steps

- Validate overlay growth and coverage on a device, including rotation, system bars, and behavior at the three-minute limit.
- Verify per-app pause/resume and the five-minute inactivity reset when switching between tracked apps, untracked apps, and screen-off states.
- Review timer persistence across service restarts and reboot. Stored session timestamps use `SystemClock.elapsedRealtime()`, so reboot recovery needs explicit handling and validation.
- Validate permission denial and revocation, monitoring toggle behavior, and boot restoration on supported Android versions.
- Check foreground-app detection during rapid app switching and when opening the launcher or system UI.
