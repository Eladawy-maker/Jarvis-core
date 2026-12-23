package com.jarvis.ai

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Turns an Egyptian Arabic transcript into a real action on the phone.
 *
 * Everything here runs on the device and needs no network: the app should be
 * able to open the camera or read the battery even when the server is down.
 *
 * Matching is tolerant on purpose. Speech recognition gives us "الكاميره",
 * "افتح الكاميرا يا جارفيس" or "أفتح الكاميرا" for the same intent, so the text
 * is normalized first (hamza forms, ta marbuta, punctuation, wake words) and
 * then matched on keywords instead of whole exact phrases.
 */
object JarvisActionRouter {

    /** True when this command needs the camera, so the caller can ask first. */
    fun wantsCamera(spokenText: String): Boolean {
        val command = normalize(spokenText)
        return command.contains("كاميرا") ||
                command.contains("صورني") ||
                command.contains("خد صوره")
    }

    fun handle(context: Context, spokenText: String): String? {
        val command = normalize(spokenText)
        if (command.isBlank()) return null

        answerOnly(context, command)?.let { return it }

        // The specific phone actions (torch, media keys, reminders, timers,
        // deep links) are checked before the loose "open an app by name"
        // match, so "شغل الأغنية اللي بعدها" does not become "open an app
        // whose name contains الأغنية".
        DeviceActions.handle(context, command, spokenText)?.let { return it }

        buildIntent(context, command, spokenText)?.let { intent ->
            return launch(context, intent, command)
        }

        return openInstalledApp(context, command)
    }

    // ==============================
    // COMMANDS THAT ONLY NEED AN ANSWER
    // ==============================

    private fun answerOnly(context: Context, command: String): String? {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        if (audio != null) {
            when {
                command.contains("علي الصوت") ||
                        command.contains("ارفع الصوت") ||
                        command.contains("زود الصوت") -> {
                    audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_RAISE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    return "عليت الصوت."
                }

                command.contains("وطي الصوت") ||
                        command.contains("نزل الصوت") ||
                        command.contains("قلل الصوت") -> {
                    audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI
                    )
                    return "وطيت الصوت."
                }

                command.contains("اكتم الصوت") ||
                        command.contains("اسكت") -> {
                    audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_MUTE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    return "كتمت الصوت."
                }
            }
        }

        if (command.contains("البطاريه") || command.contains("الشحن")) {
            return batteryStatus(context)
        }

        if (command.contains("الساعه كام") ||
            command.contains("الوقت كام") ||
            command.contains("النهارده كام") ||
            command.contains("التاريخ كام") ||
            command == "الساعه" ||
            command == "الوقت"
        ) {
            val now = Date()
            val time = SimpleDateFormat("h:mm a", Locale("ar", "EG")).format(now)
            val date = SimpleDateFormat("EEEE d MMMM", Locale("ar", "EG")).format(now)
            return "دلوقتي $time، النهارده $date."
        }

        return null
    }

    private fun batteryStatus(context: Context): String {
        return try {
            val battery = context.registerReceiver(
                null,
                android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )

            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1

            if (level < 0 || scale <= 0) {
                "مش قادر أقرا نسبة البطارية."
            } else {
                val percent = (level * 100) / scale
                "البطارية عندك $percent في المية."
            }
        } catch (e: Exception) {
            "مش قادر أقرا نسبة البطارية."
        }
    }

    // ==============================
    // COMMANDS THAT OPEN SOMETHING
    // ==============================

    private fun buildIntent(
        context: Context,
        command: String,
        originalText: String
    ): Intent? {

        val wantsCamera = command.contains("كاميرا") ||
                command.contains("صورني") ||
                command.contains("خد صوره")

        if (wantsCamera) {
            return Intent("android.media.action.IMAGE_CAPTURE")
        }

        if (command.contains("الواي فاي") || command.contains("wifi")) {
            return Intent(Settings.ACTION_WIFI_SETTINGS)
        }

        if (command.contains("بلوتوث")) {
            return Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        }

        if (command.contains("الاعدادات") || command.contains("الضبط")) {
            return Intent(Settings.ACTION_SETTINGS)
        }

        if (command.contains("المنبه") || command.contains("منبه")) {
            return Intent(AlarmClock.ACTION_SHOW_ALARMS)
        }

        if (command.contains("الخرايط") ||
            command.contains("جوجل ماب") ||
            command.contains("خرايط") ||
            command.contains("maps")
        ) {
            return Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
        }

        if (command.contains("يوتيوب")) {
            return openAppOrWebsite(
                context,
                "com.google.android.youtube",
                "https://www.youtube.com"
            )
        }

        if (command.contains("واتساب")) {
            return openAppOrWebsite(
                context,
                "com.whatsapp",
                "https://www.whatsapp.com"
            )
        }

        searchQuery(command)?.let { query ->
            return Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra("query", query)
            }
        }

        dialNumber(originalText)?.let { number ->
            return Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
        }

        if (command.contains("المتصفح") ||
            command.contains("الانترنت") ||
            command.contains("براوزر")
        ) {
            return Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
        }

        return null
    }

    /** "ابحث عن ..." or "دور على ..." -> the text after it. */
    private fun searchQuery(command: String): String? {
        val triggers = listOf(
            "ابحث لي عن", "ابحث عن", "دورلي علي", "دور لي علي", "دور علي", "بحث عن"
        )

        for (trigger in triggers) {
            if (command.startsWith(trigger)) {
                val query = command.removePrefix(trigger).trim()
                if (query.isNotBlank()) return query
            }
        }
        return null
    }

    /** "اتصل ب 0100..." / "اتصل على ..." -> the digits. */
    private fun dialNumber(originalText: String): String? {
        val normalized = normalize(originalText)
        val triggers = listOf("اتصل ب", "اتصل علي", "اتصل على", "كلم", "رن علي")

        val startsWithDial = triggers.any { normalized.startsWith(it) } ||
                normalized.startsWith("اتصل ")

        if (!startsWithDial) return null

        val digits = originalText.filter { it.isDigit() || it == '+' }
        return digits.ifBlank { null }
    }

    // ==============================
    // "OPEN <APP NAME>" FOR ANY INSTALLED APP
    // ==============================

    private fun openInstalledApp(context: Context, command: String): String? {
        val requested = requestedAppName(command) ?: return null

        return try {
            val packageManager = context.packageManager

            val launcherIntent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)

            val match = packageManager
                .queryIntentActivities(launcherIntent, 0)
                .firstOrNull { activity ->
                    val label = try {
                        activity.loadLabel(packageManager).toString()
                    } catch (e: Exception) {
                        ""
                    }
                    label.isNotBlank() && normalize(label).contains(requested)
                } ?: return null

            val launchIntent = packageManager.getLaunchIntentForPackage(
                match.activityInfo.packageName
            ) ?: return null

            launch(context, launchIntent, command)
        } catch (e: Exception) {
            null
        }
    }

    private fun requestedAppName(command: String): String? {
        val prefixes = listOf(
            "افتح لي ", "افتحلي ", "افتح ", "شغل لي ", "شغللي ", "شغل ",
            "فتح لي ", "فتحلي ", "فتح "
        )

        val prefix = prefixes.firstOrNull { command.startsWith(it) } ?: return null
        val name = command.removePrefix(prefix).trim()

        return name.takeIf { it.length >= 3 }
    }

    // ==============================
    // LAUNCHING
    // ==============================

    private fun launch(context: Context, intent: Intent, command: String): String {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)

            when {
                command.contains("اتصل") || command.contains("كلم") ->
                    "فتحت شاشة الاتصال. راجع الرقم واضغط اتصال بنفسك."

                command.contains("ابحث") || command.contains("دور") ->
                    "فتحت البحث عن طلبك."

                else ->
                    "حاضر، فتحت المطلوب."
            }
        } catch (e: SecurityException) {
            "التطبيق رفض الأمر ده. ممكن يكون محتاج صلاحية من إعدادات الموبايل."
        } catch (e: Exception) {
            "مش قادر أفتح المطلوب على الجهاز."
        }
    }

    private fun openAppOrWebsite(
        context: Context,
        packageName: String,
        fallbackUrl: String
    ): Intent {
        val appIntent = context.packageManager
            .getLaunchIntentForPackage(packageName)

        return appIntent ?: Intent(
            Intent.ACTION_VIEW,
            Uri.parse(fallbackUrl)
        )
    }

    // ==============================
    // ARABIC NORMALIZATION
    // ==============================

    /**
     * Same sentence, fewer shapes: no diacritics, no tatweel, one alef form,
     * ta marbuta and alef maqsura folded, punctuation and wake words dropped.
     */
    fun normalize(raw: String): String {
        var text = raw.trim().lowercase(Locale.ROOT)

        text = text.replace(Regex("[\u064B-\u0652\u0670\u0640]"), "")
        text = text.replace(Regex("[أإآٱ]"), "ا")
        text = text.replace('ة', 'ه')
        text = text.replace('ى', 'ي')
        text = text.replace('ئ', 'ي')
        text = text.replace('ؤ', 'و')

        text = text.replace(Regex("[\\p{Punct}؟،؛…«»]"), " ")

        for (wake in listOf("يا جارفيس", "جارفيس", "يا ابني", "لو سمحت")) {
            text = text.replace(wake, " ")
        }

        return text.replace(Regex("\\s+"), " ").trim()
    }
}
