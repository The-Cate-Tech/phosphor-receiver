// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Godowsky
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    // the README's screenshots, drawn from the real screens on a computer (Screenshots.kt)
    id("app.cash.paparazzi")
}

// The release key, when there is one: from keystore.properties on your own computer,
// or from the release build's secrets on GitHub (README.md, Signing).
// Without it, `assembleRelease` makes an unsigned APK and `assembleDebug` a debug one.
val signing = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
    System.getenv("PHOSPHOR_KEYSTORE")?.let { setProperty("storeFile", it) }
    System.getenv("PHOSPHOR_KEYSTORE_PASSWORD")?.let { setProperty("storePassword", it) }
    System.getenv("PHOSPHOR_KEY_ALIAS")?.let { setProperty("keyAlias", it) }
    System.getenv("PHOSPHOR_KEY_PASSWORD")?.let { setProperty("keyPassword", it) }
}

android {
    namespace = "org.catetech.phosphor.receiver"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.catetech.phosphor.receiver"
        minSdk = 29
        targetSdk = 35
        versionCode = 200  // only ever goes up: Android refuses an update with a lower one
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (signing.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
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
    // reproducible: no build timestamps or VCS info baked into the APK
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    // JSch's licences travel in assets/licenses with everybody else's; its jar's own copies
    // and its build's leftovers would only be there twice.
    packaging { resources.excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*.txt", "/META-INF/versions/**", "/META-INF/proguard/**") }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // how a foldable is folded
    implementation("androidx.window:window:1.3.0")
    // QR codes: ZXing (Apache-2.0); no Google Play services, works on GrapheneOS
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
    // The terminal's SSH connection: JSch, the maintained one (BSD). Pure Java, no native code.
    // What draws the terminal is Termux's, as source in app/src/main/java/com/termux.
    implementation("com.github.mwiede:jsch:2.28.10")
    // This phone's own unlock (fingerprint, face or PIN) before a PC is opened
    implementation("androidx.biometric:biometric:1.1.0")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
