package com.nice.aceclean.ui.main

import android.webkit.WebViewClient
import com.nice.aceclean.R
import com.nice.aceclean.databinding.ActivityPrivacyPolicyBinding
import com.nice.aceclean.ui.base.BaseActivity

class PrivacyPolicyActivity : BaseActivity<ActivityPrivacyPolicyBinding>(
    ActivityPrivacyPolicyBinding::inflate,
    R.layout.activity_privacy_policy,
) {
    override fun initViews() {
        binding.featureHeader.featureTitle.setText(R.string.privacy_policy)
        binding.featureHeader.featureBack.setOnClickListener { finish() }
        binding.policyWebView.webViewClient = WebViewClient()
        binding.policyWebView.loadUrl(PRIVACY_POLICY_URL)
    }

    override fun onDestroy() {
        binding.root.removeView(binding.policyWebView)
        binding.policyWebView.destroy()
        super.onDestroy()
    }

    private companion object {
        const val PRIVACY_POLICY_URL = "https://smartcleaner-7yi.pages.dev/privacy"
    }
}
