package com.nice.aceclean.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One-shot, decorative fireworks drawn over the success illustration. */
internal class SuccessFireworksView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val sparkShape = Path().apply {
        moveTo(0f, -1.5f)
        lineTo(0.52f, 0f)
        lineTo(0f, 1.5f)
        lineTo(-0.52f, 0f)
        close()
    }
    private val ribbonShape = Path().apply {
        moveTo(-1f, -0.65f)
        cubicTo(-0.25f, 0.15f, 0.45f, -0.88f, 1.1f, -0.35f)
        lineTo(0.9f, 0.44f)
        cubicTo(0.22f, 0.02f, -0.42f, 0.98f, -1.16f, 0.17f)
        close()
    }
    private val palette = intArrayOf(0xFF087DFF.toInt(), 0xFF54A8FF.toInt(), 0xFFFFC500.toInt(), 0xFFEC25A1.toInt())
    private val bursts = listOf(
        Burst(80L, 540L, 0.23f, 0.16f, 0.31f, 0.39f, palette[0], makeSparks(12, 24)),
        Burst(250L, 480L, 0.77f, 0.84f, 0.32f, 0.37f, palette[2], makeSparks(30, 22)),
        Burst(480L, 450L, 0.51f, 0.55f, 0.19f, 0.27f, palette[3], makeSparks(53, 18)),
    )
    private val animator = ValueAnimator.ofInt(0, DURATION_MS.toInt()).apply {
        duration = DURATION_MS
        interpolator = LinearInterpolator()
        addUpdateListener {
            playTime = (it.animatedValue as Int).toLong()
            invalidate()
        }
    }

    private val finished = MutableStateFlow(false)
    val playbackFinished = finished.asStateFlow()

    var playTime: Long = 0L
        private set(value) {
            field = value
            if (value >= DURATION_MS) finished.value = true
        }

    fun restorePlayTime(time: Long) {
        playTime = time.coerceIn(0L, DURATION_MS)
    }

    fun resumePlayback() {
        if (playTime >= DURATION_MS) return
        val enabled = if (Build.VERSION.SDK_INT >= 26) {
            ValueAnimator.areAnimatorsEnabled()
        } else {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }
        if (!enabled) {
            animator.cancel()
            playTime = DURATION_MS
            invalidate()
            return
        }
        if (animator.isPaused) {
            animator.resume()
        } else if (!animator.isStarted) {
            val restoredTime = playTime
            animator.start()
            animator.currentPlayTime = restoredTime
        }
    }

    fun pausePlayback() {
        if (animator.isStarted) animator.pause()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (playTime == 0L || playTime >= DURATION_MS) return
        val unit = height.toFloat()
        val span = width.toFloat()
        for (burst in bursts) {
            val elapsed = playTime - burst.delay
            val burstX = span * burst.targetX
            val burstY = unit * burst.targetY
            when {
                elapsed < 0L -> Unit
                elapsed < burst.riseDuration -> drawRocket(canvas, burst, elapsed, span, unit)
                elapsed < burst.riseDuration + BURST_MS -> {
                    val progress = (elapsed - burst.riseDuration).toFloat() / BURST_MS
                    drawBurst(canvas, burst, progress, burstX, burstY, unit)
                }
            }
        }
    }

    private fun drawRocket(canvas: Canvas, burst: Burst, elapsed: Long, span: Float, unit: Float) {
        val time = elapsed.toFloat() / burst.riseDuration
        val ascent = rocketProgress(time)
        val startY = unit * 0.98f
        val travelY = unit * burst.targetY - startY
        val startX = span * burst.launchX
        val travelX = span * (burst.targetX - burst.launchX)
        paint.color = burst.color
        paint.strokeWidth = unit * 0.018f
        for (index in 0 until 7) {
            val head = rocketProgress((time - index * 0.047f).coerceAtLeast(0f))
            val tail = rocketProgress((time - (index + 1) * 0.047f).coerceAtLeast(0f))
            paint.alpha = 220 - index * 29
            canvas.drawLine(startX + travelX * tail, startY + travelY * tail,
                startX + travelX * head, startY + travelY * head, paint)
        }
        val headX = startX + travelX * ascent
        val headY = startY + travelY * ascent
        paint.alpha = 75
        canvas.drawCircle(headX, headY, unit * 0.049f, paint)
        paint.alpha = 255
        canvas.drawCircle(headX, headY, unit * 0.026f, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(headX, headY, unit * 0.012f, paint)
    }

    private fun drawBurst(canvas: Canvas, burst: Burst, time: Float, x: Float, y: Float, unit: Float) {
        val remaining = 1f - time
        val spread = 1f - remaining * remaining * remaining
        val gravity = time * time * unit * 0.49f
        val opacity = ((1f - time) / 0.52f).coerceIn(0f, 1f)
        val radius = unit * burst.radius
        if (time < 0.22f) {
            val flash = time / 0.22f
            paint.color = burst.color
            paint.alpha = ((1f - flash) * 155f).toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = unit * 0.012f
            canvas.drawCircle(x, y, radius * (0.14f + flash * 0.68f), paint)
            paint.style = Paint.Style.FILL
            paint.alpha = ((1f - flash) * 115f).toInt()
            canvas.drawCircle(x, y, unit * (0.025f + flash * 0.065f), paint)
        }
        for (spark in burst.sparks) {
            val distance = spread * radius * spark.distance
            val px = x + spark.directionX * distance
            val py = y + spark.directionY * distance + gravity * spark.weight
            val size = unit * spark.size * (1f - 0.30f * time)
            paint.color = spark.color
            paint.alpha = (255f * opacity).toInt()
            if (spark.shape == SparkShape.DOT) {
                canvas.drawCircle(px, py, size * 0.55f, paint)
            } else {
                canvas.save()
                canvas.translate(px, py)
                canvas.rotate(spark.rotation + time * spark.spin)
                canvas.scale(size, size)
                canvas.drawPath(if (spark.shape == SparkShape.RIBBON) ribbonShape else sparkShape, paint)
                canvas.restore()
            }
        }
    }

    private fun makeSparks(seed: Int, count: Int): List<Spark> {
        val random = Random(seed)
        return List(count) { index ->
            val angle = (index + random.nextFloat() * 0.70f) * 2.0 * PI / count
            val shape = SparkShape.entries[index % SparkShape.entries.size]
            Spark(
                directionX = cos(angle).toFloat(),
                directionY = sin(angle).toFloat() * 0.79f,
                distance = 0.49f + random.nextFloat() * 0.51f,
                weight = 0.75f + random.nextFloat() * 0.37f,
                size = 0.013f + random.nextFloat() * 0.020f,
                rotation = Math.toDegrees(angle).toFloat() + 90f,
                spin = (random.nextFloat() - 0.5f) * 480f,
                color = palette[index % palette.size],
                shape = shape,
            )
        }
    }

    private fun rocketProgress(time: Float): Float = time * (0.55f + 0.45f * time)

    private data class Burst(
        val delay: Long,
        val riseDuration: Long,
        val launchX: Float,
        val targetX: Float,
        val targetY: Float,
        val radius: Float,
        val color: Int,
        val sparks: List<Spark>,
    )

    private data class Spark(
        val directionX: Float,
        val directionY: Float,
        val distance: Float,
        val weight: Float,
        val size: Float,
        val rotation: Float,
        val spin: Float,
        val color: Int,
        val shape: SparkShape,
    )

    private enum class SparkShape { DOT, RIBBON, DIAMOND }

    private companion object {
        const val BURST_MS = 1_330L
        const val DURATION_MS = 2_260L
    }
}
