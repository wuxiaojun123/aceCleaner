package com.nice.aceclean.ui.main

import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.nice.aceclean.R
import com.nice.aceclean.databinding.DialogHomeNotificationPromptBinding
import com.nice.aceclean.databinding.ItemHomeNotificationGuideCardBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class HomeNotificationPromptDialog : DialogFragment() {
    private var content: DialogHomeNotificationPromptBinding? = null
    private var previewJob: Job? = null
    private var featuredIndex = 0
    private val cardInterpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val binding = DialogHomeNotificationPromptBinding.inflate(layoutInflater)
        content = binding
        binding.promptMessage.text = getString(
            R.string.string_home_notification_prompt_message,
            getString(R.string.app_name).trim(),
        )
        previewCards(binding).zip(examples).forEach { (card, example) -> bindExample(card, example) }
        binding.previewCards.visibility = View.INVISIBLE
        binding.closePrompt.setOnClickListener { dismiss() }
        binding.enableNotifications.setOnClickListener {
            binding.enableNotifications.isEnabled = false
            dismiss()
            parentFragmentManager.setFragmentResult(RESULT_KEY, Bundle())
        }
        return Dialog(requireContext()).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(binding.root)
            setCanceledOnTouchOutside(true)
            window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setGravity(Gravity.BOTTOM)
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setDimAmount(0.6f)
                setWindowAnimations(R.style.OnboardingSheetAnimation)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val binding = content ?: return
        binding.previewCards.doOnLayout {
            if (content !== binding || dialog?.isShowing != true) return@doOnLayout
            positionCards(binding, animate = false)
            binding.previewCards.visibility = View.VISIBLE
            if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) return@doOnLayout
            previewJob = lifecycleScope.launch {
                while (isActive) {
                    delay(CARD_INTERVAL_MS)
                    featuredIndex = (featuredIndex + 1) % examples.size
                    positionCards(binding, animate = true)
                }
            }
        }
    }

    override fun onStop() {
        previewJob?.cancel()
        previewJob = null
        content?.let { binding ->
            previewCards(binding).forEach { it.root.animate().cancel() }
        }
        super.onStop()
    }

    override fun onDestroyView() {
        content = null
        super.onDestroyView()
    }

    private fun previewCards(binding: DialogHomeNotificationPromptBinding) =
        listOf(binding.previewFront, binding.previewBack, binding.previewMiddle)

    private fun positionCards(binding: DialogHomeNotificationPromptBinding, animate: Boolean) {
        val density = resources.displayMetrics.density
        val cardWidth = (binding.previewCards.width - 24f * density).coerceAtLeast(1f)
        val sideWidthRatio = ((cardWidth - 40f * density) / cardWidth).coerceAtLeast(0.5f)
        previewCards(binding).forEachIndexed { index, card ->
            val slot = (index - featuredIndex + examples.size) % examples.size
            val featured = slot == 0
            val top = when (slot) {
                0 -> 95f
                1 -> 129f
                else -> 71f
            } * density
            val scaleX = if (featured) 1f else sideWidthRatio * 0.96f
            val scaleY = if (featured) 1f else (56f / 66f) * 0.96f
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
        val body = getString(example.body)
        binding.exampleBody.text = SpannableString(body).apply {
            EXAMPLE_VALUE.find(body)?.range?.let { range ->
                val color = ContextCompat.getColor(requireContext(), R.color.color_FFFF4545)
                setSpan(ForegroundColorSpan(color), range.first, range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(StyleSpan(android.graphics.Typeface.BOLD), range.first, range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private data class Example(val icon: Int, val title: Int, val body: Int)

    companion object {
        internal const val RESULT_KEY = "home_notification_prompt_enable"
        private const val TAG = "home_notification_prompt"
        private const val CARD_INTERVAL_MS = 2_200L
        private const val CARD_TRANSITION_MS = 520L
        private val EXAMPLE_VALUE = Regex("""\p{Nd}+(?:[.,]\p{Nd}+)?\s*(?:[%٪]|\p{L}+)""")
        private val examples = listOf(
            Example(R.drawable.home_notification_guide_photos, 0,
                R.string.string_home_notification_example_photos),
            Example(R.drawable.home_notification_guide_ram, R.string.string_home_used_memory,
                R.string.string_home_notification_example_ram),
            Example(R.drawable.home_notification_guide_junk, R.string.string_onboarding_first_junk_title,
                R.string.string_home_notification_example_junk),
        )

        internal fun show(manager: FragmentManager): Boolean {
            if (manager.isStateSaved || manager.findFragmentByTag(TAG) != null) return false
            HomeNotificationPromptDialog().show(manager, TAG)
            return true
        }
    }
}
