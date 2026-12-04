package com.nice.aceclean.ui.fragment

import android.animation.Keyframe
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.graphics.Rect
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.core.view.doOnLayout
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.core.view.ViewCompat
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
import com.nice.aceclean.ui.main.HomeHandGuideStore
import com.nice.aceclean.ui.main.HomeFeatureBadgeState
import com.nice.aceclean.ui.main.homeFeatureBadgeState
import com.nice.aceclean.ui.widget.createTapHandAnimator
import com.nice.aceclean.util.DeviceStats
import com.nice.aceclean.util.EventUtils
import com.nice.aceclean.util.NetworkSpeedSampler
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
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
    private var cleanupStatusExpiry: Job? = null
    private var handGuideAnimator: AnimatorSet? = null
    private var lastHandGuideFeature: ScanFeature? = null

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
                stopHandGuideAnimation()
                ringBackAnimator = null
                ringFrontAnimator = null
                notificationTipAnimator = null
            }
        })
        binding.homeCenterContent.setTrackedClickListener(EventUtils.CLICK_HOME_CLEANUP) {
            markHandGuideFeatureUsed(ScanFeature.CLEAN_UP)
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
            markHandGuideFeatureUsed(ScanFeature.CLEAN_UP)
            (activity as? MainActivity)?.openCleanUp()
        }
        setupPinnedTopBar()
        binding.cleanUpButton.setTrackedClickListener(EventUtils.CLICK_HOME_CLEANUP) {
            markHandGuideFeatureUsed(ScanFeature.CLEAN_UP)
            (activity as? MainActivity)?.openCleanUp()
        }
        binding.homePrimaryNetwork.root.setTrackedClickListener(EventUtils.CLICK_HOME_NETWORK) {
            markHandGuideFeatureUsed(ScanFeature.NETWORK_TRAFFIC)
            (activity as? MainActivity)?.openNetworkTraffic()
        }
        binding.homePrimaryDuplicate.root.setTrackedClickListener(EventUtils.CLICK_HOME_DUPLICATES) {
            markHandGuideFeatureUsed(ScanFeature.DUPLICATE_PHOTO)
            (activity as? MainActivity)?.openDuplicatePhotoCleaner()
        }
        binding.homeWideNotification.root.setTrackedClickListener(EventUtils.CLICK_HOME_NOTIFICATIONS) {
            markHandGuideFeatureUsed(ScanFeature.NOTIFICATIONS)
            (activity as? MainActivity)?.openNotificationCleaner()
        }
        binding.homePrimaryAppManager.root.setTrackedClickListener(EventUtils.CLICK_HOME_APPS) {
            markHandGuideFeatureUsed(ScanFeature.APP_MANAGER)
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
            (activity as? MainActivity)?.openSettings()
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
                updateHandGuidePosition(autoScroll = false)
            },
        )
        binding.homeScrollView.doOnLayout {
            updatePinnedTopBar(binding.homeScrollView.scrollY)
            updateHomeAnimation()
            updateHandGuidePosition(autoScroll = true)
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
            binding.homeScrollView.doOnLayout {
                updateHomeAnimation()
                updateHandGuidePosition(autoScroll = true)
            }
        }
    }

    override fun onPause() {
        cleanupStatusExpiry?.cancel()
        ringBackAnimator?.pause()
        ringFrontAnimator?.pause()
        stopHandGuideAnimation()
        if (hasViewBinding) {
            binding.homeBallAnimation.pauseAnimation()
            stopNotificationTipAnimation()
        }
        super.onPause()
    }

    private fun markHandGuideFeatureUsed(feature: ScanFeature) {
        HomeHandGuideStore.markCurrentFeatureComplete(requireContext(), feature)
        lastHandGuideFeature = null
    }

    private fun updateHandGuidePosition(autoScroll: Boolean) {
        if (!hasViewBinding || !isResumed) return
        val feature = HomeHandGuideStore.currentFeature(requireContext())
        val hand = binding.homeHandGuide
        if (feature == null) {
            hand.visibility = View.GONE
            stopHandGuideAnimation()
            lastHandGuideFeature = null
            return
        }
        val target = handGuideTarget(feature)
        if (target == null || !target.isShown || target.width == 0 || target.height == 0) {
            hand.visibility = View.GONE
            stopHandGuideAnimation()
            return
        }

        val isNewTarget = lastHandGuideFeature != feature
        lastHandGuideFeature = feature
        val visibleRect = Rect()
        val fullyVisible = target.getGlobalVisibleRect(visibleRect) &&
            visibleRect.width() >= target.width && visibleRect.height() >= target.height
        if (autoScroll && isNewTarget && !fullyVisible) {
            val targetRect = Rect(0, 0, target.width, target.height)
            binding.homeScrollView.offsetDescendantRectToMyCoords(target, targetRect)
            val desiredY = (targetRect.centerY() - binding.homeScrollView.height / 2)
                .coerceAtLeast(0)
            binding.homeScrollView.smoothScrollTo(0, desiredY)
            hand.post { updateHandGuidePosition(autoScroll = false) }
            return
        }
        if (!fullyVisible) {
            hand.visibility = View.GONE
            stopHandGuideAnimation()
            return
        }

        hand.visibility = View.VISIBLE
        hand.scaleX = if (binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1f else 1f
        hand.post {
            if (!hasViewBinding || !isResumed || handGuideTarget(feature) !== target || hand.width == 0) return@post
            val targetLocation = IntArray(2)
            val rootLocation = IntArray(2)
            target.getLocationOnScreen(targetLocation)
            binding.root.getLocationOnScreen(rootLocation)
            val density = resources.displayMetrics.density
            val rtl = binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val tipX = if (rtl) hand.width - 2f * density else 2f * density
            val tipY = 9f * density
            val left = (targetLocation[0] - rootLocation[0] + target.width / 2f - tipX)
                .toInt().coerceIn(0, (binding.root.width - hand.width).coerceAtLeast(0))
            val top = (targetLocation[1] - rootLocation[1] + target.height / 2f - tipY)
                .toInt().coerceIn(0, (binding.root.height - hand.height).coerceAtLeast(0))
            val params = hand.layoutParams as android.widget.FrameLayout.LayoutParams
            if (params.leftMargin != left || params.topMargin != top) {
                params.gravity = android.view.Gravity.TOP or android.view.Gravity.LEFT
                params.leftMargin = left
                params.topMargin = top
                hand.layoutParams = params
            }
            startHandGuideAnimation(hand, rtl)
        }
    }

    private fun handGuideTarget(feature: ScanFeature): View? = when (feature) {
        ScanFeature.CLEAN_UP -> binding.cleanUpButton
        ScanFeature.NETWORK_TRAFFIC -> binding.homePrimaryNetwork.root
        ScanFeature.DUPLICATE_PHOTO -> binding.homePrimaryDuplicate.root
        ScanFeature.APP_MANAGER -> binding.homePrimaryAppManager.root
        ScanFeature.NOTIFICATIONS -> binding.homeWideNotification.root
        else -> null
    }

    private fun startHandGuideAnimation(hand: View, rtl: Boolean) {
        val animationsEnabled = Settings.Global.getFloat(
            requireContext().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) > 0f
        if (!animationsEnabled) {
            stopHandGuideAnimation()
            hand.translationX = 0f
            hand.translationY = 0f
            return
        }
        if (handGuideAnimator?.isRunning == true) return
        stopHandGuideAnimation()
        handGuideAnimator = createTapHandAnimator(hand, rtl).apply { start() }
    }

    private fun stopHandGuideAnimation() {
        handGuideAnimator?.cancel()
        handGuideAnimator = null
        if (hasViewBinding) {
            binding.homeHandGuide.translationX = 0f
            binding.homeHandGuide.translationY = 0f
        }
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
        val cleanupRemaining = FeatureUsageStore.recentCleanupRemainingMs(requireContext())
        val recentlyCleaned = cleanupRemaining > 0
        binding.homeRingBack.setImageResource(when {
            recentlyCleaned || memoryPercent < 50 -> R.drawable.home_reference_4
            memoryPercent < 80 -> R.drawable.home_reference_5
            else -> R.drawable.home_reference_6
        })
        binding.homeRingFront.setImageResource(when {
            recentlyCleaned || memoryPercent < 50 -> R.drawable.home_reference_7
            memoryPercent < 80 -> R.drawable.home_reference_8
            else -> R.drawable.home_reference_9
        })
        if (recentlyCleaned) {
            binding.homeRingBack.setColorFilter(ContextCompat.getColor(requireContext(), R.color.color_FF168965))
            binding.homeRingFront.setColorFilter(ContextCompat.getColor(requireContext(), R.color.color_FF53CF9B))
        } else {
            binding.homeRingBack.clearColorFilter()
            binding.homeRingFront.clearColorFilter()
        }
        binding.homeCenterIcon.setImageResource(
            if (recentlyCleaned) R.drawable.ic_home_cleanup_success else R.drawable.home_reference_19,
        )
        cleanupStatusExpiry?.cancel()
        cleanupStatusExpiry = if (recentlyCleaned) {
            viewLifecycleOwner.lifecycleScope.launch {
                delay(cleanupRemaining)
                renderDeviceState()
            }
        } else null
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
        renderFeatureBadge(
            binding.homePrimaryDuplicate.root,
            binding.homePrimaryDuplicate.statusBadge,
            ScanFeature.DUPLICATE_PHOTO,
            showPermissionWarning = false,
        )
        renderFeatureBadge(binding.homeSecondaryScreenshot.root, binding.homeSecondaryScreenshot.statusBadge, ScanFeature.SCREENSHOT)
        renderFeatureBadge(binding.homeSecondaryLargeFile.root, binding.homeSecondaryLargeFile.statusBadge, ScanFeature.BIG_FILE)
        renderFeatureBadge(binding.homeWideVideo.root, binding.homeWideVideo.statusBadge, ScanFeature.VIDEO)
        renderFeatureBadge(binding.homeWideNotification.root, binding.homeWideNotification.statusBadge, ScanFeature.NOTIFICATIONS)
        renderFeatureBadge(
            binding.homePrimaryNetwork.root,
            binding.homePrimaryNetwork.statusBadge,
            ScanFeature.NETWORK_TRAFFIC,
            dailyReminder = false,
            showPermissionWarning = false,
        )
        renderFeatureBadge(
            binding.homePrimaryAppManager.root,
            binding.homePrimaryAppManager.statusBadge,
            ScanFeature.APP_MANAGER,
            dailyReminder = false,
            showPermissionWarning = false,
        )
        renderFeatureBadge(binding.homeToolRam.root, binding.homeToolRam.statusBadge, ScanFeature.RAM, false)
    }

    private fun renderFeatureBadge(
        entry: View,
        badge: ViewHomeFeatureBadgeBinding,
        feature: ScanFeature,
        dailyReminder: Boolean = true,
        showPermissionWarning: Boolean = true,
    ) {
        val state = homeFeatureBadgeState(
            feature.hasPermission(requireContext()),
            FeatureUsageStore.wasUsedToday(requireContext(), feature),
            dailyReminder,
        )
        badge.permissionWarning.visibility =
            if (showPermissionWarning && state == HomeFeatureBadgeState.PERMISSION_REQUIRED) View.VISIBLE else View.GONE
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
