plugins {
    id("com.android.application") version "9.1.1"
    id("com.chaquo.python") version "17.2.0"
}
android {
    namespace = "io.github.syrisekzd.ekztract.runtimeprobe"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.syrisekzd.ekztract.runtimeprobe"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-probe"
        ndk { abiFilters += "arm64-v8a" }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
chaquopy {
    defaultConfig {
        version = "3.13"
        pip {
            install("yt-dlp==2026.11.23")
        }
    }
}
dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
