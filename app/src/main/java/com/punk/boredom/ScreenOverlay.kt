package com.punk.boredom

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.roundToInt

internal class ScreenOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private val maximumPassThroughOpacity = maximumPassThroughOpacity(context)

    fun show(progress: Float, opacityPercent: Int) {
        require(opacityPercent in 0..100)
        val height = max(1, (context.resources.displayMetrics.heightPixels * progress.coerceIn(0f, 1f)).roundToInt())
        val windowAlpha = opacityPercent / 100f
        val blocksTouches = windowAlpha > maximumPassThroughOpacity
        // Android clamps non-touchable alert windows to its pass-through opacity limit.
        // Higher opacity must receive covered touches rather than passing them through.
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            (if (blocksTouches) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        if (view == null) {
            val overlay = View(context).apply {
                setBackgroundColor(Color.BLACK)
                isClickable = blocksTouches
            }
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val layout = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                height,
                type,
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                alpha = windowAlpha
                title = "boredom usage overlay"
            }
            windowManager.addView(overlay, layout)
            view = overlay
            params = layout
        } else {
            val layout = checkNotNull(params)
            layout.height = height
            layout.alpha = windowAlpha
            layout.flags = flags
            checkNotNull(view).isClickable = blocksTouches
            windowManager.updateViewLayout(checkNotNull(view), layout)
        }
    }

    fun hide() {
        view?.let { windowManager.removeView(it) }
        view = null
        params = null
    }

    companion object {
        fun maximumPassThroughOpacity(context: Context): Float {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.INPUT_SERVICE) as InputManager).maximumObscuringOpacityForTouch
            } else {
                1f
            }
        }
    }
}
