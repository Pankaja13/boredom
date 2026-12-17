package com.punk.boredom

import android.content.Context
import android.os.Build
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat

class Store(
    private val context: Context,
    private val currentTimeMillis: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeMillis: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val TAG = "Store"
    private val sharedPref = context.getSharedPreferences("data", Context.MODE_PRIVATE)

    internal fun ping(applicationName: String): Boolean {
        if (!isMonitoringEnabled()) {
            Log.i(TAG, "ping: monitoring disabled")
            return false
        }

        val elapsedMillis = trackForegroundApp(applicationName)
        if (elapsedMillis == null) {
            showMonitoringNotification()
            return false
        }

        val timeSeconds = elapsedMillis / 1000
        val appLabel = getApplicationLabel(applicationName)
        val builder = NotificationUtils(context).getNotificationBuilder()
        if (!canPostNotifications()) {
            Log.i(TAG, "ping: notification permission not available, skipping notify")
            return true
        }
        with(NotificationManagerCompat.from(context)) {
            builder.setContentTitle(context.getString(R.string.tracking_notification_title, appLabel))
            builder.setContentText(context.getString(R.string.tracking_notification_body, timeSeconds))
            Log.i(TAG, "ping: posting notification for $appLabel timeSeconds=$timeSeconds")
            notify(NotificationUtils.NOTIFICATION_ID, builder.build())
        }
        return true
    }

    // Null means there is no active tracked session. A newly started session can be at zero.
    internal fun trackForegroundApp(applicationName: String): Long? {
        if (!isMonitoringEnabled()) return null
        val now = elapsedRealtimeMillis()
        recoverInterruptedSession(now)
        val activeApp = sharedPref.getString(KEY_ACTIVE_APP, "").orEmpty()
        val activeStart = sharedPref.getLong(KEY_ACTIVE_START, 0L)

        if (activeApp.isNotBlank() && activeApp != applicationName) {
            pauseActiveApp(activeApp, activeStart, now)
        }

        Log.i(TAG, "ping: applicationName=$applicationName")
        if (!isSelectedApp(applicationName)) {
            clearActiveSession(now)
            return null
        }

        var elapsedBeforeCurrentSession = getStoredElapsed(applicationName)
        val lastInactiveAt = getStoredLastInactive(applicationName)
        var currentSessionStart = sharedPref.getLong(KEY_ACTIVE_START, 0L)
        val continuingCurrentSession = activeApp == applicationName && currentSessionStart > 0L

        if (!continuingCurrentSession) {
            if (lastInactiveAt > 0L && now - lastInactiveAt > RESET_AFTER_INACTIVE_MS) {
                Log.i(TAG, "ping: resetting timer for $applicationName after inactivity")
                elapsedBeforeCurrentSession = 0L
                setStoredElapsed(applicationName, 0L)
            }
            currentSessionStart = now
            sharedPref.edit()
                .putString(KEY_ACTIVE_APP, applicationName)
                .putLong(KEY_ACTIVE_START, currentSessionStart)
                .remove(lastInactiveKey(applicationName))
                .apply()
        }

        recordObservation(now)
        return elapsedBeforeCurrentSession + (now - currentSessionStart)
    }

    fun sendTestNotification() {
        Log.i(TAG, "sendTestNotification")
        if (!canPostNotifications()) {
            Log.i(TAG, "sendTestNotification: notifications unavailable")
            return
        }
        val builder = NotificationUtils(context).getNotificationBuilder()
            .setContentTitle(context.getString(R.string.test_notification_title))
            .setContentText(context.getString(R.string.test_notification_body))
        NotificationManagerCompat.from(context).notify(NotificationUtils.TEST_NOTIFICATION_ID, builder.build())
        Log.i(TAG, "sendTestNotification: notification posted")
    }

    fun getSelectedApps(): Set<String> {
        return sharedPref.getStringSet(KEY_SELECTED_APPS, emptySet())?.toSet() ?: emptySet()
    }

    fun isMonitoringEnabled(): Boolean {
        return getSnoozeRemainingMillis() == 0L
    }

    fun getSnoozeDurationMinutes(): Int {
        return sharedPref.getInt(KEY_SNOOZE_DURATION, DEFAULT_SNOOZE_MINUTES)
            .coerceIn(1, MAX_SNOOZE_MINUTES)
    }

    fun getSnoozeRemainingMillis(): Long {
        // Wall time lets an outstanding snooze survive process death and reboot.
        return (sharedPref.getLong(KEY_SNOOZE_UNTIL, 0L) - currentTimeMillis())
            .coerceAtLeast(0L)
    }

    fun snoozeMonitoring(minutes: Int) {
        require(minutes in 1..MAX_SNOOZE_MINUTES)
        clearActiveSession()
        sharedPref.edit()
            .putInt(KEY_SNOOZE_DURATION, minutes)
            .putLong(KEY_SNOOZE_UNTIL, currentTimeMillis() + minutes * 60_000L)
            .remove("monitoringEnabled")
            .apply()
    }

    fun resumeMonitoring() {
        sharedPref.edit().remove(KEY_SNOOZE_UNTIL).remove("monitoringEnabled").apply()
    }

    fun getSnoozeStatus(): String {
        val seconds = (getSnoozeRemainingMillis() + 999L) / 1000L
        return context.getString(R.string.monitoring_snoozed, seconds / 60, seconds % 60)
    }

    fun getOverlayDurationSeconds(): Int {
        return sharedPref.getInt(KEY_OVERLAY_DURATION, DEFAULT_OVERLAY_DURATION_SECONDS)
            .coerceIn(1, MAX_OVERLAY_DURATION_SECONDS)
    }

    fun getOverlayOpacityPercent(): Int {
        return sharedPref.getInt(KEY_OVERLAY_OPACITY, 100).coerceIn(0, 100)
    }

    fun setOverlaySettings(durationSeconds: Int, opacityPercent: Int) {
        require(durationSeconds in 1..MAX_OVERLAY_DURATION_SECONDS)
        require(opacityPercent in 0..100)
        sharedPref.edit()
            .putInt(KEY_OVERLAY_DURATION, durationSeconds)
            .putInt(KEY_OVERLAY_OPACITY, opacityPercent)
            .apply()
    }

    fun addSelectedApp(packageName: String) {
        Log.i(TAG, "addSelectedApp: package=$packageName")
        val selectedApps = getSelectedApps().toMutableSet()
        selectedApps.add(packageName)
        sharedPref.edit().putStringSet(KEY_SELECTED_APPS, selectedApps).apply()
    }

    fun removeSelectedApp(packageName: String) {
        Log.i(TAG, "removeSelectedApp: package=$packageName")
        val selectedApps = getSelectedApps().toMutableSet()
        selectedApps.remove(packageName)
        sharedPref.edit().putStringSet(KEY_SELECTED_APPS, selectedApps).apply()

        val activeApp = sharedPref.getString(KEY_ACTIVE_APP, "")
        if (activeApp == packageName) {
            clearActiveSession()
            cancelTrackingNotification()
        }
    }

    fun isSelectedApp(packageName: String): Boolean {
        return packageName.isNotBlank() && getSelectedApps().contains(packageName)
    }

    fun clearActiveSession(now: Long = elapsedRealtimeMillis()) {
        recoverInterruptedSession(now)
        val activeApp = sharedPref.getString(KEY_ACTIVE_APP, "").orEmpty()
        val activeStart = sharedPref.getLong(KEY_ACTIVE_START, 0L)
        if (activeApp.isNotBlank()) {
            pauseActiveApp(activeApp, activeStart, now)
        }
        Log.i(TAG, "clearActiveSession")
        sharedPref.edit()
            .remove(KEY_ACTIVE_APP)
            .remove(KEY_ACTIVE_START)
            .putLong(KEY_LAST_OBSERVED, now)
            .apply()
    }

    fun cancelTrackingNotification() {
        if (!canPostNotifications()) {
            Log.i(TAG, "cancelTrackingNotification: notifications unavailable")
            return
        }
        Log.i(TAG, "cancelTrackingNotification: cancel id=${NotificationUtils.NOTIFICATION_ID}")
        NotificationManagerCompat.from(context).cancel(NotificationUtils.NOTIFICATION_ID)
    }

    fun showMonitoringNotification() {
        if (!canPostNotifications()) {
            Log.i(TAG, "showMonitoringNotification: notifications unavailable")
            return
        }
        Log.i(TAG, "showMonitoringNotification")
        val builder = NotificationUtils(context).getMonitoringNotification()
        NotificationManagerCompat.from(context).notify(NotificationUtils.NOTIFICATION_ID, builder)
    }

    fun getOverlayProgress(packageName: String): Float {
        val now = elapsedRealtimeMillis()
        recoverInterruptedSession(now)
        val lastInactiveAt = getStoredLastInactive(packageName)
        if (lastInactiveAt > 0L && now - lastInactiveAt > RESET_AFTER_INACTIVE_MS) {
            sharedPref.edit().remove(elapsedKey(packageName)).remove(lastInactiveKey(packageName)).apply()
            return 0f
        }
        val elapsedMillis = getStoredElapsed(packageName) + getActiveSessionElapsed(packageName, now)
        if (elapsedMillis <= 0L) {
            return 0f
        }
        val durationMillis = getOverlayDurationSeconds() * 1000L
        return (elapsedMillis.toFloat() / durationMillis).coerceIn(0f, 1f)
    }

    private fun getActiveSessionElapsed(packageName: String, now: Long): Long {
        val activeApp = sharedPref.getString(KEY_ACTIVE_APP, "").orEmpty()
        val activeStart = sharedPref.getLong(KEY_ACTIVE_START, 0L)
        if (activeApp != packageName || activeStart == 0L) {
            return 0L
        }
        return (now - activeStart).coerceAtLeast(0L)
    }

    private fun pauseActiveApp(packageName: String, activeStart: Long, now: Long) {
        if (activeStart == 0L) {
            return
        }
        val elapsed = getStoredElapsed(packageName) + (now - activeStart).coerceAtLeast(0L)
        Log.i(TAG, "pauseActiveApp: package=$packageName elapsed=$elapsed")
        sharedPref.edit()
            .putLong(elapsedKey(packageName), elapsed)
            .putLong(lastInactiveKey(packageName), now)
            .remove(KEY_ACTIVE_APP)
            .remove(KEY_ACTIVE_START)
            .apply()
    }

    private fun getStoredElapsed(packageName: String): Long {
        return sharedPref.getLong(elapsedKey(packageName), 0L)
    }

    fun resetUsageSessions() {
        val editor = sharedPref.edit()
        sharedPref.all.keys.filter {
            it == KEY_ACTIVE_APP || it == KEY_ACTIVE_START || it == KEY_LAST_OBSERVED ||
                it.startsWith(KEY_ELAPSED_PREFIX) || it.startsWith(KEY_LAST_INACTIVE_PREFIX)
        }.forEach { editor.remove(it) }
        editor.apply()
    }

    private fun recordObservation(now: Long) {
        sharedPref.edit().putLong(KEY_LAST_OBSERVED, now).apply()
    }

    private fun recoverInterruptedSession(now: Long) {
        val lastObserved = sharedPref.getLong(KEY_LAST_OBSERVED, 0L)
        val activeStart = sharedPref.getLong(KEY_ACTIVE_START, 0L)
        if (lastObserved > now || activeStart > now || sharedPref.all.any {
                it.key.startsWith(KEY_LAST_INACTIVE_PREFIX) && (it.value as? Long ?: 0L) > now
            }) {
            // elapsedRealtime timestamps from a previous boot cannot be reused.
            resetUsageSessions()
            return
        }
        val activeApp = sharedPref.getString(KEY_ACTIVE_APP, "").orEmpty()
        if (activeApp.isNotBlank() && lastObserved > 0L && now - lastObserved > MAX_UNOBSERVED_GAP_MS) {
            // A suspended/killed service cannot count the unobserved interval as usage.
            pauseActiveApp(activeApp, activeStart, lastObserved)
        }
    }

    private fun setStoredElapsed(packageName: String, elapsed: Long) {
        sharedPref.edit().putLong(elapsedKey(packageName), elapsed).apply()
    }

    private fun getStoredLastInactive(packageName: String): Long {
        return sharedPref.getLong(lastInactiveKey(packageName), 0L)
    }

    private fun elapsedKey(packageName: String): String {
        return "${KEY_ELAPSED_PREFIX}$packageName"
    }

    private fun lastInactiveKey(packageName: String): String {
        return "${KEY_LAST_INACTIVE_PREFIX}$packageName"
    }

    private fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.i(TAG, "canPostNotifications: disabled by system")
            return false
        }
        if (Build.VERSION.SDK_INT < 33) {
            Log.i(TAG, "canPostNotifications: allowed on pre-33 device")
            return true
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            "android.permission.POST_NOTIFICATIONS"
        ) == PackageManager.PERMISSION_GRANTED
        Log.i(TAG, "canPostNotifications: runtimeGranted=$granted")
        return granted
    }

    private fun getApplicationLabel(packageName: String): String {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    companion object {
        private const val KEY_ACTIVE_APP = "activeApp"
        private const val KEY_ACTIVE_START = "activeStart"
        private const val KEY_LAST_OBSERVED = "lastObservedElapsed"
        private const val KEY_SELECTED_APPS = "selectedApps"
        private const val KEY_SNOOZE_DURATION = "snoozeDurationMinutes"
        private const val KEY_SNOOZE_UNTIL = "snoozeUntil"
        const val DEFAULT_SNOOZE_MINUTES = 15
        const val MAX_SNOOZE_MINUTES = 1440
        private const val KEY_ELAPSED_PREFIX = "elapsed:"
        private const val KEY_LAST_INACTIVE_PREFIX = "lastInactive:"
        private const val KEY_OVERLAY_DURATION = "overlayDurationSeconds"
        private const val KEY_OVERLAY_OPACITY = "overlayOpacityPercent"
        const val DEFAULT_OVERLAY_DURATION_SECONDS = 180
        const val MAX_OVERLAY_DURATION_SECONDS = 86400
        private const val RESET_AFTER_INACTIVE_MS = 300_000L
        private const val MAX_UNOBSERVED_GAP_MS = 10_000L
    }
}
