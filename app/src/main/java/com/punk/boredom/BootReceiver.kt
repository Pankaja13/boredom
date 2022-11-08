package com.punk.boredom

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver: BroadcastReceiver() {
    private val TAG = "BootReceiver"

    override fun onReceive(context: Context, _intent: Intent) {
        Log.i(TAG, "onReceiveSpecial: intent ${_intent.action}")
        if (_intent.action == "android.intent.action.BOOT_COMPLETED") {
            Log.i(TAG, "onReceive: Setting boredom Alarm")
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, AlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setRepeating(AlarmManager.RTC_WAKEUP,0, 1000 * 30, pendingIntent)
        }
    }
}