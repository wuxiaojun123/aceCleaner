package com.nice.aceclean.notification

import android.app.Application
import android.content.Context
import android.widget.Toast
import com.nice.aceclean.util.LogUtils
import com.nice.library_push.api.PushLibrary
import com.nice.library_push.api.PushStyle
import com.nice.library_push.api.PushTestNotificationResult
import com.nice.library_push.backend.PushConfigSource

/** Debug-only bridge so release source and bytecode never reference library_push. */
object LegacyPushDebugBridge {
    @JvmStatic
    fun postTestNotification(context: Context, scene: String, styleName: String) {
        val application = context.applicationContext as Application
        PushLibrary.initialize(
            application = application,
            // Keep the legacy runtime's automatic push scenes disabled during manual tests.
            source = PushConfigSource { "{}" },
            enableTriggers = false,
        )
        val style = runCatching { PushStyle.valueOf(styleName) }.getOrDefault(PushStyle.DEFAULT)
        PushLibrary.postTestNotification(scene, style) { result ->
            val message = when (result) {
                PushTestNotificationResult.POSTED -> com.nice.library_push.R.string.nice_push_test_posted
                PushTestNotificationResult.BLOCKED -> com.nice.library_push.R.string.nice_push_test_blocked
                PushTestNotificationResult.FAILED -> com.nice.library_push.R.string.nice_push_test_failed
                PushTestNotificationResult.NOT_INITIALIZED -> com.nice.library_push.R.string.nice_push_test_uninitialized
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            if (result == PushTestNotificationResult.FAILED) {
                LogUtils.e("library_push test notification failed", tag = "LegacyPushTest")
            }
        }
    }
}
