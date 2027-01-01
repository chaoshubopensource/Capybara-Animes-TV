plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.capybara.animes"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.capybara.animes.nativo"
        minSdk = 24
        targetSdk = 34
        versionCode = 16
        versionName = "0.16"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    // versão "release" abre bem mais rápido que a de depuração; assina com a mesma chave de sempre
    val fixedKey = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotEmpty() }
    signingConfigs {
        if (fixedKey != null) create("fixed") {
            storeFile = file(fixedKey)
            storePassword = "capybara"
            keyAlias = "capybara"
            keyPassword = "capybara"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (fixedKey != null) "fixed" else "debug")
        }
    }
    lint { checkReleaseBuilds = false }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    // libass: legenda .ass de verdade (estilos, posições, karaokê)
    implementation("io.github.peerless2012:ass-kt:0.2.2")
}
