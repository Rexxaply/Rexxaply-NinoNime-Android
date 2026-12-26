plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun prop(name: String) = providers.gradleProperty(name).get()

android {
    namespace = "com.ninonime.app"
    compileSdk = 35

    defaultConfig {
        applicationId = prop("ninoAppId")
        minSdk = 26
        targetSdk = 35
        versionCode = prop("ninoVersionCode").toInt()
        versionName = prop("ninoVersionName")
        resValue("string", "app_name", prop("ninoAppName"))
        buildConfigField("boolean", "DEV", prop("ninoAppId").endsWith(".dev").toString())
        // Supabase yang sama dengan Ninokuu (hanya kunci publik/anon)
        // Server utama: Supabase Cloud (laptop tidak lagi jadi server). Hanya kunci publik (publishable); kunci rahasia tidak pernah di sini.
        buildConfigField("String", "SUPABASE_URL", "\"https://ocersqyrztzegwzjvvoh.supabase.co\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"sb_publishable_RsXtbJpTDEISJ-q6pKeXdg_oiYaVQa9\"")
        // Server cadangan: kosong = tidak ada. Isi lagi (mis. panel.ninokuu.site + kunci publishable lokal) bila sudah ada perangkat server cadangan.
        buildConfigField("String", "FALLBACK_URL", "\"\"")
        buildConfigField("String", "FALLBACK_KEY", "\"\"")
        buildConfigField("String", "SITE_URL", "\"https://ninokuu.id/ninonime/\"")
        // Versi demo: data anime & sampul contoh (seperti DEMO_DATA/DEMO_COVERS di versi web)
        buildConfigField("boolean", "DEMO_DATA", "false")
        // Masuk dengan Google: Client ID OAuth tipe Web (bukan rahasia). CI mengisinya dari secret GOOGLE_WEB_CLIENT_ID lewat env;
        // lokal bisa lewat gradle.properties (googleWebClientId). Kosong = fitur mati.
        val googleWebClientId = (providers.environmentVariable("GOOGLE_WEB_CLIENT_ID").orNull ?: providers.gradleProperty("googleWebClientId").orNull ?: "").trim()
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        // Skema deep link balik dari OAuth per varian: dev = ninonime-dev://auth-callback, release = ninonime://auth-callback (tidak bentrok bila keduanya terpasang)
        val authScheme = if (prop("ninoAppId").endsWith(".dev")) "ninonime-dev" else "ninonime"
        manifestPlaceholders["authScheme"] = authScheme
        buildConfigField("String", "AUTH_SCHEME", "\"$authScheme\"")
        buildConfigField("String", "AUTH_REDIRECT", "\"$authScheme://auth-callback\"")
        // FCM (push): nilai dari Firebase Console → Project settings → aplikasi Android (kosong = push mati). Bukan rahasia.
        for ((k, n) in listOf("FCM_APP_ID" to "fcmAppId", "FCM_API_KEY" to "fcmApiKey", "FCM_PROJECT_ID" to "fcmProjectId", "FCM_SENDER_ID" to "fcmSenderId"))
            buildConfigField("String", k, "\"" + (providers.gradleProperty(n).orNull ?: "") + "\"")
    }

    buildTypes {
        // APK dibangun sebagai "debug" yang ditandatangani kunci tetap dari secret (lihat workflow)
        // tidak debuggable: ART mengoptimasi kode & profil bawaan Compose terpasang → buka pertama & scroll jauh lebih ringan
        debug { isMinifyEnabled = false; isDebuggable = false }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // .dex disimpan tanpa kompresi: tambalan pembaruan (tools/tambalan) jadi sekitar 2 MB. APK utuhnya lebih besar, tetapi ruang di HP tidak bertambah
    packaging { dex { useLegacyPackaging = false } }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.text.google.fonts)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)      // banner GIF (animasi)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.mlkit.subject.segmentation)
    implementation(libs.code.scanner)
    implementation(libs.firebase.messaging)
    // Masuk dengan Google (Credential Manager + ID token) dan tautan akun lewat Chrome Custom Tabs
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.androidx.browser)
    // Tahap 6: pemutar (ExoPlayer + HLS + PlayerView) dan lapisan sumber (OkHttp ber-DoH, Jsoup)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)
    // Clip Anime: potong / crop / watermark -> MP4 (versi sama dengan media3 di libs.versions.toml)
    implementation("androidx.media3:media3-transformer:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-effect:${libs.versions.media3.get()}")
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.jsoup)
    // ekstraksi arsip Batch Offline di dalam aplikasi (ZIP sudah internal): RAR4/RAR5 dan 7Z
    implementation(libs.junrar)
    implementation(libs.commons.compress)
    implementation(libs.commons.io)
    implementation(libs.commons.lang3)
    implementation(libs.xz)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.slf4j.nop)
}
