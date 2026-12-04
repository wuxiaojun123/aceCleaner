package com.nice.library_push2.production.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nice.library_push2.production.api.PushEvent
import com.nice.library_push2.production.api.PushLibrary
import com.nice.library_push2.production.config.PushScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Receives app install/removal even when the host process was not already running. */
class PackageBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val packageName = intent.data?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: return
        val subtype = when (intent.action) {
            Intent.ACTION_PACKAGE_ADDED -> if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return else 1
            Intent.ACTION_PACKAGE_REPLACED -> 1
            Intent.ACTION_PACKAGE_REMOVED -> if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return else 2
            else -> return
        }
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val configFlow = PushLibrary.configFlow() ?: return@launch
                val config = withTimeoutOrNull(CONFIG_WAIT_MILLIS) {
                    configFlow.first { pushConfig ->
                        val scene = pushConfig.scene(PushScene.PACKAGE)
                        scene.enabled && scene.templates.any { it.weight > 0 }
                    }
                } ?: return@launch
                if (config.scene(PushScene.PACKAGE).enabled) {
                    PushLibrary.triggerAndWait(
                        PushEvent(
                            scene = PushScene.PACKAGE,
                            subType = subtype,
                            metadata = mapOf("package" to packageName),
                        ),
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val CONFIG_WAIT_MILLIS = 10_000L
    }
}
