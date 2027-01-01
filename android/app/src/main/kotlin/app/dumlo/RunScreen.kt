package app.dumlo

import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** The screen during a workout. Made to be read from across the room: the colour says work or rest, the number says how long. */
class RunScreen(private val a: MainActivity) {
    private val k = a.kit; private val s = a.session; private val tank = TankView(a); private val body: LinearLayout
    private val where: TextView; private val state: TextView; private val what: TextView; private val next: TextView; private val hint: TextView; private val strip = StripView(a, k.look)
    private val count = CountView(a, k.big); private val figure = FigureView(a, true); private val controls: LinearLayout; private val small: LinearLayout; private val end: FrameLayout
    private var phase: Phase? = null; private var mode = ""; private var sheet: android.app.Dialog? = null
    val view: View

    private val wide = a.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    init {
        where = k.one(k.text("", 16, face = k.bold)).apply { gravity = Gravity.CENTER }; end = FrameLayout(a)
        state = k.text("", 24, face = k.bold).apply { gravity = Gravity.CENTER }; what = k.text("", if (wide) 36 else 42, face = k.big).apply { gravity = Gravity.CENTER; maxLines = 2 }; next = k.text("", 20, face = k.bold).apply { gravity = Gravity.CENTER; maxLines = 2 }; hint = k.text("", 15).apply { gravity = Gravity.CENTER; visibility = View.GONE }
        controls = k.row(26) { gravity = Gravity.CENTER }; small = k.row(6) {}
        val top = k.row(8) { addView(end, k.lp(k.dp(48), k.dp(48))); addView(where, k.lp(0, WRAP_CONTENT, 1f)); addView(View(a), k.lp(k.dp(48), k.dp(1))) }
        body = k.col {
            addView(top); addView(strip, k.lp(MATCH_PARENT, k.dp(if (wide) 20 else 34), top = 8))
            if (wide) addView(k.row(24) {
                addView(k.col { gravity = Gravity.CENTER; addView(state); addView(what, k.lp(top = 2)); addView(figure, k.lp(MATCH_PARENT, 0, 1f, top = 4)); addView(next, k.lp(top = 4)); addView(hint); addView(small, k.lp(top = 10)) }, k.lp(0, MATCH_PARENT, 1f))
                addView(k.col { gravity = Gravity.CENTER; addView(count, k.lp(MATCH_PARENT, 0, 1f, top = 12)); addView(controls, k.lp(top = 14)) }, k.lp(0, MATCH_PARENT, 1f))
            }, k.lp(MATCH_PARENT, 0, 1f, top = 6))
            else { addView(state, k.lp(top = 14)); addView(what, k.lp(top = 2)); addView(figure, k.lp(MATCH_PARENT, 0, .46f, top = 8)); addView(count, k.lp(MATCH_PARENT, 0, 1f, top = 18)); addView(next, k.lp(top = 16)); addView(hint, k.lp(top = 6)); addView(controls, k.lp(top = 18)); addView(small, k.lp(top = 18)) }
        }
        count.setOnClickListener { s.toggle() }
        view = FrameLayout(a).apply { addView(tank); addView(body) }
    }
    fun room(p: IntArray) = body.setPadding(k.dp(16) + p[0], k.dp(10) + p[1], k.dp(16) + p[2], k.dp(14) + p[3])
    fun close() { sheet?.dismiss() }

    private fun dress(ph: Phase, paused: Boolean) {
        phase = ph; val back = ph.ink and 0xFFFFFF or 0x26000000
        listOf(state, what, next).forEach { it.setTextColor(ph.ink) }; where.setTextColor(ph.ink); hint.setTextColor(ph.ink)
        strip.work = ph.ink; strip.rest = ph.ink and 0xFFFFFF or (0x99 shl 24); strip.past = ph.fill.let { if (a.kit.look.dark) 0xFF000000.toInt() or blend(ph.base, ph.ink, .28f) else blend(ph.base, ph.ink, .24f) }; strip.invalidate()
        figure.tint(ph.ink, blend(ph.ink, ph.fill, .18f), blend(ph.ink, ph.fill, .5f), blend(ph.ink, ph.fill, .6f))
        end.removeAllViews(); end.addView(k.icon(Glyph.CLOSE, "End the workout", 48, ph.ink, back, 20, ::end))
        controls.removeAllViews(); small.removeAllViews()
        controls.addView(k.icon(Glyph.BACK, "Back", if (wide) 56 else 72, ph.ink, back, if (wide) 24 else 30) { s.back() }); controls.addView(k.icon(if (paused) Glyph.PLAY else Glyph.PAUSE, if (paused) "Resume" else "Pause", if (wide) 72 else 100, ph.onKey, ph.key, if (wide) 32 else 44) { s.toggle() }); controls.addView(k.icon(Glyph.NEXT, "Skip", if (wide) 56 else 72, ph.ink, back, if (wide) 24 else 30) { s.skip() })
        fun little(t: String, go: () -> Unit) = small.addView(k.button(t, quiet = true, size = 15, go = go).apply { setTextColor(ph.ink); setPadding(0, k.dp(8), 0, k.dp(8)); maxLines = 1; background = k.press(back, 24, over = ph.ink) }, k.lp(0, WRAP_CONTENT, 1f))
        little("Repeat") { s.again() }; little("+15 s") { s.more() }; little("How to", ::how); little("Swap", ::swap); if (a.desk.claude.ready) little("Ask", ::ask)
    }
    private fun blend(x: Int, y: Int, t: Float): Int {
        fun c(s: Int) = ((x shr s and 255) * (1 - t) + (y shr s and 255) * t).toInt() shl s
        return 0xFF000000.toInt() or c(16) or c(8) or c(0) }

    fun paint() {
        val t = s.timer ?: return; val p = t.now; val work = p.kind == Period.Kind.WORK; val move = t.next(); val left = t.seconds; val b = t.plan.blocks[p.block]
        val ph = if (t.paused) k.look.paused else if (work) k.look.working else k.look.resting
        val m = "$work ${t.paused}"; if (m != mode) { mode = m; dress(ph, t.paused) }
        tank.set(ph, !t.paused) { t.fraction }
        where.text = "${b.name}${if (b.rounds > 1) " ${p.round + 1} of ${b.rounds}" else ""}, ${(t.totalLeft + 59) / 60} min left"
        state.text = (if (t.paused) "Paused" else if (work) "Work" else if (p.kind == Period.Kind.READY) "Get ready" else if (p.pause != null) "Break" else "Rest") + if (p.sides) (if (left > p.seconds / 2) ", first side" else ", other side") else ""
        what.text = if (work) p.name else "Next: ${move?.name ?: ""}"; figure.show(move?.name.orEmpty()); figure.visibility = if (Moves.find(move?.name.orEmpty()) == null) View.INVISIBLE else View.VISIBLE
        count.show(clockText(left), ph.ink); strip.periods = t.periods; strip.done = t.done
        val after = t.periods.getOrNull(t.index + 1); val then = t.next(t.index + 1)
        next.text = if (!work) "for ${spoken(move?.seconds ?: 0)}" else if (after == null) "Last one" else if (after.kind == Period.Kind.WORK) "Then ${after.name}" else "Then ${clockText(after.seconds)}${if (after.seconds < 60) " s" else ""} ${if (after.pause != null) "break" else "rest"}, ${then?.name}"
        hint.text = if (a.app.voice.silent && a.store.options.voice) "This phone has no voice installed, so follow the beeps." else if (a.store.options.listen && Ears.allowed(a)) "Say “Dumlo, pause”" else ""
        hint.visibility = if (hint.text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun held(name: String, f: LinearLayout.(android.app.Dialog) -> Unit) { val was = s.running; s.pause(true); sheet = k.sheet(name, { s.hush(); if (was) s.resume() }, f) }
    fun end() {
        val was = s.running; s.pause(true); var over = false
        sheet = k.sheet("End this workout?", { if (!over && was) s.resume() }) { d -> addView(k.soft("It's paused. Ending saves the time you've done.")); addView(k.button("End it", main = true) { over = true; d.dismiss(); s.finish() }); addView(k.button("Keep going") { d.dismiss() }) }
    }
    private fun how() { val m = s.timer?.next() ?: return
        sheet = k.sheet(m.name) { d -> if (Moves.find(m.name) != null) addView(FigureView(a, true).tint(k.look.work, k.look.ink, k.look.line, k.look.line).show(m.name), k.lp(MATCH_PARENT, k.dp(170))); addView(k.text(s.tip(), 19)); addView(k.button("Close", main = true) { d.dismiss() }) }; s.how() }
    private fun swap() { val m = s.timer?.next() ?: return
        held("Swap ${m.name}") { d -> addView(k.soft("Changes it for the rest of this workout.")); Moves.swaps(m.name).forEach { n -> addView(k.pick(n) { s.swap(n); d.dismiss() }) }; addView(k.button("Keep ${m.name}") { d.dismiss() }) } }
    private fun ask() { val m = s.timer?.next() ?: return
        held("Ask about ${m.name}") { d ->
            val answer = k.text("", 19).apply { visibility = View.GONE }; val box = k.field("", "Your question", limit = 300)
            fun send(q: String) { if (q.isBlank()) return; a.hideKeys(); answer.visibility = View.VISIBLE; answer.text = "Thinking…"; a.desk.ask(q, m) { if (d.isShowing) { answer.text = it; s.say(it) } } }
            addView(k.flow(*listOf("How do I know I'm doing it right?", "Make it easier", "How far should I go?").map { q -> k.chip(q, false) { send(q) } }.toTypedArray())); addView(box); addView(answer)
            addView(k.button("Ask Claude", main = true) { send(box.text.toString()) }); addView(k.button("Back to the workout") { d.dismiss() })
        } }
}

/** A row with a move's drawing and name, to choose it. */
fun Kit.pick(n: String, go: () -> Unit) = row(14) { background = press(look.raised, 16); setPadding(dp(12), dp(6), dp(16), dp(6)); addView(FigureView(ctx, false).tint(look.work, look.ink, look.line, look.line).show(n), lp(dp(72), dp(56))); addView(text(n, 17, face = bold), lp(0, WRAP_CONTENT, 1f)); tap(go) }
