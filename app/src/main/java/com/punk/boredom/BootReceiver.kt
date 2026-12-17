package com.punk.boredom

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import android.content.Intent

class BootReceiver: BroadcastReceiver() {
    private val TAG = "BootReceiver"

    override fun onReceive(context: Context, _intent: Intent) {
        Log.i(TAG, "onReceiveSpecial: intent ${_intent.action}")
        if (_intent.action == "android.intent.action.BOOT_COMPLETED") {
            Store(context).resetUsageSessions()
            Log.i(TAG, "onReceive: starting monitoring service")
            MonitoringScheduler.schedule(context)
        }
    }
}
