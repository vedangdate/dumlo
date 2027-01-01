package app.dumlo

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** Where plans get made and changed. Claude does it when there is a key; the built-in planner always can. */
class Desk(private val store: Store, val claude: Claude) {
    private val coach = Coach(store, claude); private val work = Executors.newSingleThreadExecutor(); private val main = Handler(Looper.getMainLooper())
    /** What Claude is doing now, or empty. */
    var busy = ""; private set
    /** What went wrong last time, in words. */
    var trouble = ""
    /** The plan as it was before the last change. */
    var before: Plan? = null
    var changed: () -> Unit = {}

    private fun <T> away(doing: String, job: () -> T, done: (Result<T>) -> Unit) {
        if (busy.isNotEmpty()) return; busy = doing; trouble = ""; changed()
        work.execute { val r = runCatching(job); main.post { busy = ""; done(r); changed() } }
    }
    private fun why(e: Throwable) = (e as? ClaudeError)?.why ?: Why.ODD
    private fun open(p: Plan) { store.keep(p); store.open(p.id); before = null }

    fun plan(then: () -> Unit = {}) {
        val w = store.wish
        fun own() = open(Planner.build(w.minutes, w.focus, w.effort))
        if (!claude.ready) { own(); trouble = ""; changed(); then(); return }
        away("Claude is planning your workout", { coach.plan(w, store.current) }) { r ->
            r.onSuccess { open(it); store.wish = store.wish.copy(ask = ""); then() }
            r.onFailure { val y = why(it); if (y != Why.CANCELLED) { own(); trouble = "${y.text} I used the built-in planner this time."; then() } }
        }
    }
    fun change(wanted: String) { val p = store.current; away("Claude is changing the plan", { coach.change(p, wanted, store.wish) }) { r -> r.onSuccess { store.keep(it); before = p }; r.onFailure { val y = why(it); if (y != Why.CANCELLED) trouble = "${y.text} The plan is as it was." } } }
    /** Changes the open plan by hand. Everything changed while one panel is open is undone together: see [hold]. */
    fun edit(f: (Plan) -> Plan) { val p = store.current; val q = f(p); if (q != p) { before = held ?: p; store.keep(q) }; changed() }
    private var held: Plan? = null
    fun hold() { held = store.current }
    fun release() { held = null }
    fun undo() { before?.let(store::keep); before = null; changed() }
    fun ask(q: String, move: Period?, done: (String) -> Unit) = work.execute { val a = runCatching { coach.answer(q, move, store.wish) }.getOrElse { why(it).text }; main.post { done(a) } }
    /** Tries a key before it is saved. */
    fun check(key: String, done: (Why?) -> Unit) = work.execute { val r = runCatching { claude.check(key) }.exceptionOrNull()?.let(::why); main.post { done(r) } }
}
