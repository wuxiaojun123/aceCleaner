package com.nice.library_push2

import androidx.annotation.StringRes

enum class PreviewStyle(@param:StringRes val label: Int) {
    RECOMMENDED(R.string.string_push2_default_style),
    SYSTEM(R.string.string_push2_system),
    MESSAGING(R.string.string_push2_messaging),
    CUSTOM(R.string.string_push2_custom),
}

enum class PreviewDestination {
    CLEAN_UP, BATTERY, SCREENSHOT, NETWORK, RAM, PHOTOS, LARGE_FILES, VIDEO, APPS, NOTIFICATIONS, PREVIEW,
}

enum class PreviewCategory {
    EVENT, POLLING, PERSISTENT, VERSION, FIRST, SUMMARY,
}

enum class PreviewAction(@param:StringRes val text: Int) {
    VIEW(R.string.string_push2_view),
    DELETE(R.string.string_push2_delete),
    CLEAN(R.string.string_push2_clean),
    RECOVER(R.string.string_push2_recover),
    UPDATE(R.string.string_push2_update),
}

enum class PushPreviewScene(
    val referenceId: Int,
    val category: PreviewCategory,
    val destination: PreviewDestination,
    val action: PreviewAction,
    @param:StringRes val label: Int,
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
) {
    APP_INSTALLED(1101, PreviewCategory.EVENT, PreviewDestination.CLEAN_UP, PreviewAction.DELETE,
        R.string.string_push2_app_installed_label, R.string.string_push2_app_installed_title, R.string.string_push2_app_installed_body),
    APP_UNINSTALLED(1102, PreviewCategory.EVENT, PreviewDestination.CLEAN_UP, PreviewAction.VIEW,
        R.string.string_push2_app_uninstalled_label, R.string.string_push2_app_uninstalled_title, R.string.string_push2_app_uninstalled_body),
    CHARGE_START(1103, PreviewCategory.EVENT, PreviewDestination.BATTERY, PreviewAction.VIEW,
        R.string.string_push2_charge_start_label, R.string.string_push2_charge_start_title, R.string.string_push2_charge_start_body),
    CHARGE_FULL(1104, PreviewCategory.EVENT, PreviewDestination.BATTERY, PreviewAction.VIEW,
        R.string.string_push2_charge_full_label, R.string.string_push2_charge_full_title, R.string.string_push2_charge_full_body),
    CHARGE_DISCONNECTED(1105, PreviewCategory.EVENT, PreviewDestination.BATTERY, PreviewAction.VIEW,
        R.string.string_push2_charge_disconnected_label, R.string.string_push2_charge_disconnected_title, R.string.string_push2_charge_disconnected_body),
    BATTERY_LOW(1106, PreviewCategory.EVENT, PreviewDestination.BATTERY, PreviewAction.VIEW,
        R.string.string_push2_battery_low_label, R.string.string_push2_battery_low_title, R.string.string_push2_battery_low_body),
    SCREENSHOT(1107, PreviewCategory.EVENT, PreviewDestination.SCREENSHOT, PreviewAction.DELETE,
        R.string.string_push2_screenshot_label, R.string.string_push2_screenshot_title, R.string.string_push2_screenshot_body),
    WIFI_CONNECTED(1108, PreviewCategory.EVENT, PreviewDestination.NETWORK, PreviewAction.VIEW,
        R.string.string_push2_wifi_connected_label, R.string.string_push2_wifi_connected_title, R.string.string_push2_wifi_connected_body),
    WIFI_DISCONNECTED(1109, PreviewCategory.EVENT, PreviewDestination.NETWORK, PreviewAction.VIEW,
        R.string.string_push2_wifi_disconnected_label, R.string.string_push2_wifi_disconnected_title, R.string.string_push2_wifi_disconnected_body),
    POLL_TRASH(1201, PreviewCategory.POLLING, PreviewDestination.CLEAN_UP, PreviewAction.VIEW,
        R.string.string_push2_poll_trash_label, R.string.string_push2_poll_trash_title, R.string.string_push2_poll_trash_body),
    POLL_RAM(1202, PreviewCategory.POLLING, PreviewDestination.RAM, PreviewAction.VIEW,
        R.string.string_push2_poll_ram_label, R.string.string_push2_poll_ram_title, R.string.string_push2_poll_ram_body),
    POLL_BATTERY(1203, PreviewCategory.POLLING, PreviewDestination.BATTERY, PreviewAction.VIEW,
        R.string.string_push2_poll_battery_label, R.string.string_push2_poll_battery_title, R.string.string_push2_poll_battery_body),
    POLL_IMAGES(1204, PreviewCategory.POLLING, PreviewDestination.SCREENSHOT, PreviewAction.VIEW,
        R.string.string_push2_poll_images_label, R.string.string_push2_poll_images_title, R.string.string_push2_poll_images_body),
    POLL_PHOTO_RECOVERY(1205, PreviewCategory.POLLING, PreviewDestination.PREVIEW, PreviewAction.RECOVER,
        R.string.string_push2_poll_photo_recovery_label, R.string.string_push2_poll_photo_recovery_title, R.string.string_push2_poll_photo_recovery_body),
    POLL_VIDEO_RECOVERY(1206, PreviewCategory.POLLING, PreviewDestination.PREVIEW, PreviewAction.RECOVER,
        R.string.string_push2_poll_video_recovery_label, R.string.string_push2_poll_video_recovery_title, R.string.string_push2_poll_video_recovery_body),
    POLL_AUDIO_RECOVERY(1207, PreviewCategory.POLLING, PreviewDestination.PREVIEW, PreviewAction.RECOVER,
        R.string.string_push2_poll_audio_recovery_label, R.string.string_push2_poll_audio_recovery_title, R.string.string_push2_poll_audio_recovery_body),
    POLL_DOCUMENT_RECOVERY(1208, PreviewCategory.POLLING, PreviewDestination.PREVIEW, PreviewAction.RECOVER,
        R.string.string_push2_poll_document_recovery_label, R.string.string_push2_poll_document_recovery_title, R.string.string_push2_poll_document_recovery_body),
    PERSISTENT(1000, PreviewCategory.PERSISTENT, PreviewDestination.CLEAN_UP, PreviewAction.CLEAN,
        R.string.string_push2_persistent_label, R.string.string_push2_persistent_title, R.string.string_push2_persistent_body),
    VERSION(200, PreviewCategory.VERSION, PreviewDestination.PREVIEW, PreviewAction.UPDATE,
        R.string.string_push2_version_label, R.string.string_push2_version_title, R.string.string_push2_version_body),
    FIRST_TRASH_JUNK(2101, PreviewCategory.FIRST, PreviewDestination.CLEAN_UP, PreviewAction.VIEW,
        R.string.string_push2_first_trash_junk_label, R.string.string_push2_first_trash_junk_title, R.string.string_push2_first_trash_junk_body),
    FIRST_TRASH_EMPTY(2102, PreviewCategory.FIRST, PreviewDestination.CLEAN_UP, PreviewAction.VIEW,
        R.string.string_push2_first_trash_empty_label, R.string.string_push2_first_trash_empty_title, R.string.string_push2_first_trash_empty_body),
    FIRST_TRASH_ROUTINE(2103, PreviewCategory.FIRST, PreviewDestination.CLEAN_UP, PreviewAction.VIEW,
        R.string.string_push2_first_trash_routine_label, R.string.string_push2_first_trash_routine_title, R.string.string_push2_first_trash_routine_body),
    FIRST_RAM(2104, PreviewCategory.FIRST, PreviewDestination.RAM, PreviewAction.VIEW,
        R.string.string_push2_first_ram_label, R.string.string_push2_first_ram_title, R.string.string_push2_first_ram_body),
    FIRST_SCREENSHOT(2105, PreviewCategory.FIRST, PreviewDestination.SCREENSHOT, PreviewAction.DELETE,
        R.string.string_push2_first_screenshot_label, R.string.string_push2_first_screenshot_title, R.string.string_push2_first_screenshot_body),
    FIRST_PHOTOS(2106, PreviewCategory.FIRST, PreviewDestination.PHOTOS, PreviewAction.VIEW,
        R.string.string_push2_first_photos_label, R.string.string_push2_first_photos_title, R.string.string_push2_first_photos_body),
    FIRST_LARGE(2107, PreviewCategory.FIRST, PreviewDestination.LARGE_FILES, PreviewAction.VIEW,
        R.string.string_push2_first_large_label, R.string.string_push2_first_large_title, R.string.string_push2_first_large_body),
    FIRST_VIDEO(2108, PreviewCategory.FIRST, PreviewDestination.VIDEO, PreviewAction.VIEW,
        R.string.string_push2_first_video_label, R.string.string_push2_first_video_title, R.string.string_push2_first_video_body),
    SUMMARY(3000, PreviewCategory.SUMMARY, PreviewDestination.NOTIFICATIONS, PreviewAction.VIEW,
        R.string.string_push2_summary_label, R.string.string_push2_summary_title, R.string.string_push2_summary_body),
    ;

    val suggestedStyle: PreviewStyle
        get() = when (this) {
            WIFI_CONNECTED, WIFI_DISCONNECTED, VERSION -> PreviewStyle.MESSAGING
            PERSISTENT, SUMMARY -> PreviewStyle.CUSTOM
            else -> PreviewStyle.SYSTEM
        }
}

