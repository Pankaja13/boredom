package com.punk.boredom

import android.os.Bundle
import android.view.MenuItem
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import com.punk.boredom.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val passThroughLimit = (ScreenOverlay.maximumPassThroughOpacity(this) * 100).toInt()
        binding.overlayTouchBehavior.text = if (passThroughLimit < 100) {
            getString(R.string.overlay_touch_behavior, passThroughLimit)
        } else {
            getString(R.string.overlay_touch_passthrough)
        }

        binding.overlayDurationInput.setText(store.getOverlayDurationSeconds().toString())
        binding.overlayOpacitySlider.progress = store.getOverlayOpacityPercent()
        updateOpacityPreview(binding.overlayOpacitySlider.progress)
        binding.overlayOpacitySlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateOpacityPreview(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.saveSettingsButton.setOnClickListener {
            val seconds = binding.overlayDurationInput.text.toString().trim().toIntOrNull()
            if (seconds == null || seconds !in 1..Store.MAX_OVERLAY_DURATION_SECONDS) {
                binding.overlayDurationInput.error = getString(R.string.overlay_duration_error)
                binding.overlayDurationInput.requestFocus()
                return@setOnClickListener
            }
            store.setOverlaySettings(seconds, binding.overlayOpacitySlider.progress)
            finish()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun updateOpacityPreview(percent: Int) {
        binding.overlayOpacityValue.text = getString(R.string.overlay_opacity_value, percent)
        binding.overlayOpacitySlider.contentDescription = getString(R.string.overlay_opacity_value, percent)
        binding.overlayPreviewBlack.alpha = percent / 100f
    }
}
