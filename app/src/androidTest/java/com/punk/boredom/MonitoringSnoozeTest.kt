package com.punk.boredom

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonitoringSnoozeTest {
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private var now = 1_000_000L

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        preferences = target.getSharedPreferences("snooze-test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context = object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
        }
    }

    @After
    fun tearDown() {
        preferences.edit().clear().commit()
    }

    private fun store() = Store(context, currentTimeMillis = { now })

    @Test
    fun defaultsToFifteenMinutesAndMonitoringActive() {
        assertEquals(15, store().getSnoozeDurationMinutes())
        assertTrue(store().isMonitoringEnabled())
    }

    @Test
    fun customSnoozeSurvivesStoreRecreationAndExpiresAtDeadline() {
        store().snoozeMonitoring(25)
        now += 25 * 60_000L - 1L
        val restored = store()
        assertEquals(25, restored.getSnoozeDurationMinutes())
        assertFalse(restored.isMonitoringEnabled())
        assertEquals(1L, restored.getSnoozeRemainingMillis())
        now += 1L
        assertTrue(restored.isMonitoringEnabled())
        assertEquals(0L, restored.getSnoozeRemainingMillis())
    }

    @Test
    fun expiredSnoozeDoesNotRestartWhenAppReopens() {
        store().snoozeMonitoring(15)
        now += 16 * 60_000L
        assertTrue(store().isMonitoringEnabled())
        assertEquals(15, store().getSnoozeDurationMinutes())
    }

    @Test
    fun resumeEarlyKeepsPreferredDurationForNextSnooze() {
        store().snoozeMonitoring(30)
        store().resumeMonitoring()
        assertTrue(store().isMonitoringEnabled())
        assertEquals(30, store().getSnoozeDurationMinutes())
    }

    @Test
    fun replacingSnoozeStartsNewDurationFromNow() {
        store().snoozeMonitoring(15)
        now += 5 * 60_000L
        store().snoozeMonitoring(2)
        assertEquals(120_000L, store().getSnoozeRemainingMillis())
        now += 120_000L
        assertTrue(store().isMonitoringEnabled())
    }

    @Test
    fun invalidDurationsLeaveExistingSnoozeUnchanged() {
        store().snoozeMonitoring(15)
        for (minutes in listOf(-1, 0, Store.MAX_SNOOZE_MINUTES + 1, Int.MAX_VALUE)) {
            try {
                store().snoozeMonitoring(minutes)
                fail("Expected invalid snooze duration to be rejected")
            } catch (_: IllegalArgumentException) {
                assertEquals(900_000L, store().getSnoozeRemainingMillis())
                assertEquals(15, store().getSnoozeDurationMinutes())
            }
        }
    }

    @Test
    fun snoozingPausesActiveUsageAndSnoozedPingsCannotStartTracking() {
        preferences.edit()
            .putStringSet("selectedApps", setOf("test.app"))
            .putString("activeApp", "test.app")
            .putLong("activeStart", SystemClock.elapsedRealtime() - 5000L)
            .commit()
        store().snoozeMonitoring(15)
        assertFalse(preferences.contains("activeApp"))
        val elapsed = preferences.getLong("elapsed:test.app", 0L)
        assertTrue(elapsed >= 5000L)
        store().ping("test.app")
        assertFalse(preferences.contains("activeApp"))
        assertEquals(elapsed, preferences.getLong("elapsed:test.app", 0L))
    }

    @Test
    fun legacyDisabledToggleCannotKeepMonitoringOffIndefinitely() {
        preferences.edit().putBoolean("monitoringEnabled", false).commit()
        assertTrue(store().isMonitoringEnabled())
    }
}
