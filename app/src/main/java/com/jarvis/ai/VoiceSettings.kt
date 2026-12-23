package com.jarvis.ai

import android.content.Context

/**
 * Which text-to-speech engine JARVIS speaks with.
 *
 * Empty means the phone's own default engine, which is where the app starts:
 * if an installed neural engine sounds wrong, the device voice is still one tap
 * away.
 */
object VoiceSettings {

    private const val PREFS = "jarvis_voice"

    private const val KEY_ENGINE = "engine_package"

    private const val KEY_EDGE_VOICE = "edge_voice"

    private const val KEY_RATE = "rate_percent"

    private const val KEY_SPELLING = "name_spelling"

    private const val KEY_PROVIDER = "voice_provider"

    /** Which free voice out is in use: Edge, Google, or the phone's own. */
    const val PROVIDER_EDGE = "edge"

    const val PROVIDER_GOOGLE = "google"

    const val PROVIDER_DEVICE = "device"

    const val DEFAULT_EDGE_VOICE = "ar-EG-ShakirNeural"

    const val DEFAULT_RATE = 8

    const val DEFAULT_SPELLING = "جارفيس"

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * The voice source he picked. An install from before the picker existed
     * has an engine package stored, which means the phone's own voice.
     */
    fun provider(context: Context): String {

        val stored = prefs(context).getString(KEY_PROVIDER, null)

        if (stored != null && stored.isNotBlank()) return stored

        return if (engine(context) != null) PROVIDER_DEVICE else PROVIDER_EDGE
    }

    fun setProvider(context: Context, provider: String) {

        prefs(context).edit().putString(KEY_PROVIDER, provider).apply()
    }

    /** The chosen engine package, or null for the device default. */
    fun engine(context: Context): String? =
        prefs(context).getString(KEY_ENGINE, "")?.takeIf { it.isNotBlank() }

    fun setEngine(context: Context, packageName: String?) {

        prefs(context).edit()
            .putString(KEY_ENGINE, packageName ?: "")
            .putString(KEY_EDGE_VOICE, "")
            .apply()
    }

    /** The Edge voice, or null when he picked a phone engine instead. */
    fun edgeVoice(context: Context): String? {

        val stored = prefs(context).getString(KEY_EDGE_VOICE, null)

        if (stored == null) return DEFAULT_EDGE_VOICE

        return stored.takeIf { it.isNotBlank() }
    }

    fun setEdgeVoice(context: Context, voice: String?) {

        prefs(context).edit()
            .putString(KEY_EDGE_VOICE, voice ?: "")
            .putString(KEY_ENGINE, "")
            .apply()
    }

    fun ratePercent(context: Context): Int =
        prefs(context).getInt(KEY_RATE, DEFAULT_RATE)

    fun setRatePercent(context: Context, percent: Int) {

        prefs(context).edit().putInt(KEY_RATE, percent).apply()
    }

    /** How the assistant name is spelled for the voice. */
    fun nameSpelling(context: Context): String {

        val stored = prefs(context).getString(KEY_SPELLING, null)

        return stored?.takeIf { it.isNotBlank() } ?: DEFAULT_SPELLING
    }

    fun setNameSpelling(context: Context, spelling: String) {

        prefs(context).edit()
            .putString(KEY_SPELLING, spelling.trim().ifBlank { DEFAULT_SPELLING })
            .apply()
    }
}

/**
 * The keys the user types in himself.
 *
 * They live in the phone's own preferences and are never compiled into the
 * build, so a downloaded APK never carries a secret.
 */
object AppKeys {

    private const val PREFS = "jarvis_keys"

    private const val KEY_GEMINI = "gemini_api_key"

    private const val KEY_VOICEBOX_URL = "voicebox_url"

    private const val KEY_VOICEBOX_TOKEN = "voicebox_token"

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The optional Gemini key. Empty means Gemini TTS is off. */
    fun geminiKey(context: Context): String =
        prefs(context).getString(KEY_GEMINI, "") ?: ""

    fun setGeminiKey(context: Context, key: String) {

        prefs(context).edit().putString(KEY_GEMINI, key.trim()).apply()
    }

    fun voiceboxUrl(context: Context): String =
        prefs(context).getString(KEY_VOICEBOX_URL, "") ?: ""

    fun setVoiceboxUrl(context: Context, url: String) {

        prefs(context).edit().putString(KEY_VOICEBOX_URL, url.trim()).apply()
    }

    fun voiceboxToken(context: Context): String =
        prefs(context).getString(KEY_VOICEBOX_TOKEN, "") ?: ""

    fun setVoiceboxToken(context: Context, token: String) {

        prefs(context).edit().putString(KEY_VOICEBOX_TOKEN, token.trim()).apply()
    }
}
