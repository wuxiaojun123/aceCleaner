package com.nice.aceclean.ui.main

import android.content.Context

/** Persists the first-use home guide independently from daily feature reminders. */
internal object HomeHandGuideStore {
    private const val PREFS_NAME = "home_hand_guide"
    private const val COMPLETED_FEATURES = "completed_features"

    private val guideOrder = listOf(
        ScanFeature.CLEAN_UP,
        ScanFeature.NETWORK_TRAFFIC,
        ScanFeature.DUPLICATE_PHOTO,
        ScanFeature.APP_MANAGER,
        ScanFeature.NOTIFICATIONS,
    )

    fun currentFeature(context: Context): ScanFeature? {
        val completed = completedFeatures(context)
        return guideOrder.firstOrNull { it.name !in completed }
    }

    fun markCurrentFeatureComplete(context: Context, feature: ScanFeature) {
        if (currentFeature(context) != feature) return
        val completed = completedFeatures(context).toMutableSet().apply { add(feature.name) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet(COMPLETED_FEATURES, completed).apply()
    }

    private fun completedFeatures(context: Context): Set<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(COMPLETED_FEATURES, emptySet())?.toSet().orEmpty()
}
