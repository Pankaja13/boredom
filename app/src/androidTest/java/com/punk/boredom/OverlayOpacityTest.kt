package com.punk.boredom

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.PowerManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.FrameLayout
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class OverlayOpacityTest {
    @Test
    fun savedOpacityCompositesCorrectlyAndUpdatesAnExistingOverlayWindow() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val power = target.getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguard = target.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        // Never grant permissions, wake/unlock the phone, or change device settings for this test.
        val unlockDeadline = SystemClock.elapsedRealtime() + 60_000L
        while ((!power.isInteractive || keyguard.isKeyguardLocked) && SystemClock.elapsedRealtime() < unlockDeadline) {
            SystemClock.sleep(200L)
        }
        assumeTrue("Unlock the phone to verify overlay pixels", power.isInteractive && !keyguard.isKeyguardLocked)
        assumeTrue("Overlay permission must already be granted", Settings.canDrawOverlays(target))
        val preferences = target.getSharedPreferences("overlay-render-test", Context.MODE_PRIVATE)
        val testContext = object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
        }
        val store = Store(testContext)
        var overlay: ScreenOverlay? = null
        val contentBounds = Rect()
        val measurements = mutableListOf<String>()
        val clicks = AtomicInteger()
        try {
            ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContentView(FrameLayout(activity).apply {
                        setBackgroundColor(Color.WHITE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isForceDarkAllowed = false
                        setOnClickListener { clicks.incrementAndGet() }
                    })
                    overlay = ScreenOverlay(activity)
                }
                instrumentation.waitForIdleSync()
                // Idle does not guarantee the first layout/frame has reached the display.
                SystemClock.sleep(500L)
                scenario.onActivity {
                    val content = it.findViewById<android.view.View>(android.R.id.content)
                    assertTrue("Test content has not been laid out", content.getGlobalVisibleRect(contentBounds))
                    assertTrue("Test content bounds are empty", !contentBounds.isEmpty)
                }
                val baseline = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                val baselinePixel = baseline.getPixel(contentBounds.centerX(), contentBounds.centerY())
                if (Color.red(baselinePixel) < 240) {
                    target.cacheDir.resolve("opacity-baseline.png").outputStream().use {
                        baseline.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                baseline.recycle()
                assertTrue("White background is not visible: pixel=$baselinePixel, bounds=$contentBounds", Color.red(baselinePixel) >= 240)
                try {
                    for (percent in listOf(0, 50, 100, 25, 94, 0)) {
                        store.setOverlaySettings(180, percent)
                        scenario.onActivity { overlay!!.show(1f, Store(testContext).getOverlayOpacityPercent()) }
                        instrumentation.waitForIdleSync()
                        SystemClock.sleep(250L)
                        val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                        val pixel = screenshot.getPixel(contentBounds.centerX(), contentBounds.centerY())
                        screenshot.recycle()
                        val expected = (255 * (1f - percent / 100f)).roundToInt()
                        val actual = Color.red(pixel)
                        Log.i("OverlayOpacityTest", "$percent% opacity: expected brightness $expected, observed $actual")
                        measurements += "$percent%=$actual"
                        assertTrue("$percent% opacity rendered as $actual, expected about $expected", abs(expected - actual) <= 20)
                        assertTrue(abs(Color.green(pixel) - actual) <= 2 && abs(Color.blue(pixel) - actual) <= 2)

                        assumeTrue("Phone locked during visual test", power.isInteractive && !keyguard.isKeyguardLocked)
                        val previousClicks = clicks.get()
                        val downTime = SystemClock.uptimeMillis()
                        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                            val time = SystemClock.uptimeMillis()
                            val event = MotionEvent.obtain(downTime, time, action,
                                contentBounds.centerX().toFloat(), contentBounds.centerY().toFloat(), 0)
                            event.source = InputDevice.SOURCE_TOUCHSCREEN
                            try {
                                assertTrue("Could not inject test tap", instrumentation.uiAutomation.injectInputEvent(event, true))
                            } finally {
                                event.recycle()
                            }
                        }
                        instrumentation.waitForIdleSync()
                        val shouldPassThrough = percent / 100f <= ScreenOverlay.maximumPassThroughOpacity(target)
                        val expectedClicks = previousClicks + if (shouldPassThrough) 1 else 0
                        assertTrue("Unexpected tap behavior at $percent% opacity", clicks.get() == expectedClicks)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        instrumentation.addResults(Bundle().apply {
                            putString("overlay_opacity_brightness", measurements.joinToString(", "))
                        })
                    }
                } finally {
                    instrumentation.runOnMainSync { overlay?.hide() }
                }
            }
        } finally {
            preferences.edit().clear().commit()
        }
    }
}
