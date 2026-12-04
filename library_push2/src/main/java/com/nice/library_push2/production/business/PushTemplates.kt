package com.nice.library_push2.production.business

import android.content.Context
import com.nice.library_push2.production.api.PushContent
import com.nice.library_push2.production.api.PushEvent
import com.nice.library_push2.production.api.PushTemplate
import com.nice.library_push2.production.config.PushTemplateSpec
import com.nice.library_push2.production.business.file.FilePushTemplate
import com.nice.library_push2.production.business.web.WebPushTemplate
import com.nice.library_push2.production.business.video.VideoPushTemplate
import com.nice.library_push2.production.business.social.SocialPushTemplate
import com.nice.library_push2.production.business.battery.BatteryPushTemplate

/** Business templates remain independent of triggers and backend transport. */
object PushTemplates {
    fun defaults(): List<PushTemplate> = listOf(
        BasicTemplate("default"), BasicTemplate("image"),
        BatteryPushTemplate(),
        WebPushTemplate(), VideoPushTemplate(), SocialPushTemplate(), FilePushTemplate(),
    )
}

private class BasicTemplate(override val type: String) : PushTemplate {
    override fun render(context: Context, event: PushEvent, spec: PushTemplateSpec): PushContent {
        return PushContent(
            title = event.title.ifBlank { spec.title.ifBlank { context.applicationInfo.loadLabel(context.packageManager).toString() } },
            body = event.content.ifBlank { spec.content },
            button = spec.buttonText,
            imageUrl = event.imageUrl.ifBlank { spec.imageUrls.firstOrNull().orEmpty() },
            target = event.target.ifBlank { spec.target },
        )
    }
}
