package com.punk.boredom

import android.widget.EditText
import android.widget.Button
import android.widget.SeekBar
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsActivityTest {
    @Test
    fun editsSurviveRecreationValidateBeforeSavingAndReopenWithSavedValues() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = Store(context)
        val previousDuration = store.getOverlayDurationSeconds()
        val previousOpacity = store.getOverlayOpacityPercent()
        try {
            ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
                scenario.onActivity {
                    it.findViewById<EditText>(R.id.overlayDurationInput).setText("90")
                    it.findViewById<SeekBar>(R.id.overlayOpacitySlider).progress = 45
                }
                scenario.recreate()
                scenario.onActivity {
                    assertEquals("90", it.findViewById<EditText>(R.id.overlayDurationInput).text.toString())
                    assertEquals(45, it.findViewById<SeekBar>(R.id.overlayOpacitySlider).progress)
                    assertEquals(0.45f, it.findViewById<View>(R.id.overlayPreviewBlack).alpha, 0.0001f)
                }
                scenario.onActivity {
                    it.findViewById<EditText>(R.id.overlayDurationInput).setText("0")
                    it.findViewById<Button>(R.id.saveSettingsButton).performClick()
                    assertNotNull(it.findViewById<EditText>(R.id.overlayDurationInput).error)
                }
                assertEquals(previousDuration, store.getOverlayDurationSeconds())
                assertEquals(previousOpacity, store.getOverlayOpacityPercent())
                scenario.onActivity {
                    it.findViewById<EditText>(R.id.overlayDurationInput).setText("90")
                    it.findViewById<Button>(R.id.saveSettingsButton).performClick()
                }
                assertEquals(90, store.getOverlayDurationSeconds())
                assertEquals(45, store.getOverlayOpacityPercent())
            }
            ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
                scenario.onActivity {
                    assertEquals("90", it.findViewById<EditText>(R.id.overlayDurationInput).text.toString())
                    assertEquals(45, it.findViewById<SeekBar>(R.id.overlayOpacitySlider).progress)
                }
            }
        } finally {
            store.setOverlaySettings(previousDuration, previousOpacity)
        }
    }
}
