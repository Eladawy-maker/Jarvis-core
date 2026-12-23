package com.jarvis.ai

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * More than one device.
 *
 * This is the part of the app that lets one JARVIS drive a second phone or a
 * tablet. What is here today is the identity and pairing half: every install
 * has its own id, a six digit code another device can be paired with, and a
 * list of the devices he has paired. Sending an action to another device needs
 * a relay both devices can reach and the app installed on the other one; that
 * is what [TRANSPORT_READY] reports, so the app never claims a second device
 * is being controlled when nothing is listening on the other side.
 */
object DeviceLink {

    /** False until a relay exists. The app says so in the devices screen. */
    const val TRANSPORT_READY = false

    private const val PREFS = "jarvis_devices"

    private const val KEY_ID = "this_device_id"

    private const val KEY_DEVICES = "paired_devices"

    data class Device(
        val id: String,
        val name: String,
        val addedAt: Long
    )

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** A stable id for this install, created the first time it is needed. */
    fun thisDeviceId(context: Context): String {

        val stored = prefs(context).getString(KEY_ID, null)

        if (stored != null && stored.isNotBlank()) return stored

        val created = UUID.randomUUID().toString()

        prefs(context).edit().putString(KEY_ID, created).apply()

        return created
    }

    fun thisDeviceName(): String {

        val manufacturer = Build.MANUFACTURER
            .replaceFirstChar { it.uppercase() }

        return "$manufacturer ${Build.MODEL}"
    }

    fun pairedDevices(context: Context): List<Device> {

        val raw = prefs(context).getString(KEY_DEVICES, "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                Device(
                    id = item.optString("id"),
                    name = item.optString("name"),
                    addedAt = item.optLong("added")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addDevice(context: Context, id: String, name: String) {

        if (id.isBlank() || id == thisDeviceId(context)) return

        val existing = pairedDevices(context).filterNot { it.id == id }

        val updated = existing + Device(id, name.ifBlank { "جهاز" }, System.currentTimeMillis())

        val array = JSONArray()

        for (device in updated) {
            array.put(
                JSONObject()
                    .put("id", device.id)
                    .put("name", device.name)
                    .put("added", device.addedAt)
            )
        }

        prefs(context).edit().putString(KEY_DEVICES, array.toString()).apply()
    }

    fun removeDevice(context: Context, id: String) {

        val remaining = pairedDevices(context).filterNot { it.id == id }

        val array = JSONArray()

        for (device in remaining) {
            array.put(
                JSONObject()
                    .put("id", device.id)
                    .put("name", device.name)
                    .put("added", device.addedAt)
            )
        }

        prefs(context).edit().putString(KEY_DEVICES, array.toString()).apply()
    }

    /**
     * The six digits another device types in to be paired. It is derived from
     * this device's own id, so it is stable for this phone and meaningless
     * anywhere else.
     */
    fun pairingCode(context: Context): String {

        val id = thisDeviceId(context)

        var hash = 0L

        for (character in id) {
            hash = (hash * 31 + character.code) and 0xFFFFFFFFL
        }

        val code = (hash % 1_000_000L).toInt()

        return code.toString().padStart(6, '0')
    }

    /** One line for the HUD: how many devices are paired with this one. */
    fun statusLine(context: Context): String {

        val paired = pairedDevices(context).size

        return when (paired) {
            0 -> "جهاز واحد"
            1 -> "جهازين"
            2 -> "٣ أجهزة"
            else -> "${paired + 1} أجهزة"
        }
    }

    /**
     * What the pairing screen says under the code. It is deliberately plain
     * about the missing half: a phone cannot push an action to another phone
     * without something in the middle both can reach.
     */
    fun pairingExplanation(context: Context): String {

        return "الكود ده بتاع الجهاز اللي في إيدك. لو جبت تليفون تاني " +
            "وسطّبت عليه جارفيس، هتقدر تربطهم ببعض. " +
            "لكن التحكم في جهاز تاني محتاج سيرفر في النص الاتنين يوصلوه " +
            "والبرنامج يكون متسطّب على التاني، وده لسه مش مبني."
    }
}
