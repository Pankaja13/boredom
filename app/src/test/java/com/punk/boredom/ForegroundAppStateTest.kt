package com.punk.boredom

import android.app.usage.UsageEvents
import org.junit.Assert.assertEquals
import org.junit.Test

@Suppress("DEPRECATION")
class ForegroundAppStateTest {
    @Test
    fun appPauseClearsForegroundEvenWhenNoOtherAppHasResumed() {
        val state = ForegroundAppState()
        state.accept("tracked", "Main", UsageEvents.Event.MOVE_TO_FOREGROUND)
        state.accept("tracked", "Main", UsageEvents.Event.MOVE_TO_BACKGROUND)
        assertEquals("", state.packageName)
    }

    @Test
    fun launcherReplacesTrackedAppAndLatePauseCannotClearLauncher() {
        val state = ForegroundAppState()
        state.accept("tracked", "Main", UsageEvents.Event.MOVE_TO_FOREGROUND)
        state.accept("launcher", "Home", UsageEvents.Event.MOVE_TO_FOREGROUND)
        state.accept("tracked", "Main", UsageEvents.Event.MOVE_TO_BACKGROUND)
        assertEquals("launcher", state.packageName)
    }

    @Test
    fun latePauseFromPreviousActivityDoesNotClearNewActivityInSameApp() {
        val state = ForegroundAppState()
        state.accept("tracked", "First", UsageEvents.Event.MOVE_TO_FOREGROUND)
        state.accept("tracked", "Second", UsageEvents.Event.MOVE_TO_FOREGROUND)
        state.accept("tracked", "First", UsageEvents.Event.MOVE_TO_BACKGROUND)
        assertEquals("tracked", state.packageName)
    }

    @Test
    fun screenOffAndLockScreenClearForegroundUntilNextResume() {
        val state = ForegroundAppState()
        state.accept("tracked", "Main", UsageEvents.Event.MOVE_TO_FOREGROUND)
        state.accept(null, null, UsageEvents.Event.SCREEN_NON_INTERACTIVE)
        assertEquals("", state.packageName)
        state.accept("tracked", "Main", UsageEvents.Event.MOVE_TO_FOREGROUND)
        state.accept(null, null, UsageEvents.Event.KEYGUARD_SHOWN)
        assertEquals("", state.packageName)
    }
}
