package com.jarvis.ai

import android.content.Context

/**
 * Background listening is opt-in. Nothing listens in the background until the
 * switch in the app is turned on, and saying "باي جارفيس" or tapping Stop in
 * the notification puts it to sleep until the app is opened again.
 */
object WakeSettings {

    private const val PREFS = "jarvis_wake"

    private const val KEY_ENABLED = "background_listening"

    private const val KEY_SLEEPING = "sleeping"

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {

        prefs(context).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putBoolean(KEY_SLEEPING, false)
            .apply()
    }

    fun isSleeping(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SLEEPING, false)

    fun setSleeping(context: Context, sleeping: Boolean) {

        prefs(context).edit()
            .putBoolean(KEY_SLEEPING, sleeping)
            .apply()
    }

    /** True only when the switch is on and nobody told JARVIS to stop. */
    fun shouldListen(context: Context): Boolean =
        isEnabled(context) && !isSleeping(context)
}

/**
 * Whether the background listener is actually alive.
 *
 * A background microphone is the kind of thing a phone kills quietly, so the
 * service writes a heartbeat every few seconds and the app reads it: "the
 * switch is on" and "something is listening" are different facts, and the HUD
 * shows the second one.
 */
object WakeStatus {

    private const val PREFS = "jarvis_wake_status"

    private const val KEY_BEAT = "last_beat"

    private const val KEY_REASON = "last_reason"

    /** How long a heartbeat stays believable. */
    private const val FRESH_MILLIS = 45_000L

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun beat(context: Context) {

        prefs(context).edit()
            .putLong(KEY_BEAT, System.currentTimeMillis())
            .putString(KEY_REASON, "")
            .apply()
    }

    fun stopped(context: Context, reason: String) {

        prefs(context).edit()
            .putLong(KEY_BEAT, 0L)
            .putString(KEY_REASON, reason)
            .apply()
    }

    fun isAlive(context: Context): Boolean {

        val beat = prefs(context).getLong(KEY_BEAT, 0L)

        if (beat <= 0L) return false

        return System.currentTimeMillis() - beat < FRESH_MILLIS
    }

    /** Why the last run ended, for the settings hint. */
    fun lastReason(context: Context): String =
        prefs(context).getString(KEY_REASON, "") ?: ""
}
