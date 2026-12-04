package com.nice.aceclean.ui.widget

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.LinearInterpolator

internal fun createTapHandAnimator(hand: View, rtl: Boolean): AnimatorSet {
    val distance = 9f * hand.resources.displayMetrics.density
    val horizontalDistance = if (rtl) -distance else distance
    val moveX = ObjectAnimator.ofFloat(hand, View.TRANSLATION_X, -horizontalDistance, horizontalDistance)
    val moveY = ObjectAnimator.ofFloat(hand, View.TRANSLATION_Y, -distance, distance)
    for (animator in listOf(moveX, moveY)) {
        animator.duration = 700L
        animator.interpolator = LinearInterpolator()
        animator.repeatCount = ValueAnimator.INFINITE
        animator.repeatMode = ValueAnimator.REVERSE
    }
    return AnimatorSet().apply { playTogether(moveX, moveY) }
}
