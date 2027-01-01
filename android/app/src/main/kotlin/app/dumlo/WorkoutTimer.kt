package app.dumlo

import org.json.JSONArray
import org.json.JSONObject

/** A length of time, as a person would say it. */
fun spoken(s: Int): String {
    val m = s / 60; val r = s % 60
    return when {
        m == 0 -> if (s == 1) "1 second" else "$s seconds"
        r == 30 -> if (m == 1) "a minute and a half" else "$m and a half minutes"
        else -> "$m ${if (m == 1) "minute" else "minutes"}${if (r > 0) " $r" else ""}"
    }
}
fun clockText(s: Int) = if (s < 60) "$s" else "${s / 60}:${(s % 60).toString().padStart(2, '0')}"

enum class Cue { ENTER, LATE, COUNT, SIDES, HALF, TEN, DONE }

/**
 * The workout clock, the same rules as core/timer.js. It knows nothing about screens or sound: call [tick] a few
 * times a second and it reports through [on]. The count comes from the moment the period ends, so it stays right
 * however rarely the phone lets the app run.
 */
class WorkoutTimer(val plan: Plan, private val clock: () -> Long, private val on: (Cue) -> Unit) {
    var periods: List<Period> = listOf(Period(Period.Kind.READY, 10)) + plan.periods(); private set
    var index = 0; private set
    var paused = false; private set
    var over = false; private set
    val skipped = linkedSetOf<String>()
    private var end = clock() + 10_000L
    private var left = 0L
    private var last = 11

    val now: Period get() = periods[index]
    /** The move being done, or the one after this rest. */
    fun next(from: Int = index): Period? = periods.drop(from).firstOrNull { it.kind == Period.Kind.WORK }
    private fun millis() = (if (paused) left else end - clock()).coerceAtLeast(0)
    val seconds: Int get() = ((millis() + 999) / 1000).toInt()
    val fraction: Float get() = (millis() / 1000f / now.seconds).coerceIn(0f, 1f)
    val totalLeft: Int get() = seconds + periods.drop(index + 1).sumOf { it.seconds }
    /** Seconds of the plan already behind us. */
    val done: Int get() = if (over) periods.drop(1).sumOf { it.seconds } else periods.drop(1).take((index - 1).coerceAtLeast(0)).sumOf { it.seconds } + if (index > 0) now.seconds - seconds else 0
    fun blockFraction(b: Int): Float {
        val total = periods.filter { it.kind != Period.Kind.READY && it.block == b }.sumOf { it.seconds }
        val gone = periods.withIndex().filter { (_, p) -> p.kind != Period.Kind.READY && p.block == b }.sumOf { (i, p) -> if (i < index || over) p.seconds else if (i == index) p.seconds - seconds else 0 }
        return if (total == 0) 0f else (gone.toFloat() / total).coerceIn(0f, 1f)
    }
    private fun mark() { last = seconds + 1 }

    /** True when the screen needs drawing again. */
    fun tick(): Boolean {
        if (paused || over) return false
        val now0 = clock(); var late = -1L
        while (now0 >= end) {
            if (index >= periods.lastIndex) { over = true; on(Cue.DONE); return true }
            late = now0 - end; index++; end += now.seconds * 1000L
        }
        val s = seconds; val p = now; val moved = late >= 0
        if (moved) on(if (late > 2500) Cue.LATE else Cue.ENTER)
        else if (s != last) {
            fun hit(t: Int) = s <= t && last > t && last - s < 3
            val half = p.seconds / 2
            if (s in 1..3) on(Cue.COUNT)
            if (p.sides && hit(half)) on(Cue.SIDES)
            else if (p.kind == Period.Kind.WORK && p.seconds >= 60 && hit(half)) on(Cue.HALF)
            else if (p.seconds >= 30 && hit(10)) on(Cue.TEN)
        }
        val draw = moved || s != last; last = s; return draw
    }

    fun pause() { if (paused || over) return; left = millis(); paused = true }
    fun resume() { if (!paused) return; end = clock() + left; paused = false; mark() }
    private fun jump(i: Int) {
        if (over) return
        if (i > periods.lastIndex) { paused = false; over = true; on(Cue.DONE); return }
        index = i.coerceAtLeast(0); paused = false; end = clock() + now.seconds * 1000L; mark(); on(Cue.ENTER)
    }
    fun skip() { if (now.kind == Period.Kind.WORK && seconds > now.seconds / 2) skipped += now.name; jump(index + 1) }
    /** Start this move again, or go to the one before if it has only just begun. */
    fun back() {
        if (now.kind == Period.Kind.WORK && now.seconds - seconds > 3) return jump(index)
        jump((index - 1 downTo 0).firstOrNull { periods[it].kind == Period.Kind.WORK } ?: 0)
    }
    fun add(s: Int) { if (over) return; if (paused) left += s * 1000L else end += s * 1000L; periods = periods.mapIndexed { i, p -> if (i == index) p.copy(seconds = p.seconds + s) else p }; mark() }
    fun swap(to: String) {
        val old = next()?.name ?: return; val tip = Moves.find(to)?.tip ?: ""
        periods = periods.mapIndexed { i, p -> if (i >= index && p.kind == Period.Kind.WORK && p.name == old) p.copy(name = to, tip = tip) else p }
    }

    /** What to say when a period begins. */
    fun line(): String {
        val p = now; val n = next()?.name ?: ""
        return when {
            p.kind == Period.Kind.READY -> "Get ready. First, $n."
            p.kind == Period.Kind.WORK -> "${if (periods.getOrNull(index - 1)?.kind == Period.Kind.WORK) "Switch." else "Go."} ${p.name}, ${spoken(p.seconds)}."
            p.pause == Period.Pause.BLOCK -> "${plan.blocks.getOrNull(p.block - 1)?.let { it.name + " done. " } ?: ""}Break, ${spoken(p.seconds)}. Next, $n."
            p.pause == Period.Pause.ROUND -> "Round ${p.round} of ${plan.blocks[p.block].rounds} done. Break, ${spoken(p.seconds)}. Next, $n."
            p.seconds <= 12 -> "Next, $n."
            else -> "Rest, ${spoken(p.seconds)}. Next, $n."
        }
    }
    /** Where we are, for "what was that again?" */
    fun again(): String {
        val t = spoken(seconds)
        return if (now.kind == Period.Kind.WORK) "${now.name}. $t left." else "${if (now.kind == Period.Kind.READY) "Get ready" else "Rest"}. ${next()?.name} in $t."
    }
    fun tenLine(): String = if (now.kind != Period.Kind.WORK) "10 seconds. Get ready." else periods.getOrNull(index + 1)?.takeIf { it.kind == Period.Kind.WORK }?.let { "10 seconds. Next, ${it.name}." } ?: "10 seconds."

    fun save(): JSONObject = JSONObject().put("plan", plan.json()).put("i", index).put("left", millis()).put("skipped", JSONArray(skipped.toList())).put("at", clock())
        .put("ps", JSONArray(periods.map { p -> JSONObject().put("k", p.kind.name).put("s", p.seconds).put("n", p.name).put("tip", p.tip).put("b", p.block).put("r", p.round).put("p", p.pause?.name ?: "") }))

    companion object {
        /** Picks a saved workout up again at the same second. Null if the save can't be read. */
        fun restore(o: JSONObject, clock: () -> Long, on: (Cue) -> Unit): WorkoutTimer? = runCatching {
            val t = WorkoutTimer(Plan.tidy(o.getJSONObject("plan"))!!, clock, on); val a = o.getJSONArray("ps")
            t.periods = (0 until a.length()).map { a.getJSONObject(it) }.map { Period(Period.Kind.valueOf(it.getString("k")), it.getInt("s"), it.optString("n"), it.optString("tip"), it.getInt("b"), it.getInt("r"), it.optString("p").takeIf(String::isNotEmpty)?.let(Period.Pause::valueOf)) }
            t.index = o.getInt("i").coerceIn(0, t.periods.lastIndex); t.end = clock() + o.getLong("left"); t.mark()
            o.optJSONArray("skipped")?.let { s -> (0 until s.length()).forEach { t.skipped += s.getString(it) } }
            t
        }.getOrNull()
    }
}
