package com.jarvis.ai

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Google's free Arabic read-aloud, the one the Translate page uses.
 *
 * No key, no account, no card, and it never runs out. It needs a network
 * connection like the Edge voice does, but it is a second free source, so a
 * day when the Edge endpoint refuses still has a natural Arabic voice. The
 * response is a short MP3 per request, so long replies are split and the MP3
 * frames are joined; an MP3 player plays that as one clip.
 */
object GoogleTts {

    private const val ENDPOINT = "https://translate.googleapis.com/translate_tts"

    /** The endpoint cuts a request off after roughly 200 characters. */
    private const val MAX_CHARS = 170

    fun synthesize(
        text: String,
        language: String = "ar",
        timeoutMillis: Int = 20000
    ): ByteArray? {

        val clean = text.trim()

        if (clean.isBlank()) return null

        val chunks = split(clean)

        val joined = ByteArrayOutputStream()

        for (chunk in chunks) {

            val audio = request(chunk, language, timeoutMillis) ?: return null

            if (audio.isEmpty()) return null

            joined.write(audio)
        }

        val bytes = joined.toByteArray()

        return bytes.takeIf { it.isNotEmpty() }
    }

    private fun request(
        chunk: String,
        language: String,
        timeoutMillis: Int
    ): ByteArray? {

        var connection: HttpURLConnection? = null

        return try {

            val encoded = URLEncoder.encode(chunk, "UTF-8")

            val url = URL(
                "$ENDPOINT?ie=UTF-8&client=gtx&tl=$language&q=$encoded"
            )

            connection = url.openConnection() as HttpURLConnection

            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            connection.requestMethod = "GET"

            // The endpoint answers a plain client with a 403.
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
            )
            connection.setRequestProperty("Accept", "audio/mpeg")

            if (connection.responseCode !in 200..299) return null

            connection.inputStream.use { it.readBytes() }

        } catch (_: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    /** Cuts the reply into pieces at sentence ends, then at spaces. */
    private fun split(text: String): List<String> {

        if (text.length <= MAX_CHARS) return listOf(text)

        val pieces = mutableListOf<String>()

        var remaining = text

        while (remaining.length > MAX_CHARS) {

            val window = remaining.substring(0, MAX_CHARS)

            val cut = maxOf(
                window.lastIndexOf('.').takeIf { it > 40 } ?: -1,
                window.lastIndexOf('؟').takeIf { it > 40 } ?: -1,
                window.lastIndexOf('!').takeIf { it > 40 } ?: -1,
                window.lastIndexOf('،').takeIf { it > 40 } ?: -1,
                window.lastIndexOf(' ').takeIf { it > 40 } ?: -1
            )

            val end = if (cut > 0) cut + 1 else MAX_CHARS

            pieces.add(remaining.substring(0, end).trim())

            remaining = remaining.substring(end).trim()
        }

        if (remaining.isNotBlank()) pieces.add(remaining)

        return pieces.filter { it.isNotBlank() }
    }
}
