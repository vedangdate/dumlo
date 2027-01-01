package app.dumlo

import org.json.JSONObject

/** Speech and beeps, so that tests can listen in. */
interface Speaker {
    enum class Beep { COUNT, WORK, REST, SIDES, END }
    fun say(text: String); fun beep(b: Beep); fun hush()
}

/** What someone can ask for out loud, after the word "Dumlo". [sounds] lists how it tends to come out, in the listener's own sound alphabet. */
enum class Command(val say: String, vararg val sounds: String) {
    PAUSE("Dumlo, pause", "P AO1 Z", "P AA1 Z", "B AA1 Z"),
    RESUME("Dumlo, resume", "R IH0 Z UW1 M", "R IY1 Z UW1 M", "R IH1 Z Y UW1 M"),
    SKIP("Dumlo, skip", "S K IH1 P", "S K EY1 P", "S K EH1 P"),
    BACK("Dumlo, go back", "G OW1 B AE1 K", "G AH0 L B AE1 K"),
    AGAIN("Dumlo, say again", "S EY1 AH0 G EH1 N", "S AE1 G EH1 N", "S AE1 G AH0 N", "S AY1 AH0 G EH1 N"),
    LEFT("Dumlo, how long", "HH AW1 L AO1 NG", "h ào l àng"),
    MORE("Dumlo, more time", "M AO1 R T AY1 M"),
    HOW("Dumlo, how to", "HH AW1 T UW1", "HH AW1 D UW1"),
}

/** One running workout: the clock, what gets said, and what is saved. Main thread only. */
class Session(private val store: Store, private val out: Speaker, private val clock: () -> Long, private val now: () -> Long = System::currentTimeMillis) {
    var timer: WorkoutTimer? = null; private set
    /** The workout that has just ended, until the person leaves the page about it. */
    var ended: Done? = null
    private val watchers = linkedSetOf<() -> Unit>()
    private var stashed = 0L
    fun watch(f: () -> Unit) { watchers += f }
    fun unwatch(f: () -> Unit) { watchers -= f }
    private fun changed() = watchers.toList().forEach { it() }
    val running: Boolean get() = timer?.paused == false

    fun begin(plan: Plan) { timer = WorkoutTimer(plan, clock, ::cue); start { line() } }
    fun carryOn(saved: JSONObject): Boolean { timer = WorkoutTimer.restore(saved, clock, ::cue) ?: run { store.live = null; return false }; start { again() }; return true }
    private fun start(first: WorkoutTimer.() -> String) { ended = null; stash(); out.say(timer!!.first()); changed() }
    private fun stash() { stashed = clock(); store.live = timer?.save() }
    fun tick() { val t = timer ?: return; if (t.tick() && timer != null) { if (clock() - stashed > 2000) stash(); changed() } }

    private fun cue(c: Cue) {
        val t = timer ?: return; val o = store.options
        fun beep(b: Speaker.Beep) { if (o.beeps) out.beep(b) }
        when (c) {
            Cue.DONE -> finish(true)
            Cue.COUNT -> beep(Speaker.Beep.COUNT)
            Cue.LATE -> out.say(t.again())
            Cue.ENTER -> { if (t.now.kind == Period.Kind.WORK) beep(Speaker.Beep.WORK) else if (t.now.kind == Period.Kind.REST) beep(Speaker.Beep.REST); out.say(t.line()) }
            Cue.SIDES -> { beep(Speaker.Beep.SIDES); out.say("Switch sides.") }
            Cue.HALF -> if (o.calls) out.say("Halfway.")
            Cue.TEN -> if (o.calls) out.say(t.tenLine())
        }
    }
    private fun act(f: WorkoutTimer.() -> Unit) { val t = timer ?: return; t.f(); if (timer != null) { stash(); changed() } }
    fun pause(quiet: Boolean = false) = act { if (!paused) { pause(); out.hush(); if (!quiet) out.say("Paused.") } }
    fun resume() = act { if (paused) { resume(); out.say(again()) } }
    fun toggle() = if (running) pause() else resume()
    fun skip() = act { skip() }
    fun back() = act { back() }
    fun more() = act { add(15); out.say("15 seconds added.") }
    fun swap(to: String) = act { swap(to); out.say(again()) }
    fun again() { timer?.let { out.say(it.again()) } }
    fun tip(): String = timer?.next()?.tip.orEmpty().ifEmpty { "Move slowly and keep breathing." }
    fun how() = out.say(tip())
    fun say(text: String) = out.say(text)
    fun hush() = out.hush()
    fun hear(c: Command) { when (c) {
        Command.PAUSE -> if (running) pause() else again()
        Command.RESUME -> if (running) again() else resume()
        Command.SKIP -> skip(); Command.BACK -> back(); Command.AGAIN -> again(); Command.MORE -> more(); Command.HOW -> how()
        Command.LEFT -> timer?.let { out.say("${it.again()} About ${spoken((it.totalLeft + 30) / 60 * 60)} to the end.") }
    } }
    /** Ends it. Under a minute isn't worth remembering. */
    fun finish(whole: Boolean = false) {
        val t = timer ?: return; val secs = t.done
        timer = null; store.live = null; out.hush()
        if (secs >= 60) ended = Done("log-" + now().toString(36), t.plan.title, now(), secs, t.plan.seconds, whole, t.skipped.take(12)).also(store::record)
        if (whole) { if (store.options.beeps) out.beep(Speaker.Beep.END); out.say("Done. Good work.") }
        changed()
    }
}
