package com.nice.aceclean.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.nice.aceclean.R
import com.nice.aceclean.databinding.ItemHomeNotificationGuideCardBinding
import com.nice.aceclean.databinding.ViewNotificationPreviewCarouselBinding

internal class NotificationPreviewCarouselView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {
    private val binding = ViewNotificationPreviewCarouselBinding.inflate(LayoutInflater.from(context), this, true)
    private val cards = listOf(binding.previewFront, binding.previewBack, binding.previewMiddle)
    private val cardInterpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    private val advance = Runnable(::advanceCards)
    private var featuredIndex = 0

    init {
        cards.zip(EXAMPLES).forEach { (card, example) -> bindExample(card, example) }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) {
            stopPlayback()
            updatePlayback()
        }
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) updatePlayback() else stopPlayback()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) updatePlayback() else stopPlayback()
    }

    override fun onDetachedFromWindow() {
        stopPlayback()
        super.onDetachedFromWindow()
    }

    private fun updatePlayback() {
        removeCallbacks(advance)
        if (canRunCarousel()) postDelayed(advance, CARD_INTERVAL_MS)
    }

    private fun canRunCarousel(): Boolean =
        isAttachedToWindow && isShown && windowVisibility == VISIBLE && hasWindowFocus() &&
            binding.previewCards.height > 0 &&
            (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())

    private fun advanceCards() {
        if (!canRunCarousel()) return
        featuredIndex = (featuredIndex + 1) % cards.size
        positionCards(animate = true)
        postDelayed(advance, CARD_INTERVAL_MS)
    }

    private fun stopPlayback() {
        removeCallbacks(advance)
        cards.forEach { it.root.animate().cancel() }
        if (binding.previewCards.height > 0) positionCards(animate = false)
    }

    private fun positionCards(animate: Boolean) {
        val density = resources.displayMetrics.density
        val cardWidth = cards.first().root.width.coerceAtLeast(1)
        val sideWidthRatio = ((cardWidth - 40f * density) / cardWidth).coerceAtLeast(0.5f)
        val heightScale = (binding.previewCards.height / (195f * density)).coerceAtMost(1f)
        cards.forEachIndexed { index, card ->
            val slot = (index - featuredIndex + cards.size) % cards.size
            val featured = slot == 0
            val top = when (slot) {
                0 -> 95f
                1 -> 129f
                else -> 71f
            } * density * heightScale
            val scaleX = if (featured) 1f else sideWidthRatio * 0.96f
            val scaleY = (if (featured) 1f else (56f / 66f) * 0.96f) * heightScale
            val opacity = if (featured) 1f else 0.78f
            val depth = if (featured) 4f * density else 0f
            val view = card.root
            view.pivotX = view.width / 2f
            view.pivotY = 0f
            if (animate) {
                view.animate().translationY(top).translationZ(depth).scaleX(scaleX).scaleY(scaleY)
                    .alpha(opacity).setDuration(CARD_TRANSITION_MS).setInterpolator(cardInterpolator).start()
            } else {
                view.translationY = top
                view.translationZ = depth
                view.scaleX = scaleX
                view.scaleY = scaleY
                view.alpha = opacity
            }
        }
    }

    private fun bindExample(binding: ItemHomeNotificationGuideCardBinding, example: Example) {
        binding.exampleIcon.setImageResource(example.icon)
        binding.exampleTitle.isVisible = example.title != 0
        if (example.title != 0) binding.exampleTitle.setText(example.title)
        val body = context.getString(example.body)
        binding.exampleBody.text = SpannableString(body).apply {
            EXAMPLE_VALUE.find(body)?.range?.let { range ->
                val color = ContextCompat.getColor(context, R.color.color_FFFF4545)
                setSpan(ForegroundColorSpan(color), range.first, range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(StyleSpan(Typeface.BOLD), range.first, range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private data class Example(val icon: Int, val title: Int, val body: Int)

    companion object {
        private const val CARD_INTERVAL_MS = 2_200L
        private const val CARD_TRANSITION_MS = 520L
        private val EXAMPLE_VALUE = Regex("""\p{Nd}+(?:[.,]\p{Nd}+)?\s*(?:[%٪]|\p{L}+)""")
        private val EXAMPLES = listOf(
            Example(R.drawable.home_notification_guide_photos, 0,
                R.string.string_home_notification_example_photos),
            Example(R.drawable.home_notification_guide_ram, R.string.string_home_used_memory,
                R.string.string_home_notification_example_ram),
            Example(R.drawable.home_notification_guide_junk, R.string.string_onboarding_first_junk_title,
                R.string.string_home_notification_example_junk),
        )
    }
}
