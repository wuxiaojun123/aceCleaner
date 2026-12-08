package com.nice.aceclean.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.graphics.ColorUtils
import com.nice.aceclean.R
import com.nice.aceclean.util.DeviceStats

/** Illustrates the storage permission request using sample files before storage access is granted. */
internal class LargeFilePermissionAnimationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val shape = Path()
    private val lensClip = Path()
    private val phoneEdge = LinearGradient(
        25f, 35f, 156f, 263f, 0xFFBCCEFC.toInt(), 0xFF829DE9.toInt(), Shader.TileMode.CLAMP,
    )
    private val lensRing = LinearGradient(
        -21f, -20f, 21f, 20f, 0xFF96B2FF.toInt(), 0xFF496BD3.toInt(), Shader.TileMode.CLAMP,
    )
    private val threshold by lazy {
        context.getString(R.string.string_large_file_permission_size_threshold, sizeLabel(LARGE_FILE_MB))
    }
    private val resultSizes by lazy {
        files.map { file -> if (file.isLarge) sizeLabel(file.megabytes) else null }
    }
    private var elapsed = 0f
    private var animator: ValueAnimator? = null

    fun resumeScan() {
        if (elapsed >= DURATION_SECONDS) return
        val motionEnabled = Settings.Global.getFloat(
            context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) > 0f && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())
        if (!motionEnabled) {
            animator?.cancel()
            animator = null
            elapsed = DURATION_SECONDS
            invalidate()
            return
        }
        animator?.let {
            if (it.isPaused) it.resume()
            return
        }
        animator = ValueAnimator.ofFloat(elapsed, DURATION_SECONDS).apply {
            duration = ((DURATION_SECONDS - elapsed) * 1000f).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                elapsed = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun pauseScan() {
        animator?.takeIf { it.isStarted }?.pause()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = minOf(width / 320f, height / 300f)
        canvas.save()
        canvas.translate((width - 320f * scale) / 2f, (height - 300f * scale) / 2f)
        canvas.scale(scale, scale)
        drawBackdrop(canvas)
        drawPhone(canvas)
        drawResults(canvas)
        drawMovingLens(canvas)
        canvas.restore()
    }

    private fun drawBackdrop(canvas: Canvas) {
        paint.color = 0xFFE9E9FF.toInt()
        canvas.drawOval(17f, 48f, 299f, 261f, paint)
        paint.color = 0xFFDCE5FF.toInt()
        canvas.drawOval(34f, 249f, 283f, 277f, paint)
        sparkle(canvas, 33f, 37f, 7f, 0xFF9EB3F7.toInt())
        sparkle(canvas, 287f, 45f, 8f, 0xFFA88BF0.toInt())
        sparkle(canvas, 297f, 227f, 6f, 0xFF7BCFAE.toInt())
        paint.color = 0xFFBBCEF7.toInt()
        canvas.drawCircle(269f, 35f, 3f, paint)
        canvas.drawCircle(20f, 218f, 3f, paint)
    }

    private fun drawPhone(canvas: Canvas) {
        rounded(canvas, 35f, 39f, 169f, 269f, 25f, 0xFFCAD6F8.toInt())
        paint.shader = phoneEdge
        canvas.drawRoundRect(28f, 31f, 163f, 263f, 25f, 25f, paint)
        paint.shader = null
        rounded(canvas, 33f, 35f, 157f, 257f, 21f, 0xFFFCFCFF.toInt())
        rounded(canvas, 77f, 42f, 113f, 48f, 3f, 0xFF8199DC.toInt())
        rounded(canvas, 73f, 246f, 117f, 250f, 2f, 0xFFD9E3FC.toInt())
        rounded(canvas, 44f, 61f, 146f, 85f, 8f, 0xFFEEF2FF.toInt())
        drawFileIcon(canvas, 57f, 73f, .58f, FileKind.FOLDER)
        rounded(canvas, 70f, 68f, 105f, 72f, 2f, 0xFF91A6DB.toInt())
        rounded(canvas, 70f, 76f, 123f, 79f, 1.5f, 0xFFCDD8F6.toInt())
        drawFiles(canvas)
    }

    private fun drawFiles(canvas: Canvas) {
        for (file in files) {
            val found = file.isLarge && elapsed >= file.foundAt
            rounded(
                canvas, file.x - 22f, file.y - 19f, file.x + 22f, file.y + 19f, 9f,
                if (found) file.kind.selectedTile else file.kind.tile,
            )
            drawFileIcon(canvas, file.x, file.y - 2f, .88f, file.kind)
            if (found) {
                drawCheck(canvas, file.x + 17f, file.y - 12f, 5.5f)
                val flash = (elapsed - file.foundAt) / .34f
                if (flash < 1f) {
                    sparkle(canvas, file.x + 16f, file.y - 23f, 6f * (1f - flash), 0xFF7BCFAE.toInt())
                }
            }
        }
    }

    private fun drawResults(canvas: Canvas) {
        rounded(canvas, 189f, 60f, 282f, 86f, 13f, 0xFFE0E8FF.toInt())
        drawLabel(canvas, threshold, 235.5f, 73f, 13f, 81f, 0xFF4F64AD.toInt(), Paint.Align.CENTER)
        var row = 0
        files.forEachIndexed { index, file ->
            val size = resultSizes[index] ?: return@forEachIndexed
            val finalTop = 96f + row * 49f
            row++
            val reveal = eased((elapsed - file.foundAt) / .42f)
            if (reveal == 0f) {
                rounded(canvas, 174f, finalTop, 304f, finalTop + 40f, 12f, 0xFFF2F2FF.toInt())
                rounded(canvas, 192f, finalTop + 17f, 257f, finalTop + 22f, 2.5f, 0xFFE4E7FA.toInt())
                return@forEachIndexed
            }
            val left = 174f - 28f * (1f - reveal)
            val top = finalTop + 11f * (1f - reveal)
            rounded(canvas, left + 2f, top + 4f, left + 131f, top + 42f, 12f, 0xFFD4DDF9.toInt())
            rounded(canvas, left, top, left + 130f, top + 40f, 12f, 0xFFFCFCFF.toInt())
            rounded(canvas, left + 7f, top + 6f, left + 35f, top + 34f, 8f, file.kind.tile)
            drawFileIcon(canvas, left + 21f, top + 20f, .83f, file.kind)
            drawLabel(canvas, size, left + 42f, top + 20f, 16f, 63f, 0xFF374571.toInt(), Paint.Align.LEFT)
            drawCheck(canvas, left + 116f, top + 20f, 7f)
        }
    }

    private fun drawMovingLens(canvas: Canvas) {
        var nextIndex = 1
        while (nextIndex < stops.lastIndex && elapsed >= stops[nextIndex].time) nextIndex++
        val from = stops[nextIndex - 1]
        val to = stops[nextIndex]
        val travel = eased((elapsed - from.time) / (to.time - from.time))
        val x = from.x + (to.x - from.x) * travel
        val y = from.y + (to.y - from.y) * travel
        val scale = 1f - .27f * eased((elapsed - 3.98f) / .52f)

        lensClip.rewind()
        lensClip.addCircle(x, y, 23f * scale, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(lensClip)
        canvas.scale(1.17f, 1.17f, x, y)
        rounded(canvas, 37f, 92f, 153f, 235f, 8f, 0xFFF8FAFF.toInt())
        drawFiles(canvas)
        canvas.restore()

        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        canvas.rotate(-42f)
        rounded(canvas, -7f, 18f, 7f, 47f, 7f, 0xFF4F69C6.toInt())
        rounded(canvas, -4f, 22f, 0f, 43f, 2f, 0xFF93A9F4.toInt())
        paint.color = 0x24A8D5FF
        canvas.drawCircle(0f, 0f, 23f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.shader = lensRing
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        canvas.drawCircle(0f, 0f, 23.5f, paint)
        paint.shader = null
        paint.color = 0xEEFFFFFF.toInt()
        paint.strokeWidth = 2.5f
        canvas.drawArc(-17f, -17f, 17f, 17f, 190f, 65f, false, paint)
        paint.style = Paint.Style.FILL
        canvas.restore()
    }

    private fun drawFileIcon(canvas: Canvas, x: Float, y: Float, scale: Float, kind: FileKind) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        when (kind) {
            FileKind.FOLDER -> {
                rounded(canvas, -13f, -10f, 0f, -2f, 3f, kind.accent)
                rounded(canvas, -13f, -6f, 13f, 9f, 4f, kind.body)
                rounded(canvas, -9f, -3f, 8f, -1f, 1f, kind.detail)
            }
            FileKind.VIDEO -> {
                rounded(canvas, -12f, -11f, 12f, 11f, 5f, kind.body)
                rounded(canvas, -8f, -9f, 8f, -7f, 1f, kind.accent)
                shape.rewind()
                shape.moveTo(-3f, -5.5f)
                shape.lineTo(6f, 0f)
                shape.lineTo(-3f, 5.5f)
                shape.close()
                paint.color = kind.detail
                canvas.drawPath(shape, paint)
            }
            FileKind.PHOTO -> {
                rounded(canvas, -12f, -11f, 12f, 11f, 5f, kind.body)
                paint.color = kind.accent
                canvas.drawCircle(5f, -4.5f, 2.5f, paint)
                shape.rewind()
                shape.moveTo(-9f, 7f)
                shape.lineTo(-4f, -.5f)
                shape.lineTo(1f, 4f)
                shape.lineTo(4f, 1.5f)
                shape.lineTo(9f, 7f)
                shape.close()
                paint.color = kind.detail
                canvas.drawPath(shape, paint)
            }
            FileKind.AUDIO -> {
                rounded(canvas, -12f, -11f, 12f, 11f, 5f, kind.body)
                rounded(canvas, -1.5f, -6f, 1.5f, 5f, 1.5f, kind.detail)
                rounded(canvas, 0f, -6f, 7f, -3f, 1.5f, kind.accent)
                paint.color = kind.detail
                canvas.drawOval(-6f, 2f, 1.5f, 7f, paint)
            }
            FileKind.DOCUMENT, FileKind.ARCHIVE -> {
                val archive = kind == FileKind.ARCHIVE
                shape.rewind()
                shape.moveTo(-9f, -13f)
                shape.lineTo(3f, -13f)
                shape.lineTo(10f, -6f)
                shape.lineTo(10f, 11f)
                shape.quadTo(10f, 13f, 8f, 13f)
                shape.lineTo(-8f, 13f)
                shape.quadTo(-10f, 13f, -10f, 11f)
                shape.lineTo(-10f, -11f)
                shape.quadTo(-10f, -13f, -9f, -13f)
                shape.close()
                paint.color = kind.body
                canvas.drawPath(shape, paint)
                shape.rewind()
                shape.moveTo(3f, -13f)
                shape.lineTo(10f, -6f)
                shape.lineTo(3f, -6f)
                shape.close()
                paint.color = kind.accent
                canvas.drawPath(shape, paint)
                if (archive) {
                    rounded(canvas, -3f, -11f, 0f, 3f, 1.5f, kind.detail)
                    rounded(canvas, -4f, 1f, 1f, 6f, 1.5f, 0xFF287A66.toInt())
                } else {
                    rounded(canvas, -5f, -1f, 5f, 1f, 1f, kind.detail)
                    rounded(canvas, -5f, 4f, 3f, 6f, 1f, kind.detail)
                }
            }
        }
        canvas.restore()
    }

    private fun drawCheck(canvas: Canvas, x: Float, y: Float, radius: Float) {
        paint.color = 0xFF7BCFAE.toInt()
        canvas.drawCircle(x, y, radius, paint)
        shape.rewind()
        shape.moveTo(x - radius * .47f, y)
        shape.lineTo(x - radius * .12f, y + radius * .34f)
        shape.lineTo(x + radius * .48f, y - radius * .31f)
        paint.color = 0xFFFFFFFF.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * .26f
        canvas.drawPath(shape, paint)
        paint.style = Paint.Style.FILL
    }

    private fun sparkle(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        shape.rewind()
        shape.moveTo(x, y - radius)
        shape.lineTo(x + radius * .3f, y - radius * .3f)
        shape.lineTo(x + radius, y)
        shape.lineTo(x + radius * .3f, y + radius * .3f)
        shape.lineTo(x, y + radius)
        shape.lineTo(x - radius * .3f, y + radius * .3f)
        shape.lineTo(x - radius, y)
        shape.lineTo(x - radius * .3f, y - radius * .3f)
        shape.close()
        paint.color = color
        canvas.drawPath(shape, paint)
    }

    private fun rounded(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Int) {
        paint.color = color
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
    }

    private fun drawLabel(
        canvas: Canvas, text: String, x: Float, y: Float, size: Float, maxWidth: Float, color: Int, align: Paint.Align,
    ) {
        label.color = color
        label.textAlign = align
        label.textSize = size
        val textWidth = label.measureText(text)
        if (textWidth > maxWidth) label.textSize = size * maxWidth / textWidth
        canvas.drawText(text, x, y - (label.ascent() + label.descent()) * .5f, label)
    }

    private fun sizeLabel(megabytes: Long): String = DeviceStats.formatBytes(context, megabytes * 1_000_000L)

    private fun eased(progress: Float): Float {
        val fraction = progress.coerceIn(0f, 1f)
        return fraction * fraction * (3f - 2f * fraction)
    }

    private enum class FileKind(val tile: Int, val body: Int, val detail: Int, val accent: Int) {
        FOLDER(0xFFFFF3DB.toInt(), 0xFFFFC365.toInt(), 0xFFFFE5AA.toInt(), 0xFFDF9433.toInt()),
        VIDEO(0xFFF1E9FD.toInt(), 0xFFA88BF0.toInt(), 0xFFFFFFFF.toInt(), 0xFFDCCBFC.toInt()),
        ARCHIVE(0xFFE4F7EF.toInt(), 0xFF54B89A.toInt(), 0xFFEAFBF3.toInt(), 0xFFBBEFDC.toInt()),
        PHOTO(0xFFFFEEE6.toInt(), 0xFFF59475.toInt(), 0xFFFFECE0.toInt(), 0xFFFFD19A.toInt()),
        AUDIO(0xFFFCEAF2.toInt(), 0xFFE484B2.toInt(), 0xFFFFF3F8.toInt(), 0xFFFFD1E5.toInt()),
        DOCUMENT(0xFFE5F1FF.toInt(), 0xFF5F9EE8.toInt(), 0xFFF0F8FF.toInt(), 0xFFC5E2FF.toInt());

        val selectedTile: Int = ColorUtils.blendARGB(tile, body, .24f)
    }

    private data class File(val x: Float, val y: Float, val kind: FileKind, val megabytes: Long, val foundAt: Float = 0f) {
        val isLarge: Boolean get() = megabytes > LARGE_FILE_MB
    }

    private data class Stop(val time: Float, val x: Float, val y: Float)

    private companion object {
        const val DURATION_SECONDS = 5.2f
        const val LARGE_FILE_MB = 200L
        val files = listOf(
            File(68f, 112f, FileKind.FOLDER, 48L),
            File(123f, 112f, FileKind.VIDEO, 680L, 1.20f),
            File(68f, 160f, FileKind.ARCHIVE, 384L, 2.10f),
            File(123f, 160f, FileKind.PHOTO, 86L),
            File(68f, 208f, FileKind.AUDIO, 200L),
            File(123f, 208f, FileKind.DOCUMENT, 256L, 3.63f),
        )
        val stops = listOf(
            Stop(0f, 54f, 74f), Stop(.53f, 68f, 112f), Stop(1.20f, 123f, 112f), Stop(1.47f, 123f, 112f),
            Stop(2.10f, 68f, 160f), Stop(2.34f, 68f, 160f), Stop(2.78f, 123f, 160f),
            Stop(3.21f, 68f, 208f), Stop(3.63f, 123f, 208f), Stop(3.90f, 123f, 208f), Stop(4.50f, 137f, 241f),
        )
    }
}
