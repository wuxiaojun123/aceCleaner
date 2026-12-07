package com.nice.aceclean.ui.main

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import com.nice.aceclean.R
import com.nice.aceclean.databinding.DialogHomeNotificationPromptBinding

class HomeNotificationPromptDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val binding = DialogHomeNotificationPromptBinding.inflate(layoutInflater)
        binding.promptMessage.text = getString(
            R.string.string_home_notification_prompt_message,
            getString(R.string.app_name).trim(),
        )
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
    }

    companion object {
        internal const val RESULT_KEY = "home_notification_prompt_enable"
        private const val TAG = "home_notification_prompt"

        internal fun show(manager: FragmentManager): Boolean {
            if (manager.isStateSaved || manager.findFragmentByTag(TAG) != null) return false
            HomeNotificationPromptDialog().show(manager, TAG)
            return true
        }
    }
}
