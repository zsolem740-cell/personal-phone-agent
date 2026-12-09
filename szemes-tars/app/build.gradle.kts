import java.util.Properties

val keystorePath: String? = System.getenv("KEYSTORE_PATH")

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "hu.szemes.tars"
    compileSdk = 35

    defaultConfig {
        applicationId = "hu.szemes.tars"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
        fun quoted(v: String) = "\"" + v.trim().replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        buildConfigField("String", "GEMINI_API_KEY", quoted(localProps.getProperty("GEMINI_API_KEY", "")))
        buildConfigField("String", "GEMINI_MODEL", quoted(localProps.getProperty("GEMINI_MODEL", "gemini-flash-latest")))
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
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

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
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Gemini Nano (helyi tartalék agy)
    implementation("com.google.mlkit:genai-prompt:1.0.0")
}
