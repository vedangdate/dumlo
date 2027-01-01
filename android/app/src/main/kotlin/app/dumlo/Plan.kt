package app.dumlo

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/** A move in a plan: [work] seconds, then [rest] seconds. */
data class Item(val name: String, val work: Int, val rest: Int = 0, val tip: String = "")
/** [lead] is the break before the block, [gap] the break between its rounds. */
data class Block(val name: String, val lead: Int, val rounds: Int, val gap: Int, val items: List<Item>)
data class Plan(val id: String, val title: String, val note: String, val blocks: List<Block>) {
    /** The flat list of timed periods that the timer walks through. */
    fun periods(): List<Period> = blocks.flatMapIndexed { bi, b ->
        (0 until b.rounds).flatMap { round ->
            buildList {
                val brk = if (round > 0) b.gap else b.lead
                if (brk > 0) add(Period(Period.Kind.REST, brk, block = bi, round = round, pause = if (round > 0) Period.Pause.ROUND else Period.Pause.BLOCK))
                b.items.forEachIndexed { i, it ->
                    add(Period(Period.Kind.WORK, it.work, it.name, it.tip.ifBlank { Moves.find(it.name)?.tip ?: "" }, bi, round))
                    if (it.rest > 0 && i < b.items.lastIndex) add(Period(Period.Kind.REST, it.rest, block = bi, round = round))
                }
            }
        }
    }
    val seconds: Int get() = periods().sumOf { it.seconds }
    fun block(i: Int, f: (Block) -> Block) = copy(blocks = blocks.mapIndexed { k, b -> if (k == i) f(b) else b })
    fun item(b: Int, i: Int, f: (Item) -> Item) = block(b) { it.copy(items = it.items.mapIndexed { k, x -> if (k == i) f(x) else x }) }

    fun json(): JSONObject = JSONObject().put("id", id).put("title", title).put("note", note).put("blocks", JSONArray(blocks.map { b ->
        JSONObject().put("name", b.name).put("lead", b.lead).put("rounds", b.rounds).put("gap", b.gap).put("items", JSONArray(b.items.map { i ->
            JSONObject().put("n", i.name).put("s", i.work).put("r", i.rest).apply { if (i.tip.isNotBlank()) put("tip", i.tip) } })) }))

    companion object {
        fun newId() = "plan-" + System.currentTimeMillis().toString(36) + (0..3).map { "abcdefghijkmnpqrstuvwxyz23456789".random() }.joinToString("")

        /** Checks and tidies a plan from Claude or from storage. Null when there is nothing usable in it. */
        fun tidy(o: JSONObject?, id: String? = null): Plan? {
            fun str(v: Any?, n: Int) = (if (v == null || v == JSONObject.NULL) "" else v.toString()).trim().take(n)
            fun num(v: Any?, min: Int, max: Int, or: Int): Int { val d = (v as? Number)?.toDouble() ?: str(v, 12).toDoubleOrNull() ?: or.toDouble(); return ((if (d.isFinite()) d else or.toDouble()).coerceIn(-9999.0, 9999.0) / 5).roundToInt().times(5).coerceIn(min, max) }
            fun list(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            var blocks = list(o?.optJSONArray("blocks")).take(8).map { b ->
                Block(str(b.opt("name"), 30).ifEmpty { "Block" }, num(b.opt("lead"), 0, 180, 30), (b.opt("rounds") as? Number)?.toDouble()?.coerceIn(1.0, 8.0)?.roundToInt() ?: 1, num(b.opt("gap"), 0, 180, 45),
                    list(b.optJSONArray("items")).take(14).mapNotNull { i ->
                        val n = str(i.opt("n"), 40); val m = Moves.find(n)
                        if (n.isEmpty()) null else Item(m?.name ?: n, num(i.opt("s"), 10, 300, 40), num(i.opt("r"), 0, 120, 15), if (m == null) str(i.opt("tip"), 180) else "")
                    })
            }.filter { it.items.isNotEmpty() }
            if (blocks.isEmpty()) return null
            blocks = blocks.mapIndexed { i, b -> if (i == 0) b.copy(lead = 0) else b }
            var plan = Plan(id ?: str(o?.opt("id"), 40).ifEmpty { newId() }, str(o?.opt("title"), 50).ifEmpty { "Workout" }, str(o?.opt("note"), 220), blocks)
            while (plan.seconds > 7200 && plan.blocks.any { it.rounds > 1 }) plan = plan.copy(blocks = plan.blocks.map { if (it.rounds > 1) it.copy(rounds = it.rounds - 1) else it })
            return plan
        }
    }
}

data class Period(val kind: Kind, val seconds: Int, val name: String = "", val tip: String = "", val block: Int = 0, val round: Int = 0, val pause: Pause? = null) {
    enum class Kind { READY, WORK, REST }
    enum class Pause { BLOCK, ROUND }
    val sides: Boolean get() = kind == Kind.WORK && Moves.find(name)?.sides == true
}

/** The built-in planner. It needs no connection, so there is always a workout to do. */
object Planner {
    val minutes = listOf(10, 20, 30, 45, 60)
    val focuses = listOf("Whole body", "Shoulders", "Core", "Legs", "Stretch only")
    val efforts = listOf("Gentle", "Moderate")
    private val pick = mapOf(
        "Shoulders" to listOf("Knee push-ups", "Shoulder taps", "Y raises", "Glute bridges", "Wall slides", "Dead bugs"),
        "Core" to listOf("Dead bugs", "Bird dogs", "Knee plank", "Glute bridges", "Shoulder taps", "Slow squats"),
        "Legs" to listOf("Chair squats", "Glute bridges", "Reverse lunges", "Calf raises", "Bird dogs", "Side leg lifts"),
        "Whole body" to listOf("Chair squats", "Knee push-ups", "Glute bridges", "Y raises", "Dead bugs", "Reverse lunges"),
    )
    private val stretches = listOf("Cat and cow", "Child's pose", "Lying twist", "Figure four stretch", "Seated forward fold", "Cross-body shoulder stretch", "Overhead triceps stretch", "Chest opener", "Standing quad stretch", "Neck stretch", "Calf stretch")

    fun build(minutes: Int, focus: String, effort: String, id: String = Plan.newId(), title: String? = null): Plan {
        val easy = effort != "Moderate"; val only = focus == "Stretch only"; val blocks = mutableListOf<Block>()
        val warm = (minutes * .15).roundToInt().coerceIn(2, 7); val stretch = if (only) minutes - 2 else (minutes * .2).roundToInt().coerceIn(2, 10)
        val cardio = if (!only && minutes >= 25) (minutes * .17).roundToInt() else 0
        blocks += Block("Warm-up", 0, 1, 0, (if (only) listOf("March on the spot", "Shoulder rolls") else listOf("March on the spot", "Arm circles", "Shoulder rolls", "Slow squats", "Hip circles").take(warm.coerceIn(2, 5))).map { Item(it, 60) })
        if (!only) {
            val room = (minutes - warm - stretch - cardio) * 60; val n = if (room < 500) 4 else if (room < 900) 5 else 6
            blocks += Block("Strength", 30, (room.toDouble() / (n * (if (easy) 60 else 55) + 40)).roundToInt().coerceIn(1, 8), 60, pick[focus].orEmpty().ifEmpty { pick.getValue("Whole body") }.take(n).map { Item(it, 40, if (easy) 20 else 15) })
            if (cardio > 0) blocks += Block("Conditioning", 45, (cardio * 60 / 220.0).roundToInt().coerceAtLeast(1), 20, listOf("Step jacks", "Standing punches", "Side steps", "Heel digs").map { Item(it, 35, if (easy) 20 else 15) })
        }
        blocks += Block("Stretch", 20, if (only) (minutes / 15.0).roundToInt().coerceAtLeast(1) else 1, if (only) 20 else 0, stretches.take((stretch * .95).roundToInt().coerceIn(2, stretches.size)).map { Item(it, 50, 10) })
        return fit(Plan(id, title ?: "${if (only) "Stretch" else focus}, $minutes min", "", blocks), minutes)
    }

    private fun top(b: Block) = if (b.rounds > 1 && b.name != "Stretch") 60 else 120

    /** Nudges the work periods until the whole plan lasts the minutes asked for. */
    fun fit(plan: Plan, minutes: Int): Plan {
        var p = plan; val want = minutes * 60
        for (n in 0 until 600) {
            val diff = want - p.seconds; if (abs(diff) < 5) break
            val at = p.blocks.flatMapIndexed { b, x -> x.items.indices.map { b to it } }; val (b, i) = at[n % at.size]; val block = p.blocks[b]; val step = if (diff > 0) 5 else -5
            if (abs(diff) < 5 * block.rounds) { if (p.blocks.all { abs(diff) < 5 * it.rounds }) break; continue }
            val next = block.items[i].work + step
            if (next in 20..top(block)) p = p.item(b, i) { it.copy(work = next) }
            else if (p.blocks.all { x -> x.items.all { if (step > 0) it.work >= top(x) else it.work <= 20 } }) {
                val big = p.blocks.indices.maxBy { p.blocks[it].rounds * p.blocks[it].items.size }; val r = p.blocks[big].rounds + if (step > 0) 1 else -1
                if (r !in 1..8) break
                p = p.block(big) { it.copy(rounds = r) }
            }
        }
        return p
    }
}
