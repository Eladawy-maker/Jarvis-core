package com.jarvis.ai

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * The ringing screen.
 *
 * A full-screen intent brings this up over the lock screen with the phone
 * ringing, so answering it feels like taking a call. Answering hands the
 * microphone to [MainActivity] and the normal voice loop takes over.
 */
class CallActivity : ComponentActivity() {

    companion object {

        const val ACTION_INCOMING = "com.jarvis.ai.action.INCOMING_CALL"

        const val ACTION_ANSWER = "com.jarvis.ai.action.ANSWER_CALL"

        const val EXTRA_REASON = "com.jarvis.ai.EXTRA_CALL_REASON"

        const val EXTRA_CALLER = "com.jarvis.ai.EXTRA_CALL_CALLER"

        /** The notification's full-screen intent: ring and wait for an answer. */
        fun incomingIntent(
            context: Context,
            reason: String,
            caller: String = CallRinger.CALLER_NAME
        ): Intent = Intent(context, CallActivity::class.java).apply {
            action = ACTION_INCOMING
            putExtra(EXTRA_REASON, reason)
            putExtra(EXTRA_CALLER, caller)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        /** The Answer button: open the call already answered. */
        fun answerIntent(context: Context, reason: String): Intent =
            incomingIntent(context, reason).apply {
                action = ACTION_ANSWER
            }
    }

    private var answered by mutableStateOf(false)

    private var muted by mutableStateOf(false)

    private var speaker by mutableStateOf(false)

    private var reason: String = ""

    private var caller: String = CallRinger.CALLER_NAME

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        reason = intent?.getStringExtra(EXTRA_REASON) ?: CallRinger.ringingReason

        caller = intent?.getStringExtra(EXTRA_CALLER) ?: CallRinger.CALLER_NAME

        showOverLockScreen()

        if (intent?.action == ACTION_ANSWER) {
            answered = true
            answer()
            return
        }

        // Launched by the notification the ring already started; started
        // directly (a test ring, or a reminder while the phone was awake) it
        // rings here.
        if (!CallRinger.ringing) {
            CallRinger.ring(this, reason, caller)
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black
                ) {
                    JarvisCallScreen(
                        mode = CallMode.RINGING,
                        caller = caller,
                        reason = reason,
                        muted = muted,
                        speaker = speaker,
                        onAnswer = { answer() },
                        onDecline = { decline() },
                        onToggleMute = {},
                        onToggleSpeaker = {},
                        onEnd = { decline() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {

        super.onNewIntent(intent)

        setIntent(intent)

        reason = intent.getStringExtra(EXTRA_REASON) ?: reason

        caller = intent.getStringExtra(EXTRA_CALLER) ?: caller

        if (intent.action == ACTION_ANSWER) {
            answered = true
            answer()
        }
    }

    private fun answer() {

        CallRinger.stop(this)

        startActivity(
            MainActivity.callAnswerIntent(this, reason)
        )

        finish()
    }

    private fun decline() {

        CallRinger.stop(this)

        finish()
    }

    override fun onDestroy() {

        // Swiping the call screen away must not leave the ringtone playing.
        if (!answered) {
            CallRinger.stop(this)
        }

        super.onDestroy()
    }

    private fun showOverLockScreen() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        try {
            val keyguard = getSystemService(KeyguardManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && keyguard != null) {
                keyguard.requestDismissKeyguard(this, null)
            }
        } catch (_: Exception) {
        }

        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
    }
}
