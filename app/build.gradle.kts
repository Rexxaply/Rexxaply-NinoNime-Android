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
        buildConfigField("String", "SUPABASE_URL", "\"https://ocersqyrztzegwzjvvoh.supabase.co\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im9jZXJzcXlyenR6ZWd3emp2dm9oIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTQ2MzEyNjgsImV4cCI6MjExMDIwNzI2OH0.X7LbJUQ375iCEpypD-HHsXuopbfOOf9oc-kD5leR-lY\"")
        buildConfigField("String", "SITE_URL", "\"https://ninokuu.site/ninonime/\"")
        // Versi demo: data anime & sampul contoh (seperti DEMO_DATA/DEMO_COVERS di versi web)
        buildConfigField("boolean", "DEMO_DATA", "true")
    }

    buildTypes {
        // APK dibangun sebagai "debug" yang ditandatangani kunci tetap dari secret (lihat workflow)
        debug { isMinifyEnabled = false }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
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
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
}
