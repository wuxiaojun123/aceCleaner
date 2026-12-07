package com.nice.library_push2

import android.animation.ValueAnimator
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import com.nice.library_push2.production.api.PushEvent
import com.nice.library_push2.production.config.PushScene

internal object PushNotificationCard {
    enum class Size { COLLAPSED, EXPANDED, HEADS_UP }

    fun sceneFor(event: PushEvent): PushPreviewScene = when (event.scene) {
        PushScene.PACKAGE -> if (event.subType == 2) PushPreviewScene.APP_UNINSTALLED else PushPreviewScene.APP_INSTALLED
        PushScene.APP -> PushPreviewScene.APP_UNINSTALLED
        PushScene.WIFI -> if (event.subType == 2) PushPreviewScene.WIFI_DISCONNECTED else PushPreviewScene.WIFI_CONNECTED
        PushScene.BATTERY -> when (event.subType) {
            1 -> PushPreviewScene.CHARGE_START
            2 -> PushPreviewScene.CHARGE_DISCONNECTED
            else -> PushPreviewScene.BATTERY_LOW
        }
        PushScene.FILE -> PushPreviewScene.POLL_IMAGES
        PushScene.SCREENSHOT -> PushPreviewScene.SCREENSHOT
        else -> PushPreviewScene.POLL_TRASH
    }

    @DrawableRes
    fun smallIcon(context: Context): Int = context.applicationInfo.icon.takeIf { it != 0 }
        ?: R.drawable.ic_push2_preview

    @DrawableRes
    fun artwork(scene: PushPreviewScene): Int = when (scene) {
        PushPreviewScene.APP_INSTALLED -> R.drawable.push2_ref_pcf_413
        PushPreviewScene.APP_UNINSTALLED -> R.drawable.push2_ref_pcf_402
        PushPreviewScene.CHARGE_FULL -> R.drawable.push2_ref_pcf_397
        PushPreviewScene.BATTERY_LOW -> R.drawable.push2_ref_pcf_395
        PushPreviewScene.WIFI_DISCONNECTED -> R.drawable.push2_ref_pcf_403
        PushPreviewScene.POLL_IMAGES, PushPreviewScene.FIRST_PHOTOS -> R.drawable.push2_ref_pcf_405
        PushPreviewScene.POLL_PHOTO_RECOVERY -> R.drawable.push2_ref_pcf_129
        PushPreviewScene.POLL_VIDEO_RECOVERY -> R.drawable.push2_ref_pcf_130
        PushPreviewScene.POLL_AUDIO_RECOVERY -> R.drawable.push2_ref_pcf_47
        PushPreviewScene.POLL_DOCUMENT_RECOVERY -> R.drawable.push2_ref_pcf_48
        PushPreviewScene.VERSION -> R.drawable.push2_ref_pcf_344
        else -> when (scene.destination) {
            PreviewDestination.CLEAN_UP -> R.drawable.push2_ref_pcf_400
            PreviewDestination.BATTERY -> R.drawable.push2_ref_pcf_396
            PreviewDestination.SCREENSHOT -> R.drawable.push2_ref_pcf_410
            PreviewDestination.NETWORK -> R.drawable.push2_ref_pcf_411
            PreviewDestination.RAM -> R.drawable.push2_ref_pcf_408
            PreviewDestination.PHOTOS -> R.drawable.push2_ref_pcf_405
            PreviewDestination.LARGE_FILES -> R.drawable.push2_ref_pcf_418
            PreviewDestination.VIDEO -> R.drawable.push2_ref_pcf_426
            PreviewDestination.APPS -> R.drawable.push2_ref_pcf_402
            PreviewDestination.NOTIFICATIONS, PreviewDestination.PREVIEW -> R.drawable.push2_ref_pcf_423
        }
    }

    fun render(
        context: Context,
        scene: PushPreviewScene,
        size: Size,
        title: String,
        body: String,
        action: String,
        @DrawableRes artwork: Int,
        contentIntent: PendingIntent? = null,
        buttonIntent: PendingIntent? = null,
        closeIntent: PendingIntent? = null,
        image: Bitmap? = null,
    ): RemoteViews {
        val layout = when (size) {
            Size.COLLAPSED -> R.layout.push2_preview_collapsed
            Size.EXPANDED -> R.layout.push2_preview_expanded
            Size.HEADS_UP -> if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
                R.layout.push2_preview_heads_up_samsung
            } else R.layout.push2_preview_heads_up
        }
        val expanded = size != Size.COLLAPSED
        return RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.push2_title, title)
            setViewVisibility(R.id.push2_title, if (title.isBlank()) View.GONE else View.VISIBLE)
            setTextViewText(R.id.push2_body, body)
            setViewVisibility(R.id.push2_body, if (body.isBlank()) View.GONE else View.VISIBLE)
            setImageViewResource(R.id.push2_artwork, artwork)
            if (size == Size.EXPANDED) {
                setViewVisibility(R.id.push2_card_image, if (image == null) View.GONE else View.VISIBLE)
                if (image != null) setImageViewBitmap(R.id.push2_card_image, image)
            }
            setTextViewText(R.id.push2_action, action)
            val buttonBackground = when (scene) {
                PushPreviewScene.CHARGE_START, PushPreviewScene.CHARGE_FULL, PushPreviewScene.CHARGE_DISCONNECTED,
                PushPreviewScene.BATTERY_LOW, PushPreviewScene.POLL_BATTERY -> R.drawable.push2_ref_pcf_141
                PushPreviewScene.POLL_TRASH, PushPreviewScene.POLL_RAM, PushPreviewScene.POLL_IMAGES,
                PushPreviewScene.SCREENSHOT, PushPreviewScene.POLL_PHOTO_RECOVERY, PushPreviewScene.POLL_VIDEO_RECOVERY,
                PushPreviewScene.POLL_AUDIO_RECOVERY, PushPreviewScene.POLL_DOCUMENT_RECOVERY,
                PushPreviewScene.FIRST_TRASH_JUNK, PushPreviewScene.FIRST_TRASH_EMPTY,
                PushPreviewScene.FIRST_TRASH_ROUTINE, PushPreviewScene.FIRST_RAM,
                PushPreviewScene.FIRST_SCREENSHOT, PushPreviewScene.FIRST_PHOTOS ->
                    if (expanded) R.drawable.push2_ref_pcf_142 else R.drawable.push2_ref_pcf_143
                else -> R.drawable.push2_ref_pcf_144
            }
            val button = if (expanded) R.id.push2_action else R.id.push2_button_bg
            val buttonContainer = if (expanded) R.id.push2_button_frame else R.id.push2_button_bg
            setInt(button, "setBackgroundResource", buttonBackground)
            setViewVisibility(buttonContainer, if (action.isBlank()) View.GONE else View.VISIBLE)
            removeAllViews(R.id.push2_shimmer_slot)
            if (action.isNotBlank() && animationsEnabled(context)) {
                addView(R.id.push2_shimmer_slot, RemoteViews(context.packageName, R.layout.push2_reference_shimmer))
            }
            if (!expanded && Build.VERSION.SDK_INT <= 29) {
                val inset = (12 * context.resources.displayMetrics.density + 0.5f).toInt()
                setViewPadding(R.id.push2_shimmer_slot, inset, 0, inset, 0)
            }
            setViewVisibility(R.id.push2_card_close, if (closeIntent == null) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.push2_card_root, contentIntent)
            setOnClickPendingIntent(button, buttonIntent)
            setOnClickPendingIntent(R.id.push2_card_close, closeIntent)
        }
    }

    private fun animationsEnabled(context: Context): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f &&
            (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())
}
