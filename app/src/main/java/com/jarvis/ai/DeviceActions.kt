package com.jarvis.ai

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The things JARVIS does on the phone without him touching the screen.
 *
 * Everything here is a plain Android intent or a system service, so it needs
 * no server, no key and no account. The router calls this before it falls back
 * to "open an app by name", because these commands are the specific ones and
 * they should win over a loose match.
 */
object DeviceActions {

    /** Returns what JARVIS should say, or null when this is not its command. */
    fun handle(context: Context, command: String, originalText: String): String? {

        return torch(context, command)
            ?: media(context, command)
            ?: doNotDisturb(context, command)
            ?: reminder(context, command)
            ?: timer(context, command)
            ?: alarm(context, command)
            ?: whatsappMessage(context, command, originalText)
            ?: navigate(context, command)
            ?: youtube(context, command)
            ?: openLink(context, originalText)
            ?: openAppDeepLink(context, command)
    }

    // ==============================
    // FLASHLIGHT
    // ==============================

    private fun torch(context: Context, command: String): String? {

        val on = command.contains("شغل الكشاف") ||
            command.contains("شغل الفلاش") ||
            command.contains("فتح الكشاف") ||
            command.contains("فتح الفلاش") ||
            command.contains("الكشاف نور")

        val off = command.contains("اقفل الكشاف") ||
            command.contains("قفل الكشاف") ||
            command.contains("اطفي الكشاف") ||
            command.contains("اقفل الفلاش") ||
            command.contains("اطفي الفلاش")

        if (!on && !off) return null

        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return "مش لاقي الكاميرا."

            val cameraId = manager.cameraIdList.firstOrNull { id ->
                try {
                    manager.getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } catch (_: Exception) {
                    false
                }
            } ?: return "التليفون ده مفيهوش كشاف."

            manager.setTorchMode(cameraId, on)

            if (on) "شغلت الكشاف." else "قفلت الكشاف."
        } catch (_: Exception) {
            "مش قادر أتحكم في الكشاف دلوقتي."
        }
    }

    // ==============================
    // MUSIC AND VIDEO CONTROLS
    // ==============================

    private fun media(context: Context, command: String): String? {

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return null

        val next = command.contains("الاغنيه اللي بعدها") ||
            command.contains("اللي بعدها") ||
            command.contains("شغل اللي بعدها") ||
            command.contains("نكست")

        val previous = command.contains("الاغنيه اللي فاتت") ||
            command.contains("اللي فاتت") ||
            command.contains("رجوع للاغنيه")

        val pause = command.contains("وقف الموسيقي") ||
            command.contains("وقف الاغنيه") ||
            command.contains("وقف التشغيل") ||
            command.contains("بوز")

        val play = command.contains("شغل الموسيقي") ||
            command.contains("شغل الاغنيه") ||
            command.contains("كمل التشغيل") ||
            command.contains("شغل اللي واقف")

        val key = when {
            next -> KeyEvent.KEYCODE_MEDIA_NEXT
            previous -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            pause -> KeyEvent.KEYCODE_MEDIA_PAUSE
            play -> KeyEvent.KEYCODE_MEDIA_PLAY
            else -> return null
        }

        try {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        } catch (_: Exception) {
            return "مش قادر أتحكم في التشغيل دلوقتي."
        }

        return when (key) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> "شغلت اللي بعده."
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "رجعت للي قبله."
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "وقفت التشغيل."
            else -> "كملت التشغيل."
        }
    }

    // ==============================
    // DO NOT DISTURB
    // ==============================

    private fun doNotDisturb(context: Context, command: String): String? {

        val on = command.contains("شغل عدم الازعاج") ||
            command.contains("فعل عدم الازعاج") ||
            command.contains("وضع الصامت") ||
            command.contains("سكت الاشعارات")

        val off = command.contains("اقفل عدم الازعاج") ||
            command.contains("الغي عدم الازعاج") ||
            command.contains("شغل الاشعارات")

        if (!on && !off) return null

        return try {
            val manager = context.getSystemService(NotificationManager::class.java)
                ?: return "مش قادر أوصل لإعدادات الإشعارات."

            manager.setInterruptionFilter(
                if (on) {
                    NotificationManager.INTERRUPTION_FILTER_NONE
                } else {
                    NotificationManager.INTERRUPTION_FILTER_ALL
                }
            )

            if (on) "شغلت عدم الإزعاج." else "رجعت الإشعارات."
        } catch (_: SecurityException) {
            try {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
            "محتاج تسمح لجارفيس بالوصول لإعدادات عدم الإزعاج، فتحتلك الإعدادات."
        } catch (_: Exception) {
            "مش قادر أغير وضع عدم الإزعاج دلوقتي."
        }
    }

    // ==============================
    // REMINDERS THAT RING
    // ==============================

    private fun reminder(context: Context, command: String): String? {

        val asksToRemember = command.contains("فكرني") ||
            command.contains("افتكرني") ||
            command.contains("ذكرني")

        if (!asksToRemember) return null

        val minutes = minutesFrom(command)

        if (minutes == null || minutes <= 0) {
            return "قولي بعد قد إيه: مثلاً فكرني بعد نص ساعة."
        }

        val what = afterTimePhrase(command).ifBlank { "الحاجة اللي طلبتها" }

        val item = Reminders.scheduleInMinutes(context, minutes, what)

        val format = SimpleDateFormat("h:mm a", Locale("ar", "EG"))

        return "تمام، هفكرك الساعة " + format.format(Date(item.atMillis)) +
            " بـ" + what + "، وهكون رنيت عليك."
    }

    private fun timer(context: Context, command: String): String? {

        // The router folds hamza, so "مؤقت" arrives as "موقت".
        val isTimer = command.contains("موقت") ||
            command.contains("مؤقت") ||
            command.contains("تايمر") ||
            command.contains("عد تنازلي")

        if (!isTimer) return null

        val minutes = minutesFrom(command) ?: return "قولي المدة: مثلاً مؤقت 10 دقايق."

        val seconds = minutes * 60

        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, "جارفيس")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(intent)

            "شغلت مؤقت $minutes دقيقة."
        } catch (_: Exception) {
            "مفيش تطبيق ساعة على التليفون يقبل المؤقت."
        }
    }

    private fun alarm(context: Context, command: String): String? {

        val wantsAlarm = command.contains("منبه") ||
            command.contains("نبهني") ||
            command.contains("صحيني")

        if (!wantsAlarm) return null

        val time = hourAndMinute(command) ?: return "قولي الساعة كام: مثلاً نبهني 7 الصبح."

        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, time.first)
                putExtra(AlarmClock.EXTRA_MINUTES, time.second)
                putExtra(AlarmClock.EXTRA_MESSAGE, "جارفيس")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(intent)

            "ظبطت المنبه على " + time.first + ":" +
                time.second.toString().padStart(2, '0') + "."
        } catch (_: Exception) {
            "مفيش تطبيق منبه على التليفون."
        }
    }

    // ==============================
    // WHATSAPP MESSAGE
    // ==============================

    private fun whatsappMessage(
        context: Context,
        command: String,
        originalText: String
    ): String? {

        val mentionsWhatsapp = command.contains("واتساب") ||
            command.contains("واتس")

        if (!mentionsWhatsapp) return null

        val sending = command.contains("ابعت") ||
            command.contains("قول ل") ||
            command.contains("كلم")

        if (!sending) return null

        val digits = originalText.filter { it.isDigit() || it == '+' }

        if (digits.length < 8) {
            return "محتاج رقم: مثلاً ابعت واتساب ل 01000000000 وقوله أنا في الطريق."
        }

        val number = digits.removePrefix("+")

        val body = messageBody(originalText)

        val url = if (body.isBlank()) {
            "https://wa.me/$number"
        } else {
            "https://wa.me/$number?text=" + Uri.encode(body)
        }

        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )

            if (body.isBlank()) {
                "فتحتلك محادثة واتساب مع الرقم."
            } else {
                "فتحت واتساب والرسالة مكتوبة، دوس إرسال."
            }
        } catch (_: Exception) {
            "مش لاقي واتساب على التليفون."
        }
    }

    private fun messageBody(originalText: String): String {

        val triggers = listOf("وقوله", "وقول لها", "وقولها", "وقول له", "وقول", "فيها", "يقول")

        for (trigger in triggers) {
            val index = originalText.indexOf(trigger)
            if (index >= 0) {
                return originalText.substring(index + trigger.length).trim()
                    .trim(':', '،', '.')
            }
        }

        return ""
    }

    // ==============================
    // NAVIGATION
    // ==============================

    private fun navigate(context: Context, command: String): String? {

        val triggers = listOf(
            "روح علي", "روح على", "وصفني علي", "وصفني على",
            "نافيجيت", "خدني علي", "خدني على", "الطريق الي"
        )

        val trigger = triggers.firstOrNull { command.contains(it) } ?: return null

        val place = command.substringAfter(trigger).trim()

        if (place.isBlank()) return "قولي المكان: مثلاً وصفني على التحرير."

        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(place)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            "بدأت الملاحة لـ$place."
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "فتحت الخريطة على $place."
            } catch (_: Exception) {
                "مفيش تطبيق خرائط على التليفون."
            }
        }
    }

    // ==============================
    // YOUTUBE
    // ==============================

    private fun youtube(context: Context, command: String): String? {

        if (!command.contains("يوتيوب")) return null

        val wantsPlay = command.contains("شغل") ||
            command.contains("دور") ||
            command.contains("ابحث")

        if (!wantsPlay) return null

        val query = command
            .substringAfter("يوتيوب", "")
            .ifBlank { command.substringAfter("شغل", "").substringBefore("علي يوتيوب") }
            .replace("علي", " ")
            .replace("على", " ")
            .trim()

        if (query.isBlank()) return null

        return try {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("vnd.youtube://results?search_query=" + Uri.encode(query))
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            "فتحت يوتيوب على $query."
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "فتحت يوتيوب على $query."
            } catch (_: Exception) {
                "مش قادر أفتح يوتيوب."
            }
        }
    }

    // ==============================
    // LINKS AND APP DEEP LINKS
    // ==============================

    /** "افتح اللينك ده" or a spoken URL, opened in whatever handles it. */
    private fun openLink(context: Context, originalText: String): String? {

        val url = Regex("(https?://[^\\s]+)", RegexOption.IGNORE_CASE)
            .find(originalText)
            ?.value
            ?: return null

        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            "فتحت اللينك."
        } catch (_: Exception) {
            "مفيش تطبيق يعرف يفتح اللينك ده."
        }
    }

    /**
     * The app's own address instead of its launcher screen, so the command
     * lands where he asked: a search, a chat, a song.
     */
    private fun openAppDeepLink(context: Context, command: String): String? {

        if (!command.contains("افتح") && !command.contains("شغل")) return null

        val links = listOf(
            "انستجرام" to "instagram://app",
            "فيسبوك" to "fb://feed",
            "تليجرام" to "tg://openmessage",
            "تويتر" to "twitter://timeline",
            "اكس" to "twitter://timeline",
            "سبوتيفاي" to "spotify:",
            "تيك توك" to "snssdk1128://feed",
            "جيميل" to "googlegmail://",
            "الاعدادات" to null
        )

        for ((name, scheme) in links) {

            if (!command.contains(name) || scheme == null) continue

            return try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(scheme))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "فتحت $name."
            } catch (_: Exception) {
                "مش لاقي $name على التليفون."
            }
        }

        return null
    }

    // ==============================
    // TIME PHRASES
    // ==============================

    /**
     * Minutes from an Egyptian phrase: "بعد 10 دقايق", "بعد نص ساعة",
     * "بعد ساعة ونص", "بعد ربع ساعة".
     */
    fun minutesFrom(command: String): Int? {

        val text = toAsciiDigits(command)

        if (text.contains("نص ساعه") || text.contains("نص ساعة")) return 30
        if (text.contains("ربع ساعه") || text.contains("ربع ساعة")) return 15
        if (text.contains("تلت ساعه") || text.contains("تلت ساعة")) return 20

        val number = numberIn(text)

        if (text.contains("ساعه") || text.contains("ساعة")) {
            val hours = number ?: 1.0
            return (hours * 60).toInt()
        }

        if (text.contains("دقيقه") || text.contains("دقيقة") ||
            text.contains("دقايق") || text.contains("دقائق")
        ) {
            return (number ?: 1.0).toInt()
        }

        if (text.contains("ثانيه") || text.contains("ثانية") || text.contains("ثواني")) {
            val seconds = (number ?: 30.0).toInt()
            return maxOf(1, seconds / 60)
        }

        return null
    }

    /** The first number in the text, digits or an Egyptian word. */
    private fun numberIn(text: String): Double? {

        Regex("(\\d+([.,]\\d+)?)").find(text)?.let { match ->
            return match.value.replace(',', '.').toDoubleOrNull()
        }

        val words = mapOf(
            "نص" to 0.5,
            "ربع" to 0.25,
            "واحد" to 1.0,
            "اتنين" to 2.0,
            "تنين" to 2.0,
            "تلاته" to 3.0,
            "ثلاثه" to 3.0,
            "اربعه" to 4.0,
            "خمسه" to 5.0,
            "سته" to 6.0,
            "سبعه" to 7.0,
            "تمانيه" to 8.0,
            "تسعه" to 9.0,
            "عشره" to 10.0,
            "عشرين" to 20.0,
            "تلاتين" to 30.0,
            "اربعين" to 40.0,
            "خمسين" to 50.0
        )

        for ((word, value) in words) {
            if (text.contains(word)) return value
        }

        return null
    }

    /** "7" or "7 ونص" or "7 الصبح" -> hour and minute. */
    private fun hourAndMinute(command: String): Pair<Int, Int>? {

        val text = toAsciiDigits(command)

        val hour = Regex("(\\d{1,2})").find(text)?.value?.toIntOrNull() ?: return null

        var hourValue = hour

        val pm = text.contains("بعد الظهر") ||
            text.contains("بالليل") ||
            text.contains("مساء") ||
            text.contains("العصر")

        val am = text.contains("الصبح") ||
            text.contains("الفجر") ||
            text.contains("صباح")

        if (pm && hourValue < 12) hourValue += 12
        if (am && hourValue == 12) hourValue = 0

        val minute = if (text.contains("ونص")) 30 else if (text.contains("والربع")) 15 else 0

        if (hourValue !in 0..23) return null

        return hourValue to minute
    }

    /** Everything after the time phrase: what the reminder is about. */
    private fun afterTimePhrase(command: String): String {

        val markers = listOf(
            "ساعه", "ساعة", "دقيقه", "دقيقة", "دقايق", "دقائق", "ثانيه", "ثانية", "ثواني"
        )

        var text = command

        for (marker in markers) {
            val index = text.indexOf(marker)
            if (index >= 0) {
                text = text.substring(index + marker.length)
                break
            }
        }

        return text
            .replace("ونص", " ")
            .trim()
            .trim('،', ':', '.', ' ')
            .replace(Regex("^(علي|على|عن|ان|إن)\\s+"), "")
            .trim()
    }

    /** Arabic-Indic digits to ASCII, so one parser reads every phone. */
    fun toAsciiDigits(text: String): String {

        val builder = StringBuilder(text.length)

        for (character in text) {
            val code = character.code
            when {
                code in 0x0660..0x0669 -> builder.append(code - 0x0660)
                code in 0x06F0..0x06F9 -> builder.append(code - 0x06F0)
                else -> builder.append(character)
            }
        }

        return builder.toString()
    }
}
