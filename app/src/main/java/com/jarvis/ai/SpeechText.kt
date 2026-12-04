package com.jarvis.ai

/**
 * Text the local speech engine has to say.
 *
 * An Arabic voice model reading the Latin letters "JARVIS" says "دجارفيس",
 * so the name and the other Latin words that show up in replies are written in
 * Arabic letters before they reach the engine. English sentences are left
 * alone, so an English engine still sounds English.
 */
object SpeechText {

    private val LATIN_WORDS = listOf(
        "jarvis" to "جارفيس",
        "javis" to "جارفيس",
        "jarvez" to "جارفيس",
        "jarviz" to "جارفيس",
        "iron man" to "آيرون مان",
        "ironman" to "آيرون مان",
        "wifi" to "واي فاي",
        "wi-fi" to "واي فاي",
        "bluetooth" to "بلوتوث",
        "google" to "جوجل",
        "youtube" to "يوتيوب",
        "whatsapp" to "واتساب",
        "telegram" to "تليجرام",
        "facebook" to "فيس بوك",
        "instagram" to "انستجرام",
        "gps" to "جي بي إس",
        "sms" to "رسالة",
        "ai" to "إيه آي",
        "ok" to "أوكي",
        "okay" to "أوكي",
        "hello" to "هالو",
        "hi" to "هاي",
        "bye" to "باي",
        "app" to "تطبيق",
        "android" to "أندرويد"
    )

    /** True when the text has Arabic letters in it. */
    fun isArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' }

    /**
     * Rewrites the Latin words an Arabic engine would mispronounce, and uses
     * the spelling he picked for the assistant name. Text with no Arabic in it
     * is returned unchanged.
     */
    fun forSpeech(text: String, nameSpelling: String = "جارفيس"): String {

        if (!isArabic(text)) return text

        var spoken = text

        for ((latin, arabic) in LATIN_WORDS) {
            spoken = Regex(
                "(?i)(?<![\\p{L}])" + Regex.escape(latin) + "(?![\\p{L}])"
            ).replace(spoken, arabic)
        }

        // Whatever spelling he typed wins over the built-in one, so it is
        // applied last.
        if (nameSpelling.isNotBlank() && nameSpelling != "جارفيس") {
            spoken = spoken.replace("جارفيس", nameSpelling)
        }

        return spoken
    }
}
