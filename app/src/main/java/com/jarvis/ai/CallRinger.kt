package com.jarvis.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.Person

/**
 * The ring: a real incoming-call notification, a ringtone, a vibration and a
 * full-screen call screen over the lock screen.
 *
 * There is no phone number and no VoIP provider behind this. Android shows a
 * CallStyle notification exactly like a phone call, and the full-screen intent
 * brings [CallActivity] up over the lock screen, so the phone rings and the
 * call screen is what he sees. It is the app's own call, not a carrier call,
 * which is why it costs nothing.
 */
object CallRinger {

    const val CHANNEL_ID = "jarvis_calls"

    private const val NOTIFICATION_ID = 4711

    /** Who the call screen says is calling. */
    const val CALLER_NAME = "جارفيس"

    @Volatile
    private var ringtone: Ringtone? = null

    @Volatile
    private var vibrator: Vibrator? = null

    /** True while the phone is ringing, so a second alarm does not stack. */
    @Volatile
    var ringing: Boolean = false
        private set

    /** The reason shown under the caller name, kept for the call screen. */
    @Volatile
    var ringingReason: String = ""
        private set

    fun ensureChannel(context: Context) {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return

        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        // The channel itself is silent: the ringtone and the vibration are
        // played by this object so they can loop until the call is answered.
        val channel = NotificationChannel(
            CHANNEL_ID,
            "مكالمات جارفيس",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "لما جارفيس يرن عليك"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
        }

        manager.createNotificationChannel(channel)
    }

    /**
     * Rings and shows the call screen. [reason] is what the call is about,
     * such as a reminder he asked for.
     */
    fun ring(
        context: Context,
        reason: String = "",
        caller: String = CALLER_NAME
    ) {

        ensureChannel(context)

        ringingReason = reason
        ringing = true

        postCallNotification(context, reason, caller)
        startRingtone(context)
        startVibration(context)

        // The full-screen intent covers the lock screen, but only when the
        // phone is asleep or the notification is not already visible.
        if (!canUseFullScreenIntent(context)) {
            // Nothing to do here: the app shows a banner with the settings
            // button, and the notification still rings.
        }
    }

    fun stop(context: Context) {

        ringing = false
        ringingReason = ""

        stopRingtone()
        stopVibration()

        try {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.cancel(NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    // ==============================
    // NOTIFICATION
    // ==============================

    private fun postCallNotification(
        context: Context,
        reason: String,
        caller: String
    ) {

        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return

        val answerIntent = PendingIntent.getActivity(
            context,
            10,
            CallActivity.answerIntent(context, reason),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = PendingIntent.getBroadcast(
            context,
            11,
            CallActionReceiver.intent(context, CallActionReceiver.ACTION_DECLINE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fullScreenIntent = PendingIntent.getActivity(
            context,
            12,
            CallActivity.incomingIntent(context, reason, caller),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val person = Person.Builder()
            .setName(caller)
            .setImportant(true)
            .build()

        val subtitle = reason.ifBlank { "مكالمة واردة" }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    person,
                    declineIntent,
                    answerIntent
                )
            )
            .setContentTitle(caller)
            .setContentText(subtitle)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setFullScreenIntent(fullScreenIntent, true)
            .setContentIntent(fullScreenIntent)

        try {
            manager.notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // No notification permission: the activity below still rings.
        }

        // With no notification permission the ring would be silent, so the
        // call screen is opened directly.
        if (!notificationsAllowed(context)) {
            try {
                context.startActivity(
                    CallActivity.incomingIntent(context, reason, caller)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun notificationsAllowed(context: Context): Boolean {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true

        return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    /**
     * Android 14 only lets calling and alarm apps pop a full-screen intent
     * without being asked. A sideloaded app has to have the permission
     * granted; when it is not, the app offers the settings screen.
     */
    fun canUseFullScreenIntent(context: Context): Boolean {

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true

        return try {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.canUseFullScreenIntent() ?: false
        } catch (_: Exception) {
            false
        }
    }

    /** The screen where he can allow the call to cover the lock screen. */
    fun fullScreenIntentSettings(context: Context): Intent {

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.parse("package:" + context.packageName)
            )
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.packageName)
            )
        }
    }

    // ==============================
    // SOUND AND VIBRATION
    // ==============================

    private fun startRingtone(context: Context) {

        stopRingtone()

        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return

            val tone = RingtoneManager.getRingtone(context, uri) ?: return

            tone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            // Looping needs Android 9; older phones ring once, and the
            // vibration keeps going either way.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                tone.isLooping = true
            }

            tone.play()

            ringtone = tone
        } catch (_: Exception) {
        }
    }

    private fun stopRingtone() {

        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }

        ringtone = null
    }

    private fun startVibration(context: Context) {

        stopVibration()

        val device = vibratorFor(context) ?: return

        try {
            val pattern = longArrayOf(0, 900, 700)

            device.vibrate(
                VibrationEffect.createWaveform(pattern, 0)
            )

            vibrator = device
        } catch (_: Exception) {
        }
    }

    private fun stopVibration() {

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }

        vibrator = null
    }

    private fun vibratorFor(context: Context): Vibrator? {

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(VibratorManager::class.java)
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * The Decline button and the End button of the call notification, which have
 * to be answered without an activity in the foreground.
 */
class CallActionReceiver : BroadcastReceiver() {

    companion object {

        const val ACTION_DECLINE = "com.jarvis.ai.action.DECLINE_CALL"

        fun intent(context: Context, action: String): Intent =
            Intent(context, CallActionReceiver::class.java).setAction(action)
    }

    override fun onReceive(context: Context, intent: Intent?) {

        if (intent?.action == ACTION_DECLINE) {
            CallRinger.stop(context)
        }
    }
}
