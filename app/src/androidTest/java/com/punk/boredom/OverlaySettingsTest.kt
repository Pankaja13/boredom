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
class OverlaySettingsTest {
    private lateinit var context: Context
    private lateinit var preferences: SharedPreferences

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        preferences = target.getSharedPreferences("overlay-settings-test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        context = object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
        }
    }

    @After
    fun tearDown() {
        preferences.edit().clear().commit()
    }

    @Test
    fun defaultsPreserveThreeMinuteSolidBlackOverlay() {
        assertEquals(180, Store(context).getOverlayDurationSeconds())
        assertEquals(100, Store(context).getOverlayOpacityPercent())
        preferences.edit().putLong("elapsed:test.app", 90_000L).commit()
        assertEquals(0.5f, Store(context).getOverlayProgress("test.app"), 0.0001f)
    }

    @Test
    fun customSettingsSurviveStoreRecreation() {
        Store(context).setOverlaySettings(600, 45)
        assertEquals(600, Store(context).getOverlayDurationSeconds())
        assertEquals(45, Store(context).getOverlayOpacityPercent())
    }

    @Test
    fun changingDurationRecalculatesCoverageWithoutResettingUsage() {
        preferences.edit().putLong("elapsed:test.app", 90_000L).commit()
        val store = Store(context)
        store.setOverlaySettings(360, 50)
        assertEquals(0.25f, store.getOverlayProgress("test.app"), 0.0001f)
        store.setOverlaySettings(60, 50)
        assertEquals(1f, store.getOverlayProgress("test.app"), 0.0001f)
        assertEquals(90_000L, preferences.getLong("elapsed:test.app", 0L))
        assertEquals(0f, store.getOverlayProgress("unused.app"), 0.0001f)
    }

    @Test
    fun durationAndOpacityAcceptTheirBoundaryValues() {
        Store(context).setOverlaySettings(1, 0)
        assertEquals(1, Store(context).getOverlayDurationSeconds())
        assertEquals(0, Store(context).getOverlayOpacityPercent())
        Store(context).setOverlaySettings(Store.MAX_OVERLAY_DURATION_SECONDS, 100)
        assertEquals(Store.MAX_OVERLAY_DURATION_SECONDS, Store(context).getOverlayDurationSeconds())
        assertEquals(100, Store(context).getOverlayOpacityPercent())
    }

    @Test
    fun invalidSettingsCannotPartiallyOverwriteSavedValues() {
        Store(context).setOverlaySettings(240, 65)
        for ((seconds, opacity) in listOf(0 to 50, -1 to 50, 86401 to 50, 180 to -1, 180 to 101)) {
            try {
                Store(context).setOverlaySettings(seconds, opacity)
                fail("Expected invalid settings to be rejected")
            } catch (_: IllegalArgumentException) {
                assertEquals(240, Store(context).getOverlayDurationSeconds())
                assertEquals(65, Store(context).getOverlayOpacityPercent())
            }
        }
    }
}
