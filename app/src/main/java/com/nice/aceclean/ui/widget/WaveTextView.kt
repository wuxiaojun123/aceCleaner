package com.nice.aceclean.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.appcompat.widget.AppCompatTextView
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.sin

/** Text view that gives each grapheme a small, phase-shifted vertical wave. */
class WaveTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private var originalText: CharSequence? = null
    private var waveProgress = 0f
    private var waveAnimator: ValueAnimator? = null

    fun setWaveEnabled(enabled: Boolean) {
        if (enabled) {
            if (originalText != null) return
            originalText = text
            setText(createWavedText(text.toString()), BufferType.SPANNABLE)
            if (isShown && hasWindowFocus() && areAnimatorsEnabled()) startWave()
        } else {
            stopWave()
            originalText?.let { setText(it, BufferType.NORMAL) }
            originalText = null
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (originalText != null) startWave()
    }

    override fun onDetachedFromWindow() {
        stopWave()
        super.onDetachedFromWindow()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && originalText != null) startWave() else stopWave()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && originalText != null) startWave() else stopWave()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && originalText != null) startWave() else stopWave()
    }

    private fun createWavedText(value: String): CharSequence {
        if (value.isEmpty()) return value
        val result = SpannableString(value)
        val iterator = BreakIterator.getCharacterInstance(Locale.getDefault())
        iterator.setText(value)
        var start = iterator.first()
        var index = 0
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            result.setSpan(WaveCharacterSpan(index++), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            start = end
            end = iterator.next()
        }
        return result
    }

    private fun startWave() {
        if (!isAttachedToWindow || !isShown || !hasWindowFocus() || !areAnimatorsEnabled()) return
        if (waveAnimator?.isRunning == true) return
        waveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = WAVE_CYCLE_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                waveProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopWave() {
        waveAnimator?.cancel()
        waveAnimator = null
        waveProgress = 0f
        invalidate()
    }

    private fun areAnimatorsEnabled(): Boolean =
        android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

    private inner class WaveCharacterSpan(private val index: Int) : ReplacementSpan() {
        override fun getSize(
            paint: Paint,
            text: CharSequence,
            start: Int,
            end: Int,
            fm: android.graphics.Paint.FontMetricsInt?,
        ): Int = paint.measureText(text, start, end).toInt()

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) {
            val phase = waveProgress * TWO_PI - index * CHARACTER_PHASE_STEP
            val offsetY = sin(phase) * WAVE_AMPLITUDE_PX
            canvas.drawText(text, start, end, x, y + offsetY.toFloat(), paint)
        }
    }

    private val WAVE_AMPLITUDE_PX: Float
        get() = WAVE_AMPLITUDE_DP * resources.displayMetrics.density

    private companion object {
        const val WAVE_CYCLE_MS = 1_200L
        const val CHARACTER_PHASE_STEP = 0.72f
        const val WAVE_AMPLITUDE_DP = 3.5f
        const val TWO_PI = 6.2831855f
    }
}
