package com.jarvis.ai

/**
 * The two phrases JARVIS listens for in the background.
 *
 * "هاي جارفيس" wakes it, "باي جارفيس" puts the microphone away.
 */
object WakePhrases {

    fun isWake(text: String): Boolean {

        val words = normalize(text)

        return words.contains("جارفيس") ||
            words.contains("جارفس") ||
            words.contains("جارفز") ||
            words.contains("jarvis") ||
            words.contains("jarviz")
    }

    fun isSleep(text: String): Boolean {

        val words = normalize(text)

        val bye = words.contains("باي") ||
            words.contains("bye") ||
            words.contains("بسلامه") ||
            words.contains("مع السلامه")

        return bye && isWake(text)
    }

    private fun normalize(text: String): String = text
        .lowercase()
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace("ـ", "")
        .filter { it.isLetter() || it == ' ' }
}
