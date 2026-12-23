plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
// Sekunteja 1.1.2026 00:00 UTC:stä: aina > 203, kasvaa joka sekunti ja pysyy Playn 2 100 000 000 -rajan alla vuoteen 2092 asti.
val autoVersionCode = ((System.currentTimeMillis() / 1000L) - 1_767_225_600L).toInt()
val runLabel = ciRunNumber?.toString() ?: "local"

android {
    namespace = "fi.kaunokki.v2"
    compileSdk = 36

    defaultConfig {
        applicationId = "fi.kaunokki.v2"
        minSdk = 26
        targetSdk = 36
        versionCode = autoVersionCode
        versionName = "0.8.47.$runLabel"
        resourceConfigurations.addAll(listOf("fi", "sv", "en"))
    }

    val releaseKeystoreFile = file("release.keystore")
    val hasReleaseKeystore = releaseKeystoreFile.exists() &&
        !System.getenv("RELEASE_KEYSTORE_PASSWORD").isNullOrBlank() &&
        !System.getenv("RELEASE_KEY_ALIAS").isNullOrBlank() &&
        !System.getenv("RELEASE_KEY_PASSWORD").isNullOrBlank()

    signingConfigs {
        getByName("debug") {
            val customKeystore = file("debug.keystore")
            if (customKeystore.exists()) {
                storeFile = customKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "Kaunokki Debug")
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            resValue("string", "app_name", "Kaunokki")
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
        resValues = true
        shaders = false
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/*.version",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
