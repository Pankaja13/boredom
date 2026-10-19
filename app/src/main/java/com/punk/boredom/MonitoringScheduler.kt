package com.punk.boredom

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object MonitoringScheduler {
    fun schedule(context: Context) {
        ContextCompat.startForegroundService(
            context,
            Intent(context, MonitoringService::class.java)
        )
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, MonitoringService::class.java))
    }
}
