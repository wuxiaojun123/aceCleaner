package com.nice.aceclean.ui.main

import android.animation.ValueAnimator
import android.app.Activity
import android.os.Build
import android.provider.Settings
import android.view.View
import com.nice.aceclean.R
import com.nice.aceclean.databinding.FragmentPermissionGateBinding
import com.nice.aceclean.permission.AllFilesAccessPermissionHelper
import com.nice.aceclean.permission.NotificationListenerPermissionHelper
import com.nice.aceclean.permission.MediaReadPermissionHelper
import com.nice.aceclean.permission.MediaReadType
import com.nice.aceclean.permission.UsageAccessPermissionHelper
import com.nice.aceclean.ui.base.BaseActivity

/** Opens the scan after permission is granted and uses the shared exit flow on Back. */
class FeatureScanPermissionActivity : BaseActivity<FragmentPermissionGateBinding>(
    { FragmentPermissionGateBinding.inflate(it) }, R.layout.fragment_permission_gate,
) {
    private val feature get() = ScanFeature.from(intent)
    private val storage = AllFilesAccessPermissionHelper(this, ::finishGranted, {})
    private val photos =
        MediaReadPermissionHelper(this, MediaReadType.IMAGES, ::finishGranted, ::showPhotoSettings)
    private val videos =
        MediaReadPermissionHelper(this, MediaReadType.VIDEO, ::finishGranted, ::showVideoSettings)
    private val notifications = NotificationListenerPermissionHelper(this, ::finishGranted)
    private val usage = UsageAccessPermissionHelper(this, ::finishGranted)

    override fun initViews() {
        val target = feature ?: return finish()
        enableBackInterstitial()
        binding.permissionToolbarTitle.setText(target.title)
        val isTraffic = target == ScanFeature.NETWORK_TRAFFIC
        val isUsage = target.permission == ScanPermission.USAGE
        binding.permissionImage.visibility = View.GONE
        if (target == ScanFeature.BIG_FILE) {
            binding.largeFilePermissionAnimation.visibility = View.VISIBLE
        } else {
            binding.permissionAnimation.visibility = View.VISIBLE
            val stillArtwork = when (target) {
                ScanFeature.CLEAN_UP -> R.drawable.onboarding_image_permission_storage
                ScanFeature.SCREENSHOT -> R.drawable.screenshot_permission_scan_poster
                ScanFeature.VIDEO -> R.drawable.video_permission_scan_poster
                else -> null
            }
            if (stillArtwork != null) {
                binding.permissionAnimation.setFallbackResource(stillArtwork)
            }
            if (target == ScanFeature.CLEAN_UP) {
                binding.permissionAnimation.repeatCount = 0
            }
            binding.permissionAnimation.setAnimation(
                when (target) {
                    ScanFeature.CLEAN_UP -> R.raw.cleanup_permission_scan
                    ScanFeature.NOTIFICATIONS -> R.raw.scan_notice
                    ScanFeature.DUPLICATE_PHOTO -> R.raw.similar_photo_permission
                    ScanFeature.NETWORK_TRAFFIC -> R.raw.network_traffic_permission
                    ScanFeature.SCREENSHOT -> R.raw.screenshot_permission
                    ScanFeature.VIDEO -> R.raw.video_permission
                    else -> if (isUsage) R.raw.app_manager_permission else R.raw.storage_permission
                },
            )
        }
        binding.permissionTitle.setText(
            if (isUsage) {
                if (isTraffic) R.string.network_traffic_permission_title else if (target == ScanFeature.RAM) R.string.string_ram_allow_usage_access else R.string.app_manager_permission_title
            } else if (target == ScanFeature.NOTIFICATIONS) R.string.notification_permission_title
            else R.string.storage_permission_required
        )
        binding.permissionDescription.setText(
            if (isUsage) {
                if (isTraffic) R.string.network_traffic_permission_text else if (target == ScanFeature.RAM) R.string.string_ram_usage_access_description else R.string.app_manager_permission_text
            } else if (target == ScanFeature.NOTIFICATIONS) R.string.notification_permission_text
            else R.string.storage_permission_explanation
        )
        binding.permissionBack.setOnClickListener { finishWithBackInterstitial() }
        binding.permissionAllow.root.setOnClickListener {
            when (target.permission) {
                ScanPermission.STORAGE -> storage.request()
                ScanPermission.IMAGES -> photos.request()
                ScanPermission.VIDEO -> videos.request()
                ScanPermission.USAGE -> usage.request()
                ScanPermission.NOTIFICATIONS -> notifications.request()
                ScanPermission.NONE -> finishGranted()
            }
        }
    }

    private fun showPhotoSettings() {
        binding.permissionAllow.root.setText(R.string.open_app_settings)
        binding.permissionAllow.root.setOnClickListener { photos.openAppSettings() }
    }

    private fun showVideoSettings() {
        binding.permissionAllow.root.setText(R.string.open_app_settings)
        binding.permissionAllow.root.setOnClickListener { videos.openAppSettings() }
    }

    override fun onResume() {
        super.onResume()
        if (isBackExitPending) return
        val target = feature
        if (target?.hasPermission(this) == true) {
            finishGranted()
            return
        }
        binding.permissionAllow.root.setAnimationEnabled(!isFinishing)
        if (target == ScanFeature.BIG_FILE) {
            if (!isFinishing) binding.largeFilePermissionAnimation.resumeScan()
            return
        }
        val galleryDemo = target == ScanFeature.SCREENSHOT || target == ScanFeature.VIDEO
        if (galleryDemo && !isFinishing && !galleryMotionEnabled()) {
            binding.permissionAnimation.cancelAnimation()
            binding.permissionAnimation.progress = 1f
            return
        }
        val artworkFinished = binding.permissionAnimation.repeatCount == 0 &&
            binding.permissionAnimation.progress >= 1f
        if (!isFinishing && !artworkFinished) {
            binding.permissionAnimation.resumeAnimation()
        }
    }

    private fun galleryMotionEnabled(): Boolean = Settings.Global.getFloat(
        contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
    ) > 0f && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())

    override fun onPause() {
        binding.largeFilePermissionAnimation.pauseScan()
        binding.permissionAnimation.pauseAnimation()
        binding.permissionAllow.root.setAnimationEnabled(false)
        super.onPause()
    }

    private fun finishGranted() {
        if (isFinishing || isBackExitPending || feature?.hasPermission(this) != true) return
        setResult(Activity.RESULT_OK)
        finish()
    }

    override fun onDestroy() {
        binding.permissionAnimation.cancelAnimation()
        storage.close()
        photos.close()
        videos.close()
        notifications.close()
        usage.close()
        super.onDestroy()
    }
}
