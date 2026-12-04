package com.jarvis.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Keeps the microphone open while the app is in the background so saying
 * "هاي جارفيس" opens the app and starts a conversation.
 *
 * Android is strict about microphones: this must run as a foreground service
 * with a permanent notification, and since Android 14 a microphone foreground
 * service can only be started while the app is in the foreground. That is why
 * the service is started from the app and not from a boot receiver.
 */
class JarvisWakeWordService : Service() {

    private val handler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null

    private var listening = false

    private var restartDelay = 1500L

    private var pausedUntil = 0L

    override fun onCreate() {
        super.onCreate()

        createChannel()
        startAsForeground()
        startListening()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!listening) startListening()

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {

        handler.removeCallbacksAndMessages(null)

        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (e: Exception) {
        }

        recognizer = null
        listening = false

        super.onDestroy()
    }

    // ==============================
    // NOTIFICATION
    // ==============================

    private fun createChannel() {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return

        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "JARVIS wake word",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the microphone open for the wake word"
            setShowBadge(false)
        }

        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisWakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("JARVIS")
            .setContentText("بيسمع كلمة السر: هاي جارفيس")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(openApp)
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(
                        this,
                        android.R.drawable.ic_btn_speak_now
                    ),
                    "إيقاف",
                    stop
                ).build()
            )
            .build()
    }

    private fun startAsForeground() {

        val notification = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    // ==============================
    // LISTENING LOOP
    // ==============================

    private fun startListening() {

        if (listening) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelf()
            return
        }

        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
                it.setRecognitionListener(listener)
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }

        try {
            listening = true
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            listening = false
            scheduleRestart()
        }
    }

    private fun scheduleRestart(delay: Long = restartDelay) {

        handler.removeCallbacks(restart)

        handler.postDelayed(restart, delay)
    }

    private val restart = Runnable { startListening() }

    private val listener = object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {}

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {

            listening = false

            // No match and silence are the normal case for a wake word.
            val quick = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

            scheduleRestart(if (quick) 700L else restartDelay)
        }

        override fun onResults(results: Bundle?) {

            listening = false

            check(results)

            scheduleRestart(900L)
        }

        override fun onPartialResults(partialResults: Bundle?) {

            if (check(partialResults)) {
                listening = false
                try {
                    recognizer?.cancel()
                } catch (e: Exception) {
                }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    /** Returns true when the wake word was heard. */
    private fun check(results: Bundle?): Boolean {

        if (System.currentTimeMillis() < pausedUntil) return false

        val matches = results?.getStringArrayList(
            SpeechRecognizer.RESULTS_RECOGNITION
        ) ?: return false

        for (candidate in matches) {
            if (isWakePhrase(candidate)) {
                onWakeWord()
                return true
            }
        }

        return false
    }

    private fun onWakeWord() {

        pausedUntil = System.currentTimeMillis() + 4000L

        restartDelay = 1500L

        val launch = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_WAKE, true)
        }

        try {
            startActivity(launch)
        } catch (e: Exception) {
        }

        scheduleRestart(3500L)
    }

    companion object {

        const val ACTION_STOP = "com.jarvis.ai.STOP_WAKE_WORD"

        private const val CHANNEL_ID = "jarvis_wake_word"

        private const val NOTIFICATION_ID = 42

        fun start(context: Context) {
            try {
                val intent = Intent(context, JarvisWakeWordService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, JarvisWakeWordService::class.java))
            } catch (e: Exception) {
            }
        }

        /** Tolerant match: "هاي جارفيس", "جارفيس", "Jarvis", "جارفس". */
        fun isWakePhrase(spokenText: String): Boolean {

            val text = spokenText
                .lowercase()
                .replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ة', 'ه')
                .replace('ى', 'ي')
                .replace("ـ", "")
                .filter { it.isLetter() || it == ' ' }

            return text.contains("جارفيس") ||
                text.contains("جارفس") ||
                text.contains("جارفز") ||
                text.contains("jarvis") ||
                text.contains("jarviz")
        }
    }
}
