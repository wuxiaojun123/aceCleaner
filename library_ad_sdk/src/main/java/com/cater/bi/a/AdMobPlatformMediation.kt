package com.cater.bi.a


import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.ump.FormError
import com.nice.library_ad_sdk.util.LogUtils
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.thread

/**
 * AdMob platform mediation implementation
 * 
 * created on 2025/8/10
 * @author holmes
 */
object AdMobPlatformMediation : AdPlatformMediation() {

    private const val APPLICATION_ID_META = "com.google.android.gms.ads.APPLICATION_ID"

    private var consentAttempt: Deferred<FormError?>? = null
    @Volatile
    private var latestExtras: Map<String, String> = emptyMap()
    
    override fun getPlatformType(): String {
        return AdPlatforms.ADMOB
    }
    
    override fun init(context: Context, appId: String, appKey: String, extras: Map<String, String>) {
        if (!initCall.compareAndSet(false, true)) {
            return
        }

        latestExtras = extras.toMap()
        
        val appContext = context.applicationContext
        val effectiveAppId = appId.takeIf { it.isNotBlank() } ?: readAppIdFromManifest(appContext)

        thread(name = "gma-next-gen-init") {
            try {
                val config = InitializationConfig.Builder(effectiveAppId).build()
                MobileAds.initialize(appContext, config) { initializationStatus ->
                    val statusMap = initializationStatus.adapterStatusMap
                    for (adapterClass in statusMap.keys) {
                        val status = statusMap[adapterClass]
                        LogUtils.d(tag = "AdMob", msg = "Adapter: $adapterClass, Status: ${status?.description}, Latency: ${status?.latency}")
                    }
                }
                Adm.handler.post { onInitSuccess() }
            } catch (e: Exception) {
                Adm.handler.post { onInitFailed("AdMob initialization failed: ${e.message}") }
            }
        }

        AdPlatformManager.scope.launch {
            getOrStartConsentAttempt(context)
        }
    }

    private fun readAppIdFromManifest(context: Context): String {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(
                context.packageName,
                PackageManager.GET_META_DATA
            )
            appInfo.metaData?.getString(APPLICATION_ID_META).orEmpty()
        } catch (e: Exception) {
            ""
        }
    }

    override fun updateExtras(extras: Map<String, String>) {
        latestExtras = extras.toMap()
    }

    override suspend fun beforeLoadAd(context: Context): AdErrorC? = withContext(Dispatchers.Main.immediate) {
        val consentManager = GoogleMobileAdsConsentManager.getInstance(context.applicationContext)
        val attempt = getOrStartConsentAttempt(context)
        if (consentManager.canRequestAds) {
            return@withContext null
        }

        if (attempt == null) {
            return@withContext AdErrorC(
                AdErrorC.ERROR_INTERNAL,
                "AdMob UMP requires an active Activity before requesting ads"
            )
        }

        val completed = withTimeoutOrNull(60_000L) { attempt.join() }
        if (consentManager.canRequestAds) return@withContext null
        if (completed == null) return@withContext AdErrorC(
            AdErrorC.ERROR_TIMEOUT,
            "AdMob UMP consent timeout"
        )

        AdErrorC(
            AdErrorC.ERROR_INTERNAL,
            attempt.await()?.message ?: "AdMob UMP consent does not permit ad requests"
        )
    }

    // Called on Main. Each caller waits on its own attempt, even if a later request starts a retry.
    private fun getOrStartConsentAttempt(context: Context): Deferred<FormError?>? {
        consentAttempt?.let { return it }
        val activity = ContextActivityContainer(context).getActivity() ?: return null
        if (activity.isFinishing || activity.isDestroyed) return null

        val consentManager = GoogleMobileAdsConsentManager.getInstance(context.applicationContext)
        val attempt = CompletableDeferred<FormError?>()
        consentAttempt = attempt
        consentManager.testDeviceId = latestExtras["admob_ump_test_device_id"]
        consentManager.gatherConsent(activity) { error ->
            val retryOnNextRequest = error?.errorCode == FormError.ErrorCode.INTERNET_ERROR ||
                error?.errorCode == FormError.ErrorCode.TIME_OUT
            if (error != null) {
                LogUtils.w(
                    tag = "AdMob",
                    msg = "UMP failed code=${error.errorCode} canRequestAds=${consentManager.canRequestAds} " +
                        "retryOnNextRequest=$retryOnNextRequest: ${error.message}"
                )
            }
            if (retryOnNextRequest) {
                consentAttempt = null
            }
            attempt.complete(error)
        }
        return attempt
    }

    fun isPrivacyOptionsRequired(context: Context): Boolean {
        val consentManager = GoogleMobileAdsConsentManager.getInstance(context.applicationContext)
        return consentManager.isPrivacyOptionsRequired
    }

    fun showPrivacyOptionsForm(activity: Activity, onDismiss: (AdErrorC?) -> Unit) {
        val consentManager = GoogleMobileAdsConsentManager.getInstance(activity.applicationContext)
        consentManager.showPrivacyOptionsForm(activity) { formError ->
            if (formError == null) {
                onDismiss(null)
            } else {
                onDismiss(
                    AdErrorC(
                        AdErrorC.ERROR_INTERNAL,
                        formError.message
                    )
                )
            }
        }
    }
    
    override fun createBanner(metadata: AdMetadata): AdBase? {
        return AdMobBannerAd(metadata)
    }
    
    override fun createInterstitial(metadata: AdMetadata): AdBase? {
        return AdMobInterstitialAd(metadata)
    }
    
    override fun createNative(metadata: AdMetadata): AdBase? {
        return AdMobNativeAd(metadata)
    }
    
    override fun createRewarded(metadata: AdMetadata): AdBase? {
        return AdMobRewardedAd(metadata)
    }
    
    override fun createSplash(metadata: AdMetadata): AdBase? {
        return AdMobSplashAd(metadata)
    }
    
    override fun dumpRevenue(ad: AdBase): Any? {
        return ad.getRevenue()
    }
    
    override fun getPlatformConfig(): Map<String, Any> {
        return mapOf(
            "platform" to "AdMob",
            "version" to "1.4.0",
            "initialized" to isInitedSuccess()
        )
    }
}
