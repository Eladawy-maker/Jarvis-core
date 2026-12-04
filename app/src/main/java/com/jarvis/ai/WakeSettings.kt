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
