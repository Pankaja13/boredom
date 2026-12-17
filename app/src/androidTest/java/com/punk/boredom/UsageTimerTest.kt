package com.punk.boredom

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UsageTimerTest {
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences
    private var elapsed = 1_000_000L
    private var wall = 1_800_000_000_000L
    private fun store() = Store(context, currentTimeMillis = { wall }, elapsedRealtimeMillis = { elapsed })

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        preferences = target.getSharedPreferences("usage-timer-test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context = object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
        }
        store().addSelectedApp("app.a")
        store().addSelectedApp("app.b")
    }

    @After
    fun tearDown() {
        preferences.edit().clear().commit()
    }

    private fun useApp(packageName: String, seconds: Int): Long {
        var usage = store().trackForegroundApp(packageName)
        repeat(seconds) {
            elapsed += 1000L
            usage = store().trackForegroundApp(packageName)
        }
        return checkNotNull(usage)
    }

    @Test
    fun returningAfterMoreThanFiveMinutesStartsAtZero() {
        assertEquals(20_000L, useApp("app.a", 20))
        store().trackForegroundApp("launcher")
        elapsed += 300_001L
        assertEquals(0L, store().trackForegroundApp("app.a"))
        assertEquals(1000L, useApp("app.a", 1))
    }

    @Test
    fun exactlyFiveMinutesStillResumesAccumulatedTime() {
        useApp("app.a", 20)
        store().trackForegroundApp("launcher")
        elapsed += 300_000L
        assertEquals(20_000L, store().trackForegroundApp("app.a"))
    }

    @Test
    fun timersStayIndependentWhileSwitchingBetweenTrackedApps() {
        useApp("app.a", 20)
        assertEquals(10_000L, useApp("app.b", 10))
        assertEquals(20_000L, store().trackForegroundApp("app.a"))
        assertEquals(10_000L, store().trackForegroundApp("app.b"))
        useApp("app.b", 301)
        assertEquals(0L, store().trackForegroundApp("app.a"))
        assertEquals(311_000L, store().trackForegroundApp("app.b"))
    }

    @Test
    fun pausedScreenSessionResetsAfterFiveMinutesWithoutCountingScreenOffTime() {
        useApp("app.a", 20)
        store().clearActiveSession()
        elapsed += 300_001L
        assertEquals(0f, store().getOverlayProgress("app.a"), 0.0001f)
        assertEquals(0L, store().trackForegroundApp("app.a"))
    }

    @Test
    fun missedPauseDuringLongServiceGapCannotKeepOldSessionAlive() {
        useApp("app.a", 20)
        elapsed += 300_001L
        assertEquals(0L, store().trackForegroundApp("app.a"))
        assertEquals(0f, store().getOverlayProgress("app.a"), 0.0001f)
    }

    @Test
    fun shorterServiceGapResumesWithoutChargingUnobservedTime() {
        useApp("app.a", 20)
        elapsed += 120_000L
        assertEquals(20_000L, store().trackForegroundApp("app.a"))
        assertEquals(21_000L, useApp("app.a", 1))
    }

    @Test
    fun staleElapsedRealtimeAfterRebootCannotResurrectOldUsage() {
        useApp("app.a", 20)
        store().clearActiveSession()
        elapsed = 5000L
        assertEquals(0L, store().trackForegroundApp("app.a"))
        assertEquals(setOf("app.a", "app.b"), store().getSelectedApps())
    }

    @Test
    fun clockChangesDoNotAlterFiveMinuteInactivityRule() {
        useApp("app.a", 20)
        store().clearActiveSession()
        wall -= 86_400_000L
        elapsed += 120_000L
        assertEquals(20_000L, store().trackForegroundApp("app.a"))
        store().clearActiveSession()
        wall += 172_800_000L
        elapsed += 300_001L
        assertEquals(0L, store().trackForegroundApp("app.a"))
    }

    @Test
    fun resettingUsagePreservesSelectionOverlaySettingsAndSnooze() {
        useApp("app.a", 20)
        store().setOverlaySettings(90, 94)
        store().snoozeMonitoring(15)
        store().resetUsageSessions()
        assertEquals(setOf("app.a", "app.b"), store().getSelectedApps())
        assertEquals(90, store().getOverlayDurationSeconds())
        assertEquals(94, store().getOverlayOpacityPercent())
        assertFalse(store().isMonitoringEnabled())
        assertEquals(900_000L, store().getSnoozeRemainingMillis())
        assertFalse(preferences.contains("elapsed:app.a"))
    }
}
