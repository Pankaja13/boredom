package com.punk.boredom

import android.app.Service
import android.content.Context.POWER_SERVICE
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

class MonitoringService : Service() {
    private val tag = "MonitoringService"
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var overlay: ScreenOverlay

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!store.isMonitoringEnabled()) {
                overlay.hide()
                store.showMonitoringNotification()
                handler.postDelayed(this, MONITOR_INTERVAL_MS)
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
        overlay = ScreenOverlay(this)
        Log.i(tag, "onCreate")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(tag, "onStartCommand: startId=$startId")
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
        overlay.hide()
        store.clearActiveSession()
        store.cancelTrackingNotification()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateOverlay(currentAppName: String) {
        if (currentAppName.isBlank()) {
            Log.i(tag, "updateOverlay: no active app, hiding overlay")
            overlay.hide()
            return
        }
        if (!store.isSelectedApp(currentAppName)) {
            Log.i(tag, "updateOverlay: app not tracked, hiding overlay")
            overlay.hide()
            return
        }
        if (!hasOverlayAccess()) {
            Log.i(tag, "updateOverlay: overlay permission missing")
            overlay.hide()
            return
        }

        val progress = store.getOverlayProgress(currentAppName)
        Log.i(tag, "updateOverlay: currentAppName=$currentAppName progress=$progress")
        overlay.show(progress, store.getOverlayOpacityPercent())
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
