// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.syrisekzd.ekztract"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.syrisekzd.ekztract"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs.useLegacyPackaging = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    // Align the wrapper and app on a maintained Jackson 2.x LTS family.
    implementation(platform("com.fasterxml.jackson:jackson-bom:2.21.7"))
    implementation("com.fasterxml.jackson.core:jackson-databind")

    // The wrapper uses these to unpack its bundled Python runtime.
    constraints {
        implementation("org.apache.commons:commons-compress:1.28.0")
        implementation("commons-io:commons-io:2.22.0")
    }

    // The wrapper exposes common as an implementation dependency, not compile API.
    testImplementation("io.github.junkfood02.youtubedl-android:common:0.18.1")
    testImplementation("junit:junit:4.13.2")
}
