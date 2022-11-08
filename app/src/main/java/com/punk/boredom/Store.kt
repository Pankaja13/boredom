package com.punk.boredom

import android.content.Context
import android.os.SystemClock
import android.util.Log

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
                    Log.i(TAG, "$applicationName has been running for $timeSeconds")
                }
            }
            apply()
        }
    }
}