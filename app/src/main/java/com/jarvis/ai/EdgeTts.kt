package com.jarvis.ai

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Microsoft Edge's read-aloud voice, the free endpoint the Edge browser uses.
 *
 * No key, no account, no card: it speaks Egyptian Arabic with
 * ar-EG-ShakirNeural. It needs a network connection; everything else in the
 * app works without one.
 */
object EdgeTts {

    const val SHAKIR = "ar-EG-ShakirNeural"

    const val SALMA = "ar-EG-SalmaNeural"

    private const val ENDPOINT =
        "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .build()
    }

    private fun timestamp(): String {
        val format = SimpleDateFormat(
            "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'",
            Locale.US
        )
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date())
    }

    private fun muid(): String =
        UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US)

    /** Returns MP3 bytes, or null when the endpoint refuses or times out. */
    fun synthesize(
        text: String,
        voice: String = SHAKIR,
        ratePercent: Int = 8,
        timeoutSeconds: Long = 25
    ): ByteArray? {

        val connectionId = UUID.randomUUID().toString().replace("-", "")

        val url = ENDPOINT +
            "?TrustedClientToken=" + EdgeToken.TRUSTED_CLIENT_TOKEN +
            "&Sec-MS-GEC=" + EdgeToken.secMsGec() +
            "&Sec-MS-GEC-Version=" + EdgeToken.SEC_MS_GEC_VERSION +
            "&ConnectionId=" + connectionId

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("Accept-Encoding", "gzip, deflate, br")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("User-Agent", userAgent())
            .header("Cookie", "muid=" + muid() + ";")
            .build()

        val audio = ByteArrayOutputStream()

        val done = CountDownLatch(1)

        var failed = false

        val socket = client.newWebSocket(request, object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {

                webSocket.send(configMessage())
                webSocket.send(ssmlMessage(text, voice, ratePercent))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {

                if (text.contains("Path:turn.end")) {
                    done.countDown()
                    webSocket.close(1000, null)
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {

                val data = bytes.toByteArray()

                if (data.size < 2) return

                val headerLength =
                    ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)

                if (data.size < 2 + headerLength) return

                val header = String(data, 2, headerLength, Charsets.UTF_8)

                if (header.contains("Path:audio")) {
                    audio.write(data, 2 + headerLength, data.size - 2 - headerLength)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                failed = true
                done.countDown()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                done.countDown()
            }
        })

        val finished = done.await(timeoutSeconds, TimeUnit.SECONDS)

        socket.cancel()

        if (!finished || failed) return null

        val bytes = audio.toByteArray()

        return if (bytes.isEmpty()) null else bytes
    }

    private fun userAgent(): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0"

    private fun configMessage(): String =
        "X-Timestamp:" + timestamp() + "\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{" +
            "\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"}," +
            "\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}"

    private fun ssmlMessage(text: String, voice: String, ratePercent: Int): String {

        val escaped = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        val rate = (if (ratePercent >= 0) "+" else "") + ratePercent + "%"

        return "X-RequestId:" + UUID.randomUUID().toString().replace("-", "") + "\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:" + timestamp() + "Z\r\n" +
            "Path:ssml\r\n\r\n" +
            "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='ar-EG'>" +
            "<voice name='" + voice + "'>" +
            "<prosody pitch='+0Hz' rate='" + rate + "' volume='+0%'>" +
            escaped +
            "</prosody></voice></speak>"
    }
}
