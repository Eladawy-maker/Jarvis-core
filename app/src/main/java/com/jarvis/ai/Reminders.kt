package com.jarvis.ai

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reminders that ring like a call.
 *
 * "فكرني بعد نص ساعة أشرب المية" sets an alarm; when it fires, JARVIS rings
 * the phone with the reminder as the reason, so the reminder is a call he can
 * answer and talk back to, not a notification that scrolls away.
 */
object Reminders {

    private const val PREFS = "jarvis_reminders"

    private const val KEY_ITEMS = "items"

    data class Item(
        val id: Long,
        val atMillis: Long,
        val text: String
    )

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(context: Context): List<Item> {

        val raw = prefs(context).getString(KEY_ITEMS, "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                Item(
                    id = item.optLong("id"),
                    atMillis = item.optLong("at"),
                    text = item.optString("text")
                )
            }.sortedBy { it.atMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Adds a reminder and sets the alarm that will ring for it. */
    fun schedule(context: Context, atMillis: Long, text: String): Item {

        val item = Item(
            id = System.currentTimeMillis(),
            atMillis = atMillis,
            text = text
        )

        save(context, all(context) + item)

        setAlarm(context, item)

        return item
    }

    fun scheduleInMinutes(context: Context, minutes: Int, text: String): Item =
        schedule(
            context,
            System.currentTimeMillis() + minutes * 60_000L,
            text
        )

    fun cancel(context: Context, id: Long) {

        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

        try {
            manager?.cancel(alarmIntent(context, id))
        } catch (_: Exception) {
        }

        save(context, all(context).filterNot { it.id == id })
    }

    fun cancelAll(context: Context) {

        for (item in all(context)) {
            cancel(context, item.id)
        }
    }

    /** After a reboot the alarms are gone; this puts the future ones back. */
    fun rescheduleAll(context: Context) {

        val now = System.currentTimeMillis()

        val upcoming = all(context).filter { it.atMillis > now }

        save(context, upcoming)

        for (item in upcoming) {
            setAlarm(context, item)
        }
    }

    fun describe(item: Item): String {

        val format = SimpleDateFormat("h:mm a", Locale("ar", "EG"))

        return format.format(Date(item.atMillis)) + " — " + item.text
    }

    // ==============================
    // INTERNALS
    // ==============================

    private fun setAlarm(context: Context, item: Item) {

        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return

        val pending = alarmIntent(context, item.id)

        try {
            // An alarm-clock alarm is exact and shows in the phone's own alarm
            // icon, which is what makes a reminder survive Doze.
            manager.setAlarmClock(
                AlarmManager.AlarmClockInfo(item.atMillis, pending),
                pending
            )
        } catch (_: SecurityException) {
            try {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    item.atMillis,
                    pending
                )
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
    }

    private fun alarmIntent(context: Context, id: Long): PendingIntent {

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_FIRE
            putExtra(ReminderReceiver.EXTRA_ID, id)
        }

        return PendingIntent.getBroadcast(
            context,
            (id % Int.MAX_VALUE).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun save(context: Context, items: List<Item>) {

        val array = JSONArray()

        for (item in items) {
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("at", item.atMillis)
                    .put("text", item.text)
            )
        }

        prefs(context).edit().putString(KEY_ITEMS, array.toString()).apply()
    }
}

/** Fires the reminder as an incoming call. */
class ReminderReceiver : BroadcastReceiver() {

    companion object {

        const val ACTION_FIRE = "com.jarvis.ai.action.REMINDER"

        const val EXTRA_ID = "com.jarvis.ai.EXTRA_REMINDER_ID"
    }

    override fun onReceive(context: Context, intent: Intent?) {

        val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L

        val item = Reminders.all(context).firstOrNull { it.id == id }

        val text = item?.text ?: "فاكر حاجة كنت عايز تفتكرها"

        if (item != null) {
            Reminders.cancel(context, item.id)
        }

        CallRinger.ring(context, text)
    }
}

/** Puts the pending reminders back after the phone restarts. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {

        if (intent?.action != Intent.ACTION_BOOT_COMPLETED &&
            intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        try {
            Reminders.rescheduleAll(context)
        } catch (_: Exception) {
        }
    }
}
