
package com.jarvis.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.*

enum class JarvisState {
    LISTENING,
    THINKING,
    SPEAKING,
    WAITING
}

class MainActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var textToSpeech: TextToSpeech? = null

    private val networkExecutor = Executors.newSingleThreadExecutor()

    /** Prayer times, weather and the dollar, kept off the chat's queue. */
    private val liveExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var activeConnection: HttpURLConnection? = null

    private var jarvisState by mutableStateOf(JarvisState.WAITING)

    /** Background listening is opt-in and off until he turns it on. */
    private var wakeEnabled by mutableStateOf(false)

    /** Voice entries: id ("edge:..." or "tts:<package>") and label. */
    private var ttsEngines by mutableStateOf<List<Pair<String, String>>>(emptyList())

    private var showVoicePicker by mutableStateOf(false)

    private var activeEngineLabel by mutableStateOf("")

    private var nameSpelling by mutableStateOf(VoiceSettings.DEFAULT_SPELLING)

    private var voiceRate by mutableStateOf(VoiceSettings.DEFAULT_RATE)

    /** True while a call is up: the call screen replaces the HUD. */
    private var callActive by mutableStateOf(false)

    private var callReason by mutableStateOf("")

    private var callMuted by mutableStateOf(false)

    private var callSpeaker by mutableStateOf(false)

    private var pendingCallGreeting = false

    /** How many devices are paired, for the devices row in the HUD. */
    private var deviceStatus by mutableStateOf("جهاز واحد")

    private var deviceDialogOpen by mutableStateOf(false)

    private var devicePairingCode by mutableStateOf("")

    private var deviceExplanation by mutableStateOf("")

    private var introFinished = false
    private var destroyed = false

    private var recognizerActive = false

    /** True once he actually spoke in the current recognizer session. */
    private var heardSpeechThisSession = false

    private var networkNoticeShown = false

    /** True while the background listener is really alive, for the HUD. */
    private var wakeAlive by mutableStateOf(false)

    /** The three live items on the home screen. */
    private var liveItems by mutableStateOf<List<String>>(emptyList())

    /** True between onStart and onStop: the app owns the microphone then. */
    private var activityVisible = false

    private var requestInFlight = false
    private var speechInProgress = false

    private var ttsReady = false
    private var retryDelay = 1200L
    private var utteranceCounter = 0

    private val serverUrl =
        "https://jarvis-ai-server.astrogame373.workers.dev/chat"

    // No secret is compiled into the APK. The optional Gemini key and the
    // optional voicebox URL/token are typed into the app's own settings and
    // kept on the phone, so a downloaded APK never carries a key.
    private var geminiKey by mutableStateOf("")
    private val geminiModel = BuildConfig.GEMINI_TTS_MODEL
    private val geminiVoice = BuildConfig.GEMINI_TTS_VOICE

    @Volatile
    private var geminiStatus = 0

    private var geminiWarningShown = false

    private var voiceboxUrl = ""
    private var voiceboxToken = ""
    private val voiceboxVoice = BuildConfig.VOICEBOX_VOICE

    private val voiceExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var voiceboxStatus = 0

    private var voiceboxWarningShown = false

    companion object {
        /**
         * Sent with every conversation turn so the model stops claiming it has
         * no permission: the app does have device actions, it just runs them
         * itself before the text ever reaches the server.
         */
        const val GOOGLE_TTS_ENGINE = "com.google.android.tts"

        /** Set when the wake word service brought the app up. */
        const val EXTRA_WAKE = "com.jarvis.ai.EXTRA_WAKE"

        /** Set when the call screen's Answer button opened the app. */
        const val EXTRA_CALL_ANSWER = "com.jarvis.ai.EXTRA_CALL_ANSWER"

        const val EXTRA_CALL_REASON = "com.jarvis.ai.EXTRA_CALL_REASON"

        /** The Answer button: open the app with the call already up. */
        fun callAnswerIntent(context: Context, reason: String): Intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_CALL_ANSWER, true)
                putExtra(EXTRA_CALL_REASON, reason)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }

        // Free, offline neural engines we prefer when the user installed one.
        val NEURAL_TTS_ENGINES = listOf(
            "com.k2fsa.sherpa.onnx.tts.engine"
        )

        /** How long a silence one recognizer session should wait out. */
        const val SESSION_SILENCE = 25000L

        /** Gap between sessions: short enough that nobody notices it. */
        const val SESSION_RESTART = 220L

        /** A session that never calls back is restarted after this. */
        const val SESSION_WATCHDOG = 45000L

        /** One retry when the brain's free tier says it is out of tokens. */
        const val MAX_RATE_LIMIT_RETRIES = 1

        /** How often the prayer times, weather and dollar are refreshed. */
        const val LIVE_REFRESH_MILLIS = 20L * 60L * 1000L

        const val DEVICE_CAPABILITIES_NOTE =
            "(ملاحظة: إنت جارفيس شغال جوه تطبيق على تليفون المستخدم، والتطبيق بينفذ أوامر الجهاز بنفسه: " +
                "فتح الكاميرا، الإعدادات، الواي فاي، البلوتوث، المنبه، الخرايط، يوتيوب، واتساب، " +
                "البحث، الاتصال، المتصفح، فتح أي تطبيق بالاسم، الصوت، البطارية، الوقت. " +
                "لو الطلب محتاج حاجة مش في القايمة دي، قول إنها مش مدعومة في النسخة الحالية، " +
                "ومتقولش إنك مش معاك صلاحية.)"
    }

    private val listenRunnable = Runnable {
        startListening()
    }

    private data class ServerReply(
        val text: String,
        val audioBase64: String,
        val audioMimeType: String,
        val audioError: String
    )

    private var pendingCameraCommand: String? = null

    /** The question being answered, so the turn can be remembered. */
    private var lastQuestion: String = ""

    private var geminiFailures = 0

    private var voiceSetupNoticeShown = false

    private var activeTtsEngine: String? = null

    private val cameraPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            val pending = pendingCameraCommand
            pendingCameraCommand = null

            if (granted && pending != null) {
                handleSpokenText(pending)
            } else if (!granted) {
                speakText(
                    "محتاج تسمح بالكاميرا الأول: الإعدادات، التطبيقات، JARVIS، الصلاحيات، الكاميرا."
                )
            }
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { }

    private val microphonePermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                initializeSpeechRecognizer()
                startListening()
            } else {
                showMessage(
                    "لازم تسمح لجارفيس باستخدام الميكروفون: الإعدادات، التطبيقات، JARVIS، الصلاحيات، الميكروفون."
                )
                jarvisState = JarvisState.WAITING
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val wokeByVoice = intent?.getBooleanExtra(EXTRA_WAKE, false) == true

        val answeredCall = intent?.getBooleanExtra(EXTRA_CALL_ANSWER, false) == true

        deviceStatus = DeviceLink.statusLine(this)

        devicePairingCode = DeviceLink.pairingCode(this)

        deviceExplanation = DeviceLink.pairingExplanation(this)

        wakeEnabled = WakeSettings.isEnabled(this)

        nameSpelling = VoiceSettings.nameSpelling(this)

        geminiKey = AppKeys.geminiKey(this)

        voiceboxUrl = AppKeys.voiceboxUrl(this).trimEnd('/')

        voiceboxToken = AppKeys.voiceboxToken(this)

        voiceRate = VoiceSettings.ratePercent(this)

        // Opening the app re-arms background listening after "باي جارفيس".
        if (wakeEnabled) {
            WakeSettings.setSleeping(this, false)
        }

        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK

        initializeTextToSpeech()
        warmUpVoicebox()

        if (wokeByVoice) {
            introFinished = true
            handler.post { requestStartupPermissions() }
        }

        if (answeredCall) {
            beginCall(intent?.getStringExtra(EXTRA_CALL_REASON) ?: "")
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black
                ) {

                    if (callActive) {

                        JarvisCallScreen(
                            mode = CallMode.ACTIVE,
                            caller = CallRinger.CALLER_NAME,
                            reason = callReason,
                            muted = callMuted,
                            speaker = callSpeaker,
                            onAnswer = {},
                            onDecline = { endCall() },
                            onToggleMute = { toggleCallMute() },
                            onToggleSpeaker = { toggleCallSpeaker() },
                            onEnd = { endCall() }
                        )

                    } else {

                    JarvisApp(
                        state = jarvisState,
                        wakeEnabled = wakeEnabled,
                        wakeAlive = wakeAlive,
                        liveItems = liveItems,
                        onToggleWake = {
                            toggleBackgroundListening()
                        },
                        voiceLabel = activeEngineLabel,
                        voicePickerOpen = showVoicePicker,
                        voiceEngines = ttsEngines,
                        nameSpelling = nameSpelling,
                        ratePercent = voiceRate,
                        geminiKey = geminiKey,
                        onGeminiKeyChange = { value ->
                            geminiKey = value
                            AppKeys.setGeminiKey(this, value)
                        },
                        onOpenVoicePicker = {
                            showVoicePicker = true
                        },
                        onCloseVoicePicker = {
                            showVoicePicker = false
                        },
                        onSelectVoice = { id ->
                            selectVoice(id)
                        },
                        onSpellingChange = { value ->
                            nameSpelling = value
                            VoiceSettings.setNameSpelling(this, value)
                        },
                        onCycleRate = {
                            val next = when (voiceRate) {
                                0 -> 8
                                8 -> 15
                                15 -> 25
                                else -> 0
                            }
                            voiceRate = next
                            VoiceSettings.setRatePercent(this, next)
                        },
                        onTestVoice = {
                            testVoice()
                        },
                        onIntroFinished = {
                            introFinished = true
                            requestStartupPermissions()
                        },
                        onInterrupt = {
                            interruptJarvis()
                        },
                        deviceStatus = deviceStatus,
                        devicePairingCode = devicePairingCode,
                        deviceExplanation = deviceExplanation,
                        devicesOpen = deviceDialogOpen,
                        onOpenDevices = {
                            deviceStatus = DeviceLink.statusLine(this)
                            deviceDialogOpen = true
                        },
                        onCloseDevices = {
                            deviceDialogOpen = false
                        },
                        onTestRing = {
                            testRing()
                        },
                        onOpenFirstAid = {
                            openFirstAid(null)
                        }
                    )

                    }
                }
            }
        }
    }

    override fun onStart() {

        super.onStart()

        activityVisible = true

        if (wakeEnabled) {
            WakeSettings.setSleeping(this, false)
        }

        // The app itself owns the microphone while it is on screen. The wake
        // word service stays alive but steps aside: no start/stop churn.
        MicGate.acquire(MicGate.OWNER_ACTIVITY)

        // Start the background listener here, while the app is in front.
        // Android 14+ refuses a microphone foreground service that starts from
        // the background, and the old code only started it in onStop, so on
        // this phone it never ran at all.
        maybeStartWakeWord()

        startWakeStatusTick()

        clearWakeNotification()

        refreshLiveData()

        handler.removeCallbacks(liveTick)
        handler.postDelayed(liveTick, LIVE_REFRESH_MILLIS)

        if (callActive) {

            setSpeakerphone(callSpeaker)

            if (pendingCallGreeting) {

                pendingCallGreeting = false

                handler.postDelayed({
                    if (!destroyed && callActive) {
                        speakText(
                            if (callReason.isBlank()) {
                                "أيوه يا مهند، معاك."
                            } else {
                                "أيوه يا مهند، معاك. " + callReason
                            }
                        )
                    }
                }, 700L)
            }
        }

        startListening()
    }

    override fun onStop() {

        super.onStop()

        activityVisible = false

        // Stop our own recognizer before the service takes the microphone
        // back, otherwise the two cancel each other out.
        pauseInAppListening()

        MicGate.release(MicGate.OWNER_ACTIVITY)

        stopWakeStatusTick()

        handler.removeCallbacks(liveTick)

        // The service is already running: it takes the microphone back by
        // itself once the gate is free. Starting it from here would be
        // refused on Android 14+.
    }

    override fun onNewIntent(intent: Intent) {

        super.onNewIntent(intent)

        if (intent.getBooleanExtra(EXTRA_WAKE, false)) {
            introFinished = true
            requestStartupPermissions()
        }

        if (intent.getBooleanExtra(EXTRA_CALL_ANSWER, false)) {
            beginCall(intent.getStringExtra(EXTRA_CALL_REASON) ?: "")
            introFinished = true
        }
    }

    // ==============================
    // TEXT TO SPEECH FALLBACK
    // ==============================

    private fun initializeTextToSpeech() {

        // The init callback can fire before the constructor returns, so the
        // real setup runs after this method has assigned textToSpeech.
        val listener = TextToSpeech.OnInitListener { status ->
            handler.post { onTextToSpeechReady(status) }
        }

        // Prefer a neural engine: the sherpa-onnx Arabic engine sounds far
        // better than the built-in voices, then Google's engine, then
        // whatever the phone defaults to.
        val engine = preferredTtsEngine()

        activeTtsEngine = engine

        textToSpeech = if (engine != null) {
            TextToSpeech(this, listener, engine)
        } else {
            TextToSpeech(this, listener)
        }

        refreshTtsEngines()
    }

    private fun onTextToSpeechReady(status: Int) {

        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            return
        }

        configureTextToSpeech()

        // The engine list is only complete once the engine has started.
        refreshTtsEngines()

        textToSpeech?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {

                override fun onStart(utteranceId: String?) {
                    runOnUiThread {
                        if (!destroyed) {
                            speechInProgress = true
                            jarvisState = JarvisState.SPEAKING
                        }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        finishSpeaking()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        finishSpeaking()
                    }
                }

                override fun onError(
                    utteranceId: String?,
                    errorCode: Int
                ) {
                    runOnUiThread {
                        finishSpeaking()
                    }
                }
            }
        )
    }

    private fun hasGoogleTtsEngine(): Boolean = isInstalled(GOOGLE_TTS_ENGINE)

    private fun isInstalled(packageName: String): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * The engine he picked in the voice picker. With nothing picked the app
     * uses the phone's own engine, so a neural engine that sounds wrong is
     * never forced on him.
     */
    private fun preferredTtsEngine(): String? {

        val chosen = VoiceSettings.engine(this) ?: return null

        return if (isInstalled(chosen)) chosen else null
    }

    /** The Edge voices plus everything the phone can speak with. */
    private fun refreshTtsEngines() {

        val options = mutableListOf<Pair<String, String>>(
            "edge:" + EdgeTts.SHAKIR to "شاكر — مصري (Edge)",
            "edge:" + EdgeTts.SALMA to "سلمى — مصرية (Edge)",
            "google:" to "جوجل — عربي مجاني (بدون مفتاح)",
            "tts:" to "صوت الجهاز (الافتراضي)"
        )

        try {
            val installed = textToSpeech?.engines ?: emptyList()

            for (engine in installed) {
                val name = engine.name ?: continue
                val label = engine.label?.toString()?.takeIf { it.isNotBlank() } ?: name
                if (options.any { it.first == "tts:" + name }) continue
                options.add("tts:" + name to label)
            }
        } catch (_: Exception) {
        }

        ttsEngines = options

        val edgeVoice = VoiceSettings.edgeVoice(this)

        activeEngineLabel = when (VoiceSettings.provider(this)) {

            VoiceSettings.PROVIDER_GOOGLE -> "جوجل — عربي"

            VoiceSettings.PROVIDER_EDGE -> if (edgeVoice == EdgeTts.SALMA) {
                "سلمى — Edge"
            } else {
                "شاكر — Edge"
            }

            else -> {
                val chosen = VoiceSettings.engine(this)
                options.firstOrNull { it.first == "tts:" + (chosen ?: "") }?.second
                    ?: "صوت الجهاز"
            }
        }
    }

    /** Applies a pick from the voice dialog: an Edge voice or a phone engine. */
    private fun selectVoice(id: String) {

        if (id.startsWith("edge:")) {
            VoiceSettings.setProvider(this, VoiceSettings.PROVIDER_EDGE)
            VoiceSettings.setEdgeVoice(this, id.removePrefix("edge:"))
        } else if (id.startsWith("google:")) {
            VoiceSettings.setProvider(this, VoiceSettings.PROVIDER_GOOGLE)
        } else {
            VoiceSettings.setProvider(this, VoiceSettings.PROVIDER_DEVICE)
            val packageName = id.removePrefix("tts:").takeIf { it.isNotBlank() }
            VoiceSettings.setEngine(this, packageName)
            applyLocalEngine(packageName)
        }

        refreshTtsEngines()

        showVoicePicker = false

        handler.postDelayed({ testVoice() }, 700)
    }

    /** Rebuilds the phone speech engine in place. */
    private fun applyLocalEngine(packageName: String?) {

        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        } catch (_: Exception) {
        }

        textToSpeech = null
        ttsReady = false

        activeTtsEngine = packageName

        initializeTextToSpeech()
    }

    /** Speaks a short sample with whatever is selected right now. */
    private fun testVoice() {

        val sample = "أهلاً يا مهندس، أنا جارفيس. الصوت ده تجربة."

        when (VoiceSettings.provider(this)) {

            VoiceSettings.PROVIDER_GOOGLE -> {
                requestGoogleAudio(sample)
                return
            }

            VoiceSettings.PROVIDER_DEVICE -> {
                speakFallback(sample)
                return
            }
        }

        val edgeVoice = VoiceSettings.edgeVoice(this)

        if (edgeVoice != null) {
            requestEdgeAudio(sample, edgeVoice)
        } else {
            speakFallback(sample)
        }
    }

    /** The Egyptian Edge voice: online only, silent rather than robotic. */
    private fun requestEdgeAudio(text: String, voice: String) {

        voiceExecutor.execute {

            val spoken = SpeechText.forSpeech(
                text,
                VoiceSettings.nameSpelling(this)
            )

            val audio = EdgeTts.synthesize(
                spoken,
                voice,
                VoiceSettings.ratePercent(this)
            )

            runOnUiThread {

                if (destroyed) return@runOnUiThread

                if (audio != null && audio.isNotEmpty()) {
                    playJarvisAudio(audio, "audio/mpeg", text)
                } else {
                    // Offline, or the endpoint refused. The phone's own voice
                    // is what he called robotic, so show the words instead.
                    if (geminiKey.isNotBlank() && geminiFailures < 2) {
                        requestGeminiAudio(text)
                    } else {
                        speechInProgress = false
                        showMessage(text)
                        finishSpeaking()
                    }
                }
            }
        }
    }

    /** Arabic first, then the best available ar voice on the device. */
    private fun configureTextToSpeech() {

        val tts = textToSpeech ?: return

        var result = tts.setLanguage(Locale("ar", "EG"))

        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            result = tts.setLanguage(Locale("ar"))
        }

        ttsReady =
            result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED

        try {
            val arabicVoices = tts.voices?.filter { it.locale.language == "ar" }

            val preferred = arabicVoices?.firstOrNull {
                it.locale.country.equals("EG", ignoreCase = true) &&
                    !it.isNetworkConnectionRequired
            } ?: arabicVoices?.firstOrNull {
                it.locale.country.equals("EG", ignoreCase = true)
            } ?: arabicVoices?.firstOrNull {
                it.locale.country.equals("SA", ignoreCase = true)
            }

            if (preferred != null) {
                tts.voice = preferred
            }
        } catch (e: Exception) {
            // Keep the language default.
        }

        tts.setSpeechRate(0.98f)
        tts.setPitch(1.0f)

        announceVoiceSetupIfNeeded()
    }

    /**
     * Once per launch: if the phone is stuck on a basic voice, say how to get
     * a natural Arabic one. The app never installs anything by itself.
     */
    private fun announceVoiceSetupIfNeeded() {

        if (voiceSetupNoticeShown) return

        val engine = activeTtsEngine ?: ""

        val hasNeural = NEURAL_TTS_ENGINES.any { it == engine }
        val hasArabicVoice = try {
            textToSpeech?.voices?.any { voice ->
                voice.locale.language == "ar" &&
                    voice.locale.country.equals("EG", ignoreCase = true)
            } == true
        } catch (e: Exception) {
            false
        }

        if (hasNeural || hasArabicVoice) return

        voiceSetupNoticeShown = true

        showMessage(
            "صوت الأندرويد الحالي مش فيه عربي مصري. نزّل محرك الصوت المجاني (sherpa-onnx) أو نزّل بيانات صوت العربي من إعدادات الصوت."
        )
    }

    private fun speakFallback(text: String) {

        if (text.isBlank()) {
            showMessage("السيرفر لم يرجع ردًا صوتيًا أو نصيًا.")
            finishSpeaking()
            return
        }

        stopMediaPlayer()

        if (!ttsReady || textToSpeech == null) {
            showMessage(text)
            finishSpeaking()
            return
        }

        try {
            speechInProgress = true
            jarvisState = JarvisState.SPEAKING

            utteranceCounter++

            val utteranceId = "jarvis_$utteranceCounter"

            // An Arabic engine reads "JARVIS" as "دجارفيس": hand it Arabic
            // letters instead.
            val result = textToSpeech?.speak(
                SpeechText.forSpeech(text, VoiceSettings.nameSpelling(this)),
                TextToSpeech.QUEUE_FLUSH,
                null,
                utteranceId
            )

            if (result == TextToSpeech.ERROR) {
                speechInProgress = false
                showMessage(text)
                finishSpeaking()
            }

        } catch (e: Exception) {
            speechInProgress = false
            showMessage(text)
            finishSpeaking()
        }
    }

    // ==============================
    // MICROPHONE PERMISSION
    // ==============================

    private fun requestStartupPermissions() {

        checkMicrophonePermission()

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )
        }
    }

    /** The switch in the HUD. Off by default: no background microphone at all. */
    private fun toggleBackgroundListening() {

        wakeEnabled = !wakeEnabled

        WakeSettings.setEnabled(this, wakeEnabled)

        if (wakeEnabled) {

            WakeSettings.setSleeping(this, false)

            JarvisWakeWordService.start(this)

            refreshWakeAlive()

            requestBackgroundPermissions()

            speakText(
                "الاستماع في الخلفية اتفتح. لو لسه مش شغال، لازم تسمح لجارفيس " +
                    "إنه يشتغل في الخلفية ومن غير توفير طاقة. " +
                    "قول هاي جارفيس عشان أنادي، وباي جارفيس عشان أقفله."
            )
        } else {

            JarvisWakeWordService.stop(this)

            refreshWakeAlive()

            speakText("قفلت الاستماع في الخلفية. الميكروفون مش هيشتغل غير والتطبيق مفتوح.")
        }
    }

    /** "باي جارفيس" said to the app itself: same as the switch, minus the mic. */
    private fun sleepBackgroundListening() {

        WakeSettings.setSleeping(this, true)

        JarvisWakeWordService.stop(this)

        speakText("ماشي، قفلت الميكروفون في الخلفية. افتح التطبيق لو عايز أشغل تاني.")
    }

    /**
     * Runs the wake word listener for as long as the microphone is allowed.
     * Android 14+ only lets a microphone foreground service start while the
     * app is in front, which is why this is called from the app itself.
     */
    private fun maybeStartWakeWord() {

        if (!WakeSettings.shouldListen(this)) return

        if (JarvisWakeWordService.running) return

        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            JarvisWakeWordService.start(this)
        }
    }

    /** Opens the first-aid reference, on the case he asked about. */
    private fun openFirstAid(caseId: String?) {

        try {
            startActivity(
                Intent(this, FirstAidActivity::class.java)
                    .putExtra(FirstAidActivity.EXTRA_CASE_ID, caseId)
            )
        } catch (_: Exception) {
        }
    }

    private val liveTick = object : Runnable {
        override fun run() {
            refreshLiveData()
            handler.postDelayed(this, LIVE_REFRESH_MILLIS)
        }
    }

    /** Fetches the live numbers and puts them on the screen. */
    private fun refreshLiveData() {

        liveExecutor.execute {

            val snapshot = try {
                LiveData.refresh(this)
            } catch (_: Exception) {
                LiveData.cached(this)
            }

            val items = LiveData.strip(snapshot)

            runOnUiThread {
                if (!destroyed) {
                    liveItems = items
                }
            }
        }
    }

    /** Reads whether the background listener is really beating. */
    private fun refreshWakeAlive() {
        wakeAlive = wakeEnabled && WakeStatus.isAlive(this)
    }

    private val wakeStatusTick = object : Runnable {
        override fun run() {
            refreshWakeAlive()
            handler.postDelayed(this, 5000L)
        }
    }

    private fun startWakeStatusTick() {
        refreshWakeAlive()
        handler.removeCallbacks(wakeStatusTick)
        handler.postDelayed(wakeStatusTick, 5000L)
    }

    private fun stopWakeStatusTick() {
        handler.removeCallbacks(wakeStatusTick)
    }

    private fun clearWakeNotification() {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE)
                as? android.app.NotificationManager
            manager?.cancel(JarvisWakeWordService.WAKE_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    /**
     * The two things ColorOS needs before a background microphone survives:
     * the battery optimizer has to leave the app alone, and (on many phones)
     * the app needs "display over other apps" before it may bring itself to
     * the front when it hears the wake word.
     */
    private fun requestBackgroundPermissions() {

        try {
            val power = getSystemService(Context.POWER_SERVICE)
                as? android.os.PowerManager

            if (power?.isIgnoringBatteryOptimizations(packageName) != true) {
                startActivity(
                    Intent(
                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:" + packageName)
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        } catch (_: Exception) {
        }

        try {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + packageName)
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun checkMicrophonePermission() {

        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            initializeSpeechRecognizer()
            startListening()
        } else {
            microphonePermissionLauncher.launch(
                Manifest.permission.RECORD_AUDIO
            )
        }
    }

    // ==============================
    // SPEECH RECOGNIZER
    // ==============================

    /**
     * One recognizer, reused.
     *
     * The system recognizer is a one-shot session: it ends after a stretch of
     * silence and has to be asked again. The app does ask again, but nothing
     * about the interface changes when it does: the session boundary is
     * invisible, the state stays LISTENING, and the next session starts in a
     * couple of hundred milliseconds. The old loop flipped the state to
     * "waiting" on every silence and then waited half a second to two seconds,
     * which is what looked like the microphone opening and closing by itself.
     */
    private fun initializeSpeechRecognizer() {

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showMessage("خدمة التعرف على الكلام غير متاحة على الجهاز.")
            return
        }

        if (speechRecognizer != null) return

        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(recognitionListener)
        } catch (e: Exception) {
            speechRecognizer = null
            recognizerActive = false
            showMessage("تعذر تشغيل خدمة الميكروفون.")
            scheduleListening(2000L)
        }
    }

    /** Rebuilds the recognizer after the service reported it is unusable. */
    private fun recreateSpeechRecognizer() {

        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }

        speechRecognizer = null
        recognizerActive = false

        initializeSpeechRecognizer()
    }

    private val recognitionListener = object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {
            if (destroyed) return
            heardSpeechThisSession = false
            jarvisState = JarvisState.LISTENING
        }

        override fun onBeginningOfSpeech() {
            if (destroyed) return
            heardSpeechThisSession = true
            jarvisState = JarvisState.LISTENING
        }

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            if (destroyed) return
            // A pause is not an answer. Only show "thinking" when he actually
            // said something, otherwise the interface flickers on every
            // silence.
            if (heardSpeechThisSession) {
                jarvisState = JarvisState.THINKING
            }
        }

        override fun onError(error: Int) {

            recognizerActive = false
            handler.removeCallbacks(sessionWatchdog)

            if (destroyed) return

            // A reply is on its way: the loop resumes when it finishes.
            if (requestInFlight || speechInProgress) return

            if (callActive && callMuted) return

            when (error) {

                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    // The normal end of a quiet session, not a failure.
                    jarvisState = JarvisState.LISTENING
                    scheduleListening(SESSION_RESTART)
                }

                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_CLIENT -> {
                    jarvisState = JarvisState.LISTENING
                    recreateSpeechRecognizer()
                    scheduleListening(SESSION_RESTART * 2)
                }

                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    jarvisState = JarvisState.WAITING
                    microphonePermissionLauncher.launch(
                        Manifest.permission.RECORD_AUDIO
                    )
                }

                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    jarvisState = JarvisState.LISTENING
                    if (!networkNoticeShown) {
                        networkNoticeShown = true
                        showMessage(
                            "التعرف على الكلام محتاج نت عشان يفهم العربي."
                        )
                    }
                    scheduleListening(1500L)
                }

                else -> {
                    jarvisState = JarvisState.LISTENING
                    scheduleListening(600L)
                }
            }
        }

        override fun onResults(results: Bundle?) {

            recognizerActive = false
            handler.removeCallbacks(sessionWatchdog)

            if (destroyed) return

            val matches = results?.getStringArrayList(
                SpeechRecognizer.RESULTS_RECOGNITION
            )

            val spokenText = matches?.firstOrNull()?.trim()

            if (spokenText.isNullOrBlank()) {
                // Nothing understood: stay in the same loop instead of
                // stopping and starting.
                if (!requestInFlight && !speechInProgress) {
                    jarvisState = JarvisState.LISTENING
                    scheduleListening(SESSION_RESTART)
                }
                return
            }

            if (
                JarvisActionRouter.wantsCamera(spokenText) &&
                checkSelfPermission(Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                pendingCameraCommand = spokenText
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                return
            }

            handleSpokenText(spokenText)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            // Hearing anything at all is enough to know the session is live.
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()

            if (!partial.isNullOrBlank()) {
                heardSpeechThisSession = true
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    /**
     * A session that never calls back would leave the app deaf until it is
     * reopened, so a silent session is cancelled and started again.
     */
    private val sessionWatchdog = Runnable {

        // Runnable { } is a lambda, so a bare return is not allowed here.
        if (!recognizerActive) return@Runnable

        recognizerActive = false

        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }

        jarvisState = JarvisState.LISTENING

        scheduleListening(SESSION_RESTART)
    }

    /**
     * One long session instead of a two second one: the silence windows keep
     * the recognizer open through the pauses inside a sentence.
     */
    private fun recognizerIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {

            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )

            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")

            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG")

            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)

            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                SESSION_SILENCE
            )

            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                SESSION_SILENCE
            )

            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                1200L
            )
        }

    // ==============================
    // START LISTENING
    // ==============================

    private fun startListening() {

        if (destroyed || !introFinished) return

        // Only the visible app listens; in the background the wake word
        // service owns the microphone.
        if (!activityVisible) return

        // A muted call is still a call: the microphone stays closed.
        if (callActive && callMuted) return

        if (MicGate.busyFor(MicGate.OWNER_ACTIVITY)) return

        MicGate.acquire(MicGate.OWNER_ACTIVITY)

        if (
            requestInFlight ||
            speechInProgress ||
            recognizerActive
        ) return

        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        if (speechRecognizer == null) {
            initializeSpeechRecognizer()
        }

        val recognizer = speechRecognizer ?: return

        try {

            handler.removeCallbacks(listenRunnable)
            handler.removeCallbacks(sessionWatchdog)

            recognizerActive = true
            heardSpeechThisSession = false

            // Keep the interface honest: the session is live from here.
            jarvisState = JarvisState.LISTENING

            handler.postDelayed(sessionWatchdog, SESSION_WATCHDOG)

            recognizer.startListening(recognizerIntent())

        } catch (e: Exception) {

            recognizerActive = false
            handler.removeCallbacks(sessionWatchdog)
            jarvisState = JarvisState.LISTENING
            scheduleListening(400L)
        }
    }

    /**
     * Drops our own listener without asking for it again. Used when the app
     * goes to the background and the wake word service takes over.
     */
    private fun pauseInAppListening() {

        handler.removeCallbacks(listenRunnable)

        recognizerActive = false

        // Destroy it rather than leave it parked: while the app is in the
        // background the only recognizer in the process belongs to the wake
        // word service.
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }

        speechRecognizer = null

        if (!requestInFlight && !speechInProgress) {
            jarvisState = JarvisState.WAITING
        }
    }

    /** Routes one spoken command, or sends it to the server. */
    private fun handleSpokenText(spokenText: String) {

        if (WakePhrases.isSleep(spokenText)) {
            sleepBackgroundListening()
            return
        }

        // First aid is answered on the phone and opened on screen: it must
        // work with no network and no model.
        val firstAidCase = FirstAid.match(spokenText)

        if (firstAidCase != null) {
            openFirstAid(firstAidCase.id)
            speakText(FirstAid.spoken(firstAidCase))
            return
        }

        // "افتكر إن ..." and "إنت فاكر إيه" are answered here, on the phone.
        val memoryReply = Memory.handle(
            this,
            JarvisActionRouter.normalize(spokenText),
            spokenText
        )

        if (memoryReply != null) {
            speakText(memoryReply)
            return
        }

        // Prayer times, the weather and the dollar are answered from their own
        // sources, so the spoken answer matches what the screen shows and the
        // model is not asked to remember a number.
        if (LiveAnswers.matches(spokenText)) {

            jarvisState = JarvisState.THINKING

            liveExecutor.execute {

                val answer = try {
                    LiveAnswers.answer(this, spokenText)
                } catch (_: Exception) {
                    ""
                }

                runOnUiThread {

                    if (destroyed) return@runOnUiThread

                    if (answer.isBlank()) {
                        sendToServer(spokenText + "\n\n" + DEVICE_CAPABILITIES_NOTE)
                    } else {
                        speakText(answer)
                    }
                }
            }

            return
        }

        val actionReply = JarvisActionRouter.handle(
            this,
            spokenText
        )

        if (actionReply != null) {
            // The phone did it. Confirm right away, even with no network.
            speakText(actionReply)
        } else {

            lastQuestion = spokenText

            sendToServer(
                spokenText +
                    "\n\n" + DEVICE_CAPABILITIES_NOTE +
                    "\n\n" + Memory.promptBlock(this)
            )
        }
    }

    private fun scheduleListening(delayMillis: Long) {

        if (destroyed || !introFinished || !activityVisible) return

        handler.removeCallbacks(listenRunnable)

        handler.postDelayed(
            listenRunnable,
            delayMillis
        )
    }

    // ==============================
    // SERVER COMMUNICATION
    // ==============================

    private data class HttpOutcome(
        val code: Int,
        val body: String,
        val failure: String?
    )

    /** One POST to the brain, with the response body kept for the error text. */
    private fun postChat(requestBody: String): HttpOutcome {

        var connection: HttpURLConnection? = null

        return try {

            connection = URL(serverUrl).openConnection() as HttpURLConnection

            activeConnection = connection

            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 60000
            connection.doOutput = true
            connection.doInput = true
            connection.useCaches = false

            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )

            connection.setRequestProperty("Accept", "application/json")

            connection.outputStream.use { output ->
                output.write(requestBody.toByteArray(Charsets.UTF_8))
                output.flush()
            }

            val code = connection.responseCode

            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val body = stream
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: ""

            HttpOutcome(code, body, null)

        } catch (e: Exception) {

            HttpOutcome(0, "", e.message ?: "حدث خطأ غير معروف أثناء الاتصال.")

        } finally {

            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }

            if (activeConnection === connection) {
                activeConnection = null
            }
        }
    }

    /**
     * The brain runs on a free model tier with a tokens-per-minute cap, so a
     * few turns in the same minute come back as a rate limit. The reply names
     * how long the window is, so the app waits that long and asks once more
     * instead of telling him the server failed.
     */
    private fun rateLimitWaitSeconds(body: String): Int? {

        val limited = body.contains("Rate limit", ignoreCase = true) ||
            body.contains("try again in", ignoreCase = true) ||
            body.contains("tokens per minute", ignoreCase = true)

        if (!limited) return null

        val match = Regex(
            "try again in ([0-9]+(?:\\.[0-9]+)?)s",
            RegexOption.IGNORE_CASE
        ).find(body)

        val seconds = match?.groupValues?.get(1)?.toDoubleOrNull()?.toInt() ?: 15

        return seconds.coerceIn(3, 30)
    }

    /** A short Egyptian sentence instead of an HTTP code. */
    private fun friendlyServerError(code: Int, body: String): String {

        if (rateLimitWaitSeconds(body) != null) {
            return "السيرفر مزحوم دلوقتي. استنى نص دقيقة وجرب تاني."
        }

        return when {
            code >= 500 -> "السيرفر واقع دلوقتي (HTTP $code). جرب تاني بعد شوية."
            code == 401 || code == 403 -> "السيرفر رافض الطلب (HTTP $code)."
            code == 0 -> "مفيش نت."
            else -> "خطأ من السيرفر: HTTP $code"
        }
    }

    private fun sendToServer(text: String) {

        if (destroyed || requestInFlight) return

        requestInFlight = true
        recognizerActive = false

        handler.removeCallbacks(listenRunnable)

        jarvisState = JarvisState.THINKING

        networkExecutor.execute {

            val requestBody = JSONObject()
                .put("text", text)
                .toString()

            var attempt = 0
            var errorMessage = "حدث خطأ غير معروف أثناء الاتصال."

            while (attempt <= MAX_RATE_LIMIT_RETRIES) {

                val outcome = postChat(requestBody)

                if (outcome.failure != null) {
                    errorMessage = outcome.failure
                    break
                }

                if (outcome.code in 200..299) {

                    try {

                        val json = JSONObject(outcome.body)

                        if (!json.optBoolean("success", false)) {
                            throw Exception(
                                json.optString(
                                    "error",
                                    "السيرفر لم يستطع تنفيذ الطلب."
                                )
                            )
                        }

                        val reply = ServerReply(
                            text = json.optString("reply", ""),
                            audioBase64 = json.optString("audioBase64", ""),
                            audioMimeType = json.optString(
                                "audioMimeType",
                                json.optString("mimeType", "audio/mpeg")
                            ),
                            audioError = json.optString("audioError", "")
                        )

                        runOnUiThread {

                            if (destroyed) return@runOnUiThread

                            requestInFlight = false
                            retryDelay = 1200L

                            handleServerReply(reply)
                        }

                        return@execute

                    } catch (e: Exception) {
                        errorMessage = e.message ?: errorMessage
                        break
                    }
                }

                val waitSeconds = rateLimitWaitSeconds(outcome.body)

                if (waitSeconds != null && attempt < MAX_RATE_LIMIT_RETRIES) {

                    attempt++

                    runOnUiThread {
                        if (!destroyed) {
                            showMessage(
                                "السيرفر مزحوم شوية، هستنى " +
                                    waitSeconds + " ثانية وأجرب تاني."
                            )
                        }
                    }

                    try {
                        Thread.sleep(waitSeconds * 1000L)
                    } catch (_: InterruptedException) {
                    }

                    continue
                }

                errorMessage = friendlyServerError(outcome.code, outcome.body)

                break
            }

            runOnUiThread {

                if (destroyed) return@runOnUiThread

                requestInFlight = false

                jarvisState = JarvisState.WAITING

                showMessage("تعذر الاتصال بجارفيس: $errorMessage")

                scheduleListening(1800L)
            }
        }
    }

    // ==============================
    // HANDLE SERVER RESPONSE
    // ==============================

    private fun handleServerReply(reply: ServerReply) {

        if (reply.text.isNotBlank() && lastQuestion.isNotBlank()) {
            Memory.addTurn(this, lastQuestion, reply.text)
        }

        if (reply.audioBase64.isNotBlank()) {

            try {

                val audioBytes = Base64.decode(
                    reply.audioBase64,
                    Base64.DEFAULT
                )

                if (audioBytes.isNotEmpty()) {
                    playJarvisAudio(
                        audioBytes,
                        reply.audioMimeType,
                        reply.text
                    )
                    return
                }

            } catch (e: Exception) {
                // Fall through to the free voice.
            }
        }

        speakText(reply.text)
    }

    // ==============================
    // VOICE OUT: ELEVENLABS -> GEMINI -> VOICEBOX -> ANDROID TTS
    // ==============================

    /**
     * Speaks text with the first configured natural voice: Gemini TTS, then a
     * voicebox Edge-TTS service, then Android's own TTS.
     */
    private fun speakText(text: String) {

        if (text.isBlank()) {
            showMessage("السيرفر لم يرجع ردًا.")
            finishSpeaking()
            return
        }

        // The voice he picked. Google's free read-aloud is the second free
        // source; the phone's own engine is only used when he asked for it.
        when (VoiceSettings.provider(this)) {

            VoiceSettings.PROVIDER_GOOGLE -> {
                requestGoogleAudio(text)
                return
            }

            VoiceSettings.PROVIDER_DEVICE -> {
                speakFallback(text)
                return
            }
        }

        val edgeVoice = VoiceSettings.edgeVoice(this)

        if (edgeVoice != null) {
            requestEdgeAudio(text, edgeVoice)
            return
        }

        if (geminiKey.isNotBlank() && geminiFailures < 2) {
            requestGeminiAudio(text)
            return
        }

        if (hasVoicebox()) {
            requestVoiceboxAudio(text)
            return
        }

        speakFallback(text)
    }

    private fun hasVoicebox(): Boolean =
        voiceboxUrl.isNotBlank() && voiceboxToken.isNotBlank()

    // ==============================
    // GEMINI TTS
    // ==============================

    private fun requestGeminiAudio(text: String) {

        voiceExecutor.execute {

            val audio = fetchGeminiAudio(text)

            runOnUiThread {

                if (destroyed) return@runOnUiThread

                if (audio != null && audio.isNotEmpty()) {
                    playJarvisAudio(audio, "audio/wav", text)
                } else {
                    geminiFailures++

                    if (!geminiWarningShown && geminiStatus != 0) {
                        geminiWarningShown = true
                        showMessage(
                            "صوت Gemini مش شغال (HTTP $geminiStatus) - هستخدم صوت الأندرويد."
                        )
                    }

                    if (hasVoicebox()) {
                        requestVoiceboxAudio(text)
                    } else {
                        speakFallback(text)
                    }
                }
            }
        }
    }

    private fun fetchGeminiAudio(text: String): ByteArray? {
        return fetchGeminiInteraction(text) ?: fetchGeminiGenerateContent(text)
    }

    /** Interactions API: unary replies come back as a complete WAV. */
    private fun fetchGeminiInteraction(text: String): ByteArray? {

        val body = JSONObject()
            .put("model", geminiModel)
            .put(
                "input",
                JSONArray().put(
                    JSONObject()
                        .put("type", "user_input")
                        .put(
                            "content",
                            JSONArray().put(
                                JSONObject()
                                    .put("type", "text")
                                    .put("text", text.take(2000))
                            )
                        )
                )
            )
            .put("response_format", JSONObject().put("type", "audio"))
            .put(
                "generation_config",
                JSONObject().put(
                    "speech_config",
                    JSONArray().put(JSONObject().put("voice", geminiVoice))
                )
            )
            .toString()

        val response = postGemini(
            "https://generativelanguage.googleapis.com/v1beta/interactions",
            body
        ) ?: return null

        val steps = JSONObject(response).optJSONArray("steps") ?: return null

        for (i in 0 until steps.length()) {
            val contents = steps.optJSONObject(i)?.optJSONArray("content") ?: continue
            for (j in 0 until contents.length()) {
                val data = contents.optJSONObject(j)?.optString("data", "") ?: ""
                if (data.isNotBlank()) return Base64.decode(data, Base64.DEFAULT)
            }
        }

        return null
    }

    /** Fallback: generateContent returns raw 24 kHz PCM, wrapped here. */
    private fun fetchGeminiGenerateContent(text: String): ByteArray? {

        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", text.take(2000)))
                    )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", geminiVoice)
                            )
                        )
                    )
            )
            .toString()

        val response = postGemini(
            "https://generativelanguage.googleapis.com/v1beta/models/$geminiModel:generateContent",
            body
        ) ?: return null

        val candidates = JSONObject(response).optJSONArray("candidates") ?: return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return null

        for (i in 0 until parts.length()) {
            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
            val data = inline.optString("data", "")
            if (data.isBlank()) continue

            val pcm = Base64.decode(data, Base64.DEFAULT)
            val mimeType = inline.optString("mimeType", "")

            return if (mimeType.contains("wav", ignoreCase = true)) {
                pcm
            } else {
                wrapPcmAsWav(pcm, 24000)
            }
        }

        return null
    }

    private fun postGemini(url: String, body: String): String? {

        var connection: HttpURLConnection? = null

        return try {
            connection = URL(url).openConnection() as HttpURLConnection

            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 45000
            connection.doOutput = true
            connection.useCaches = false

            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.setRequestProperty("x-goog-api-key", geminiKey)

            connection.outputStream.use { output ->
                output.write(body.toByteArray(Charsets.UTF_8))
                output.flush()
            }

            geminiStatus = connection.responseCode

            if (geminiStatus !in 200..299) return null

            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    /** 44-byte RIFF header so MediaPlayer can play raw PCM. */
    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int): ByteArray {

        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8

        val header = java.nio.ByteBuffer.allocate(44)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)

        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + pcm.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcm.size)

        return header.array() + pcm
    }

    private fun requestVoiceboxAudio(text: String) {

        voiceExecutor.execute {

            val audioBytes = fetchVoiceboxAudio(text)

            runOnUiThread {

                if (destroyed) return@runOnUiThread

                if (audioBytes != null && audioBytes.isNotEmpty()) {
                    playJarvisAudio(audioBytes, "audio/mpeg", text)
                } else {
                    if (!voiceboxWarningShown && voiceboxStatus in listOf(401, 503)) {
                        voiceboxWarningShown = true
                        showMessage(
                            "صوت voicebox مش متظبط (HTTP $voiceboxStatus) - هستخدم صوت الأندرويد."
                        )
                    }
                    speakFallback(text)
                }
            }
        }
    }

    private fun fetchVoiceboxAudio(text: String): ByteArray? {

        var connection: HttpURLConnection? = null

        return try {

            connection =
                URL("$voiceboxUrl/speak").openConnection() as HttpURLConnection

            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 45000
            connection.doOutput = true
            connection.useCaches = false

            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )

            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("x-api-key", voiceboxToken)

            val requestBody = JSONObject()
                .put("text", text.take(2000))
                .put("voice", voiceboxVoice)
                .put("speed", 1.0)
                .put("format", "base64")
                .toString()

            connection.outputStream.use { output ->
                output.write(requestBody.toByteArray(Charsets.UTF_8))
                output.flush()
            }

            voiceboxStatus = connection.responseCode

            if (voiceboxStatus !in 200..299) return null

            val response = connection.inputStream
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }

            val audio = JSONObject(response).optString("audio", "")

            if (audio.isBlank()) null
            else Base64.decode(audio, Base64.DEFAULT)

        } catch (e: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    /** Render's free tier sleeps; a ping at launch makes the first reply fast. */
    private fun warmUpVoicebox() {

        if (voiceboxUrl.isBlank() || voiceboxToken.isBlank()) return

        voiceExecutor.execute {
            try {
                val connection =
                    URL("$voiceboxUrl/health").openConnection() as HttpURLConnection

                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.inputStream.close()
                connection.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    // ==============================
    // AUDIO MIME TYPE
    // ==============================

    private fun getAudioExtension(mimeType: String): String {

        return when (mimeType.lowercase(Locale.ROOT)) {

            "audio/mpeg",
            "audio/mp3" -> "mp3"

            "audio/wav",
            "audio/x-wav" -> "wav"

            "audio/ogg",
            "application/ogg" -> "ogg"

            "audio/mp4",
            "audio/m4a",
            "audio/x-m4a" -> "m4a"

            "audio/aac" -> "aac"

            "audio/3gpp" -> "3gp"

            else -> "audio"
        }
    }

    // ==============================
    // PLAY SERVER AUDIO
    // ==============================

    private fun playJarvisAudio(
        audioBytes: ByteArray,
        mimeType: String,
        fallbackText: String
    ) {

        if (destroyed) return

        try {

            stopMediaPlayer()

            textToSpeech?.stop()

            val extension = getAudioExtension(mimeType)

            val audioFile = File(
                cacheDir,
                "jarvis_reply.$extension"
            )

            audioFile.writeBytes(audioBytes)

            val player = MediaPlayer()

            mediaPlayer = player

            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_SPEECH
                    )
                    .build()
            )

            player.setDataSource(audioFile.absolutePath)

            player.setOnPreparedListener { preparedPlayer ->

                if (destroyed) {
                    preparedPlayer.release()
                    return@setOnPreparedListener
                }

                speechInProgress = true
                jarvisState = JarvisState.SPEAKING

                preparedPlayer.start()
            }

            player.setOnCompletionListener { completedPlayer ->

                completedPlayer.release()

                if (mediaPlayer === completedPlayer) {
                    mediaPlayer = null
                }

                finishSpeaking()
            }

            player.setOnErrorListener { failedPlayer, what, extra ->

                failedPlayer.release()

                if (mediaPlayer === failedPlayer) {
                    mediaPlayer = null
                }

                speechInProgress = false

                if (!destroyed) {
                    showMessage(
                        "خطأ تشغيل صوت جارفيس: what=$what extra=$extra"
                    )
                    speakFallback(fallbackText)
                }

                true
            }

            player.prepareAsync()

        } catch (e: Exception) {

            stopMediaPlayer()

            if (!destroyed) {
                showMessage(
                    "تعذر تشغيل صوت جارفيس: ${e.message ?: "خطأ غير معروف"}"
                )
                speakFallback(fallbackText)
            }
        }
    }

    // ==============================
    // FINISH SPEAKING
    // ==============================

    private fun finishSpeaking() {

        if (destroyed) return

        speechInProgress = false

        jarvisState = JarvisState.WAITING

        // Back into the loop quickly: the microphone should feel continuous.
        scheduleListening(250L)
    }

    // ==============================
    // STOP AUDIO
    // ==============================

    private fun stopMediaPlayer() {

        try {
            mediaPlayer?.setOnCompletionListener(null)
            mediaPlayer?.setOnErrorListener(null)
            mediaPlayer?.setOnPreparedListener(null)
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }

        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }

        mediaPlayer = null
    }

    // ==============================
    // INTERRUPT JARVIS
    // ==============================

    private fun interruptJarvis() {

        if (destroyed) return

        handler.removeCallbacks(listenRunnable)

        speechInProgress = false

        stopMediaPlayer()

        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }

        jarvisState = JarvisState.WAITING

        scheduleListening(400L)
    }

    // ==============================
    // THE CALL
    // ==============================

    /**
     * Starts a call that was answered on the call screen: the call layout
     * takes over and the voice loop starts with a greeting.
     */
    private fun beginCall(reason: String) {

        callActive = true
        callReason = reason
        callMuted = false
        callSpeaker = false
        pendingCallGreeting = true
        introFinished = true

        requestStartupPermissions()
    }

    private fun endCall() {

        callActive = false
        callMuted = false
        callReason = ""

        setSpeakerphone(false)

        CallRinger.stop(this)

        handler.removeCallbacks(listenRunnable)

        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }

        recognizerActive = false

        interruptJarvis()
    }

    private fun toggleCallMute() {

        callMuted = !callMuted

        if (callMuted) {

            handler.removeCallbacks(listenRunnable)

            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }

            speechRecognizer = null
            recognizerActive = false

            if (!speechInProgress) {
                jarvisState = JarvisState.WAITING
            }

        } else {

            startListening()
        }
    }

    private fun toggleCallSpeaker() {

        callSpeaker = !callSpeaker

        setSpeakerphone(callSpeaker)
    }

    private fun setSpeakerphone(on: Boolean) {

        try {
            val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return

            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = on

        } catch (_: Exception) {
        }
    }

    /**
     * Rings the phone on purpose so he can check the call screen, the ringtone
     * and the Answer button without waiting for a reminder.
     */
    private fun testRing() {

        if (CallRinger.canUseFullScreenIntent(this) == false) {
            showMessage(
                "الرن محتاج صلاحية الشاشة الكاملة. افتحها من الإعدادات اللي هتفتحلك."
            )
        }

        showMessage("هيرن عليك بعد ٣ ثواني. اقفل الشاشة عشان تشوف شاشة المكالمة.")

        handler.postDelayed({

            if (destroyed) return@postDelayed

            CallRinger.ring(
                this,
                "دي تجربة الرن. لو سمعتها يبقى شغال.",
                CallRinger.CALLER_NAME
            )
        }, 3000L)
    }

    /** Google's free read-aloud: no key, no account, a second free source. */
    private fun requestGoogleAudio(text: String) {

        voiceExecutor.execute {

            val spoken = SpeechText.forSpeech(
                text,
                VoiceSettings.nameSpelling(this)
            )

            val audio = GoogleTts.synthesize(spoken, "ar")

            runOnUiThread {

                if (destroyed) return@runOnUiThread

                if (audio != null && audio.isNotEmpty()) {
                    playJarvisAudio(audio, "audio/mpeg", text)
                    return@runOnUiThread
                }

                // Google refused or there is no network: the Edge voice is
                // the next free source, then Gemini if a key is saved.
                val edgeVoice = VoiceSettings.edgeVoice(this)

                if (edgeVoice != null) {
                    requestEdgeAudio(text, edgeVoice)
                } else if (geminiKey.isNotBlank() && geminiFailures < 2) {
                    requestGeminiAudio(text)
                } else {
                    speechInProgress = false
                    showMessage(text)
                    finishSpeaking()
                }
            }
        }
    }

    // ==============================
    // USER MESSAGES
    // ==============================

    private fun showMessage(message: String) {

        if (destroyed || message.isBlank()) return

        Toast.makeText(
            applicationContext,
            message,
            Toast.LENGTH_LONG
        ).show()
    }

    // ==============================
    // ACTIVITY CLEANUP
    // ==============================

    override fun onDestroy() {

        destroyed = true

        activityVisible = false

        handler.removeCallbacksAndMessages(null)

        MicGate.release(MicGate.OWNER_ACTIVITY)

        try {
            activeConnection?.disconnect()
        } catch (_: Exception) {
        }

        activeConnection = null

        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }

        speechRecognizer = null

        stopMediaPlayer()

        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        } catch (_: Exception) {
        }

        textToSpeech = null

        networkExecutor.shutdownNow()
        voiceExecutor.shutdownNow()
        liveExecutor.shutdownNow()

        super.onDestroy()
    }
}

/* =================================
   JARVIS CINEMATIC INTRO
================================= */

@Composable
fun JarvisApp(
    state: JarvisState,
    wakeEnabled: Boolean,
    wakeAlive: Boolean,
    liveItems: List<String>,
    onToggleWake: () -> Unit,
    voiceLabel: String,
    voicePickerOpen: Boolean,
    voiceEngines: List<Pair<String, String>>,
    nameSpelling: String,
    ratePercent: Int,
    geminiKey: String,
    onGeminiKeyChange: (String) -> Unit,
    onOpenVoicePicker: () -> Unit,
    onCloseVoicePicker: () -> Unit,
    onSelectVoice: (String) -> Unit,
    onSpellingChange: (String) -> Unit,
    onCycleRate: () -> Unit,
    onTestVoice: () -> Unit,
    onIntroFinished: () -> Unit,
    onInterrupt: () -> Unit,
    deviceStatus: String,
    devicePairingCode: String,
    deviceExplanation: String,
    devicesOpen: Boolean,
    onOpenDevices: () -> Unit,
    onCloseDevices: () -> Unit,
    onTestRing: () -> Unit,
    onOpenFirstAid: () -> Unit
) {

    var introComplete by remember { mutableStateOf(false) }

    val hudProgress by animateFloatAsState(
        targetValue = if (introComplete) 1f else 0f,
        animationSpec = tween(
            durationMillis = 2400,
            easing = FastOutSlowInEasing
        ),
        label = "hud"
    )

    LaunchedEffect(Unit) {
        delay(1500)
        introComplete = true

        delay(1900)
        onIntroFinished()
    }

    JarvisHudScreen(
        state = state,
        formation = hudProgress,
        wakeEnabled = wakeEnabled,
        wakeAlive = wakeAlive,
        liveItems = liveItems,
        onToggleWake = onToggleWake,
        voiceLabel = voiceLabel,
        voicePickerOpen = voicePickerOpen,
        voiceEngines = voiceEngines,
        nameSpelling = nameSpelling,
        ratePercent = ratePercent,
        geminiKey = geminiKey,
        onGeminiKeyChange = onGeminiKeyChange,
        onOpenVoicePicker = onOpenVoicePicker,
        onCloseVoicePicker = onCloseVoicePicker,
        onSelectVoice = onSelectVoice,
        onSpellingChange = onSpellingChange,
        onCycleRate = onCycleRate,
        onTestVoice = onTestVoice,
        onInterrupt = onInterrupt,
        deviceStatus = deviceStatus,
        devicePairingCode = devicePairingCode,
        deviceExplanation = deviceExplanation,
        devicesOpen = devicesOpen,
        onOpenDevices = onOpenDevices,
        onCloseDevices = onCloseDevices,
        onTestRing = onTestRing,
        onOpenFirstAid = onOpenFirstAid
    )
}
