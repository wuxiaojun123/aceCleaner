package com.nice.library_push2

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import kotlin.math.roundToInt

/** Explicit, local previews. This module has no background triggers or production quota state. */
object PushPreview {
    enum class Result { POSTED, BLOCKED, FAILED }

    @SuppressLint("MissingPermission") // Rechecked immediately before notify; a concurrent revocation is caught below.
    fun post(
        context: Context,
        scene: PushPreviewScene,
        requestedStyle: PreviewStyle,
        artwork: Int,
        intentFor: (PreviewDestination) -> Intent,
    ): Result {
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return Result.BLOCKED
        val category = when (scene.category) {
            PreviewCategory.FIRST -> PreviewCategory.POLLING
            else -> scene.category
        }
        val channel = channelFor(category)
        val style = if (requestedStyle == PreviewStyle.RECOMMENDED) scene.suggestedStyle else requestedStyle

        return try {
            if (Build.VERSION.SDK_INT >= 26) {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(
                    NotificationChannel(channel.id, context.getString(channel.label), channel.importance),
                )
                if (manager.getNotificationChannel(channel.id)?.importance == NotificationManager.IMPORTANCE_NONE) {
                    return Result.BLOCKED
                }
            }

            val title = context.getString(R.string.string_push2_preview_title, context.getString(scene.title))
            val body = context.getString(R.string.string_push2_preview_body, context.getString(scene.body))
            val content = click(context, scene, 0, intentFor(scene.destination))
            val builder = NotificationCompat.Builder(context, channel.id)
                .setSmallIcon(R.drawable.ic_push2_preview)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(content)
                .setAutoCancel(scene != PushPreviewScene.PERSISTENT)
                .setOngoing(scene == PushPreviewScene.PERSISTENT)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPriority(if (channel.importance >= NotificationManager.IMPORTANCE_HIGH) {
                    NotificationCompat.PRIORITY_HIGH
                } else NotificationCompat.PRIORITY_DEFAULT)

            if (scene == PushPreviewScene.PERSISTENT && style != PreviewStyle.CUSTOM) {
                addShortcut(builder, context, scene, 1, R.string.string_push2_clean, PreviewDestination.CLEAN_UP, intentFor)
                addShortcut(builder, context, scene, 2, R.string.string_push2_shortcut_apps, PreviewDestination.APPS, intentFor)
                addShortcut(builder, context, scene, 3, R.string.string_push2_shortcut_photos, PreviewDestination.SCREENSHOT, intentFor)
            } else if (scene != PushPreviewScene.PERSISTENT && style != PreviewStyle.CUSTOM) {
                addShortcut(builder, context, scene, 1, scene.action.text, scene.destination, intentFor)
            }

            when (style) {
                PreviewStyle.MESSAGING -> {
                    val sender = Person.Builder()
                        .setName(context.getString(R.string.string_push2_sender))
                        .setKey("preview_sender")
                        .setIcon(IconCompat.createWithResource(context, artwork))
                        .build()
                    val recipient = Person.Builder().setName(context.getString(R.string.string_push2_recipient)).setKey("preview_recipient").build()
                    builder.setStyle(
                        NotificationCompat.MessagingStyle(recipient)
                            .setConversationTitle(title)
                            .setGroupConversation(true)
                            .addMessage(body, System.currentTimeMillis(), sender),
                    )
                }
                PreviewStyle.CUSTOM -> {
                    val collapsed = customView(context, scene, title, body, artwork, expanded = false, intentFor)
                    val expanded = customView(context, scene, title, body, artwork, expanded = true, intentFor)
                    val headsUp = if (scene == PushPreviewScene.PERSISTENT) expanded else customView(
                        context, scene, title, body, artwork, expanded = true, intentFor, headsUp = true,
                    )
                    builder.setCustomContentView(collapsed)
                        .setCustomBigContentView(expanded)
                        .setCustomHeadsUpContentView(headsUp)
                        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                }
                PreviewStyle.SYSTEM -> {
                    val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48f, context.resources.displayMetrics)
                        .toInt().coerceAtLeast(1)
                    ContextCompat.getDrawable(context, artwork)?.let { icon ->
                        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                        icon.setBounds(0, 0, size, size)
                        icon.draw(Canvas(bitmap))
                        builder.setLargeIcon(bitmap)
                    }
                    builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
                }
                PreviewStyle.RECOMMENDED -> error("Preview style must be resolved")
            }

            notifications.cancel(TAG, scene.referenceId)
            notifications.notify(TAG, scene.referenceId, builder.build())
            Result.POSTED
        } catch (_: SecurityException) {
            Result.BLOCKED
        } catch (_: IllegalArgumentException) {
            Result.FAILED
        }
    }

    fun clear(context: Context) {
        val notifications = NotificationManagerCompat.from(context)
        PushPreviewScene.entries.forEach { notifications.cancel(TAG, it.referenceId) }
    }

    fun isActive(context: Context, scene: PushPreviewScene): Boolean =
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .any { it.tag == TAG && it.id == scene.referenceId }

    fun renderCustomPreview(context: Context, scene: PushPreviewScene, artwork: Int, expanded: Boolean): View {
        val title = context.getString(R.string.string_push2_preview_title, context.getString(scene.title))
        val body = context.getString(R.string.string_push2_preview_body, context.getString(scene.body))
        // An AppCompat activity installs a factory that substitutes ImageView subclasses.
        // RemoteViews requires the framework classes and their remotable methods.
        return customView(context, scene, title, body, artwork, expanded, null)
            .apply(context.applicationContext, null)
    }

    private fun customView(
        context: Context,
        scene: PushPreviewScene,
        title: String,
        body: String,
        artwork: Int,
        expanded: Boolean,
        intentFor: ((PreviewDestination) -> Intent)?,
        headsUp: Boolean = false,
    ): RemoteViews {
        if (scene == PushPreviewScene.PERSISTENT) {
            val layout = if (expanded) R.layout.push2_preview_shortcuts_expanded else R.layout.push2_preview_shortcuts
            return RemoteViews(context.packageName, layout).apply {
                setCountBadge(R.id.push2_ref_badge_app_count, SAMPLE_NEW_APPS)
                setCountBadge(R.id.push2_ref_tv_screenshot_sub, SAMPLE_NEW_SCREENSHOTS)
                setViewVisibility(R.id.push2_ref_badge_trash_warn, View.VISIBLE)
                setImageViewBitmap(R.id.push2_shortcut_ram_icon, drawRamRing(context, SAMPLE_RAM_PERCENT))
                if (intentFor != null) {
                    setOnClickPendingIntent(R.id.push2_clean, click(context, scene, 1, intentFor(PreviewDestination.CLEAN_UP)))
                    setOnClickPendingIntent(R.id.push2_apps, click(context, scene, 2, intentFor(PreviewDestination.APPS)))
                    setOnClickPendingIntent(R.id.push2_photos, click(context, scene, 3, intentFor(PreviewDestination.SCREENSHOT)))
                    setOnClickPendingIntent(R.id.push2_ram, click(context, scene, 4, intentFor(PreviewDestination.RAM)))
                    if (expanded) {
                        setOnClickPendingIntent(R.id.push2_shortcut_action, click(context, scene, 5, intentFor(PreviewDestination.CLEAN_UP)))
                    }
                }
            }
        }
        val layout = when {
            headsUp && Build.MANUFACTURER.equals("samsung", ignoreCase = true) -> R.layout.push2_preview_heads_up_samsung
            headsUp -> R.layout.push2_preview_heads_up
            expanded -> R.layout.push2_preview_expanded
            else -> R.layout.push2_preview_collapsed
        }
        return RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.push2_title, title)
            setTextViewText(R.id.push2_body, body)
            setImageViewResource(R.id.push2_artwork, artwork)
            setTextViewText(R.id.push2_action, context.getString(scene.action.text))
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
            setInt(button, "setBackgroundResource", buttonBackground)
            if (!expanded && Build.VERSION.SDK_INT <= 29) {
                val inset = (12 * context.resources.displayMetrics.density + 0.5f).toInt()
                setViewPadding(R.id.push2_shimmer_slot, inset, 0, inset, 0)
            }
            if (intentFor != null) {
                setOnClickPendingIntent(button, click(context, scene, 1, intentFor(scene.destination)))
            }
        }
    }

    private fun RemoteViews.setCountBadge(viewId: Int, count: Int) {
        setTextViewText(viewId, count.toString())
        setViewVisibility(viewId, if (count > 0) View.VISIBLE else View.GONE)
    }

    private fun drawRamRing(context: Context, ramPercent: Int): Bitmap {
        val percent = ramPercent.coerceIn(0, 100)
        val size = (30f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        val center = size / 2f
        val strokeWidth = size * 0.11f
        val inset = strokeWidth / 2f
        val bounds = RectF(inset, inset, size - inset, size - inset)
        val progressColor = when {
            percent < 50 -> 0xFF346DFF.toInt()
            percent < 80 -> 0xFFFF7700.toInt()
            else -> 0xFFFF5F5F.toInt()
        }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            this.strokeWidth = strokeWidth
            color = 0x1A111112
        }
        canvas.drawOval(bounds, ringPaint)
        ringPaint.color = progressColor
        canvas.drawArc(bounds, -90f, percent * 3.6f, false, ringPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = progressColor
            textAlign = Paint.Align.CENTER
            textSize = size * 0.3f
            typeface = Typeface.DEFAULT_BOLD
        }
        val baseline = center - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(context.getString(R.string.string_push2_ram_percent, percent), center, baseline, textPaint)
        return bitmap
    }

    private fun addShortcut(
        builder: NotificationCompat.Builder,
        context: Context,
        scene: PushPreviewScene,
        slot: Int,
        label: Int,
        destination: PreviewDestination,
        intentFor: (PreviewDestination) -> Intent,
    ) {
        builder.addAction(R.drawable.ic_push2_preview, context.getString(label),
            click(context, scene, slot, intentFor(destination)))
    }

    private fun click(context: Context, scene: PushPreviewScene, slot: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context, REQUEST_OFFSET + scene.referenceId * 10 + slot, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private data class Channel(val id: String, val label: Int, val importance: Int)

    private fun channelFor(category: PreviewCategory) = when (category) {
        PreviewCategory.EVENT -> Channel("push2_preview_events", R.string.string_push2_event, NotificationManager.IMPORTANCE_HIGH)
        PreviewCategory.POLLING, PreviewCategory.FIRST ->
            Channel("push2_preview_polling", R.string.string_push2_polling, NotificationManager.IMPORTANCE_HIGH)
        PreviewCategory.PERSISTENT ->
            Channel("push2_preview_widget", R.string.string_push2_persistent, NotificationManager.IMPORTANCE_DEFAULT)
        PreviewCategory.VERSION -> Channel("push2_preview_version", R.string.string_push2_version, NotificationManager.IMPORTANCE_HIGH)
        PreviewCategory.SUMMARY -> Channel("push2_preview_interception", R.string.string_push2_summary, NotificationManager.IMPORTANCE_LOW)
    }

    private const val TAG = "aceclean.push2.preview"
    private const val REQUEST_OFFSET = 54_000
    private const val SAMPLE_NEW_APPS = 3
    private const val SAMPLE_NEW_SCREENSHOTS = 7
    private const val SAMPLE_RAM_PERCENT = 62
}
