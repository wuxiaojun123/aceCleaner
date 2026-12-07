package com.nice.aceclean.ui.onboarding

import android.content.Context
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.nice.aceclean.util.LogUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

internal object OverlayPermissionGuideGate {
    private const val TAG = "OverlayPermissionGuideGate"
    private const val SHOW_KEY = "show_overlay_permission_activity"
    private const val DEFAULT_SHOW = true
    private const val REMOTE_CONFIG_TIMEOUT_MS = 2_000L
    private const val INSTALL_REFERRER_TIMEOUT_MS = 1_500L
    private val adClickKeys = setOf("gclid", "gbraid", "wbraid", "dclid", "msclkid", "ttclid")
    private val paidMedia = setOf("cpc", "cpm", "cpa", "cpv", "ppc", "display", "retargeting", "ads")
    private val untrackedValues = setOf("", "organic", "(organic)", "direct", "(direct)", "none", "(none)", "(not set)")

    suspend fun shouldShow(context: Context): Boolean {
        // Temporarily disabled so the Remote Config switch controls the guide for all installs.
        // if (!isNonOrganic(readInstallReferrer(context))) return false
        return fetchSwitch()
    }

    private suspend fun fetchSwitch(): Boolean = try {
        val config = FirebaseRemoteConfig.getInstance()
        config.setDefaultsAsync(mapOf(SHOW_KEY to DEFAULT_SHOW))
        val fetch = config.fetchAndActivate()
        withTimeoutOrNull(REMOTE_CONFIG_TIMEOUT_MS) {
            suspendCancellableCoroutine<Unit> { continuation ->
                fetch.addOnCompleteListener { if (continuation.isActive) continuation.resume(Unit) }
            }
        }
        if (config.getValue(SHOW_KEY).source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC) {
            DEFAULT_SHOW
        } else {
            config.getBoolean(SHOW_KEY)
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        LogUtils.w("Could not load the overlay permission guide switch", TAG, error)
        DEFAULT_SHOW
    }

    private suspend fun readInstallReferrer(context: Context): String? = withContext(Dispatchers.IO) {
        val client = InstallReferrerClient.newBuilder(context).build()
        try {
            withTimeoutOrNull(INSTALL_REFERRER_TIMEOUT_MS) {
                val connected = suspendCancellableCoroutine<Boolean> { continuation ->
                    val responded = AtomicBoolean(false)
                    client.startConnection(object : InstallReferrerStateListener {
                        private fun complete(connected: Boolean) {
                            if (responded.compareAndSet(false, true)) continuation.resume(connected)
                        }

                        override fun onInstallReferrerSetupFinished(responseCode: Int) {
                            complete(responseCode == InstallReferrerClient.InstallReferrerResponse.OK)
                        }

                        override fun onInstallReferrerServiceDisconnected() = complete(false)
                    })
                }
                if (connected) client.installReferrer.installReferrer else null
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            LogUtils.w("Could not read the Play install referrer", TAG, error)
            null
        } finally {
            runCatching { client.endConnection() }.onFailure {
                LogUtils.w("Could not close the Play install referrer connection", TAG, it)
            }
        }
    }

    internal fun isNonOrganic(referrer: String?): Boolean {
        val query = referrer?.trim()?.substringAfter('?')?.substringBefore('#') ?: return false
        val parameters = query.split('&').mapNotNull { field ->
            val delimiter = field.indexOf('=')
            if (delimiter <= 0) return@mapNotNull null
            runCatching {
                URLDecoder.decode(field.substring(0, delimiter), Charsets.UTF_8.name()).lowercase() to
                    URLDecoder.decode(field.substring(delimiter + 1), Charsets.UTF_8.name()).trim()
            }.getOrNull()
        }.toMap()
        val medium = parameters["utm_medium"].orEmpty().lowercase().replace('-', '_')
        if (medium == "organic" || medium == "(organic)") return false
        if (adClickKeys.any { !parameters[it].isNullOrBlank() }) return true
        if (medium in paidMedia || medium == "paid" || medium.startsWith("paid_")) return true
        return medium !in untrackedValues &&
            parameters["utm_source"].orEmpty().lowercase() !in untrackedValues &&
            parameters["utm_campaign"].orEmpty().lowercase() !in untrackedValues
    }
}
