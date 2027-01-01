package app.dumlo

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** A clock that only moves when told to. */
class Rig(plan: Plan = Planner.build(45, "Whole body", "Moderate")) {
    var t = 1_000_000L; val log = mutableListOf<Cue>(); val w = WorkoutTimer(plan, { t }) { log += it }
    fun go(s: Int) = repeat(s * 5) { t += 200; w.tick() }
    fun sleep(s: Int) { t += s * 1000L; w.tick() }
}

class CoreTest {
    private fun show(p: Plan) = p.blocks.joinToString("|") { b -> "${b.name}/${b.lead}/${b.rounds}/${b.gap}:" + b.items.joinToString(";") { "${it.name},${it.work},${it.rest}" } }

    @Test fun `plans, timer and spoken lines match the page exactly`() {
        val lines = mutableListOf<String>()
        for (m in Planner.minutes) for (f in Planner.focuses) for (e in Planner.efforts) { val p = Planner.build(m, f, e); lines += "plan $m $f $e = ${p.seconds} ${p.title} ${show(p)}" }
        var t = 0L; lateinit var w: WorkoutTimer
        w = WorkoutTimer(Planner.build(30, "Whole body", "Moderate"), { t }) { c ->
            val say = when (c) { Cue.ENTER -> w.line(); Cue.LATE -> w.again(); Cue.TEN -> w.tenLine(); else -> "" }
            lines += "$t ${c.name.lowercase()} ${w.index} ${w.seconds} ${w.totalLeft} $say".trim()
        }
        fun go(s: Int) = repeat(s * 4) { t += 250; w.tick() }
        go(75); w.pause(); go(40); w.resume(); go(20); w.skip(); go(5); w.back(); w.add(15); go(100); t += 190_000; w.tick(); w.swap("Wall slides"); w.back(); go(30); w.back(); go(2); w.skip(); go(6); w.skip(); go(3); w.skip(); lines += "again " + w.again(); go(3000)
        lines += "skipped " + w.skipped.joinToString(",")
        val want = javaClass.getResource("/parity.txt")!!.readText().trim().lines()
        want.zip(lines).forEachIndexed { i, (a, b) -> assertEquals("line ${i + 1}", a, b) }
        assertEquals(want.size, lines.size)
    }
    @Test fun `built-in plans last the minutes asked for and use known moves`() {
        for (m in Planner.minutes) for (f in Planner.focuses) for (e in Planner.efforts) {
            val p = Planner.build(m, f, e); assertTrue("$m $f $e ${p.seconds}", abs(p.seconds - m * 60) <= 30)
            p.blocks.flatMap { it.items }.forEach { assertNotNull(it.name, Moves.find(it.name)) }
        }
    }
    @Test fun `every move can be drawn inside its frame and its swaps exist`() {
        for (m in Moves.all) {
            val frames = Figure.frames(m); assertEquals(m.name, m.poses.size, frames.size)
            frames.flatten().flatMap { it.points }.forEach { assertTrue("${m.name} ${it.toList()}", it.all(Float::isFinite) && it[0] in -5f..145f && it[1] in -14f..101f) }
            m.alt.forEach { assertNotNull(it, Moves.find(it)) }; assertTrue(Moves.swaps(m.name).isNotEmpty())
        }
    }
    @Test fun `a whole workout ends on time and calls everything once`() {
        val r = Rig(); r.go(r.w.plan.seconds + 9); assertFalse(r.w.over); r.go(1); assertTrue(r.w.over)
        assertEquals(r.w.periods.size - 1, r.log.count { it == Cue.ENTER }); assertEquals(r.w.periods.size * 3, r.log.count { it == Cue.COUNT }); assertEquals(1, r.log.count { it == Cue.DONE })
        assertEquals(r.w.plan.seconds, r.w.done); r.w.plan.blocks.indices.forEach { assertEquals(1f, r.w.blockFraction(it)) }
    }
    @Test fun `a long sleep is caught up and announced once`() {
        val a = Rig(); val b = Rig(); a.go(200); b.go(20); b.log.clear(); b.sleep(180)
        assertEquals(a.w.index, b.w.index); assertEquals(a.w.seconds, b.w.seconds); assertEquals(listOf(Cue.LATE), b.log)
        val c = Rig(); c.sleep(99_999); assertEquals(listOf(Cue.DONE), c.log)
    }
    @Test fun `pause holds the count, and added time shows while paused`() {
        val r = Rig(); r.go(30); val s = r.w.seconds; r.w.pause(); r.go(500); assertEquals(s, r.w.seconds); r.w.add(15); assertEquals(s + 15, r.w.seconds); r.w.resume(); r.go(5); assertEquals(s + 10, r.w.seconds)
    }
    @Test fun `a saved workout comes back at the same second`() {
        val r = Rig(); r.w.skip(); r.w.skip(); r.go(77); val s = JSONObject(r.w.save().toString()); val w = WorkoutTimer.restore(s, { 5_000_000_000L }) {}!!
        assertEquals(r.w.seconds, w.seconds); assertEquals(r.w.now, w.now); assertEquals(r.w.periods, w.periods); assertEquals(r.w.skipped.toList(), w.skipped.toList())
        assertNull(WorkoutTimer.restore(JSONObject("{}"), { 0 }) {})
    }
    @Test fun `controls do nothing once it is over`() {
        val r = Rig(); while (!r.w.over) r.w.skip(); val n = r.log.size; r.w.skip(); r.w.back(); r.w.add(15); r.w.pause(); r.go(5); assertEquals(n, r.log.size); assertFalse(r.w.paused)
    }
    @Test fun `odd plans are tidied or refused`() {
        assertNull(Plan.tidy(null)); assertNull(Plan.tidy(JSONObject("{}"))); assertNull(Plan.tidy(JSONObject("""{"blocks":[{"items":[]}]}"""))); assertNull(Plan.tidy(JSONObject("""{"blocks":"no"}""")))
        val p = Plan.tidy(JSONObject("""{"title":"${"x".repeat(99)}","note":null,"blocks":[{"name":"A","lead":60,"rounds":99,"items":[{"n":"knee PUSH-UPS","s":"9999","r":-4,"tip":"no"},{"n":"","s":5},{"n":"Odd one","s":"abc","tip":"Slowly."}]}]}"""))!!
        assertEquals(50, p.title.length); assertEquals("", p.note); assertEquals(0, p.blocks[0].lead); assertEquals(listOf(Item("Knee push-ups", 300, 0), Item("Odd one", 40, 15, "Slowly.")), p.blocks[0].items); assertTrue(p.seconds <= 7200)
        assertEquals(p, Plan.tidy(JSONObject(p.json().toString())))
    }
}
