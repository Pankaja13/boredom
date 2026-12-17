package com.punk.boredom

import android.app.AppOpsManager
import android.content.pm.ApplicationInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.text.InputType
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.ListView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import com.punk.boredom.databinding.ActivityMainBinding


class MainActivity : AppCompatActivity() {

    private val TAG = "Main Activity"
    private val notificationPermission = "android.permission.POST_NOTIFICATIONS"
    private lateinit var context: Context
    private lateinit var binding: ActivityMainBinding
    private lateinit var store: Store
    private var trackedAppSearchQuery = ""
    private var notificationPermissionRequested = false
    private val snoozeHandler = Handler(Looper.getMainLooper())
    private val refreshSnooze = object : Runnable {
        override fun run() {
            updateSnoozeState()
            snoozeHandler.postDelayed(this, 1000L)
        }
    }
    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            Log.i(TAG, "notification permission result: granted=$it")
            notificationPermissionRequested = true
            updatePermissionState()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        context = this@MainActivity
        store = Store(context)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        Log.i(TAG, "onCreate")
        setupUi()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // Inflate the menu; this adds items to the action bar if it is present.
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.
        return when (item.itemId) {
            R.id.action_test_notification -> {
                Log.i(TAG, "menu: test notification tapped")
                store.sendTestNotification()
                true
            }
            R.id.action_notification_settings -> {
                Log.i(TAG, "menu: notification settings tapped")
                openNotificationSettings()
                true
            }
            R.id.action_settings -> {
                Log.i(TAG, "menu: settings tapped")
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onResume() {
        super.onResume()
        Log.i(TAG, "onResume")
        updatePermissionState()
        snoozeHandler.removeCallbacks(refreshSnooze)
        snoozeHandler.post(refreshSnooze)
        renderAppList()
        MonitoringScheduler.schedule(context)
        maybeRequestNotificationPermission()
    }

    override fun onPause() {
        snoozeHandler.removeCallbacks(refreshSnooze)
        super.onPause()
    }

    private fun setupUi() {
        binding.content.usageAccessButton.setOnClickListener {
            Log.i(TAG, "usage access button tapped")
            runCatching {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }.onFailure {
                Log.e(TAG, "failed to open usage access settings", it)
            }
        }
        binding.content.addAppButton.setOnClickListener {
            Log.i(TAG, "add apps button tapped")
            runCatching {
                showAddAppsDialog()
            }.onFailure {
                Log.e(TAG, "failed to show add apps dialog", it)
            }
        }
        binding.content.overlayAccessButton.setOnClickListener {
            Log.i(TAG, "overlay access button tapped")
            runCatching {
                openOverlaySettings()
            }.onFailure {
                Log.e(TAG, "failed to open overlay settings", it)
            }
        }
        binding.content.searchTrackedAppsInput.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    trackedAppSearchQuery = s?.toString().orEmpty()
                    Log.i(TAG, "tracked app search changed: query=$trackedAppSearchQuery")
                    renderAppList()
                }
            }
        )
        binding.content.snoozeButton.setOnClickListener { showSnoozeDialog() }
        binding.content.resumeMonitoringButton.setOnClickListener {
            store.resumeMonitoring()
            MonitoringScheduler.schedule(context)
            updateSnoozeState()
        }
        Log.i(TAG, "UI listeners attached")
    }

    private fun updatePermissionState() {
        val hasUsageAccess = hasUsageStatsPermission()
        val hasNotificationAccess = hasNotificationPermission()
        val hasOverlayAccess = hasOverlayAccess()
        Log.i(
            TAG,
            "updatePermissionState: usageAccess=$hasUsageAccess notificationAccess=$hasNotificationAccess overlayAccess=$hasOverlayAccess"
        )
        binding.content.permissionStatus.text = if (!hasUsageAccess) {
            getString(R.string.usage_access_required)
        } else if (!hasNotificationAccess) {
            getString(R.string.notification_access_required)
        } else if (!hasOverlayAccess) {
            getString(R.string.overlay_access_required)
        } else {
            getString(R.string.permissions_ready)
        }
        binding.content.usageAccessButton.isEnabled = !hasUsageAccess
        binding.content.overlayAccessButton.isEnabled = !hasOverlayAccess
    }

    private fun updateSnoozeState() {
        val snoozed = !store.isMonitoringEnabled()
        binding.content.monitoringStatus.text = if (snoozed) store.getSnoozeStatus()
            else getString(R.string.monitoring_active)
        binding.content.resumeMonitoringButton.visibility = if (snoozed) View.VISIBLE else View.GONE
    }

    private fun showSnoozeDialog() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.snooze_duration_hint)
            contentDescription = hint
            setSingleLine()
            setText(store.getSnoozeDurationMinutes().toString())
            selectAll()
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.snooze_duration_title)
            .setView(input)
            .setPositiveButton(R.string.snooze_confirm, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val minutes = input.text.toString().trim().toIntOrNull()
                if (minutes == null || minutes !in 1..Store.MAX_SNOOZE_MINUTES) {
                    input.error = getString(R.string.snooze_duration_error)
                } else {
                    store.snoozeMonitoring(minutes)
                    MonitoringScheduler.schedule(context)
                    updateSnoozeState()
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun maybeRequestNotificationPermission() {
        Log.i(TAG, "maybeRequestNotificationPermission: sdk=${Build.VERSION.SDK_INT}")
        if (Build.VERSION.SDK_INT < 33) {
            Log.i(TAG, "notification permission not required on this sdk")
            return
        }
        if (ContextCompat.checkSelfPermission(this, notificationPermission) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.i(TAG, "notification permission already granted")
            return
        }
        if (notificationPermissionRequested) {
            Log.i(TAG, "notification permission already requested this session")
            return
        }
        Log.i(TAG, "requesting notification permission")
        notificationPermissionRequested = true
        requestNotificationPermission.launch(notificationPermission)
    }

    private fun renderAppList() {
        val selectedApps = store.getSelectedApps()
        Log.i(TAG, "renderAppList: selectedApps=${selectedApps.size}")
        val items = loadAvailableApps()
            .filter { selectedApps.contains(it.packageName) }
            .map { it.copy(selected = true) }
            .filter { matchesSearch(it, trackedAppSearchQuery) }
            .sortedBy { it.name.lowercase() }
        Log.i(TAG, "renderAppList: visibleTrackedApps=${items.size}")

        binding.content.selectedAppsSummary.text = resources.getQuantityString(
            R.plurals.selected_apps_count,
            selectedApps.size,
            selectedApps.size
        )
        binding.content.emptyState.visibility = if (items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        binding.content.appList.adapter = CustomAdapter(
            this,
            items,
            R.string.remove_app,
            ::removeTrackedApp
        )
    }

    private fun removeTrackedApp(item: DataModel) {
        Log.i(TAG, "removeTrackedApp: package=${item.packageName} name=${item.name}")
        store.removeSelectedApp(item.packageName)
        renderAppList()
    }

    private fun showAddAppsDialog() {
        val selectedApps = store.getSelectedApps()
        Log.i(TAG, "showAddAppsDialog: selectedApps=${selectedApps.size}")
        val allItems = loadAvailableApps()
            .filter { !selectedApps.contains(it.packageName) }
            .sortedBy { it.name.lowercase() }
        Log.i(TAG, "showAddAppsDialog: availableApps=${allItems.size}")

        if (allItems.isEmpty()) {
            Log.i(TAG, "showAddAppsDialog: no apps available to add")
            AlertDialog.Builder(this)
                .setTitle(R.string.add_app_dialog_title)
                .setMessage(R.string.no_more_apps_to_add)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }

        var dialog: AlertDialog? = null
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_app_picker, null)
        val searchInput = dialogView.findViewById<EditText>(R.id.searchInput)
        val appList = dialogView.findViewById<ListView>(R.id.appList)
        val addApp: (DataModel) -> Unit = { item ->
            Log.i(TAG, "addTrackedApp: package=${item.packageName} name=${item.name}")
            store.addSelectedApp(item.packageName)
            renderAppList()
            dialog?.dismiss()
        }
        var filteredItems = allItems
        var adapter = CustomAdapter(this, filteredItems, R.string.add_app, addApp)
        appList.adapter = adapter
        appList.setOnItemClickListener { _, _, position, _ ->
            Log.i(TAG, "add apps dialog row tapped: index=$position")
            addApp(adapter.getItem(position))
        }
        searchInput.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val query = s?.toString().orEmpty()
                    filteredItems = allItems.filter { matchesSearch(it, query) }
                    Log.i(TAG, "showAddAppsDialog: filter query=$query results=${filteredItems.size}")
                    adapter = CustomAdapter(this@MainActivity, filteredItems, R.string.add_app, addApp)
                    appList.adapter = adapter
                }
            }
        )

        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.add_app_dialog_title)
            .setView(dialogView)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        Log.i(TAG, "showAddAppsDialog: dialog shown")
    }

    private fun openOverlaySettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return
        }
        startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun openNotificationSettings() {
        runCatching {
            startActivity(
                Intent(ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(EXTRA_APP_PACKAGE, packageName)
                }
            )
        }.onFailure {
            Log.e(TAG, "failed to open notification settings", it)
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                )
            }.onFailure { fallbackError ->
                Log.e(TAG, "failed to open app details settings", fallbackError)
            }
        }
    }

    private fun loadAvailableApps(): List<DataModel> {
        val appMap = linkedMapOf<String, DataModel>()

        loadInstalledPackages().forEach { packageInfo ->
            val appInfo = packageInfo.applicationInfo ?: return@forEach
            if (appInfo.packageName == packageName) {
                return@forEach
            }
            val label = packageManager.getApplicationLabel(appInfo).toString().trim()
            if (label.isBlank()) {
                return@forEach
            }
            appMap[appInfo.packageName] = DataModel(
                name = label,
                packageName = appInfo.packageName,
                selected = false
            )
        }

        loadLauncherApps().forEach { resolveInfo ->
            val launcherPackage = resolveInfo.activityInfo.packageName
            if (launcherPackage == packageName) {
                return@forEach
            }
            val label = resolveInfo.loadLabel(packageManager).toString().trim()
            if (label.isBlank()) {
                return@forEach
            }
            appMap[launcherPackage] = DataModel(
                name = label,
                packageName = launcherPackage,
                selected = false
            )
        }

        Log.i(TAG, "loadAvailableApps: count=${appMap.size}")
        return appMap.values.toList()
    }

    private fun loadInstalledPackages(): List<PackageInfo> {
        val packages = packageManager.getInstalledPackages(PackageManager.GET_ACTIVITIES)
        Log.i(TAG, "loadInstalledPackages: count=${packages.size}")
        return packages
    }

    private fun loadLauncherApps(): List<ResolveInfo> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val launcherApps = packageManager.queryIntentActivities(launcherIntent, 0)
        Log.i(TAG, "loadLauncherApps: count=${launcherApps.size}")
        return launcherApps
    }

    private fun matchesSearch(item: DataModel, query: String): Boolean {
        if (query.isBlank()) {
            return true
        }
        val normalizedQuery = query.trim().lowercase()
        return item.name.lowercase().contains(normalizedQuery) ||
            item.packageName.lowercase().contains(normalizedQuery)
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                packageName
            )
        }
        Log.i(TAG, "hasUsageStatsPermission: mode=$mode")
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun hasNotificationPermission(): Boolean {
        val notificationsEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
        if (!notificationsEnabled) {
            Log.i(TAG, "hasNotificationPermission: notifications disabled by system")
            return false
        }
        if (Build.VERSION.SDK_INT < 33) {
            Log.i(TAG, "hasNotificationPermission: enabled on pre-33 device")
            return true
        }
        val granted = ContextCompat.checkSelfPermission(this, notificationPermission) ==
            PackageManager.PERMISSION_GRANTED
        Log.i(TAG, "hasNotificationPermission: runtimeGranted=$granted")
        return granted
    }

    private fun hasOverlayAccess(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true
        }
        return Settings.canDrawOverlays(this)
    }
}
