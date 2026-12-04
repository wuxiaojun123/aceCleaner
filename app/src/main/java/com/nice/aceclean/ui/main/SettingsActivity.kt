package com.nice.aceclean.ui.main

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.InflateException
import android.view.View
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.nice.aceclean.BuildConfig
import com.nice.aceclean.R
import com.nice.aceclean.analytics.setTrackedClickListener
import com.nice.aceclean.databinding.ActivitySettingsBinding
import com.nice.aceclean.ui.base.BaseActivity
import com.nice.aceclean.util.EventUtils
import com.nice.aceclean.util.LogUtils
import com.nice.library_push2.production.api.PushLibrary
import com.nice.library_push2.production.api.PushPermissions
import com.nice.library_push2.production.api.PushStyle
import com.nice.library_push2.production.api.PushTestNotificationResult
import com.nice.library_push2.production.config.PushScene
import com.nice.library_push2.production.config.PushTemplateSpec
import com.nice.library_push2.PreviewDestination
import com.nice.library_push2.PreviewStyle
import com.nice.library_push2.PushPreview
import com.nice.library_push2.PushPreviewScene
import com.nice.library_push2.R as Push2Resources
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SettingsActivity : BaseActivity<ActivitySettingsBinding>(
    { ActivitySettingsBinding.inflate(it) },
    R.layout.activity_settings,
) {

    override val navigationBarColorRes: Int = R.color.color_FFFAF9F7

    private var pendingLibraryPushTemplate: LibraryPushTestTemplate? = null
    private var pendingLegacyPushScene: String = PushScene.UNLOCK
    private var pendingLegacyPushStyle: String = PushStyle.DEFAULT.name
    private val pushTestSceneOrder = listOf(
        PushScene.UNLOCK,
        PushScene.TIMER,
        PushScene.BACKGROUND,
        PushScene.PACKAGE,
        PushScene.WIFI,
        PushScene.SCREENSHOT,
        PushScene.BATTERY,
        PushScene.APP,
        PushScene.FILE,
    )

    private val pushPreviewPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted && BuildConfig.DEBUG) showPushPreviewScenes()
        else Toast.makeText(this, Push2Resources.string.string_push2_permission, Toast.LENGTH_SHORT).show()
    }

    private val pushLibraryPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) pendingLibraryPushTemplate?.let(::postPushLibraryTestNotification)
        else showPushLibraryTestResult(PushTestNotificationResult.BLOCKED)
    }

    private val legacyPushPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) postLegacyPushTestNotification(pendingLegacyPushScene, pendingLegacyPushStyle)
        else Toast.makeText(this, Push2Resources.string.string_nice_push_test_blocked, Toast.LENGTH_LONG).show()
    }

    private val languageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK &&
            result.data?.getBooleanExtra(LanguageActivity.EXTRA_LANGUAGE_CHANGED, false) == true
        ) {
            setResult(RESULT_OK, Intent().putExtra(LanguageActivity.EXTRA_LANGUAGE_CHANGED, true))
            finish()
        }
    }

    override fun initViews() {
        binding.featureHeader.featureTitle.setText(R.string.settings)
        binding.featureHeader.featureBack.setTrackedClickListener(EventUtils.CLICK_LANGUAGE_BACK) {
            finish()
        }
        binding.settingsLanguageRow.setTrackedClickListener(EventUtils.CLICK_HOME_LANGUAGE) {
            languageLauncher.launch(Intent(this, LanguageActivity::class.java))
        }
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        binding.settingsVersionValue.text = getString(R.string.version_value, versionName)
        if (BuildConfig.DEBUG) {
            binding.settingsPushTestLibrary.visibility = View.VISIBLE
            binding.settingsPushTestLibrary.setOnClickListener { showPushLibraryTestScenes() }
            binding.settingsPushPreview.visibility = View.VISIBLE
            binding.settingsPushPreview.setOnClickListener { showPushPreviewScenes() }
        }
        if (BuildConfig.DEBUG && BuildConfig.ENABLE_LEGACY_PUSH_TEST) {
            binding.settingsPushTestLegacy.visibility = View.VISIBLE
            binding.settingsPushTestLegacy.setOnClickListener { showLegacyPushTestScenes() }
        }
    }

    private fun showLegacyPushTestScenes() {
        val scenes = listOf(
            PushScene.UNLOCK to Push2Resources.string.string_nice_push_test_scene_unlock,
            PushScene.TIMER to Push2Resources.string.string_nice_push_test_scene_timer,
            PushScene.BACKGROUND to Push2Resources.string.string_nice_push_test_scene_background,
            PushScene.PACKAGE to Push2Resources.string.string_nice_push_test_scene_package,
            PushScene.WIFI to Push2Resources.string.string_nice_push_test_scene_wifi,
            PushScene.SCREENSHOT to Push2Resources.string.string_nice_push_test_scene_screenshot,
            PushScene.BATTERY to Push2Resources.string.string_nice_push_test_scene_battery,
            PushScene.APP to Push2Resources.string.string_nice_push_test_scene_app,
            PushScene.FILE to Push2Resources.string.string_nice_push_test_scene_file,
        )
        AlertDialog.Builder(this)
            .setTitle(Push2Resources.string.string_nice_push_test_choose_scene)
            .setItems(scenes.map { getString(it.second) }.toTypedArray()) { _, index ->
                showLegacyPushTestStyles(scenes[index].first)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showLegacyPushTestStyles(scene: String) {
        val styles = listOf(
            PushStyle.DEFAULT to Push2Resources.string.string_nice_push_test_style_default,
            PushStyle.CALENDAR to Push2Resources.string.string_nice_push_test_style_calendar,
            PushStyle.WEATHER to Push2Resources.string.string_nice_push_test_style_weather,
            PushStyle.NEWS to Push2Resources.string.string_nice_push_test_style_news,
        )
        AlertDialog.Builder(this)
            .setTitle(Push2Resources.string.string_nice_push_test_choose_style)
            .setItems(styles.map { getString(it.second) }.toTypedArray()) { _, index ->
                requestLegacyPushTestNotification(scene, styles[index].first.name)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun requestLegacyPushTestNotification(scene: String, style: String) {
        pendingLegacyPushScene = scene
        pendingLegacyPushStyle = style
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            legacyPushPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!PushPermissions.canPostNotifications(this)) {
            Toast.makeText(this, Push2Resources.string.string_nice_push_test_blocked, Toast.LENGTH_LONG).show()
            openPushNotificationSettings()
            return
        }
        postLegacyPushTestNotification(scene, style)
    }

    private fun postLegacyPushTestNotification(scene: String, style: String) {
        if (!BuildConfig.DEBUG || !BuildConfig.ENABLE_LEGACY_PUSH_TEST) return
        runCatching {
            Class.forName("com.nice.aceclean.notification.LegacyPushDebugBridge")
                .getMethod("postTestNotification", android.content.Context::class.java, String::class.java, String::class.java)
                .invoke(null, applicationContext, scene, style)
        }.onFailure { error ->
            LogUtils.e("Unable to start library_push test bridge", tag = "LegacyPushTest", throwable = error)
            Toast.makeText(this, Push2Resources.string.string_nice_push_test_failed, Toast.LENGTH_LONG).show()
        }
    }

    private data class LibraryPushTestScene(val key: String, val label: Int)
    private data class LibraryPushTestTemplate(val scene: String, val spec: PushTemplateSpec)

    private fun showPushLibraryTestScenes() {
        val current = PushLibrary.currentConfig()
        if (current?.scenes?.isNotEmpty() == true) {
            showConfiguredPushScenes(current)
            return
        }
        PushLibrary.refresh()
        lifecycleScope.launch {
            val loaded = withTimeoutOrNull(5_000L) {
                PushLibrary.configFlow()?.first { it.scenes.isNotEmpty() }
            }
            if (loaded == null) showPushLibraryTestResult(PushTestNotificationResult.NOT_CONFIGURED)
            else showConfiguredPushScenes(loaded)
        }
    }

    private fun showConfiguredPushScenes(config: com.nice.library_push2.production.config.PushConfig) {
        val scenes = pushTestSceneOrder.mapNotNull { key ->
            val scene = config.scenes[key] ?: return@mapNotNull null
            if (!scene.enabled || scene.templates.none { it.weight > 0 }) return@mapNotNull null
            pushTestSceneLabel(key)?.let { LibraryPushTestScene(key, it) }
        }
        if (scenes.isEmpty()) {
            showPushLibraryTestResult(PushTestNotificationResult.NOT_CONFIGURED)
            return
        }
        AlertDialog.Builder(this)
            .setTitle(Push2Resources.string.string_nice_push_test_choose_scene)
            .setItems(scenes.map { getString(it.label) }.toTypedArray()) { _, index ->
                showConfiguredPushTemplates(scenes[index].key, config)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showConfiguredPushTemplates(
        scene: String,
        config: com.nice.library_push2.production.config.PushConfig,
    ) {
        val templates = config.scene(scene).templates.filter { it.weight > 0 }
        val labels = templates.map { spec ->
            val styleLabel = when (spec.type) {
                "calendar" -> Push2Resources.string.string_nice_push_test_style_calendar
                "weather" -> Push2Resources.string.string_nice_push_test_style_weather
                "news" -> Push2Resources.string.string_nice_push_test_style_news
                else -> Push2Resources.string.string_nice_push_test_style_default
            }
            getString(
                Push2Resources.string.string_nice_push_test_template_option,
                getString(styleLabel),
                spec.tempId,
                spec.subType,
                spec.contentId,
            )
        }
        AlertDialog.Builder(this)
            .setTitle(Push2Resources.string.string_nice_push_test_choose_template)
            .setItems(labels.toTypedArray()) { _, index ->
                requestPushLibraryTestNotification(LibraryPushTestTemplate(scene, templates[index]))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pushTestSceneLabel(scene: String): Int? = when (scene) {
        PushScene.UNLOCK -> Push2Resources.string.string_nice_push_test_scene_unlock
        PushScene.TIMER -> Push2Resources.string.string_nice_push_test_scene_timer
        PushScene.BACKGROUND -> Push2Resources.string.string_nice_push_test_scene_background
        PushScene.PACKAGE -> Push2Resources.string.string_nice_push_test_scene_package
        PushScene.WIFI -> Push2Resources.string.string_nice_push_test_scene_wifi
        PushScene.SCREENSHOT -> Push2Resources.string.string_nice_push_test_scene_screenshot
        PushScene.BATTERY -> Push2Resources.string.string_nice_push_test_scene_battery
        PushScene.APP -> Push2Resources.string.string_nice_push_test_scene_app
        PushScene.FILE -> Push2Resources.string.string_nice_push_test_scene_file
        else -> null
    }

    private fun requestPushLibraryTestNotification(selection: LibraryPushTestTemplate) {
        pendingLibraryPushTemplate = selection
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pushLibraryPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!PushPermissions.canPostNotifications(this)) {
            showPushLibraryTestResult(PushTestNotificationResult.BLOCKED)
            openPushNotificationSettings()
            return
        }
        postPushLibraryTestNotification(selection)
    }

    private fun postPushLibraryTestNotification(selection: LibraryPushTestTemplate) {
        PushLibrary.postConfiguredTestNotification(selection.scene, selection.spec, ::showPushLibraryTestResult)
    }

    private fun showPushLibraryTestResult(result: PushTestNotificationResult) {
        val message = when (result) {
            PushTestNotificationResult.POSTED -> Push2Resources.string.string_nice_push_test_posted
            PushTestNotificationResult.BLOCKED -> Push2Resources.string.string_nice_push_test_blocked
            PushTestNotificationResult.FAILED -> Push2Resources.string.string_nice_push_test_failed
            PushTestNotificationResult.NOT_INITIALIZED -> Push2Resources.string.string_nice_push_test_uninitialized
            PushTestNotificationResult.NOT_CONFIGURED -> Push2Resources.string.string_nice_push_test_unavailable
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun showPushPreviewScenes() {
        val scenes = PushPreviewScene.entries
        AlertDialog.Builder(this)
            .setTitle(Push2Resources.string.string_push2_choose_scene)
            .setItems(scenes.map { getString(it.label) }.toTypedArray()) { _, index ->
                showPushPreviewStyles(scenes[index])
            }
            .setNeutralButton(Push2Resources.string.string_push2_clear) { _, _ -> PushPreview.clear(this) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showPushPreviewStyles(scene: PushPreviewScene) {
        val styles = PreviewStyle.entries
        AlertDialog.Builder(this)
            .setTitle(Push2Resources.string.string_push2_choose_style)
            .setItems(styles.map { getString(it.label) }.toTypedArray()) { _, index ->
                postAndShowPushPreview(scene, styles[index])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun postAndShowPushPreview(scene: PushPreviewScene, selection: PreviewStyle) {
        val style = if (selection == PreviewStyle.RECOMMENDED) scene.suggestedStyle else selection
        val result = PushPreview.post(this, scene, style, pushPreviewArtwork(scene), ::pushPreviewIntent)
        lifecycleScope.launch {
            if (result == PushPreview.Result.POSTED) delay(500L)
            lifecycle.withResumed {
                val removed = result == PushPreview.Result.POSTED &&
                    !PushPreview.isActive(this@SettingsActivity, scene)
                showPushPreviewResult(scene, style, result, removed)
            }
        }
    }

    private fun showPushPreviewResult(
        scene: PushPreviewScene,
        style: PreviewStyle,
        result: PushPreview.Result,
        removed: Boolean,
    ) {
        val status = getString(when (result) {
            PushPreview.Result.POSTED -> if (removed) Push2Resources.string.string_push2_removed
                else Push2Resources.string.string_push2_posted
            PushPreview.Result.BLOCKED -> Push2Resources.string.string_push2_blocked
            PushPreview.Result.FAILED -> Push2Resources.string.string_push2_error
        })
        val dialog = AlertDialog.Builder(this)
            .setTitle(scene.label)
            .setPositiveButton(android.R.string.ok, null)
        val cards = if (style == PreviewStyle.CUSTOM) buildPushPreviewCards(scene) else null
        if (cards != null) {
            dialog.setMessage(getString(Push2Resources.string.string_push2_custom_details, getString(style.label), status))
            dialog.setView(cards)
        } else {
            dialog.setIcon(pushPreviewArtwork(scene))
            dialog.setMessage(getString(
                Push2Resources.string.string_push2_preview_details,
                getString(scene.title), getString(scene.body), getString(scene.action.text), status,
            ))
        }
        if (removed) {
            dialog.setNeutralButton(Push2Resources.string.string_push2_listener_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        } else if (result == PushPreview.Result.BLOCKED) {
            dialog.setNeutralButton(Push2Resources.string.string_push2_notification_settings) { _, _ ->
                openPushNotificationSettings()
            }
        }
        dialog.show()
    }

    private fun buildPushPreviewCards(scene: PushPreviewScene): LinearLayout? {
        val artwork = pushPreviewArtwork(scene)
        return try {
            val collapsed = PushPreview.renderCustomPreview(this, scene, artwork, expanded = false)
            val expanded = PushPreview.renderCustomPreview(this, scene, artwork, expanded = true)
            val margin = (20 * resources.displayMetrics.density).toInt()
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(margin, 0, margin, margin)
                addView(collapsed)
                addView(expanded, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = margin / 2 })
            }
        } catch (error: RuntimeException) {
            if (error !is RemoteViews.ActionException && error !is InflateException) throw error
            LogUtils.e("Unable to render notification preview cards", tag = "PushPreview", throwable = error)
            null
        }
    }

    private fun pushPreviewArtwork(scene: PushPreviewScene): Int = when (scene) {
        PushPreviewScene.APP_INSTALLED -> R.drawable.push_preview_installer
        PushPreviewScene.APP_UNINSTALLED -> R.drawable.push_preview_apps
        PushPreviewScene.CHARGE_FULL -> R.drawable.push_preview_full_battery
        PushPreviewScene.BATTERY_LOW -> R.drawable.push_preview_low_battery
        PushPreviewScene.WIFI_DISCONNECTED -> R.drawable.push_preview_wifi_disconnected
        PushPreviewScene.POLL_IMAGES, PushPreviewScene.FIRST_PHOTOS -> R.drawable.push_preview_photo
        PushPreviewScene.POLL_PHOTO_RECOVERY -> R.drawable.push_preview_photo_recovery
        PushPreviewScene.POLL_VIDEO_RECOVERY -> R.drawable.push_preview_video_recovery
        PushPreviewScene.POLL_AUDIO_RECOVERY -> R.drawable.push_preview_audio
        PushPreviewScene.POLL_DOCUMENT_RECOVERY -> R.drawable.push_preview_document
        PushPreviewScene.VERSION -> R.drawable.push_preview_update
        else -> when (scene.destination) {
            PreviewDestination.CLEAN_UP -> R.drawable.push_preview_cleanup
            PreviewDestination.BATTERY -> R.drawable.push_preview_battery
            PreviewDestination.SCREENSHOT -> R.drawable.push_preview_screenshot
            PreviewDestination.NETWORK -> R.drawable.push_preview_wifi
            PreviewDestination.RAM -> R.drawable.push_preview_ram
            PreviewDestination.PHOTOS -> R.drawable.push_preview_photo
            PreviewDestination.LARGE_FILES -> R.drawable.push_preview_storage
            PreviewDestination.VIDEO -> R.drawable.push_preview_video
            PreviewDestination.APPS -> R.drawable.push_preview_apps
            PreviewDestination.NOTIFICATIONS, PreviewDestination.PREVIEW -> R.drawable.push_preview_summary
        }
    }

    private fun openPushNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            pushPreviewPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = if (Build.VERSION.SDK_INT >= 26) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            }
            startActivity(intent)
        }
    }

    private fun pushPreviewIntent(destination: PreviewDestination): Intent {
        val target = when (destination) {
            PreviewDestination.CLEAN_UP -> NotificationDestination.CLEAN_UP
            PreviewDestination.BATTERY -> NotificationDestination.BATTERY
            PreviewDestination.SCREENSHOT -> NotificationDestination.SCREENSHOT
            PreviewDestination.NETWORK -> NotificationDestination.NETWORK
            PreviewDestination.RAM -> NotificationDestination.RAM
            PreviewDestination.PHOTOS -> NotificationDestination.PHOTOS
            PreviewDestination.LARGE_FILES -> NotificationDestination.LARGE_FILES
            PreviewDestination.VIDEO -> NotificationDestination.VIDEO
            PreviewDestination.APPS -> NotificationDestination.APPS
            PreviewDestination.NOTIFICATIONS -> NotificationDestination.NOTIFICATIONS
            PreviewDestination.PREVIEW -> return Intent(this, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return SplashActivity.notificationIntent(this, target)
    }
}
