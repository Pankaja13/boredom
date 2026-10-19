package com.punk.boredom

import android.app.Service
import android.content.Context.POWER_SERVICE
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.roundToInt

class MonitoringService : Service() {
    private val tag = "MonitoringService"
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var overlayLayoutParams: WindowManager.LayoutParams? = null

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!store.isMonitoringEnabled()) {
                Log.i(tag, "monitor tick: monitoring disabled, stopping")
                stopSelf()
                return
            }
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            val currentAppName = if (powerManager.isInteractive) {
                UsageStats(this@MonitoringService).getCurrentApplication()
            } else {
                ""
            }
            Log.i(tag, "monitor tick: currentAppName=$currentAppName")
            store.ping(currentAppName)
            updateOverlay(currentAppName)
            handler.postDelayed(this, MONITOR_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        Log.i(tag, "onCreate")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(tag, "onStartCommand: startId=$startId")
        if (!store.isMonitoringEnabled()) {
            Log.i(tag, "onStartCommand: monitoring disabled, stopping")
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(
            NotificationUtils.MONITOR_NOTIFICATION_ID,
            NotificationUtils(this).getMonitoringNotification()
        )
        handler.removeCallbacks(monitorRunnable)
        handler.post(monitorRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        Log.i(tag, "onDestroy")
        handler.removeCallbacks(monitorRunnable)
        hideOverlay()
        store.cancelTrackingNotification()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateOverlay(currentAppName: String) {
        if (currentAppName.isBlank()) {
            Log.i(tag, "updateOverlay: no active app, hiding overlay")
            hideOverlay()
            return
        }
        if (!store.isSelectedApp(currentAppName)) {
            Log.i(tag, "updateOverlay: app not tracked, hiding overlay")
            hideOverlay()
            return
        }
        if (!hasOverlayAccess()) {
            Log.i(tag, "updateOverlay: overlay permission missing")
            hideOverlay()
            return
        }

        val progress = store.getOverlayProgress(currentAppName)
        Log.i(tag, "updateOverlay: currentAppName=$currentAppName progress=$progress")
        showOrResizeOverlay(progress)
    }

    private fun showOrResizeOverlay(progress: Float) {
        val screenHeight = resources.displayMetrics.heightPixels
        val overlayHeight = max(1, (screenHeight * progress.coerceIn(0f, 1f)).roundToInt())
        val type = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        if (overlayView == null) {
            overlayView = View(this).apply {
                setBackgroundColor(Color.BLACK)
            }
            overlayLayoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayHeight,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            windowManager.addView(overlayView, overlayLayoutParams)
            Log.i(tag, "showOrResizeOverlay: added overlay height=$overlayHeight")
            return
        }

        overlayLayoutParams?.height = overlayHeight
        windowManager.updateViewLayout(overlayView, overlayLayoutParams)
        Log.i(tag, "showOrResizeOverlay: updated overlay height=$overlayHeight")
    }

    private fun hideOverlay() {
        if (overlayView == null) {
            return
        }
        windowManager.removeView(overlayView)
        overlayView = null
        overlayLayoutParams = null
        Log.i(tag, "hideOverlay")
    }

    private fun hasOverlayAccess(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M) {
            return true
        }
        return Settings.canDrawOverlays(this)
    }

    companion object {
        private const val MONITOR_INTERVAL_MS = 1000L
    }
}
