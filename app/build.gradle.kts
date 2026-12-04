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
        versionCode = 2
        versionName = "1.1"

        // Free Edge-TTS voice (a voicebox-render service you own, or any
        // compatible /speak endpoint). Both values are opt-in and never
        // committed: they come from CI secrets or environment variables. With
        // no URL the app never calls a third party and stays on Android TTS.
        val voiceboxUrl =
            (findProperty("VOICEBOX_URL") as String?)
                ?: System.getenv("VOICEBOX_URL")
                ?: ""

        val voiceboxToken =
            (findProperty("VOICEBOX_TOKEN") as String?)
                ?: System.getenv("VOICEBOX_TOKEN")
                ?: ""

        // Gemini TTS: natural Egyptian Arabic on the free tier with the
        // user's own AI Studio key. Also opt-in and never committed.
        val geminiKey =
            (findProperty("GEMINI_API_KEY") as String?)
                ?: System.getenv("GEMINI_API_KEY")
                ?: ""

        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiKey\"")
        buildConfigField("String", "GEMINI_TTS_MODEL", "\"gemini-3.8-flash-tts\"")
        buildConfigField("String", "GEMINI_TTS_VOICE", "\"Charon\"")

        buildConfigField("String", "VOICEBOX_URL", "\"$voiceboxUrl\"")
        buildConfigField("String", "VOICEBOX_TOKEN", "\"$voiceboxToken\"")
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

    // WebSocket client for the free Edge read-aloud voice.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
