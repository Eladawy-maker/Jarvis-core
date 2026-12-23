package com.jarvis.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What JARVIS remembers.
 *
 * Two things live here: facts he told it to keep ("افتكر إن معايا امتحان
 * الأسبوع الجاي"), and the last few turns of the conversation, so it does not
 * start cold every time the app opens. Both are kept on the phone, in the app's
 * own preferences, and both are handed to the brain with each request as a
 * short block of text. Nothing is uploaded anywhere except inside that request.
 */
object Memory {

    private const val PREFS = "jarvis_memory"

    private const val KEY_FACTS = "facts"

    private const val KEY_TURNS = "turns"

    private const val MAX_FACTS = 40

    private const val MAX_TURNS = 6

    /** How much of it goes to the brain, so a request stays small. */
    private const val PROMPT_FACTS = 8

    private const val PROMPT_TURNS = 3

    private const val PROMPT_ANSWER_CHARS = 120

    data class Fact(
        val text: String,
        val addedAt: Long
    )

    data class Turn(
        val question: String,
        val answer: String,
        val at: Long
    )

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ==============================
    // FACTS
    // ==============================

    fun facts(context: Context): List<Fact> {

        val raw = prefs(context).getString(KEY_FACTS, "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                Fact(
                    text = item.optString("text"),
                    addedAt = item.optLong("at")
                )
            }.filter { it.text.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Keeps a fact, newest first, without duplicates. */
    fun remember(context: Context, text: String): Fact? {

        val clean = text.trim().trim('.', '،', ' ', ':', '-')

        if (clean.length < 2) return null

        val existing = facts(context).filterNot {
            it.text.equals(clean, ignoreCase = true)
        }

        val fact = Fact(clean, System.currentTimeMillis())

        val kept = (listOf(fact) + existing).take(MAX_FACTS)

        val array = JSONArray()

        for (item in kept) {
            array.put(JSONObject().put("text", item.text).put("at", item.addedAt))
        }

        prefs(context).edit().putString(KEY_FACTS, array.toString()).apply()

        return fact
    }

    /** Drops every fact that contains [match], or everything when blank. */
    fun forget(context: Context, match: String): Int {

        val current = facts(context)

        val remaining = if (match.isBlank()) {
            emptyList()
        } else {
            current.filterNot { it.text.contains(match, ignoreCase = true) }
        }

        val array = JSONArray()

        for (item in remaining) {
            array.put(JSONObject().put("text", item.text).put("at", item.addedAt))
        }

        prefs(context).edit().putString(KEY_FACTS, array.toString()).apply()

        return current.size - remaining.size
    }

    // ==============================
    // CONVERSATION
    // ==============================

    fun turns(context: Context): List<Turn> {

        val raw = prefs(context).getString(KEY_TURNS, "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                Turn(
                    question = item.optString("q"),
                    answer = item.optString("a"),
                    at = item.optLong("at")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addTurn(context: Context, question: String, answer: String) {

        if (question.isBlank()) return

        val turn = Turn(
            question = question.trim(),
            answer = answer.trim().take(300),
            at = System.currentTimeMillis()
        )

        val kept = (listOf(turn) + turns(context)).take(MAX_TURNS)

        val array = JSONArray()

        for (item in kept) {
            array.put(
                JSONObject()
                    .put("q", item.question)
                    .put("a", item.answer)
                    .put("at", item.at)
            )
        }

        prefs(context).edit().putString(KEY_TURNS, array.toString()).apply()
    }

    fun forgetTurns(context: Context) {

        prefs(context).edit().putString(KEY_TURNS, "[]").apply()
    }

    // ==============================
    // WHAT GOES TO THE BRAIN
    // ==============================

    /**
     * A short block appended to every request: what he asked it to remember and
     * the last couple of exchanges. Empty when there is nothing to say, so a
     * fresh install sends exactly what it sent before.
     */
    fun promptBlock(context: Context): String {

        val facts = facts(context).take(PROMPT_FACTS)

        val turns = turns(context).take(PROMPT_TURNS).reversed()

        if (facts.isEmpty() && turns.isEmpty()) return ""

        val builder = StringBuilder()

        builder.append("(ذاكرة جارفيس عن المستخدم، استخدمها لو ليها علاقة بالسؤال " +
            "ومتقولهاش من غير ما تسأل: ")

        if (facts.isNotEmpty()) {
            builder.append("حاجات قالها قبل كده: ")
            builder.append(facts.joinToString(" | ") { it.text })
            builder.append(". ")
        }

        if (turns.isNotEmpty()) {
            builder.append("آخر كلام بينكم: ")
            for (turn in turns) {
                val answer = turn.answer.take(PROMPT_ANSWER_CHARS)
                builder.append("س: ").append(turn.question)
                    .append(" ج: ").append(answer).append(" | ")
            }
        }

        builder.append(")")

        return builder.toString()
    }

    // ==============================
    // VOICE COMMANDS
    // ==============================

    /**
     * "افتكر إن ...", "إنت فاكر إيه", "انسى ...", "امسح ذاكرتك". Returns what to
     * say, or null when this is not a memory command.
     */
    fun handle(context: Context, command: String, originalText: String): String? {

        if (command.isBlank()) return null

        val forgetAll = command.contains("امسح ذاكرتك") ||
            command.contains("امسح الذاكره") ||
            command.contains("انسى كل حاجه") ||
            command.contains("انسى كل حاجة") ||
            command.contains("امسح كل حاجه")

        if (forgetAll) {
            val removed = forget(context, "")
            forgetTurns(context)
            return if (removed > 0) {
                "مسحت ذاكرتي. مش فاكر حاجة عنك دلوقتي."
            } else {
                "مكنتش فاكر حاجة أصلاً، ومسحت كل حاجة."
            }
        }

        // The router folds alef maqsura to yaa, so "أنسى" arrives as "انسي".
        val forgetOne = command.startsWith("انسي ") ||
            command.startsWith("انسى ") ||
            command.startsWith("امسح من ذاكرتك ")

        if (forgetOne) {
            val what = originalText
                .substringAfter("انسى", originalText)
                .substringAfter("أنسى", originalText)
                .substringAfter("انسي", originalText)
                .substringAfter("امسح من ذاكرتك", originalText)
                .trim()

            val removed = forget(context, what)

            return if (removed > 0) {
                "نسيت اللي قلته عن $what."
            } else {
                "مكنتش فاكر حاجة عن $what."
            }
        }

        val asksWhatItKnows = command.contains("فاكر ايه") ||
            command.contains("فاكر ايه عني") ||
            command.contains("ذاكرتك فيها ايه") ||
            command.contains("انت فاكر") ||
            command.contains("افتكرت حاجه")

        if (asksWhatItKnows) return summary(context)

        val rememberTriggers = listOf(
            "افتكر ان", "افتكر إن", "احفظ ان", "احفظ إن",
            "خد بالك ان", "خد بالك إن", "متنساش ان", "متنساش إن",
            "فاكر ان", "سجل ان", "سجل إن"
        )

        val trigger = rememberTriggers.firstOrNull {
            command.startsWith(it) || command.contains(" " + it)
        }

        if (trigger != null) {

            val fact = originalText
                .substringAfter(trigger, "")
                .trim()
                .trim('.', '،', ' ')

            if (fact.isBlank()) return "قولي أعمل إيه بالظبط عشان أفتكره."

            remember(context, fact)

            return "تمام، حفظت إن $fact."
        }

        return null
    }

    /** What it remembers, said out loud. */
    fun summary(context: Context): String {

        val facts = facts(context)

        if (facts.isEmpty()) {
            return "لسه مش فاكر حاجة عنك. قولي افتكر إن كذا وأنا هحفظها."
        }

        val format = SimpleDateFormat("d MMMM", Locale("ar", "EG"))

        val list = facts.take(6).joinToString("، ") { fact ->
            fact.text + " (" + format.format(Date(fact.addedAt)) + ")"
        }

        val more = if (facts.size > 6) "، وفيه ${facts.size - 6} غيرهم" else ""

        return "فاكر: $list$more."
    }
}
