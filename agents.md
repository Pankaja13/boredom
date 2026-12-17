# The project so far

This is an Android app called `boredom`, written in Kotlin with a single `app` module and View Binding enabled. The app currently monitors foreground app usage through `UsageStatsManager`, using a foreground monitoring service that polls the active app and keeps an ongoing notification alive.

The main screen shows tracked apps, lets the user remove them directly, and uses a popup picker to add available installed apps. Both lists support case-insensitive search by app name or package name and are sorted alphabetically. App names use larger, bold text, with package names shown underneath. Selected package names are stored in shared preferences.

The toolbar and Settings action bar use a dark surface in dark mode to keep white menu and navigation icons readable. Overflow menus and tracked-app/picker rows follow the system light/dark theme, including surface and text colors.

The main screen includes a configurable monitoring snooze and reports missing usage access, notification access, or overlay access. Buttons open usage-access and draw-over-other-apps settings, and the app includes notification permission handling and a test-notification menu action. Snooze defaults to 15 minutes, accepts 1–1440 whole minutes, and remembers the last chosen duration. Snoozing pauses the active usage session and removes the overlay. The foreground service stays alive with a snooze countdown notification, skips foreground-app detection during snooze, and resumes monitoring automatically on its next tick after expiry. The screen shows a countdown and a Resume now button. The former indefinite monitoring toggle is removed; its saved disabled setting no longer prevents monitoring.

While monitoring is enabled, the service polls approximately once per second. It uses the most recently used package reported by `UsageStatsManager` to estimate the foreground app. The persistent notification shows the tracked app's name and accumulated usage time, or a general monitoring message when no tracked app is active. The service starts on app resume and boot, including during snooze. The snooze deadline uses wall time and is saved in shared preferences so that process restarts and reboot do not restart the duration. Manually changing the device clock changes the remaining snooze time. Android force-stop requires reopening the app before the service can resume.

Usage time is tracked separately for each selected app. Switching away or turning the screen off pauses the active session. Returning after a break of up to five minutes resumes the accumulated time; returning after more than five minutes resets that app's timer.

The overlay is implemented in `ScreenOverlay`, driven by `MonitoringService`, using `WindowManager`. With overlay permission granted, a black bar appears at the top while a tracked app is active. It starts at a minimum height of one pixel and grows with accumulated usage time, reaching the height reported by display metrics at three minutes by default. The overflow menu's Settings screen configures the time to full coverage (1–86400 whole seconds) and black overlay opacity (0–100%, default 100%), with a live opacity preview. Save persists both values in shared preferences. The service reads them on each tick, including when resizing an existing overlay; changing the duration recalculates coverage using existing accumulated usage. The overlay stays non-focusable. At or below the platform pass-through opacity limit, it is non-touchable. Above that limit (80% on the tested Pixel), covered touches are consumed so Android does not clamp the requested opacity. Settings explains this behavior. `OverlayOpacityTest` verifies actual screenshot brightness and covered-touch behavior using an isolated preference file; it requires an already-unlocked phone and existing overlay permission, and never changes device settings. It is removed when no tracked app is detected, the screen turns off, overlay permission is missing, or the service stops.

The core selection, search, tracking, and overlay flows are implemented. Full-screen coverage and lifecycle behavior still need device validation; implementation status does not imply those checks have passed.

# Project Goal

The goal of this app is to occlude the screen incrementally while the user keeps using selected apps. It should draw over only the chosen apps, starting as a small black bar and growing until it covers the full screen after a configurable duration of tracked usage (three minutes by default), at the user's chosen opacity.

# Next Steps

- Validate overlay growth and coverage on a device, including rotation, system bars, and behavior at the configured time limit and opacity. `OverlaySettingsTest` covers persistence, validation, and coverage recalculation; `SettingsActivityTest` covers editing, recreation, validation, and saving the settings screen.
- Verify per-app pause/resume and the five-minute inactivity reset when switching between tracked apps, untracked apps, and screen-off states.
- Review timer persistence across service restarts and reboot. Stored session timestamps use `SystemClock.elapsedRealtime()`, so reboot recovery needs explicit handling and validation.
- Validate permission denial and revocation, snooze expiry and early resume (including screen-off, process restart, clock changes, and reboot), and boot restoration on supported Android versions. `MonitoringSnoozeTest` covers stored duration, expiry, early resume, invalid inputs, and pausing usage; it requires a device or emulator.
- Check foreground-app detection during rapid app switching and when opening the launcher or system UI.
