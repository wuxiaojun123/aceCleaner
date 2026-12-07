package com.nice.library_push2.production.display

import android.app.Application
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.nice.library_push2.PushNotificationCard
import com.nice.library_push2.PushPreviewScene
import com.nice.library_push2.R
import com.nice.library_push2.production.api.*
import com.nice.library_push2.production.config.PushDisplayMode
import com.nice.library_push2.production.config.PushTemplateSpec
import com.nice.library_push2.databinding.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class PushPresenter(private val app: Application) {
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val windows = app.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var observerRegistered = false
    private var stopped = false
    private val dismiss = Runnable { dismissOverlay() }
    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) { dismissOverlay() }
    }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { dismissOverlay() }
    }

    fun canDisplay(mode: PushDisplayMode): Boolean = when (mode) {
        PushDisplayMode.NOTIFICATION -> PushPermissions.canPostNotifications(app)
        PushDisplayMode.OVERLAY_ONLY -> PushPermissions.canShowOverlay(app)
        PushDisplayMode.OVERLAY_PREFERRED -> PushPermissions.canShowOverlay(app) || PushPermissions.canPostNotifications(app)
    }

    suspend fun show(
        id: Int, content: PushContent, spec: PushTemplateSpec, mode: PushDisplayMode,
        channelName: String, click: PushClick, event: PushEvent, isStillEligible: () -> Boolean = { true },
    ): Boolean {
        val bitmap = PushImageLoader.load(content.imageUrl)
        return withContext(Dispatchers.Main) {
            if (stopped || !isStillEligible()) return@withContext false
            val cardScene = if (content.style == PushStyle.DEFAULT) PushNotificationCard.sceneFor(event) else null
            when (mode) {
                PushDisplayMode.NOTIFICATION -> systemNotification(id, content, spec, channelName, click, bitmap, cardScene)
                PushDisplayMode.OVERLAY_ONLY -> showOverlay(content, spec, click, id, bitmap, cardScene)
                PushDisplayMode.OVERLAY_PREFERRED ->
                    showOverlay(content, spec, click, id, bitmap, cardScene) ||
                        systemNotification(id, content, spec, channelName, click, bitmap, cardScene)
            }
        }
    }

    private fun systemNotification(id: Int, content: PushContent, spec: PushTemplateSpec, channelName: String, click: PushClick, bitmap: Bitmap?, cardScene: PushPreviewScene?): Boolean {
        if (!PushPermissions.canPostNotifications(app)) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val previousChannel = manager.getNotificationChannel(LEGACY_CHANNEL_ID)
            val channel = NotificationChannel(
                CHANNEL_ID,
                channelName.ifBlank { app.getString(R.string.nice_push_updates) },
                previousChannel?.importance ?: NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                val vibrationEnabled = previousChannel?.shouldVibrate() ?: true
                enableVibration(vibrationEnabled)
                if (vibrationEnabled) vibrationPattern = THREE_PULSE_VIBRATION_PATTERN
                previousChannel?.let { previous ->
                    description = previous.description
                    setSound(previous.sound, previous.audioAttributes)
                    enableLights(previous.shouldShowLights())
                    lightColor = previous.lightColor
                    setShowBadge(previous.canShowBadge())
                }
            }
            manager.createNotificationChannel(channel)
            if (manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        val contentIntent = pendingIntent(click, id, "content")
        val buttonIntent = pendingIntent(click, id, "button")
        val closeIntent = if (spec.showClose) pendingIntent(click, id, "close") else null
        val headsUpSize = if (Build.VERSION.SDK_INT >= 33) Size.NORMAL else Size.SMALL
        val collapsed: RemoteViews
        val headsUp: RemoteViews
        val big: RemoteViews
        if (cardScene != null) {
            fun card(size: PushNotificationCard.Size) = PushNotificationCard.render(
                app, cardScene, size, content.title, content.body, content.button,
                PushNotificationCard.artwork(cardScene), contentIntent, buttonIntent, closeIntent, bitmap,
            )
            collapsed = card(PushNotificationCard.Size.COLLAPSED)
            headsUp = card(PushNotificationCard.Size.HEADS_UP)
            big = card(PushNotificationCard.Size.EXPANDED)
        } else {
            collapsed = remoteViews(layout(content.style, Size.SMALL), content, contentIntent, buttonIntent, closeIntent, bitmap)
            headsUp = remoteViews(layout(content.style, headsUpSize), content, contentIntent, buttonIntent, closeIntent, bitmap)
            big = remoteViews(layout(content.style, Size.LARGE), content, contentIntent, buttonIntent, closeIntent, bitmap)
        }
        val smallIcon = if (cardScene != null) PushNotificationCard.smallIcon(app) else R.drawable.nice_push_icon
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setContentTitle(content.title).setContentText(content.body)
            .setContentIntent(contentIntent)
            .setCustomContentView(collapsed).setCustomBigContentView(big)
            .setCustomHeadsUpContentView(headsUp)
            .setAutoCancel(spec.autoCancel).setOngoing(spec.ongoing)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .apply {
                setStyle(NotificationCompat.DecoratedCustomViewStyle())
                if (Build.VERSION.SDK_INT < 26) setVibrate(THREE_PULSE_VIBRATION_PATTERN)
            }
            .build()
        return runCatching { manager.notify(id, notification); true }.getOrDefault(false)
    }

    private fun remoteViews(
        layout: Int, content: PushContent, contentIntent: PendingIntent,
        buttonIntent: PendingIntent, closeIntent: PendingIntent?, bitmap: Bitmap?,
    ): RemoteViews = RemoteViews(app.packageName, layout).apply {
        setTextViewText(R.id.nice_push_title, content.title)
        setTextViewText(R.id.nice_push_body, content.body)
        setTextViewText(R.id.nice_push_button, content.button)
        setTextViewText(R.id.nice_push_date, content.date)
        when (content.style) {
            PushStyle.CALENDAR -> {
                setTextViewText(R.id.nice_push_day, content.day)
                setTextViewText(R.id.nice_push_weekday, content.weekday)
            }
            PushStyle.WEATHER -> {
                setTextViewText(R.id.nice_push_label, content.label)
                setImageViewResource(R.id.nice_push_image, weatherIcon(content.weatherCondition))
                setInt(R.id.nice_push_root, "setBackgroundResource", weatherBackground(content.weatherCondition))
            }
            PushStyle.NEWS -> {
                setTextViewText(R.id.nice_push_label, content.label)
                if (bitmap != null) setImageViewBitmap(R.id.nice_push_image, bitmap)
                else setImageViewResource(R.id.nice_push_image, R.drawable.nice_push_news_placeholder)
            }
            PushStyle.DEFAULT -> error("Ordinary notifications use PushNotificationCard")
        }
        setViewVisibility(R.id.nice_push_close, if (closeIntent != null) View.VISIBLE else View.GONE)
        setOnClickPendingIntent(R.id.nice_push_root, contentIntent)
        setOnClickPendingIntent(R.id.nice_push_button, buttonIntent)
        setOnClickPendingIntent(R.id.nice_push_close, closeIntent)
    }

    private fun pendingIntent(click: PushClick, id: Int, action: String): PendingIntent {
        val intent = Intent(app, PushClickActivity::class.java).apply {
            putExtra(PushClickActivity.EXTRA_SCENE, click.scene)
            putExtra(PushClickActivity.EXTRA_TEMP_ID, click.tempId)
            putExtra(PushClickActivity.EXTRA_CONTENT_ID, click.contentId)
            putExtra(PushClickActivity.EXTRA_ACTION, action)
            putExtra(PushClickActivity.EXTRA_TARGET, click.target)
            putExtra(PushClickActivity.EXTRA_NOTIFICATION_ID, id)
            putExtra(PushClickActivity.EXTRA_TYPE, click.type)
            putExtra(PushClickActivity.EXTRA_AUTO_CANCEL, click.autoCancel)
        }
        return PendingIntent.getActivity(app, id * 3 + when (action) { "button" -> 1; "close" -> 2; else -> 0 },
            intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun showOverlay(
        content: PushContent, spec: PushTemplateSpec, click: PushClick, id: Int,
        bitmap: Bitmap?, cardScene: PushPreviewScene?,
    ): Boolean {
        if (!PushPermissions.canShowOverlay(app) || app.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return false
        dismissOverlay()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP }
        return runCatching {
            val view = if (cardScene == null) {
                createSpecializedOverlay(content, spec, click, id, bitmap)
            } else {
                val card = PushNotificationCard.render(
                    app, cardScene, PushNotificationCard.Size.EXPANDED, content.title, content.body,
                    content.button, PushNotificationCard.artwork(cardScene), pendingIntent(click, id, "content"),
                    pendingIntent(click, id, "button"),
                    if (spec.showOverlayClose) pendingIntent(click, id, "close") else null,
                    bitmap,
                )
                NicePushOverlayBinding.inflate(LayoutInflater.from(app)).let { binding ->
                    binding.overlayCard.addView(card.apply(app, binding.overlayCard))
                    binding.root
                }
            }
            ensureDismissObservers()
            view.alpha = 0f
            windows.addView(view, params)
            overlay = view
            view.animate().alpha(1f).setDuration(280).start()
            handler.postDelayed(dismiss, 8_000)
            true
        }.onFailure { dismissOverlay() }.getOrDefault(false)
    }

    private fun createSpecializedOverlay(
        content: PushContent, spec: PushTemplateSpec, click: PushClick, id: Int, bitmap: Bitmap?,
    ): View {
        val fields = overlayFields(content.style)
        fields.title.text = content.title
        fields.body.text = content.body
        fields.button.visibility = if (content.button.isNotBlank()) View.VISIBLE else View.GONE
        fields.button.apply {
            text = content.button
            setOnClickListener { runCatching { pendingIntent(click, id, "button").send() } }
        }
        fields.close.apply {
            visibility = if (spec.showOverlayClose) View.VISIBLE else View.GONE
            setOnClickListener { runCatching { pendingIntent(click, id, "close").send() } }
        }
        fields.root.setOnClickListener { runCatching { pendingIntent(click, id, "content").send() } }
        fields.date?.text = content.date
        fields.label?.text = content.label
        fields.day?.text = content.day
        fields.weekday?.text = content.weekday
        fields.image?.let { image ->
            when (content.style) {
                PushStyle.WEATHER -> image.setImageResource(weatherIcon(content.weatherCondition))
                PushStyle.NEWS -> if (bitmap != null) image.setImageBitmap(bitmap) else image.setImageResource(R.drawable.nice_push_news_placeholder)
                else -> Unit
            }
        }
        if (content.style == PushStyle.WEATHER) fields.root.setBackgroundResource(weatherBackground(content.weatherCondition))
        return fields.root
    }

    private fun ensureDismissObservers() {
        if (observerRegistered) return
        ContextCompat.registerReceiver(app, screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
        observerRegistered = true
    }

    private data class OverlayFields(
        val root: View, val title: TextView, val body: TextView, val button: TextView, val close: View,
        val image: ImageView? = null, val label: TextView? = null, val date: TextView? = null,
        val day: TextView? = null, val weekday: TextView? = null,
    )

    private fun overlayFields(style: PushStyle): OverlayFields {
        val inflater = LayoutInflater.from(app)
        return when (style) {
            PushStyle.CALENDAR -> NicePushCalendarOverlayBinding.inflate(inflater).let {
                OverlayFields(it.root, it.nicePushTitle, it.nicePushBody, it.nicePushButton, it.nicePushClose,
                    date = it.nicePushDate, day = it.nicePushDay, weekday = it.nicePushWeekday)
            }
            PushStyle.WEATHER -> NicePushWeatherOverlayBinding.inflate(inflater).let {
                OverlayFields(it.root, it.nicePushTitle, it.nicePushBody, it.nicePushButton, it.nicePushClose,
                    it.nicePushImage, it.nicePushLabel, it.nicePushDate)
            }
            PushStyle.NEWS -> NicePushNewsOverlayBinding.inflate(inflater).let {
                OverlayFields(it.root, it.nicePushTitle, it.nicePushBody, it.nicePushButton, it.nicePushClose,
                    it.nicePushImage, it.nicePushLabel, it.nicePushDate)
            }
            PushStyle.DEFAULT -> error("Ordinary notifications use PushNotificationCard")
        }
    }

    fun dismissOverlay() {
        if (Looper.myLooper() != Looper.getMainLooper()) { handler.post { dismissOverlay() }; return }
        handler.removeCallbacks(dismiss)
        val view = overlay ?: return
        overlay = null
        view.animate().cancel()
        runCatching { windows.removeView(view) }
    }

    fun stop() {
        handler.post {
            stopped = true
            dismissOverlay()
            if (observerRegistered) {
                ProcessLifecycleOwner.get().lifecycle.removeObserver(lifecycleObserver)
                runCatching { app.unregisterReceiver(screenReceiver) }
                observerRegistered = false
            }
        }
    }

    private enum class Size { SMALL, NORMAL, LARGE }

    private fun layout(style: PushStyle, size: Size): Int = when (style) {
        PushStyle.CALENDAR -> when (size) {
            Size.SMALL -> R.layout.nice_push_calendar_small
            Size.NORMAL -> R.layout.nice_push_calendar_normal
            Size.LARGE -> R.layout.nice_push_calendar_large
        }
        PushStyle.WEATHER -> when (size) {
            Size.SMALL -> R.layout.nice_push_weather_small
            Size.NORMAL -> R.layout.nice_push_weather_normal
            Size.LARGE -> R.layout.nice_push_weather_large
        }
        PushStyle.NEWS -> when (size) {
            Size.SMALL -> R.layout.nice_push_news_small
            Size.NORMAL -> R.layout.nice_push_news_normal
            Size.LARGE -> R.layout.nice_push_news_large
        }
        PushStyle.DEFAULT -> error("Ordinary notifications use PushNotificationCard")
    }

    private fun weatherIcon(condition: WeatherCondition): Int = when (condition) {
        WeatherCondition.RAIN, WeatherCondition.STORM -> R.drawable.nice_push_weather_rain
        WeatherCondition.HOT, WeatherCondition.CLEAR -> R.drawable.nice_push_weather_sun
        WeatherCondition.CLOUDY -> R.drawable.nice_push_weather_cloud
    }

    private fun weatherBackground(condition: WeatherCondition): Int = when (condition) {
        WeatherCondition.HOT, WeatherCondition.CLEAR -> R.drawable.nice_push_weather_hot_background
        else -> R.drawable.nice_push_weather_background
    }

    companion object {
        const val CHANNEL_ID = "nice_push_updates_v2"
        private const val LEGACY_CHANNEL_ID = "nice_push_updates"
        private val THREE_PULSE_VIBRATION_PATTERN = longArrayOf(0L, 220L, 160L, 220L, 160L, 220L)
    }
}
