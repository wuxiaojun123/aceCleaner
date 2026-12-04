package com.nice.aceclean.ui.widget

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.appcompat.widget.AppCompatTextView

/** Draws a soft white diagonal highlight across the view while keeping its background and text. */
class DiagonalShineTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()
    private var shineProgress = 0f
    private var shineAnimator: ValueAnimator? = null
    private val nextSweep = Runnable { startSweep() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startSweep()
    }

    override fun onDetachedFromWindow() {
        stopSweep()
        super.onDetachedFromWindow()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) startSweep() else stopSweep()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) startSweep() else stopSweep()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) startSweep() else stopSweep()
    }

    override fun onDraw(canvas: Canvas) {
        drawShine(canvas)
        super.onDraw(canvas)
    }

    private fun startSweep() {
        if (!isAttachedToWindow || !isShown || !hasWindowFocus() || !areAnimatorsEnabled()) return
        if (shineAnimator?.isRunning == true) return
        removeCallbacks(nextSweep)
        shineAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SWEEP_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener {
                shineProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    shineAnimator = null
                    shineProgress = 0f
                    invalidate()
                    if (isAttachedToWindow && isShown && hasWindowFocus() && areAnimatorsEnabled()) {
                        postDelayed(nextSweep, SWEEP_GAP_MS)
                    }
                }
            })
            start()
        }
    }

    private fun stopSweep() {
        removeCallbacks(nextSweep)
        shineAnimator?.removeAllListeners()
        shineAnimator?.cancel()
        shineAnimator = null
        shineProgress = 0f
        invalidate()
    }

    private fun drawShine(canvas: Canvas) {
        if (shineProgress <= 0f || width == 0 || height == 0) return
        val bandWidth = width * SHINE_WIDTH_RATIO
        val centerX = (shineProgress * SHINE_TRAVEL_RATIO - SHINE_START_OFFSET) * width
        shinePaint.shader = LinearGradient(
            centerX - bandWidth,
            height.toFloat(),
            centerX + bandWidth,
            0f,
            intArrayOf(Color.TRANSPARENT, SHINE_EDGE, SHINE_CENTER, SHINE_EDGE, Color.TRANSPARENT),
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
            Shader.TileMode.CLAMP,
        )
        clipPath.reset()
        clipPath.addRoundRect(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            height / 2f,
            height / 2f,
            Path.Direction.CW,
        )
        val saveCount = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shinePaint)
        canvas.restoreToCount(saveCount)
        shinePaint.shader = null
    }

    private fun areAnimatorsEnabled(): Boolean =
        android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

    private companion object {
        const val SWEEP_DURATION_MS = 1_500L
        const val SWEEP_GAP_MS = 1_000L
        const val SHINE_WIDTH_RATIO = 0.28f
        const val SHINE_TRAVEL_RATIO = 1.65f
        const val SHINE_START_OFFSET = 0.32f
        const val SHINE_EDGE = 0x26FFFFFF
        const val SHINE_CENTER = 0x80FFFFFF.toInt()
    }
}
