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
 *
 * The service never listens while the app itself is on screen: [MicGate] hands
 * the microphone to the activity and this service waits. Retries back off so a
 * busy or broken recognizer cannot turn into a restart storm.
 */
class JarvisWakeWordService : Service() {

    private val handler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null

    private var listening = false

    private var restartPending = false

    private var restartDelay = MIN_RESTART_DELAY

    private var pausedUntil = 0L

    private var graceStartPending = false

    private val gateListener: (Int) -> Unit = { owner ->

        handler.post {
            when (owner) {
                MicGate.OWNER_ACTIVITY -> pauseListening()
                MicGate.OWNER_NONE -> resumeListening()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        createChannel()
        startAsForeground()

        running = true

        MicGate.register(gateListener)

        // The app may already be on screen when the system recreates us.
        if (!MicGate.isActivityForeground()) {
            resumeListening()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        if (intent?.action == ACTION_STOP) {
            pauseListening()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!MicGate.isActivityForeground()) {
            resumeListening()
        }

        // Never let Android restart us on its own: a microphone foreground
        // service cannot legally start from the background on Android 14+,
        // and a sticky restart would just crash in a loop.
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {

        running = false

        MicGate.unregister(gateListener)

        handler.removeCallbacksAndMessages(null)

        stopListening()

        MicGate.release(MicGate.OWNER_SERVICE)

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

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            // Android 14+ refuses a microphone foreground service that starts
            // from the background. Better to die quietly than to loop.
            stopSelf()
        }
    }

    // ==============================
    // LISTENING LOOP
    // ==============================

    /**
     * Waits a moment before taking the microphone. Android fires onStart and
     * onStop around permission dialogs, the camera and the keyboard, so an
     * immediate grab turns into open/close churn.
     */
    private fun resumeListening() {

        if (MicGate.isActivityForeground()) return

        handler.removeCallbacks(graceStart)

        graceStartPending = true

        handler.postDelayed(graceStart, START_GRACE)
    }

    private val graceStart = Runnable {

        graceStartPending = false

        if (MicGate.isActivityForeground()) return@Runnable

        if (!MicGate.acquire(MicGate.OWNER_SERVICE)) return@Runnable

        startListening()
    }

    private fun pauseListening() {

        handler.removeCallbacks(restart)
        handler.removeCallbacks(graceStart)
        restartPending = false
        graceStartPending = false

        stopListening()

        MicGate.release(MicGate.OWNER_SERVICE)
    }

    private fun stopListening() {

        listening = false

        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun startListening() {

        if (listening || restartPending || graceStartPending) return

        val now = System.currentTimeMillis()

        if (now < pausedUntil) {
            scheduleRestart(pausedUntil - now)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelf()
            return
        }

        if (MicGate.busyFor(MicGate.OWNER_SERVICE)) return

        if (!MicGate.acquire(MicGate.OWNER_SERVICE)) return

        if (recognizer == null) {
            try {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
                    it.setRecognitionListener(listener)
                }
            } catch (e: Exception) {
                MicGate.release(MicGate.OWNER_SERVICE)
                scheduleRestart(nextBackoff())
                return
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
            MicGate.release(MicGate.OWNER_SERVICE)
            scheduleRestart(nextBackoff())
        }
    }

    private fun scheduleRestart(delay: Long = restartDelay) {

        handler.removeCallbacks(restart)

        restartPending = true

        handler.postDelayed(restart, delay)
    }

    /** Doubles the wait after a failure, up to [MAX_RESTART_DELAY]. */
    private fun nextBackoff(): Long {

        restartDelay = (restartDelay * 2).coerceAtMost(MAX_RESTART_DELAY)

        return restartDelay
    }

    private fun resetBackoff() {
        restartDelay = MIN_RESTART_DELAY
    }

    private val restart = Runnable {
        restartPending = false
        startListening()
    }

    private val listener = object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {
            resetBackoff()
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {

            listening = false

            MicGate.release(MicGate.OWNER_SERVICE)

            // No match and silence are the normal case for a wake word: retry
            // soon. Anything else is a real problem: back off.
            val quick = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

            if (quick) {
                resetBackoff()
                scheduleRestart(QUICK_RESTART_DELAY)
            } else {
                scheduleRestart(nextBackoff())
            }
        }

        override fun onResults(results: Bundle?) {

            listening = false

            MicGate.release(MicGate.OWNER_SERVICE)

            resetBackoff()

            if (!check(results)) {
                scheduleRestart(QUICK_RESTART_DELAY)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {

            if (check(partialResults)) {
                listening = false

                try {
                    recognizer?.cancel()
                } catch (_: Exception) {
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

        pausedUntil = System.currentTimeMillis() + WAKE_PAUSE

        resetBackoff()

        // Hand the microphone over before the app comes up, so the app's own
        // recognizer does not collide with ours.
        MicGate.release(MicGate.OWNER_SERVICE)

        val launch = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_WAKE, true)
        }

        try {
            startActivity(launch)
        } catch (_: Exception) {
        }

        // If the app never comes up, listen again once the pause is over. If
        // the app does come up, the gate keeps us quiet until it leaves.
        scheduleRestart(WAKE_PAUSE)
    }

    companion object {

        const val ACTION_STOP = "com.jarvis.ai.STOP_WAKE_WORD"

        /** True while the service exists, so the app does not start it twice. */
        @Volatile
        var running = false

        private const val CHANNEL_ID = "jarvis_wake_word"

        private const val NOTIFICATION_ID = 42

        /** Wait before the very first retry, and after every success. */
        private const val MIN_RESTART_DELAY = 2000L

        private const val MAX_RESTART_DELAY = 30000L

        private const val QUICK_RESTART_DELAY = 800L

        /** Quiet time after a wake so the service does not hear the app. */
        private const val WAKE_PAUSE = 6000L

        /** Settle time before the service takes the microphone. */
        private const val START_GRACE = 1200L

        fun start(context: Context) {
            try {
                val intent = Intent(context, JarvisWakeWordService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, JarvisWakeWordService::class.java))
            } catch (_: Exception) {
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
