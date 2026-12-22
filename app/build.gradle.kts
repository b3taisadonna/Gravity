plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val abiOverride = providers.gradleProperty("abi").orNull

android {
    namespace = "com.blockbrowser.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.gravity.browser"
        minSdk = 24
        targetSdk = 34
        versionCode = 33
        versionName = "0.4.28"

        ndk {
            abiFilters.clear()
            if (abiOverride != null) {
                // Build for one ABI only, for example: ./gradlew assembleDebug -Pabi=armeabi-v7a
                abiFilters += abiOverride.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            } else {
                // GeckoView ships native libraries for all ABIs; keep phones (arm64) and emulators (x86_64).
                abiFilters += listOf("arm64-v8a", "x86_64")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        viewBinding = true
    }

    packaging {
        // Compress Gecko's native libraries so the APK stays smaller (~170 MB instead of ~350 MB).
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.webkit:webkit:1.11.0")
    // GeckoView: Gecko (HTML/CSS) + SpiderMonkey (JavaScript) from Mozilla.
    implementation("org.mozilla.geckoview:geckoview:133.0.20241209150345")
}
