package com.nice.aceclean.ui.main

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.view.animation.DecelerateInterpolator
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.nice.aceclean.R
import com.nice.aceclean.permission.PermissionRequestAnalytics
import com.nice.aceclean.permission.NotificationPermissionHistory
import com.nice.aceclean.ad.AppAdManager
import com.nice.aceclean.ad.HotStartManager
import com.nice.aceclean.databinding.ActivitySplashBinding
import com.nice.aceclean.ui.base.BaseActivity
import com.nice.aceclean.ui.onboarding.OnboardingNavigator
import com.nice.aceclean.ui.onboarding.OnboardingState
import com.nice.aceclean.ui.onboarding.OnboardingStep
import com.nice.aceclean.ui.onboarding.OverlayPermissionGuideGate
import com.nice.aceclean.util.LogUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@SuppressLint("CustomSplashScreen")
class SplashActivity : BaseActivity<ActivitySplashBinding>(
    { ActivitySplashBinding.inflate(it) }, R.layout.activity_splash,
) {
    override val navigationBarColorRes: Int = R.color.color_FFFAF9F7
    private var splashAnimator: ValueAnimator? = null
    private var navigating = false
    private val notificationDestination: NotificationDestination?
        get() = NotificationDestination.from(intent.getStringExtra(EXTRA_NOTIFICATION_DESTINATION))
    private val permissionResult = CompletableDeferred<Unit>()
    private val notificationAnalytics = PermissionRequestAnalytics(this, PermissionRequestAnalytics.Type.POST_NOTIFICATIONS)
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationAnalytics.result(granted)
        NotificationPermissionHistory.recordResult(this, granted)
        permissionResult.complete(Unit)
    }

    override fun initViews() {
        disableSystemBack()
        renderProgress(0)
    }

    override fun initData() {
        if (isFinishing) return
        when (OnboardingState.get(this)) {
            OnboardingStep.ONE_STEP_DEVICE_SCAN -> openOnboardingPage(OnboardingStep.ONE_STEP_DEVICE_SCAN)
            OnboardingStep.NOT_STARTED -> lifecycleScope.launch {
                val firstStep = OverlayPermissionGuideGate.firstStep()
                lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                if (isFinishing || isDestroyed) return@launch
                when (OnboardingState.get(this@SplashActivity)) {
                    OnboardingStep.NOT_STARTED -> {
                        if (firstStep != OnboardingStep.OVERLAY) {
                            OnboardingState.set(this@SplashActivity, firstStep)
                        }
                        if (firstStep != OnboardingStep.DEVICE_SCAN) {
                            openOnboardingPage(firstStep)
                            return@launch
                        }
                    }
                    OnboardingStep.ONE_STEP_DEVICE_SCAN -> {
                        openOnboardingPage(OnboardingStep.ONE_STEP_DEVICE_SCAN)
                        return@launch
                    }
                    else -> Unit
                }
                startSplash()
            }
            else -> startSplash()
        }
    }

    private fun openOnboardingPage(step: OnboardingStep) {
        startActivity(OnboardingNavigator.intent(this, step))
        finish()
    }

    private fun startSplash() {
        HotStartManager.markSplashAdStarted()
        if (!intent.getBooleanExtra(EXTRA_FROM_ONBOARDING, false) && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationAnalytics.requested()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else permissionResult.complete(Unit)
        val placement = startupPlacement()
        val adsConfigured = AppAdManager.splashPlacementsConfigured
        splashAnimator = ValueAnimator.ofInt(0, if (adsConfigured) 99 else 100).apply {
            duration = if (adsConfigured) AppAdManager.LOAD_TIMEOUT_MS else SPLASH_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { renderProgress(it.animatedValue as Int) }
            start()
        }
        lifecycleScope.launch {
            val preload = async {
                try {
                    if (adsConfigured) AppAdManager.preload(this@SplashActivity, placement)
                    else { delay(SPLASH_DURATION_MS); false }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    LogUtils.w(tag = "SplashActivity", msg = "Startup ad load failed for $placement", throwable = error)
                    false
                }
            }
            permissionResult.await()
            val loaded = preload.await()
            splashAnimator?.cancel()
            renderProgress(100)
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            if (loaded) {
                try { AppAdManager.showLoaded(this@SplashActivity, placement) }
                catch (error: CancellationException) { throw error }
                catch (error: Exception) {
                    LogUtils.w(tag = "SplashActivity", msg = "Startup ad failed for $placement", throwable = error)
                }
            }
            openNextScreen()
        }
    }

    private fun startupPlacement(): String {
        if (intent.hasExtra(EXTRA_FLOAT_FEATURE)) return AppAdManager.HOT_START
        if (notificationDestination != null) return AppAdManager.HOT_START
        if (intent.getBooleanExtra(EXTRA_HOT_START, false)) return AppAdManager.HOT_START
        val prefs = getSharedPreferences("onboarding", MODE_PRIVATE)
        if (OnboardingState.get(this) != OnboardingStep.COMPLETED && !prefs.getBoolean("first_splash_consumed", false)) {
            prefs.edit().putBoolean("first_splash_consumed", true).apply()
            return AppAdManager.COLD_START
        }
        return AppAdManager.COLD_START
    }

    private fun renderProgress(progress: Int) {
        binding.splashProgress.progress = progress
        binding.splashLoading.text = getString(R.string.loading, progress)
    }

    private fun openNextScreen() {
        if (navigating || isFinishing || isDestroyed) return
        navigating = true
        val floatFeature = ScanFeature.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_FLOAT_FEATURE) }
        if (floatFeature != null) {
            startActivities(arrayOf(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                floatFeature.scanIntent(this),
            ))
            finish()
            return
        }
        notificationDestination?.let { destination ->
            val home = Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
            val feature = destination.feature
            if (feature == null) startActivity(home)
            else startActivities(arrayOf(home, feature.scanIntent(this)))
            LogUtils.d(tag = "SplashActivity", msg = "Notification destination opened: $destination")
            finish()
            return
        }
        val next = OnboardingState.get(this).restored(intent.getBooleanExtra(EXTRA_HOT_START, false))
        val target = OnboardingNavigator.intent(this, next)
        startActivity(target)
        finish()
    }

    override fun onDestroy() {
        splashAnimator?.removeAllListeners()
        splashAnimator?.cancel()
        splashAnimator = null
        HotStartManager.markHotStartAdFinished()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_HOT_START = "extra_hot_start"
        const val EXTRA_FROM_ONBOARDING = "extra_from_onboarding"
        private const val EXTRA_NOTIFICATION_DESTINATION = "notification_destination"
        private const val EXTRA_FLOAT_FEATURE = "float_feature"
        private const val SPLASH_DURATION_MS = 1_450L

        internal fun floatingIntent(context: Context, feature: ScanFeature): Intent =
            Intent(context, SplashActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(HotStartManager.EXTRA_NOTIFICATION_ENTRY, true)
                putExtra(EXTRA_HOT_START, true)
                putExtra(EXTRA_FLOAT_FEATURE, feature.name)
            }

        internal fun notificationIntent(context: Context, destination: NotificationDestination): Intent =
            Intent(context, SplashActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(HotStartManager.EXTRA_NOTIFICATION_ENTRY, true)
                putExtra(EXTRA_NOTIFICATION_DESTINATION, destination.name)
            }
    }
}
