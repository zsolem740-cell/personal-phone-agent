val keystorePath: String? = System.getenv("KEYSTORE_PATH")

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "hu.szemes.tars"
    compileSdk = 35

    defaultConfig {
        applicationId = "hu.szemes.tars"
        minSdk = 31
        targetSdk = 35
        versionCode = 2
        versionName = "0.3"
    }

    if (keystorePath != null) {
        signingConfigs {
            create("stable") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
        buildTypes {
            getByName("debug") { signingConfig = signingConfigs.getByName("stable") }
            getByName("release") {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
                signingConfig = signingConfigs.getByName("stable")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-opt-in=androidx.camera.core.ExperimentalGetImage"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // API-kulcsok titkosított tárolása (EncryptedSharedPreferences)
    implementation("androidx.security:security-crypto:1.1.0")

    // Gemini Live WebSocket-kapcsolat (okhttp; naplózó interceptor nem kerül bele)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Gemini Nano (helyi tartalék agy)
    implementation("com.google.mlkit:genai-prompt:1.0.0")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")

    // Automatikus viselkedési tesztek (JVM unit tesztek, CI-ben futnak; az APK-ba nem kerülnek)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
