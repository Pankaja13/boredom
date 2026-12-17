package com.punk.boredom

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context

internal class UsageStats(context: Context) {
    private val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val foreground = ForegroundAppState()
    private var lastQueryAt = 0L

    fun getCurrentApplication(): String {
        val now = System.currentTimeMillis()
        if (now < lastQueryAt) {
            foreground.clear()
            lastQueryAt = 0L
        }
        // Bootstrap from event history, then retain state across empty poll results.
        // Overlap queries slightly to allow delayed event delivery.
        val from = if (lastQueryAt == 0L) now - HISTORY_MS else lastQueryAt - OVERLAP_MS
        val events = manager.queryEvents(from.coerceAtLeast(0L), now)
        if (events == null) {
            foreground.clear()
            lastQueryAt = 0L
            return ""
        }
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            foreground.accept(event.packageName, event.className, event.eventType)
        }
        lastQueryAt = now
        return foreground.packageName
    }

    companion object {
        private const val HISTORY_MS = 24 * 60 * 60 * 1000L
        private const val OVERLAP_MS = 2000L
    }
}

internal class ForegroundAppState {
    var packageName: String = ""
        private set
    var activityName: String? = null
        private set

    @Suppress("DEPRECATION") // These IDs also cover ACTIVITY_RESUMED/PAUSED on newer Android.
    fun accept(packageName: String?, activityName: String?, eventType: Int) {
        when (eventType) {
            UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                this.packageName = packageName.orEmpty()
                this.activityName = activityName
            }
            UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                if (this.packageName == packageName &&
                    (this.activityName == null || activityName == null || this.activityName == activityName)) {
                    clear()
                }
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> clear()
        }
    }

    fun clear() {
        packageName = ""
        activityName = null
    }
}
