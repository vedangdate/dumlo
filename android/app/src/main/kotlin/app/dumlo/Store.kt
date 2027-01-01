package app.dumlo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** What the planner asks for. [keep] holds every time, [ask] is for today only. */
data class Wish(val minutes: Int = 30, val focus: String = "Whole body", val effort: String = "Gentle", val ask: String = "", val keep: String = "")
data class Options(val voice: Boolean = true, val voiceName: String = "", val calls: Boolean = true, val beeps: Boolean = true, val listen: Boolean = false, val look: String = "auto")
data class Done(val id: String, val title: String, val at: Long, val seconds: Int, val planned: Int, val whole: Boolean, val skipped: List<String> = emptyList(), val rate: String = "", val note: String = "")

/** Everything Dumlo remembers, on this phone only. The Claude key is not here: see [Vault]. */
class Store(ctx: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val p = ctx.getSharedPreferences("dumlo", Context.MODE_PRIVATE)
    private fun put(k: String, v: String?) = p.edit().apply { if (v == null) remove(k) else putString(k, v) }.apply()
    private fun read(k: String): JSONObject? = p.getString(k, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    private fun rows(k: String): List<JSONObject> = p.getString(k, null)?.let { s -> runCatching { JSONArray(s).let { a -> (0 until a.length()).map(a::getJSONObject) } }.getOrNull() }.orEmpty()

    val plans: List<Plan> get() = rows("plans").mapNotNull { Plan.tidy(it) }.ifEmpty { listOf(Plan.first()) }
    val current: Plan get() = plans.let { all -> all.find { it.id == p.getString("current", "") } ?: all.first() }
    fun open(id: String) = put("current", id)
    /** Saves a plan in its place, or at the top when it is new. */
    fun keep(plan: Plan) { val all = plans; write(if (all.any { it.id == plan.id }) all.map { if (it.id == plan.id) plan else it } else listOf(plan) + all) }
    fun drop(id: String) = write(plans.filter { it.id != id })
    private fun write(all: List<Plan>) = put("plans", JSONArray(all.take(60).map { it.json() }).toString())

    var wish: Wish
        get() = read("wish")?.let { Wish(it.optInt("minutes", 30), it.optString("focus", "Whole body"), it.optString("effort", "Gentle"), it.optString("ask"), it.optString("keep")) } ?: Wish()
        set(w) = put("wish", JSONObject().put("minutes", w.minutes).put("focus", w.focus).put("effort", w.effort).put("ask", w.ask.take(600)).put("keep", w.keep.take(600)).toString())
    var options: Options
        get() = read("options")?.let { Options(it.optBoolean("voice", true), it.optString("voiceName"), it.optBoolean("calls", true), it.optBoolean("beeps", true), it.optBoolean("listen"), it.optString("look", "auto")) } ?: Options()
        set(o) = put("options", JSONObject().put("voice", o.voice).put("voiceName", o.voiceName).put("calls", o.calls).put("beeps", o.beeps).put("listen", o.listen).put("look", o.look).toString())

    /** A workout that was cut short, for six hours. */
    var live: JSONObject?
        get() = read("live")?.takeIf { now() - it.optLong("saved") < 6 * 3_600_000L }
        set(o) = put("live", o?.put("saved", now())?.toString())

    val log: List<Done> get() = rows("log").map { o -> Done(o.optString("id"), o.optString("title"), o.optLong("at"), o.optInt("seconds"), o.optInt("planned"), o.optBoolean("whole"), o.optJSONArray("skipped")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty(), o.optString("rate"), o.optString("note")) }
    fun record(d: Done) { val l = log; saveLog(if (l.any { it.id == d.id }) l.map { if (it.id == d.id) d else it } else listOf(d) + l) }
    fun forget(id: String) = saveLog(log.filter { it.id != id })
    private fun saveLog(l: List<Done>) = put("log", JSONArray(l.take(400).map { d -> JSONObject().put("id", d.id).put("title", d.title).put("at", d.at).put("seconds", d.seconds).put("planned", d.planned).put("whole", d.whole).put("skipped", JSONArray(d.skipped)).put("rate", d.rate).put("note", d.note) }).toString())
}

fun minutes(s: Int) = if (s in 1..59) 1 else (s / 60.0).roundToInt()

/** The workout a new install opens with: made up, short, and easy to change. */
fun Plan.Companion.first() = Plan("first", "First session", "A short one to get to know the timer.", listOf(
    Block("Warm-up", 0, 1, 0, listOf(Item("March on the spot", 60), Item("Hip circles", 45), Item("Slow squats", 45))),
    Block("Strength", 30, 2, 60, listOf(Item("Chair squats", 40, 20), Item("Wall push-ups", 40, 20), Item("Bird dogs", 40, 20))),
    Block("Stretch", 20, 1, 0, listOf(Item("Child's pose", 40, 10), Item("Calf stretch", 60, 10), Item("Neck stretch", 40))),
))
