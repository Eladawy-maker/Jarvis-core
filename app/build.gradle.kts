plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.jarvis.ai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jarvis.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"

        // No secret is compiled into the build. The APK is published as a
        // public download, so a key inside it would leak with it. The optional
        // Gemini key and voicebox URL/token are typed into the app's own
        // settings and kept on the phone (see AppKeys).
        buildConfigField("String", "GEMINI_TTS_MODEL", "\"gemini-3.8-flash-tts\"")
        buildConfigField("String", "GEMINI_TTS_VOICE", "\"Charon\"")

        buildConfigField("String", "VOICEBOX_VOICE", "\"ar-EG-ShakirNeural\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // NotificationCompat.CallStyle, the call style notification Android shows
    // exactly like a phone call.
    implementation("androidx.core:core-ktx:1.13.1")

    // WebSocket client for the free Edge read-aloud voice.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
