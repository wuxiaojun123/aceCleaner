package com.nice.aceclean.ui.fragment

import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.core.view.doOnLayout
import androidx.core.view.ViewCompat
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nice.aceclean.R
import com.nice.aceclean.analytics.setTrackedClickListener
import com.nice.aceclean.databinding.FragmentHomeBinding
import com.nice.aceclean.databinding.ViewHomeFeatureBadgeBinding
import com.nice.aceclean.permission.SpecialPermission
import com.nice.aceclean.permission.SpecialPermissionAccess
import com.nice.aceclean.ui.base.BaseFragment
import com.nice.aceclean.ui.main.MainActivity
import com.nice.aceclean.ui.main.ScanFeature
import com.nice.aceclean.ui.main.FeatureUsageStore
import com.nice.aceclean.ui.main.HomeFeatureBadgeState
import com.nice.aceclean.ui.main.homeFeatureBadgeState
import com.nice.aceclean.util.DeviceStats
import com.nice.aceclean.util.EventUtils
import com.nice.aceclean.util.NetworkSpeedSampler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class HomeFragment : BaseFragment<FragmentHomeBinding>({ inflater, container, attach ->
    FragmentHomeBinding.inflate(inflater, container, attach)
}) {

    private var syncingNotificationSwitch = false
    private var renderedDay: String? = null
    private val animationVisibleRect = Rect()
    private var ringBackAnimator: android.animation.ObjectAnimator? = null
    private var ringFrontAnimator: android.animation.ObjectAnimator? = null
    private var notificationTipAnimator: ObjectAnimator? = null

    override fun initViews() {
        notificationTipAnimator = createNotificationTipAnimator(binding.notificationTipIcon)
        ringBackAnimator = android.animation.ObjectAnimator.ofFloat(binding.homeRingBack, View.ROTATION, 0f, -360f).apply {
            duration = 4000L
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = android.view.animation.LinearInterpolator()
        }
        ringFrontAnimator = android.animation.ObjectAnimator.ofFloat(binding.homeRingFront, View.ROTATION, 0f, 360f).apply {
            duration = 6000L
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = android.view.animation.LinearInterpolator()
        }
        viewLifecycleOwner.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                ringBackAnimator?.cancel()
                ringFrontAnimator?.cancel()
                notificationTipAnimator?.cancel()
                ringBackAnimator = null
                ringFrontAnimator = null
                notificationTipAnimator = null
            }
        })
        binding.homeCenterContent.setTrackedClickListener(EventUtils.CLICK_HOME_CLEANUP) {
            (activity as? MainActivity)?.openCleanUp()
        }
        binding.homeBallAnimation.apply {
            repeatCount = com.airbnb.lottie.LottieDrawable.INFINITE
            setFailureListener { error ->
                com.nice.aceclean.util.LogUtils.e(
                    tag = "HomeFragment", msg = "Home animation load failed", throwable = error,
                )
                setImageResource(R.drawable.bg_home_gauge_outer)
            }
            setAnimation("home_reference_ball.json")
        }
        binding.storagePercentage.setTrackedClickListener(EventUtils.CLICK_HOME_CLEANUP) {
            (activity as? MainActivity)?.openCleanUp()
        }
        setupPinnedTopBar()
        binding.cleanUpButton.setTrackedClickListener(EventUtils.CLICK_HOME_CLEANUP) {
            (activity as? MainActivity)?.openCleanUp()
        }
        binding.homePrimaryNetwork.root.setTrackedClickListener(EventUtils.CLICK_HOME_NETWORK) {
            (activity as? MainActivity)?.openNetworkTraffic()
        }
        binding.homeWideNotification.root.setTrackedClickListener(EventUtils.CLICK_HOME_NOTIFICATIONS) {
            (activity as? MainActivity)?.openNotificationCleaner()
        }
        binding.homePrimaryAppManager.root.setTrackedClickListener(EventUtils.CLICK_HOME_APPS) {
            (activity as? MainActivity)?.openAppManager()
        }
        binding.homeSecondaryScreenshot.root.setTrackedClickListener(EventUtils.CLICK_HOME_SCREENSHOTS) {
            (activity as? MainActivity)?.openScreenshotCleaner()
        }
        binding.homeSecondaryLargeFile.root.setTrackedClickListener(EventUtils.CLICK_HOME_LARGE_FILES) {
            (activity as? MainActivity)?.openBigFileCleaner()
        }
        binding.homeWideVideo.root.setTrackedClickListener(EventUtils.CLICK_HOME_VIDEOS) {
            (activity as? MainActivity)?.openVideoCleaner()
        }
        binding.homePrimaryDuplicate.root.setTrackedClickListener(EventUtils.CLICK_HOME_DUPLICATES) {
            (activity as? MainActivity)?.openDuplicatePhotoCleaner()
        }
        binding.homeToolRam.root.setTrackedClickListener(EventUtils.CLICK_HOME_RAM) {
            (activity as? MainActivity)?.openRamStatus()
        }
        binding.homeToolDevice.root.setTrackedClickListener(EventUtils.CLICK_HOME_DEVICE) {
            (activity as? MainActivity)?.openDeviceScan()
        }
        binding.homeToolBattery.root.setTrackedClickListener(EventUtils.CLICK_HOME_BATTERY) {
            (activity as? MainActivity)?.openBatteryInfo()
        }
        binding.homeToolNetworkTest.root.setTrackedClickListener(EventUtils.CLICK_HOME_SPEED_TEST) {
            (activity as? MainActivity)?.openNetworkTest()
        }

        binding.languageButton.setTrackedClickListener(EventUtils.CLICK_HOME_LANGUAGE) {
            (activity as? MainActivity)?.openLanguage()
        }
        binding.pinnedLanguageButton.setTrackedClickListener(EventUtils.CLICK_HOME_PINNED_LANGUAGE) {
            (activity as? MainActivity)?.openLanguage()
        }

        binding.settingsButton.setTrackedClickListener(EventUtils.CLICK_HOME_SETTINGS) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${requireContext().packageName}")
                )
            )
        }
        binding.notificationCard.setTrackedClickListener(EventUtils.CLICK_HOME_NOTIFICATION_TIP) {
            (activity as? MainActivity)?.openNotificationCleaner()
        }
        binding.notificationSwitch.setTrackedClickListener(EventUtils.CLICK_HOME_NOTIFICATION_SWITCH)
        binding.notificationSwitch.setOnCheckedChangeListener { _, _ ->
            if (!syncingNotificationSwitch) (activity as? MainActivity)?.openNotificationCleaner()
        }

        renderDeviceState()
        observeNetworkSpeed()
    }

    private fun setupPinnedTopBar() {
        binding.homeScrollView.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ ->
                updatePinnedTopBar(scrollY)
                updateHomeAnimation()
            },
        )
        binding.homeScrollView.doOnLayout {
            updatePinnedTopBar(binding.homeScrollView.scrollY)
            updateHomeAnimation()
        }
    }

    private fun updatePinnedTopBar(scrollY: Int) {
        val showDistance = binding.homeHeader.bottom.coerceAtLeast(1)
        val alpha = (scrollY.toFloat() / showDistance).coerceIn(0f, 1f)
        binding.homePinnedTopBar.alpha = alpha
        binding.homePinnedTopBar.visibility = if (alpha > 0f) View.VISIBLE else View.GONE
        // Keep the duplicate language entry out of accessibility traversal once the bar is shown.
        binding.homeHeader.importantForAccessibility = if (alpha >= 1f) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasViewBinding) {
            renderDeviceState()
            binding.homeScrollView.doOnLayout { updateHomeAnimation() }
        }
    }

    override fun onPause() {
        ringBackAnimator?.pause()
        ringFrontAnimator?.pause()
        if (hasViewBinding) {
            binding.homeBallAnimation.pauseAnimation()
            stopNotificationTipAnimation()
        }
        super.onPause()
    }

    private fun updateHomeAnimation() {
        if (!hasViewBinding) return
        val animation = binding.homeBallAnimation
        val enabled = Settings.Global.getFloat(
            requireContext().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) > 0f
        val tipIcon = binding.notificationTipIcon
        if (enabled && isResumed && tipIcon.isShown &&
            tipIcon.getGlobalVisibleRect(animationVisibleRect)
        ) {
            notificationTipAnimator?.let { animator ->
                if (!animator.isStarted) {
                    tipIcon.pivotX = tipIcon.width * 0.5f
                    tipIcon.pivotY = tipIcon.height * 0.18f
                    animator.start()
                }
            }
        } else {
            stopNotificationTipAnimation()
        }
        val visible = isResumed && binding.homeAnimationContainer.getGlobalVisibleRect(animationVisibleRect)
        listOfNotNull(ringBackAnimator, ringFrontAnimator).forEach { animator ->
            if (visible && enabled) {
                if (!animator.isStarted) animator.start() else animator.resume()
            } else {
                animator.pause()
            }
        }
        if (visible && enabled) {
            if (!animation.isAnimating) animation.resumeAnimation()
        } else {
            animation.pauseAnimation()
            if (!enabled) animation.progress = 0f
        }
    }

    private fun createNotificationTipAnimator(icon: View): ObjectAnimator {
        val easing = PathInterpolator(0.4f, 0f, 0.2f, 1f)
        // Four quick swings, a slower return to rest, then a 1,500 ms hold.
        val rotation = PropertyValuesHolder.ofKeyframe(
            View.ROTATION,
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(80f / NOTIFICATION_TIP_CYCLE_MS, -14f).apply { interpolator = easing },
            Keyframe.ofFloat(160f / NOTIFICATION_TIP_CYCLE_MS, 12f).apply { interpolator = easing },
            Keyframe.ofFloat(240f / NOTIFICATION_TIP_CYCLE_MS, -9f).apply { interpolator = easing },
            Keyframe.ofFloat(320f / NOTIFICATION_TIP_CYCLE_MS, 6f).apply { interpolator = easing },
            Keyframe.ofFloat(440f / NOTIFICATION_TIP_CYCLE_MS, 0f).apply { interpolator = easing },
            Keyframe.ofFloat(1f, 0f),
        )
        return ObjectAnimator.ofPropertyValuesHolder(icon, rotation).apply {
            duration = NOTIFICATION_TIP_CYCLE_MS
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
        }
    }

    private fun stopNotificationTipAnimation() {
        notificationTipAnimator?.cancel()
        binding.notificationTipIcon.rotation = 0f
    }

    private fun renderDeviceState() {
        val storage = DeviceStats.storageSnapshot(requireContext())
        val memory = android.app.ActivityManager.MemoryInfo()
        (requireContext().getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(memory)
        val memoryPercent = if (memory.totalMem > 0) ((memory.totalMem - memory.availMem) * 100 / memory.totalMem).toInt() else 0
        binding.homeRingBack.setImageResource(when {
            memoryPercent < 50 -> R.drawable.home_reference_4
            memoryPercent < 80 -> R.drawable.home_reference_5
            else -> R.drawable.home_reference_6
        })
        binding.homeRingFront.setImageResource(when {
            memoryPercent < 50 -> R.drawable.home_reference_7
            memoryPercent < 80 -> R.drawable.home_reference_8
            else -> R.drawable.home_reference_9
        })
        binding.storagePercentage.text =
            android.text.SpannableString(getString(R.string.percentage_value, memoryPercent)).apply {
                val percentIndex = indexOf('%')
                if (percentIndex >= 0) setSpan(android.text.style.RelativeSizeSpan(0.5f), percentIndex, percentIndex + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        binding.storageUsage.text = getString(
            R.string.storage_usage_value,
            DeviceStats.formatBytes(requireContext(), storage.usedBytes),
            DeviceStats.formatBytes(requireContext(), storage.totalBytes),
        )
        val notificationPermissionGranted = SpecialPermissionAccess.isGranted(
            requireContext(),
            SpecialPermission.NOTIFICATION_LISTENER,
        )
        binding.notificationCard.visibility = if (notificationPermissionGranted) {
            View.GONE
        } else {
            View.VISIBLE
        }
        syncingNotificationSwitch = true
        binding.notificationSwitch.isChecked =
            notificationPermissionGranted
        syncingNotificationSwitch = false
        renderFeatureBadges()
    }

    private fun renderFeatureBadges() {
        renderedDay = FeatureUsageStore.todayKey()
        renderFeatureBadge(binding.cleanUpButton, binding.cleanUpBadge, ScanFeature.CLEAN_UP)
        renderFeatureBadge(binding.homePrimaryDuplicate.root, binding.homePrimaryDuplicate.statusBadge, ScanFeature.DUPLICATE_PHOTO)
        renderFeatureBadge(binding.homeSecondaryScreenshot.root, binding.homeSecondaryScreenshot.statusBadge, ScanFeature.SCREENSHOT)
        renderFeatureBadge(binding.homeSecondaryLargeFile.root, binding.homeSecondaryLargeFile.statusBadge, ScanFeature.BIG_FILE)
        renderFeatureBadge(binding.homeWideVideo.root, binding.homeWideVideo.statusBadge, ScanFeature.VIDEO)
        renderFeatureBadge(binding.homeWideNotification.root, binding.homeWideNotification.statusBadge, ScanFeature.NOTIFICATIONS)
        // Keep daily reminders focused on cleaning; other tools only warn about missing permissions.
        renderFeatureBadge(binding.homePrimaryNetwork.root, binding.homePrimaryNetwork.statusBadge, ScanFeature.NETWORK_TRAFFIC, false)
        renderFeatureBadge(binding.homePrimaryAppManager.root, binding.homePrimaryAppManager.statusBadge, ScanFeature.APP_MANAGER, false)
        renderFeatureBadge(binding.homeToolRam.root, binding.homeToolRam.statusBadge, ScanFeature.RAM, false)
    }

    private fun renderFeatureBadge(
        entry: View,
        badge: ViewHomeFeatureBadgeBinding,
        feature: ScanFeature,
        dailyReminder: Boolean = true,
    ) {
        val state = homeFeatureBadgeState(
            feature.hasPermission(requireContext()),
            FeatureUsageStore.wasUsedToday(requireContext(), feature),
            dailyReminder,
        )
        badge.permissionWarning.visibility = if (state == HomeFeatureBadgeState.PERMISSION_REQUIRED) View.VISIBLE else View.GONE
        badge.unusedDot.visibility = if (state == HomeFeatureBadgeState.UNUSED_TODAY) View.VISIBLE else View.GONE
        ViewCompat.setStateDescription(entry, when (state) {
            HomeFeatureBadgeState.PERMISSION_REQUIRED -> getString(R.string.string_home_permission_required)
            HomeFeatureBadgeState.UNUSED_TODAY -> getString(R.string.string_home_unused_today)
            HomeFeatureBadgeState.NONE -> null
        })
    }

    private fun observeNetworkSpeed() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val speedSampler = NetworkSpeedSampler()
                while (true) {
                    delay(NETWORK_SAMPLE_INTERVAL_MS)
                    // Also refresh across local midnight while the home screen stays open.
                    if (renderedDay != FeatureUsageStore.todayKey()) renderFeatureBadges()
                    val bytesPerSecond = speedSampler.sampleBytesPerSecond()
                    binding.homePrimaryNetwork.homeNetworkSpeed.text =
                        getString(R.string.network_speed_value, NetworkSpeedSampler.format(requireContext(), bytesPerSecond))
                }
            }
        }
    }

    private companion object {
        const val NOTIFICATION_TIP_CYCLE_MS = 1_940L
        const val NETWORK_SAMPLE_INTERVAL_MS = 1_000L
    }
}
