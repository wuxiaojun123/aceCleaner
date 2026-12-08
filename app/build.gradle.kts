import com.bytedance.android.plugin.extensions.AabResGuardExtension
import com.github.megatronking.stringfog.plugin.StringFogExtension
import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import com.kotlin.model.ActivityGuardExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    id("org.jetbrains.kotlin.kapt")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

apply(plugin = "activityGuard")
apply(plugin = "stringfog")
apply(plugin = "com.bytedance.android.aabResGuard")
apply(from = "signing.gradle")

// Temporarily disable the library_push dependency and its debug test entry.
// val enableLegacyPushTest = providers.gradleProperty("enableLegacyPushTest")
//     .orNull?.toBoolean() ?: true


extensions.configure<ActivityGuardExtension>("actGuard") {
    isEnable = true
    whiteClassList = hashSetOf(
        "com.activityGuard.model.Bean",
        // Page event names use Activity.simpleName; preserve them before R8 runs.
        "com.nice.aceclean.*Activity",
        "com.airbnb.*",
        "com.applovin.*",
        "com.artifex.*",
        "com.bytedance.*",
        "com.isseiaoki.*",
        "com.mbridge.*",
        "com.monetization.*",
        "com.smartdigimkt.*",
        "com.squareup.*",
        "com.thinkup.*",
        "com.tramini.*",
        "com.unity3d.*",
        "com.vungle.*",
        "com.yandex.*",
        "io.appmetrica.*"
    )
    otherClassList = hashSetOf("com.nice.aceclean.*")
    changePackageList = hashSetOf("com.nice.aceclean.*")
    classNameCharPool = "abcdefghijklmnopqrstuvwxyz0123456789"
    dirNameCharPool = "abcdefghijklmnopqrstuvwxyz"
}

extensions.configure<StringFogExtension>("stringfog") {
    enable = true
    debug = false
    implementation = "com.github.megatronking.stringfog.xor.StringFogImpl"
    fogPackages = arrayOf("com.nice.aceclean")
}

extensions.configure<AabResGuardExtension>("aabResGuard") {
    val releaseSigningConfig = android.signingConfigs.getByName("release")

    enableObfuscate = true
    mappingFile = file("aabresguard-mapping.txt").toPath()
    whiteList = mutableSetOf(
        "*.R.raw.*",
        "*.R.drawable.icon",
        // FirebaseOptions loads these generated Google Services resources by name at runtime.
        "*.R.string.google_storage_bucket",
        "*.R.string.com.crashlytics.android.build_id",
        "*.R.string.google_app_id",
        "*.R.string.project_id",
        "*.R.drawable.ic_launcher",
        "*.R.mipmap.ic_launcher",
        "*.R.mipmap.icon",
        "*.R.drawable.icon",
        "*.R.string.app_name",

        "*.R.array.Thumbnails*",
        "*.R.drawable.gp*",
        "*.R.raw.click",
        "*.R.raw.background_*",

        //过滤使用ref_前缀资源。
        "*.R.anim.ref_*",
        "*.R.drawable.ref_*",
        "*.R.mipmap.ref_*",
        "*.R.id.ref_*",
        "*.R.string.ref_*",
        "*.R.layout.ref_*",
        "*.R.dimen.ref_*",
        "*.R.style.ref_*",
        "*.R.color.ref_*",

        // for fabric
        "*.R.string.com.crashlytics.*",

        // for google-services
        "*.R.string.google_app_id",
        "*.R.string.gcm_defaultSenderId",
        "*.R.string.default_web_client_id",
        "*.R.string.ga_trackingId",
        "*.R.string.firebase_database_url",
        "*.R.string.google_api_key",
        "*.R.string.google_crash_reporting_api_key",

        // Firebase
        "*.R.string.project_id",

        //mtg
        "*.R.layout.mtg_*",
        "*.R.anim.mbridge_*",
        "*.R.drawable.mbridge_*",
        "*.R.layout.mbridge_*",
        "*.R.string.mbridge_*",
        "*.R.id.mbridge_*",
        "*.R.color.mbridge_*",
        "*.R.dimen.mbridge_*",
        "*.R.style.mbridge_*",
        "*.R.anim.tt_*",
        "*.R.drawable.tt*", //R.drawable.tt_*,R.drawable.ttdownloader_*
        "*.R.layout.tt*", //R.layout.tt_*,R.layout.ttdownloader_*
        "*.R.string.tt_*",
        "*.R.color.tt_*",
        "*.R.dimen.tt_*",
        "*.R.id.tt*",//R.id.tt_browser_webview
        "*.R.integer.tt_*",

        "*.R.string.game_view_content_description",//游戏反射的名称，不能混淆
        "*.R.string.anythink_*",
        "*.R.drawable.anythink_*",
        "*.R.layout.anythink_*",
        "*.R.id.anythink_*",
        "*.R.dimen.anythink_*",
        "*.R.style.anythink_*",
        "*.R.color.anythink_*",
        "*.R.anim.antyhink_*",

        "*.R.string.thinkup_*",
        "*.R.drawable.thinkup_*",
        "*.R.layout.thinkup_*",
        "*.R.id.thinkup_*",
        "*.R.dimen.thinkup_*",
        "*.R.style.thinkup_*",
        "*.R.color.thinkup_*",
        "*.R.anim.thinkup_*",

        // hms
        "*.R.string.hms*",
        "*.R.string.connect_server_fail_prompt_toast",
        "*.R.string.getting_message_fail_prompt_toast",
        "*.R.string.no_available_network_prompt_toast",
        "*.R.string.third_app_*",
        "*.R.string.upsdk_*",
        "*.R.layout.hms*",
        "*.R.layout.upsdk_*",
        "*.R.drawable.upsdk*",
        "*.R.color.upsdk*",
        "*.R.dimen.upsdk*",
        "*.R.style.upsdk*",
        "*.R.string.agc*",
        "*.R.string.com.google.*",
        "*.R.string.com.google.firebase.crashlytics_*",

        "*.R.string.sdm_*",
        "*.R.drawable.sdm_*",
        "*.R.layout.sdm_*",
        "*.R.id.sdm_*",
        "*.R.dimen.sdm_*",
        "*.R.style.sdm_*",
        "*.R.color.sdm_*",
        "*.R.anim.sdm_*",
    )
    obfuscatedBundleFileName = "ace-clean-obfuscated.aab"
    mergeDuplicatedRes = true
    enableFilterFiles = true
    filterList = mutableSetOf("META-INF/*")
    enableFilterStrings = false
    signFilepath = releaseSigningConfig.storeFile?.absolutePath.orEmpty()
    signPwd = releaseSigningConfig.storePassword.orEmpty()
    signAlias = releaseSigningConfig.keyAlias.orEmpty()
}

android {
    namespace = "com.nice.aceclean"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nice.aceclean"
        manifestPlaceholders["admobAppId"] = "ca-app-pub-8618274698733670~1068647389"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "1.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // buildConfigField("boolean", "ENABLE_LEGACY_PUSH_TEST", enableLegacyPushTest.toString())
            buildConfigField("boolean", "ENABLE_LEGACY_PUSH_TEST", "false")
        }
        release {
            buildConfigField("boolean", "ENABLE_LEGACY_PUSH_TEST", "false")
            isMinifyEnabled = true
            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = false
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    // if (enableLegacyPushTest) {
    //     sourceSets.getByName("debug").java.srcDir("src/legacyPushTest/java")
    // }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
    lint {
        checkReleaseBuilds = true
        checkDependencies = true
        abortOnError = true
        fatal += setOf("HardcodedText", "SetTextI18n", "StringFormatInvalid", "StringFormatMatches", "StringFormatCount")
    }
}

tasks.register("checkLocalization") {
    group = "verification"
    description = "Check XML resources and Android Lint localization rules, including library modules."
    dependsOn(rootProject.tasks.named("checkStringResources"), "lintVitalRelease")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Exclude legacy GMA pulled in by mediation adapters from the final app.
configurations.configureEach {
    exclude(group = "com.google.android.gms", module = "play-services-ads")
    exclude(group = "com.google.android.gms", module = "play-services-ads-lite")
}

dependencies {
    implementation(project(":library_ad_sdk"))
    implementation(project(":library_push2"))
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // if (enableLegacyPushTest) debugImplementation(project(":library_push"))
    implementation(project(":library_float"))
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.coordinatorlayout:coordinatorlayout:1.1.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("com.github.bumptech.glide:glide:4.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.airbnb.android:lottie:6.5.2")
    implementation("com.github.megatronking.stringfog:xor:5.0.0")

    testImplementation(libs.junit)

    // review
    implementation(libs.google.review)
    implementation(libs.google.review.ktx)
    // firebase相关
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytic)
    implementation(libs.firebase.config)
    implementation(libs.firebase.crash)
    implementation(libs.firebase.messaging)
    implementation(libs.install.ref)
    implementation(libs.androidx.lifecycle.process)


}
