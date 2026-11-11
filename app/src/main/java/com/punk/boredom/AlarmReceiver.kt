package com.punk.boredom

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Context.POWER_SERVICE
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class AlarmReceiver : BroadcastReceiver() {
    private val tag = "AlarmReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.i(tag, "onReceive: action=${intent.action}")
        val store = Store(context)
        val powerManager = context.getSystemService(POWER_SERVICE) as PowerManager
        if (!powerManager.isInteractive) {
            Log.i(tag, "onReceive: device not interactive")
            store.clearActiveSession()
            store.cancelTrackingNotification()
            return
        }

        val currentAppName = UsageStats(context).getCurrentApplication()
        Log.i(tag, "onReceive: currentAppName=$currentAppName")
        store.ping(currentAppName)
    }
}

class NotificationUtils(base: Context) : ContextWrapper(base) {
    companion object {
        const val NOTIFICATION_ID = 1001
        const val TEST_NOTIFICATION_ID = 1002
        const val MONITOR_NOTIFICATION_ID = NOTIFICATION_ID
    }

    private val myChannelID = "App Alert Notification ID"
    private val myChannelName = "App Alert Notification"
    private var manager: NotificationManager? = null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createChannels()
        }
    }

    // Create channel for Android version 26+
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createChannels() {
        val channel = NotificationChannel(myChannelID, myChannelName, NotificationManager.IMPORTANCE_HIGH)
        channel.enableVibration(true)
        getManager().createNotificationChannel(channel)
    }

    // Get Manager
    private fun getManager() : NotificationManager {
        if (manager == null) manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager as NotificationManager
    }

    fun getNotificationBuilder(): NotificationCompat.Builder {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(applicationContext, myChannelID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(Color.YELLOW)
            .setContentIntent(pendingIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
    }

    fun getMonitoringNotification(): android.app.Notification {
        val store = Store(this)
        if (!store.isMonitoringEnabled()) {
            return getNotificationBuilder()
                .setContentTitle(getString(R.string.snooze_notification_title))
                .setContentText(store.getSnoozeStatus())
                .build()
        }
        return getNotificationBuilder()
            .setContentTitle(getString(R.string.monitoring_notification_title))
            .setContentText(getString(R.string.monitoring_notification_body))
            .build()
    }
}
