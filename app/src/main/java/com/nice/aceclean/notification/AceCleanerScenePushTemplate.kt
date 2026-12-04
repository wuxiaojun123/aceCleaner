package com.nice.aceclean.notification

import android.content.Context
import com.nice.aceclean.R
import com.nice.library_push2.production.api.PushContent
import com.nice.library_push2.production.api.PushEvent
import com.nice.library_push2.production.api.PushStyle
import com.nice.library_push2.production.api.PushTemplate
import com.nice.library_push2.production.config.PushScene
import com.nice.library_push2.production.config.PushTemplateSpec

/** Localized AceCleaner copy for regular library_push2 RemoteViews notifications. */
class AceCleanerScenePushTemplate : PushTemplate {
    override val type = TYPE

    override fun render(context: Context, event: PushEvent, spec: PushTemplateSpec): PushContent {
        val (title, body, button) = when (event.scene) {
            PushScene.PACKAGE -> if (event.subType == PACKAGE_REMOVED) {
                Triple(R.string.app_manager, R.string.clean_cache_now, R.string.clean_cache_now)
            } else {
                Triple(R.string.app_manager, R.string.uninstall_unused_apps, R.string.uninstall_unused_apps)
            }
            PushScene.WIFI -> Triple(
                R.string.network_traffic,
                R.string.string_network_intro,
                R.string.network_traffic_permission_title,
            )
            else -> Triple(
                R.string.notification_clean_up,
                R.string.clean_cache_now,
                R.string.clean_cache_now,
            )
        }
        return PushContent(
            title = context.getString(title),
            body = context.getString(body),
            button = context.getString(button),
            target = spec.target,
            style = PushStyle.DEFAULT,
        )
    }

    companion object {
        const val TYPE = "aceclean_scene"
        private const val PACKAGE_REMOVED = 2
    }
}
