package com.nice.aceclean.ui.main

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.graphics.Rect
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import androidx.core.view.doOnLayout
import androidx.core.widget.NestedScrollView
import com.nice.aceclean.ad.AppAdManager
import com.nice.aceclean.ad.HotStartManager
import com.nice.aceclean.util.LogUtils
import com.nice.library_ad_sdk.AdSdkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nice.aceclean.R
import com.nice.aceclean.analytics.setTrackedClickListener
import com.nice.aceclean.databinding.ActivityDeleteSuccessBinding
import com.nice.aceclean.databinding.ItemDeleteSuccessFeatureBinding
import com.nice.aceclean.ui.base.BaseActivity
import com.nice.aceclean.ui.widget.createTapHandAnimator
import com.nice.aceclean.util.DeviceStats
import com.nice.aceclean.util.EventUtils

/** Shared completion screen displayed after files or apps have actually been removed. */
class DeleteSuccessActivity : BaseActivity<ActivityDeleteSuccessBinding>(
    { ActivityDeleteSuccessBinding.inflate(it) },
    R.layout.activity_delete_success,
) {

    private lateinit var adGate: DeleteSuccessAdGate
    private var adJob: Job? = null
    private var presentingAd = false

    override fun initViews() {
        binding.deleteSuccessFireworks.restorePlayTime(
            savedStateRegistry.consumeRestoredStateForKey(FIREWORKS_STATE)?.getLong("play_time") ?: 0L,
        )
        savedStateRegistry.registerSavedStateProvider(FIREWORKS_STATE) {
            Bundle().apply { putLong("play_time", binding.deleteSuccessFireworks.playTime) }
        }
        val restored = savedStateRegistry.consumeRestoredStateForKey(AD_STATE)
        adGate = DeleteSuccessAdGate(
            entryAttempted = restored?.getBoolean("entry_attempted") ?: false,
            shown = restored?.getBoolean("shown") ?: false,
            backAttempted = restored?.getBoolean("back_attempted") ?: false,
            backRequested = restored?.getBoolean("back_requested") ?: false,
        )
        savedStateRegistry.registerSavedStateProvider(AD_STATE) {
            Bundle().apply {
                putBoolean("entry_attempted", adGate.entryAttempted)
                putBoolean("shown", adGate.shown)
                putBoolean("back_attempted", adGate.backAttempted)
                putBoolean("back_requested", adGate.backRequested)
            }
        }
        val current = Feature.fromSource(intent.getStringExtra(EXTRA_SOURCE))
        val recommended = current.recommended
        val removedCount = intent.getIntExtra(EXTRA_REMOVED_COUNT, 0).coerceAtLeast(0)
        val freedBytes = intent.getLongExtra(EXTRA_FREED_BYTES, 0L).coerceAtLeast(0L)

        binding.deleteSuccessTitle.setText(current.titleRes)
        val resultMessageRes = if (current == Feature.APP_MANAGER) {
            R.string.string_delete_success_apps_uninstalled
        } else {
            R.string.clean_success_files
        }
        binding.deleteSuccessResultMessage.text = getString(resultMessageRes, removedCount).let { result ->
            if (freedBytes > 0L) {
                getString(
                    R.string.string_result_with_detail,
                    result,
                    getString(R.string.string_delete_success_space_freed, DeviceStats.formatBytes(this, freedBytes)),
                )
            } else {
                result
            }
        }
        binding.deleteSuccessNextIcon.setImageResource(recommended.topIconRes)
        val recommendedName = getString(recommended.titleRes)
        val prompt = getString(R.string.string_delete_success_continue_with, recommendedName)
        binding.deleteSuccessRecommendedPrompt.text = SpannableString(prompt).apply {
            val start = prompt.indexOf(recommendedName)
            if (start >= 0) {
                setSpan(
                    ForegroundColorSpan(getColor(R.color.color_FF42B8FF)),
                    start,
                    start + recommendedName.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
        }

        binding.deleteSuccessOtherFeatures.layoutManager = LinearLayoutManager(this)
        binding.deleteSuccessOtherFeatures.adapter = FeatureAdapter(
            Feature.entries.filterNot { it == current },
            ::openFeature,
        )
        binding.deleteSuccessBack.setTrackedClickListener(EventUtils.CLICK_DELETE_SUCCESS_BACK) { handleBack() }
        binding.deleteSuccessTryNow.setTrackedClickListener(EventUtils.CLICK_DELETE_SUCCESS_TRY) { openFeature(recommended) }
        observeTryNowPulse()
        observeTryNowHand()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = handleBack()
        })
    }

    override fun initData() {
        executeAdAction(adGate.onEnter())
    }

    override fun onResume() {
        super.onResume()
        if (!adGate.backRequested && !adGate.finished) binding.deleteSuccessFireworks.resumePlayback()
    }

    override fun onPause() {
        binding.deleteSuccessFireworks.pausePlayback()
        super.onPause()
    }

    private fun observeTryNowPulse() {
        val button = binding.deleteSuccessTryNow
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val visibleBounds = Rect()
                val pulse = ObjectAnimator.ofPropertyValuesHolder(
                    button,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.055f, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.055f, 1f),
                ).apply {
                    duration = 900L
                    interpolator = AccelerateDecelerateInterpolator()
                }
                try {
                    delay(550L)
                    while (!isFinishing && !adGate.finished && !adGate.backRequested) {
                        val motionEnabled = Settings.Global.getFloat(
                            contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
                        ) > 0f
                        if (motionEnabled && !presentingAd && button.isShown &&
                            button.getLocalVisibleRect(visibleBounds) && visibleBounds.height() == button.height &&
                            !pulse.isRunning
                        ) {
                            button.pivotY = button.height.toFloat()
                            pulse.start()
                        }
                        delay(2_000L)
                    }
                } finally {
                    pulse.cancel()
                    button.scaleX = 1f
                    button.scaleY = 1f
                }
            }
        }
    }

    private fun observeTryNowHand() {
        val button = binding.deleteSuccessTryNow
        val hand = binding.deleteSuccessTryNowHand
        val scroll = binding.deleteSuccessScroll
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                binding.deleteSuccessFireworks.playbackFinished.first { it }
                val rtl = hand.layoutDirection == View.LAYOUT_DIRECTION_RTL
                hand.scaleX = if (rtl) -1f else 1f
                val animator = createTapHandAnimator(hand, rtl)
                val visibleBounds = Rect()
                val motionEnabled = Settings.Global.getFloat(
                    contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
                ) > 0f

                fun updateHand() {
                    val show = !isFinishing && !presentingAd && !adGate.finished && !adGate.backRequested &&
                        button.isShown && button.getLocalVisibleRect(visibleBounds) &&
                        visibleBounds.height() == button.height
                    hand.visibility = if (show) View.VISIBLE else View.INVISIBLE
                    if (show && motionEnabled) {
                        if (!animator.isStarted) animator.start()
                    } else {
                        animator.cancel()
                        hand.translationX = 0f
                        hand.translationY = 0f
                    }
                }

                scroll.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, _, _, _ -> updateHand() })
                try {
                    button.doOnLayout { if (isActive) updateHand() }
                    awaitCancellation()
                } finally {
                    scroll.setOnScrollChangeListener(null as NestedScrollView.OnScrollChangeListener?)
                    animator.cancel()
                    hand.translationX = 0f
                    hand.translationY = 0f
                    hand.visibility = View.INVISIBLE
                }
            }
        }
    }

    private fun handleBack() {
        executeAdAction(adGate.onBack())
    }

    private fun executeAdAction(action: DeleteSuccessAdGate.Action) {
        when (action) {
            DeleteSuccessAdGate.Action.NONE -> Unit
            DeleteSuccessAdGate.Action.RETURN_HOME -> returnToHome()
            DeleteSuccessAdGate.Action.SHOW_ENTRY, DeleteSuccessAdGate.Action.SHOW_BACK -> {
                adJob = lifecycleScope.launch {
                    val trigger = if (action == DeleteSuccessAdGate.Action.SHOW_ENTRY) "entry" else "back"
                    attemptCompletionAd(trigger)
                    executeAdAction(adGate.onAttemptFinished())
                }
            }
        }
    }

    private suspend fun attemptCompletionAd(trigger: String) {
        try {
            LogUtils.d("ad_attempt trigger=$trigger placement=${AppAdManager.DELETE_SUCCESS}", TAG)
            val loaded = AdSdkManager.preload(applicationContext, AppAdManager.DELETE_SUCCESS)
            if (!loaded) {
                LogUtils.d("ad_finished trigger=$trigger loaded=false shown=false", TAG)
                return
            }
            lifecycle.withResumed { }
            if (isFinishing || isDestroyed || adGate.finished) return
            val previousSkip = HotStartManager.skipNextHotStart
            HotStartManager.markSkipNextHotStart()
            presentingAd = true
            try {
                val closed = AppAdManager.showLoaded(this, AppAdManager.DELETE_SUCCESS) {
                    adGate.onShown()
                    LogUtils.d("ad_shown trigger=$trigger", TAG)
                }
                LogUtils.d("ad_finished trigger=$trigger closed=$closed shown=${adGate.shown}", TAG)
            } finally {
                presentingAd = false
                HotStartManager.skipNextHotStart = previousSkip
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            LogUtils.w("ad_failed trigger=$trigger", TAG, error)
        }
    }

    private fun openFeature(feature: Feature) {
        if (presentingAd || adGate.backRequested || adGate.finished) return
        adGate.leaveForFeature()
        adJob?.cancel()
        startActivity(Intent(this, feature.destination))
        finish()
    }

    private fun returnToHome() {
        LogUtils.d("return_home shown=${adGate.shown} backAttempted=${adGate.backAttempted}", TAG)
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
        )
        finish()
    }

    private enum class Feature(
        val source: String,
        @param:StringRes val titleRes: Int,
        @param:StringRes val descriptionRes: Int,
        @param:DrawableRes val iconRes: Int,
        @param:DrawableRes val topIconRes: Int,
        val destination: Class<out BaseActivity<*>>,
    ) {
        CLEAN_UP(
            SOURCE_CLEAN_UP, R.string.clean_up, R.string.clean_success_message,
            R.drawable.hkep_ic_one_click_finish, R.drawable.hkep_ic_one_click_finish_top,
            CleanUpActivity::class.java,
        ),
        SCREENSHOT(
            SOURCE_SCREENSHOT, R.string.screenshot_cleaner, R.string.clean_success_screenshot_hint,
            R.drawable.hkep_ic_picture_finish, R.drawable.hkep_ic_picture_finish_top,
            ScreenshotCleanerActivity::class.java,
        ),
        BIG_FILE(
            SOURCE_BIG_FILE, R.string.big_file_cleaner, R.string.clean_success_big_file_hint,
            R.drawable.hkep_ic_large_files_finish, R.drawable.hkep_ic_large_files_finish_top,
            BigFileCleanerActivity::class.java,
        ),
        VIDEO(
            SOURCE_VIDEO, R.string.video_cleaner, R.string.string_delete_success_video_hint,
            R.drawable.icon_video_cleaner, R.drawable.icon_video_cleaner,
            VideoCleanerActivity::class.java,
        ),
        DUPLICATE(
            SOURCE_DUPLICATE, R.string.duplicate_photo_cleaner, R.string.clean_success_duplicate_hint,
            R.drawable.hkep_icon_duplicate_photo_cleaner_finish,
            R.drawable.hkep_icon_duplicate_photo_cleaner_finish_top,
            SimilarPhotoCleanerActivity::class.java,
        ),
        APP_MANAGER(
            SOURCE_APP_MANAGER, R.string.app_manager, R.string.uninstall_unused_apps,
            R.drawable.icon_app_manager, R.drawable.icon_app_manager,
            AppManagerActivity::class.java,
        );

        val recommended: Feature
            get() = when (this) {
                CLEAN_UP -> SCREENSHOT
                SCREENSHOT -> DUPLICATE
                BIG_FILE -> VIDEO
                VIDEO -> SCREENSHOT
                DUPLICATE -> BIG_FILE
                APP_MANAGER -> CLEAN_UP
            }

        companion object {
            fun fromSource(source: String?): Feature = entries.firstOrNull { it.source == source } ?: CLEAN_UP
        }
    }

    private class FeatureAdapter(
        private val features: List<Feature>,
        private val onClick: (Feature) -> Unit,
    ) : RecyclerView.Adapter<FeatureAdapter.Holder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemDeleteSuccessFeatureBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val feature = features[position]
            holder.binding.featureIcon.setImageResource(feature.iconRes)
            holder.binding.featureTitle.setText(feature.titleRes)
            holder.binding.featureDescription.setText(feature.descriptionRes)
            holder.binding.root.setTrackedClickListener(EventUtils.CLICK_DELETE_SUCCESS_FEATURE) { onClick(feature) }
        }

        override fun getItemCount(): Int = features.size

        class Holder(val binding: ItemDeleteSuccessFeatureBinding) : RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        private const val TAG = "DeleteSuccessAd"
        private const val AD_STATE = "delete_success_ad"
        private const val FIREWORKS_STATE = "delete_success_fireworks"
        private const val EXTRA_REMOVED_COUNT = "removed_count"
        private const val EXTRA_FREED_BYTES = "freed_bytes"
        private const val EXTRA_FEATURE_ICON = "feature_icon"
        private const val EXTRA_SOURCE = "source"
        const val SOURCE_CLEAN_UP = "clean_up"
        const val SOURCE_SCREENSHOT = "screenshot"
        const val SOURCE_BIG_FILE = "big_file"
        const val SOURCE_VIDEO = "video"
        const val SOURCE_DUPLICATE = "duplicate"
        const val SOURCE_APP_MANAGER = "app_manager"

        fun show(
            context: Context,
            removedCount: Int,
            freedBytes: Long,
            featureIcon: Int = R.drawable.ic_competitor_success,
            source: String = SOURCE_CLEAN_UP,
            allowEmptyResult: Boolean = false,
        ) {
            if (removedCount <= 0 && !allowEmptyResult) return
            context.startActivity(
                Intent(context, DeleteSuccessActivity::class.java).apply {
                    putExtra(EXTRA_REMOVED_COUNT, removedCount)
                    putExtra(EXTRA_FREED_BYTES, freedBytes)
                    putExtra(EXTRA_FEATURE_ICON, featureIcon)
                    putExtra(EXTRA_SOURCE, source)
                },
            )
        }
    }
}
