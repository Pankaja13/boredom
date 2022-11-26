package com.punk.boredom

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat

class Store(private val context: Context){
    private val TAG = "Store"

    fun ping(applicationName: String) {
        val sharedPref = context.getSharedPreferences("data", Context.MODE_PRIVATE)
        val prevMillis = sharedPref.getLong("millis", 0L)
        val lastAppName = sharedPref.getString("lastApp", "")
        Log.i(TAG, "last value: $prevMillis - $applicationName")
        with (sharedPref.edit()) {
            if (lastAppName != applicationName) {
                Log.i(TAG, "App Change - $applicationName")
                putString("lastApp", applicationName)
                putLong("millis", SystemClock.elapsedRealtime())
            } else {
                if (applicationName != "") {
                    val timeSeconds = (SystemClock.elapsedRealtime() - prevMillis) / 1000
                    val builder = NotificationUtils(context).getNotificationBuilder()
                    with(NotificationManagerCompat.from(context)) {
                        builder.setContentText("$applicationName has been running for $timeSeconds")
                        notify(System.currentTimeMillis().toInt(), builder.build())
                    }
                }
            }
            apply()
        }
    }
}