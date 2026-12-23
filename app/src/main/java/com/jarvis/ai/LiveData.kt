package com.jarvis.ai

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The live numbers on the home screen: prayer times, the weather and the
 * dollar.
 *
 * Every one of them comes from a real source, fetched on the phone:
 *
 * - Prayer times: Aladhan (`api.aladhan.com`), calculation method 5, the
 *   Egyptian General Authority of Survey, for Cairo, in Africa/Cairo time.
 * - Weather: Open-Meteo (`api.open-meteo.com`), the current temperature and
 *   the day's high and low for Cairo's coordinates. No key.
 * - The dollar: `open.er-api.com`, the USD to EGP rate, with the time the
 *   source last updated it.
 *
 * Nothing here is guessed. When a source cannot be reached the last good answer
 * is shown with its age, and when there is no answer at all the app says so
 * instead of making a number up.
 */
object LiveData {

    private const val PREFS = "jarvis_live"

    private const val KEY_CACHE = "cache"

    /** Cairo, where he lives. */
    const val CAIRO_LATITUDE = 30.0444

    const val CAIRO_LONGITUDE = 31.2357

    /** Egyptian General Authority of Survey. */
    private const val PRAYER_METHOD = 5

    private const val PRAYER_URL =
        "https://api.aladhan.com/v1/timingsByCity?city=Cairo&country=Egypt&method=" +
            PRAYER_METHOD

    private const val WEATHER_URL =
        "https://api.open-meteo.com/v1/forecast?latitude=" + CAIRO_LATITUDE +
            "&longitude=" + CAIRO_LONGITUDE +
            "&current=temperature_2m,apparent_temperature,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min" +
            "&timezone=Africa%2FCairo"

    private const val DOLLAR_URL = "https://open.er-api.com/v6/latest/USD"

    /** How old a cached answer may be before it is fetched again. */
    private const val FRESH_MINUTES = 20L

    data class Snapshot(
        val fajr: String = "",
        val sunrise: String = "",
        val dhuhr: String = "",
        val asr: String = "",
        val maghrib: String = "",
        val isha: String = "",
        val prayerDate: String = "",
        val temperature: Int? = null,
        val feelsLike: Int? = null,
        val high: Int? = null,
        val low: Int? = null,
        val weatherCode: Int? = null,
        val dollarEgp: Double? = null,
        val dollarUpdated: String = "",
        val fetchedAt: Long = 0L
    ) {

        val hasPrayers: Boolean
            get() = fajr.isNotBlank() && dhuhr.isNotBlank()

        val hasWeather: Boolean
            get() = temperature != null

        val hasDollar: Boolean
            get() = dollarEgp != null

        val isEmpty: Boolean
            get() = !hasPrayers && !hasWeather && !hasDollar
    }

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ==============================
    // CACHE
    // ==============================

    fun cached(context: Context): Snapshot {

        val raw = prefs(context).getString(KEY_CACHE, "") ?: ""

        if (raw.isBlank()) return Snapshot()

        return try {
            val json = JSONObject(raw)
            Snapshot(
                fajr = json.optString("fajr"),
                sunrise = json.optString("sunrise"),
                dhuhr = json.optString("dhuhr"),
                asr = json.optString("asr"),
                maghrib = json.optString("maghrib"),
                isha = json.optString("isha"),
                prayerDate = json.optString("prayerDate"),
                temperature = json.optInt("temp", -999).takeIf { it != -999 },
                feelsLike = json.optInt("feels", -999).takeIf { it != -999 },
                high = json.optInt("high", -999).takeIf { it != -999 },
                low = json.optInt("low", -999).takeIf { it != -999 },
                weatherCode = json.optInt("code", -999).takeIf { it != -999 },
                dollarEgp = json.optDouble("usd", Double.NaN)
                    .takeIf { !it.isNaN() },
                dollarUpdated = json.optString("usdUpdated"),
                fetchedAt = json.optLong("at")
            )
        } catch (_: Exception) {
            Snapshot()
        }
    }

    private fun save(context: Context, snapshot: Snapshot) {

        val json = JSONObject()
            .put("fajr", snapshot.fajr)
            .put("sunrise", snapshot.sunrise)
            .put("dhuhr", snapshot.dhuhr)
            .put("asr", snapshot.asr)
            .put("maghrib", snapshot.maghrib)
            .put("isha", snapshot.isha)
            .put("prayerDate", snapshot.prayerDate)
            .put("temp", snapshot.temperature ?: -999)
            .put("feels", snapshot.feelsLike ?: -999)
            .put("high", snapshot.high ?: -999)
            .put("low", snapshot.low ?: -999)
            .put("code", snapshot.weatherCode ?: -999)
            .put("usd", snapshot.dollarEgp ?: Double.NaN)
            .put("usdUpdated", snapshot.dollarUpdated)
            .put("at", snapshot.fetchedAt)

        prefs(context).edit().putString(KEY_CACHE, json.toString()).apply()
    }

    fun isFresh(context: Context): Boolean {

        val snapshot = cached(context)

        if (snapshot.fetchedAt <= 0L) return false

        val age = System.currentTimeMillis() - snapshot.fetchedAt

        return age < FRESH_MINUTES * 60_000L
    }

    /**
     * Fetches whatever is missing or stale. Blocking: call it from a worker
     * thread. A source that fails keeps its old value.
     */
    fun refresh(context: Context, force: Boolean = false): Snapshot {

        val previous = cached(context)

        if (!force && isFresh(context) && !previous.isEmpty) return previous

        var snapshot = previous

        if (force || !previous.hasPrayers || isStale(previous.fetchedAt)) {
            fetchPrayers()?.let { part ->
                snapshot = snapshot.copy(
                    fajr = part.fajr.ifBlank { snapshot.fajr },
                    sunrise = part.sunrise.ifBlank { snapshot.sunrise },
                    dhuhr = part.dhuhr.ifBlank { snapshot.dhuhr },
                    asr = part.asr.ifBlank { snapshot.asr },
                    maghrib = part.maghrib.ifBlank { snapshot.maghrib },
                    isha = part.isha.ifBlank { snapshot.isha },
                    prayerDate = part.prayerDate.ifBlank { snapshot.prayerDate }
                )
            }
        }

        if (force || !previous.hasWeather || isStale(previous.fetchedAt)) {
            fetchWeather()?.let { part ->
                snapshot = snapshot.copy(
                    temperature = part.temperature ?: snapshot.temperature,
                    feelsLike = part.feelsLike ?: snapshot.feelsLike,
                    high = part.high ?: snapshot.high,
                    low = part.low ?: snapshot.low,
                    weatherCode = part.weatherCode ?: snapshot.weatherCode
                )
            }
        }

        if (force || !previous.hasDollar || isStale(previous.fetchedAt)) {
            fetchDollar()?.let { part ->
                snapshot = snapshot.copy(
                    dollarEgp = part.dollarEgp ?: snapshot.dollarEgp,
                    dollarUpdated = part.dollarUpdated.ifBlank { snapshot.dollarUpdated }
                )
            }
        }

        snapshot = snapshot.copy(fetchedAt = System.currentTimeMillis())

        save(context, snapshot)

        return snapshot
    }

    private fun isStale(fetchedAt: Long): Boolean =
        fetchedAt <= 0L ||
            System.currentTimeMillis() - fetchedAt > FRESH_MINUTES * 60_000L

    // ==============================
    // PRAYERS
    // ==============================

    private data class PrayerPart(
        val fajr: String = "",
        val sunrise: String = "",
        val dhuhr: String = "",
        val asr: String = "",
        val maghrib: String = "",
        val isha: String = "",
        val prayerDate: String = ""
    )

    private fun fetchPrayers(): PrayerPart? {

        val body = get(PRAYER_URL, 12000) ?: return null

        return try {
            val data = JSONObject(body).optJSONObject("data") ?: return null
            val timings = data.optJSONObject("timings") ?: return null

            PrayerPart(
                fajr = clean(timings.optString("Fajr")),
                sunrise = clean(timings.optString("Sunrise")),
                dhuhr = clean(timings.optString("Dhuhr")),
                asr = clean(timings.optString("Asr")),
                maghrib = clean(timings.optString("Maghrib")),
                isha = clean(timings.optString("Isha")),
                prayerDate = data.optJSONObject("date")?.optString("readable") ?: ""
            )
        } catch (_: Exception) {
            null
        }
    }

    /** "05:15 (EET)" -> "05:15". */
    private fun clean(value: String): String {
        val trimmed = value.substringBefore(' ').trim()
        return if (Regex("^\\d{1,2}:\\d{2}$").matches(trimmed)) trimmed else ""
    }

    /** The next prayer after now, as name and time. */
    fun nextPrayer(snapshot: Snapshot): Pair<String, String>? {

        val entries = listOf(
            "الفجر" to snapshot.fajr,
            "الظهر" to snapshot.dhuhr,
            "العصر" to snapshot.asr,
            "المغرب" to snapshot.maghrib,
            "العشاء" to snapshot.isha
        ).filter { it.second.isNotBlank() }

        if (entries.isEmpty()) return null

        val now = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"))

        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

        for ((name, time) in entries) {
            val parts = time.split(":")
            val minutes = (parts.getOrNull(0)?.toIntOrNull() ?: continue) * 60 +
                (parts.getOrNull(1)?.toIntOrNull() ?: 0)
            if (minutes > nowMinutes) return name to time
        }

        return entries.first()
    }

    // ==============================
    // WEATHER
    // ==============================

    private data class WeatherPart(
        val temperature: Int? = null,
        val feelsLike: Int? = null,
        val high: Int? = null,
        val low: Int? = null,
        val weatherCode: Int? = null
    )

    private fun fetchWeather(): WeatherPart? {

        val body = get(WEATHER_URL, 12000) ?: return null

        return try {
            val json = JSONObject(body)
            val current = json.optJSONObject("current")
            val daily = json.optJSONObject("daily")

            WeatherPart(
                temperature = current?.optDouble("temperature_2m", Double.NaN)
                    ?.takeIf { !it.isNaN() }?.toInt(),
                feelsLike = current?.optDouble("apparent_temperature", Double.NaN)
                    ?.takeIf { !it.isNaN() }?.toInt(),
                weatherCode = current?.optInt("weather_code", -1)?.takeIf { it >= 0 },
                high = daily?.optJSONArray("temperature_2m_max")
                    ?.optDouble(0, Double.NaN)?.takeIf { !it.isNaN() }?.toInt(),
                low = daily?.optJSONArray("temperature_2m_min")
                    ?.optDouble(0, Double.NaN)?.takeIf { !it.isNaN() }?.toInt()
            )
        } catch (_: Exception) {
            null
        }
    }

    /** WMO weather codes, in Egyptian Arabic. */
    fun weatherText(code: Int?): String = when (code) {
        null -> ""
        0 -> "صافي"
        1 -> "صافي تقريباً"
        2 -> "غيوم متفرقة"
        3 -> "غيوم"
        45, 48 -> "شبورة"
        51, 53, 55, 56, 57 -> "رذاذ"
        61, 63, 65 -> "مطر"
        66, 67 -> "مطر متجمد"
        71, 73, 75, 77 -> "تلج"
        80, 81, 82 -> "مطر غزير"
        85, 86 -> "تلج خفيف"
        95 -> "رعد"
        96, 99 -> "رعد ومطر"
        else -> ""
    }

    // ==============================
    // DOLLAR
    // ==============================

    private data class DollarPart(
        val dollarEgp: Double? = null,
        val dollarUpdated: String = ""
    )

    private fun fetchDollar(): DollarPart? {

        val body = get(DOLLAR_URL, 12000) ?: return null

        return try {
            val json = JSONObject(body)

            if (json.optString("result") != "success") return null

            val rate = json.optJSONObject("rates")?.optDouble("EGP", Double.NaN)
                ?.takeIf { !it.isNaN() } ?: return null

            DollarPart(
                dollarEgp = rate,
                dollarUpdated = json.optString("time_last_update_utc")
            )
        } catch (_: Exception) {
            null
        }
    }

    // ==============================
    // NETWORK
    // ==============================

    private fun get(url: String, timeoutMillis: Int): String? {

        var connection: HttpURLConnection? = null

        return try {

            connection = URL(url).openConnection() as HttpURLConnection

            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            connection.instanceFollowRedirects = true
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/json")

            if (connection.responseCode !in 200..299) return null

            connection.inputStream.bufferedReader(Charsets.UTF_8)
                .use { it.readText() }

        } catch (_: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    // ==============================
    // WHAT THE SCREEN SHOWS
    // ==============================

    /** Three short items for the HUD strip. */
    fun strip(snapshot: Snapshot): List<String> {

        val items = mutableListOf<String>()

        nextPrayer(snapshot)?.let { (name, time) ->
            items.add("$name $time")
        }

        snapshot.temperature?.let { degrees ->
            items.add("$degrees° " + weatherText(snapshot.weatherCode))
        }

        snapshot.dollarEgp?.let { rate ->
            items.add("$ " + String.format(Locale.US, "%.1f", rate))
        }

        return items
    }

    /** "17:00" -> "5:00 م". */
    fun spokenTime(time: String): String {

        val parts = time.split(":")

        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return time
        val minute = parts.getOrNull(1) ?: "00"

        val suffix = if (hour < 12) "ص" else "م"
        val display = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }

        return "$display:$minute $suffix"
    }

    fun today(): String =
        SimpleDateFormat("EEEE d MMMM", Locale("ar", "EG")).format(Date())
}

/**
 * The three live questions answered by voice, without the model: they come from
 * the same sources the home screen shows, so the spoken answer and the screen
 * can never disagree.
 */
object LiveAnswers {

    fun matches(spokenText: String): Boolean {

        val command = JarvisActionRouter.normalize(spokenText)

        if (command.isBlank()) return false

        return isPrayerQuestion(command) ||
            isWeatherQuestion(command) ||
            isDollarQuestion(command)
    }

    /** Blocking: call from a worker thread. */
    fun answer(context: Context, spokenText: String): String {

        val command = JarvisActionRouter.normalize(spokenText)

        val snapshot = try {
            LiveData.refresh(context)
        } catch (_: Exception) {
            LiveData.cached(context)
        }

        return when {
            isPrayerQuestion(command) -> prayers(snapshot)
            isWeatherQuestion(command) -> weather(snapshot)
            isDollarQuestion(command) -> dollar(snapshot)
            else -> ""
        }
    }

    private fun isPrayerQuestion(command: String): Boolean =
        command.contains("مواعيد الصلاه") ||
            command.contains("مواعيد الصلاة") ||
            command.contains("وقت الصلاه") ||
            command.contains("وقت الصلاة") ||
            command.contains("ميعاد الصلاه") ||
            command.contains("الصلاوات") ||
            command.contains("امتي الفجر") ||
            command.contains("امتى الفجر") ||
            command.contains("امتي الظهر") ||
            command.contains("امتي العصر") ||
            command.contains("امتي المغرب") ||
            command.contains("امتي العشا")

    private fun isWeatherQuestion(command: String): Boolean =
        command.contains("الجو") ||
            command.contains("الطقس") ||
            command.contains("الحراره") ||
            command.contains("درجه الحراره") ||
            command.contains("بردان") ||
            command.contains("حر ولا")

    private fun isDollarQuestion(command: String): Boolean =
        command.contains("الدولار") ||
            command.contains("سعر الدولار") ||
            command.contains("العمله") ||
            command.contains("سعر العمله")

    private fun prayers(snapshot: LiveData.Snapshot): String {

        if (!snapshot.hasPrayers) {
            return "مش قادر أوصل لمواعيد الصلاة دلوقتي، جرب تاني بعد شوية."
        }

        fun time(value: String) =
            if (value.isBlank()) "—" else LiveData.spokenTime(value)

        val next = LiveData.nextPrayer(snapshot)

        val body = "الفجر " + time(snapshot.fajr) +
            "، الظهر " + time(snapshot.dhuhr) +
            "، العصر " + time(snapshot.asr) +
            "، المغرب " + time(snapshot.maghrib) +
            "، العشاء " + time(snapshot.isha) + "."

        return if (next != null) {
            body + " اللي جاي " + next.first + " " + LiveData.spokenTime(next.second) + "."
        } else {
            body
        }
    }

    private fun weather(snapshot: LiveData.Snapshot): String {

        val temperature = snapshot.temperature
            ?: return "مش قادر أجيب الجو دلوقتي، جرب تاني بعد شوية."

        val condition = LiveData.weatherText(snapshot.weatherCode)

        val builder = StringBuilder()

        builder.append("القاهرة دلوقتي $temperature درجة")
        if (condition.isNotBlank()) builder.append("، $condition")

        val high = snapshot.high
        val low = snapshot.low

        if (high != null && low != null) {
            builder.append(". النهارده من $low لـ$high.")
        } else {
            builder.append(".")
        }

        return builder.toString()
    }

    private fun dollar(snapshot: LiveData.Snapshot): String {

        val rate = snapshot.dollarEgp
            ?: return "مش قادر أجيب سعر الدولار دلوقتي، جرب تاني بعد شوية."

        val value = String.format(Locale.US, "%.2f", rate)

        return "الدولار النهارده $value جنيه."
    }
}
