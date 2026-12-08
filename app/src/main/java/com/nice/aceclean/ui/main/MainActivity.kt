package com.nice.aceclean.ui.main

import android.Manifest
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.nice.aceclean.R
import com.nice.aceclean.ad.AppAdManager
import com.nice.aceclean.ad.HotStartManager
import com.nice.aceclean.databinding.ActivityMainBinding
import com.nice.aceclean.permission.NotificationPermissionHistory
import com.nice.aceclean.permission.PermissionRequestAnalytics
import com.nice.aceclean.service.StickyNotificationService
import com.nice.aceclean.ui.base.BaseActivity
import com.nice.aceclean.ui.fragment.HomeFragment
import com.nice.aceclean.util.LogUtils
import com.nice.library_ad_sdk.AdSdkManager
import kotlinx.coroutines.launch

class MainActivity : BaseActivity<ActivityMainBinding>({ ActivityMainBinding.inflate(it) }, R.layout.activity_main) {

    private val notificationPrompt by lazy { HomeNotificationPromptState(applicationContext) }
    private var firstHomeSession: Boolean? = null
    private var returningFromFeature = false
    private var returningFromNotificationSettings = false
    private var homeOpenRecorded = false
    private var homePromptCheckPending = false
    private val homeForegroundObserver = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            homeOpenRecorded = false
        }
    }
    private val notificationAnalytics = PermissionRequestAnalytics(this, PermissionRequestAnalytics.Type.POST_NOTIFICATIONS)
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationAnalytics.result(granted)
        NotificationPermissionHistory.recordResult(this, granted)
        if (granted) startStickyNotificationWhenResumed()
    }
    private val notificationSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled()) startStickyNotificationWhenResumed()
    }

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK &&
            result.data?.getBooleanExtra(LanguageActivity.EXTRA_LANGUAGE_CHANGED, false) == true
        ) {
            recreate()
        }
    }

    private val languageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK &&
            result.data?.getBooleanExtra(LanguageActivity.EXTRA_LANGUAGE_CHANGED, false) == true
        ) {
            recreate()
        }
    }

    override fun initViews() {
        enableBackInterstitial()
        restoreNotificationPromptState()
        supportFragmentManager.setFragmentResultListener(HomeNotificationPromptDialog.RESULT_KEY, this) { _, _ ->
            enableHomeNotifications()
        }
        AdSdkManager.preloadAsync(this, AppAdManager.FEATURE_SCAN_COMPLETE)
        if (supportFragmentManager.findFragmentById(R.id.main_container) == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.main_container, HomeFragment())
                .commit()
        }
        requestQuickSettingsTileIfNeeded()
    }

    private fun restoreNotificationPromptState() {
        savedStateRegistry.consumeRestoredStateForKey(HOME_NOTIFICATION_STATE)?.let { state ->
            if (state.containsKey(FIRST_HOME_SESSION)) firstHomeSession = state.getBoolean(FIRST_HOME_SESSION)
            returningFromFeature = state.getBoolean(RETURNING_FROM_FEATURE)
            returningFromNotificationSettings = state.getBoolean(RETURNING_FROM_NOTIFICATION_SETTINGS)
            homeOpenRecorded = state.getBoolean(HOME_OPEN_RECORDED)
        }
        savedStateRegistry.registerSavedStateProvider(HOME_NOTIFICATION_STATE) {
            Bundle().apply {
                firstHomeSession?.let { putBoolean(FIRST_HOME_SESSION, it) }
                putBoolean(RETURNING_FROM_FEATURE, returningFromFeature)
                putBoolean(RETURNING_FROM_NOTIFICATION_SETTINGS, returningFromNotificationSettings)
                putBoolean(HOME_OPEN_RECORDED, homeOpenRecorded)
            }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(homeForegroundObserver)
    }

    override fun onPostResume() {
        super.onPostResume()
        startStickyNotificationWhenResumed()
        homePromptCheckPending = true
        if (hasWindowFocus()) checkHomeNotificationPrompt()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) checkHomeNotificationPrompt()
    }

    override fun onPause() {
        homePromptCheckPending = false
        super.onPause()
    }

    override fun onDestroy() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(homeForegroundObserver)
        super.onDestroy()
    }

    private fun checkHomeNotificationPrompt() {
        if (!homePromptCheckPending || isFinishing || isDestroyed || isBackExitPending ||
            supportFragmentManager.isStateSaved
        ) return
        homePromptCheckPending = false
        if (returningFromNotificationSettings) {
            returningFromNotificationSettings = false
            homeOpenRecorded = true
            return
        }
        if (firstHomeSession == null) firstHomeSession = notificationPrompt.beginSession()
        val now = System.currentTimeMillis()
        val foregroundOpen = if (!returningFromFeature && !homeOpenRecorded) {
            homeOpenRecorded = true
            notificationPrompt.recordForegroundOpen(now)
        } else {
            null
        }
        val firstFeatureReturn = returningFromFeature && firstHomeSession == true
        if (returningFromFeature) homeOpenRecorded = true
        returningFromFeature = false
        if (NotificationManagerCompat.from(this).areNotificationsEnabled() ||
            !notificationPrompt.shouldShow(now, firstFeatureReturn, foregroundOpen)
        ) return
        if (HomeNotificationPromptDialog.show(supportFragmentManager)) {
            if (firstFeatureReturn) firstHomeSession = false
            notificationPrompt.recordShown(now)
        }
    }

    private fun enableHomeNotifications() {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !NotificationPermissionHistory.requiresSettings(this)
        ) {
            notificationAnalytics.requested()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val intent = if (Build.VERSION.SDK_INT >= 26) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        }
        returningFromNotificationSettings = true
        HotStartManager.markSkipNextHotStart()
        try {
            notificationSettings.launch(intent)
        } catch (error: ActivityNotFoundException) {
            returningFromNotificationSettings = false
            HotStartManager.skipNextHotStart = false
            LogUtils.w("Unable to open app notification settings", "MainActivity", error)
        }
    }

    private fun startStickyNotificationWhenResumed() {
        lifecycleScope.launch {
            lifecycle.withResumed {
                if (!isFinishing && !isDestroyed && !isBackExitPending) {
                    StickyNotificationService.start(this@MainActivity)
                }
            }
        }
    }

    /** Ask the system to add the Quick Settings tile once, without the app's bottom sheet. */
    private fun requestQuickSettingsTileIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        val preferences = getSharedPreferences(QUICK_TILE_PREFS, MODE_PRIVATE)
        if (preferences.getBoolean(KEY_QUICK_TILE_REQUESTED, false)) return

        window.decorView.post {
            if (isFinishing || isDestroyed || preferences.getBoolean(KEY_QUICK_TILE_REQUESTED, false)) {
                return@post
            }
            // QuickCleanBottomDialogFragment.show(supportFragmentManager)
            preferences.edit().putBoolean(KEY_QUICK_TILE_REQUESTED, true).apply()
            requestQuickSettingsTile()
        }
    }

    private fun requestQuickSettingsTile() {
        val manager = getSystemService(StatusBarManager::class.java) ?: return
        manager.requestAddTileService(
            ComponentName(this, QuickCleanTileService::class.java),
            getString(R.string.quick_clean_tile_label),
            Icon.createWithResource(this, R.drawable.ic_sticky_notification),
            mainExecutor,
        ) { _ ->
            // The platform owns the result UI. The tile works immediately when added.
        }
    }

    private fun openHomeFeature(intent: Intent) {
        returningFromFeature = true
        startActivity(intent)
    }

    private fun openHomeFeature(feature: ScanFeature) = openHomeFeature(feature.scanIntent(this))

    fun openCleanUp() = openHomeFeature(ScanFeature.CLEAN_UP)

    fun openNetworkTraffic() = openHomeFeature(ScanFeature.NETWORK_TRAFFIC)

    fun openNotificationCleaner() = openHomeFeature(ScanFeature.NOTIFICATIONS)

    fun openAppManager() = openHomeFeature(ScanFeature.APP_MANAGER)

    fun openScreenshotCleaner() = openHomeFeature(ScanFeature.SCREENSHOT)

    fun openBigFileCleaner() = openHomeFeature(ScanFeature.BIG_FILE)

    fun openVideoCleaner() = openHomeFeature(ScanFeature.VIDEO)

    fun openDuplicatePhotoCleaner() = openHomeFeature(ScanFeature.DUPLICATE_PHOTO)

    fun openRamStatus() = openHomeFeature(ScanFeature.RAM)

    fun openDeviceScan() = openHomeFeature(ScanFeature.DEVICE)

    fun openBatteryInfo() = openHomeFeature(ScanFeature.BATTERY)

    fun openNetworkTest() = openHomeFeature(Intent(this, NetworkTestActivity::class.java))

    fun openLanguage() = languageLauncher.launch(Intent(this, LanguageActivity::class.java))

    fun openSettings() = settingsLauncher.launch(Intent(this, SettingsActivity::class.java))

    private companion object {
        const val QUICK_TILE_PREFS = "quick_settings_tile"
        const val KEY_QUICK_TILE_REQUESTED = "system_tile_requested"
        const val HOME_NOTIFICATION_STATE = "home_notification_prompt"
        const val FIRST_HOME_SESSION = "first_home_session"
        const val RETURNING_FROM_FEATURE = "returning_from_feature"
        const val RETURNING_FROM_NOTIFICATION_SETTINGS = "returning_from_notification_settings"
        const val HOME_OPEN_RECORDED = "home_open_recorded"
    }
}
