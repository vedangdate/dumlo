package app.dumlo

import android.app.Dialog
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Everything outside a workout: today's plan, the planner, what's been done, and settings. */
class TabScreen(private val a: MainActivity) {
    private val k = a.kit; private val look = k.look; private val store = a.store; private val desk = a.desk
    private val page = k.col(16) {}; private val scroll = ScrollView(a).apply { isVerticalScrollBarEnabled = false; clipToPadding = false; addView(page) }
    private val bar = k.row { setBackgroundColor(look.card) }
    val view: View = k.col { layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT); addView(scroll, k.lp(MATCH_PARENT, 0, 1f)); addView(bar) }
    private var pad = intArrayOf(0, 0, 0, 0)

    fun room(p: IntArray) { pad = p; val side = maxOf(k.dp(16), (a.resources.displayMetrics.widthPixels - k.dp(620)) / 2); view.setPadding(0, p[1], 0, 0); page.setPadding(side + p[0], k.dp(12), side + p[2], k.dp(24)); bar.setPadding(k.dp(10) + p[0], k.dp(8), k.dp(10) + p[2], k.dp(8) + p[3]) }

    fun fill(top: Boolean = false) {
        val at = if (top) 0 else scroll.scrollY; page.removeAllViews(); bar.removeAllViews()
        for (t in Tab.entries) bar.addView(k.text(t.label, 15, if (t == a.tab) look.ink else look.soft, k.bold).apply { gravity = Gravity.CENTER; minHeight = k.dp(48); background = k.press(if (t == a.tab) look.raised else 0, 24); isSelected = t == a.tab; maxLines = 1; with(k) { tap { a.go(t) } } }, k.lp(0, WRAP_CONTENT, 1f))
        with(page) { when { a.session.ended != null -> done(a.session.ended!!); a.tab == Tab.TODAY -> today(); a.tab == Tab.PLAN -> plan(); a.tab == Tab.LOG -> log(); else -> settings() } }
        scroll.post { scroll.scrollTo(0, at) }
    }
    private fun LinearLayout.head(s: String) = addView(k.title(s, 40), k.lp(top = 6))
    private fun figure(n: String) = FigureView(a, false).tint(look.work, look.ink, look.line, look.line).show(n)

    // ---- today ----
    private fun LinearLayout.today() {
        val p = store.current; val live = store.live; val names = p.blocks.flatMap { it.items }.map { it.name }
        if (live != null) addView(k.card { background = k.box(look.resting.fill, 28); val old = Plan.tidy(live.optJSONObject("plan"))
            addView(k.text("You stopped partway through ${old?.title ?: "a workout"}.", 17, look.resting.ink, k.bold)); addView(k.row(8) { addView(k.button("Carry on", main = true) { a.carryOn() }, k.lp(0, WRAP_CONTENT, 1f)); addView(k.button("Forget it", quiet = true) { store.live = null; fill() }.apply { setTextColor(look.resting.ink) }, k.lp(0, WRAP_CONTENT, 1f)) }) })
        addView(k.card {
            addView(k.title(p.title, 46)); addView(k.text("${minutes(p.seconds)} minutes, ${names.distinct().size} moves", 18, look.soft, k.bold), k.lp(top = -8))
            val star = names.firstOrNull { n -> Moves.find(n)?.let { it.group == "strength" && !it.front } == true } ?: names.firstOrNull { Moves.find(it) != null }
            if (star != null) addView(FigureView(a, true).tint(look.work, look.ink, if (look.dark) 0xFF2F6B4A.toInt() else 0xFF9CCFB2.toInt(), look.line).show(star), k.lp(MATCH_PARENT, k.dp(190)))
            addView(StripView(a, look).apply { periods = p.periods() }, k.lp(MATCH_PARENT, k.dp(44)))
            addView(k.row(8) { p.blocks.forEach { b -> addView(k.one(k.text(b.name, 14, look.soft)), k.lp(0, WRAP_CONTENT, p.periods().filter { it.block == p.blocks.indexOf(b) }.sumOf { it.seconds } + 700f)) } }, k.lp(top = -6))
            addView(k.button("Start", main = true, size = 24) { a.begin(store.current) }.apply { minHeight = k.dp(68); typeface = k.big; textSize = 30f; background = k.press(look.work, 34, over = look.onWork) })
            if (p.note.isNotEmpty()) addView(k.soft(p.note))
        })
        trouble()
        addView(k.row(8) { addView(k.title("What's in it"), k.lp(0, WRAP_CONTENT, 1f)); if (desk.before != null) addView(k.button("Undo") { desk.undo() }, k.lp(WRAP_CONTENT)) }, k.lp(top = 10))
        p.blocks.forEachIndexed { bi, b -> addView(k.card {
            spaced(k, 4); addView(k.row(8) { addView(k.col { addView(k.title(b.name, 24)); addView(k.soft(listOfNotNull(if (b.rounds > 1) "${b.rounds} rounds" else null, if (b.lead > 0) "${clock(b.lead)} break first" else null).joinToString(", ").ifEmpty { "Once through" })) }, k.lp(0, WRAP_CONTENT, 1f)); addView(k.button("Edit") { block(bi) }, k.lp(WRAP_CONTENT)) })
            b.items.forEachIndexed { i, it -> addView(k.row(12) { minimumHeight = k.dp(64); background = k.press(0, 14); addView(figure(it.name), k.lp(k.dp(68), k.dp(54))); addView(k.col { addView(k.text(it.name, 17, face = k.bold)); if (it.rest > 0 && i < b.items.lastIndex) addView(k.text("then ${it.rest} s rest", 14, look.rest)) }, k.lp(0, WRAP_CONTENT, 1f)); addView(k.text(clock(it.work), 24, look.work, k.big), k.lp(WRAP_CONTENT)); with(k) { tap { item(bi, i) } }; contentDescription = "${it.name}, ${spoken(it.work)}. Change" }) }
        }) }
        if (desk.claude.ready) addView(k.card { addView(k.title("Change it with Claude", 24)); val box = k.field("", "Longer rests, and no push-ups", 2); addView(box); working() || run { addView(k.button("Change the plan") { val w = box.text.toString().trim(); if (w.isEmpty()) box.requestFocus() else { a.hideKeys(); desk.change(w) } }); true } })
    }
    private fun clock(s: Int) = if (s < 60) "$s s" else clockText(s)
    private fun LinearLayout.trouble() { if (desk.trouble.isNotEmpty()) addView(k.text(desk.trouble, 16, look.warn, k.bold)) }
    /** Shows that Claude is at work, with a way to stop it. */
    private fun LinearLayout.working(): Boolean { if (desk.busy.isEmpty()) return false
        addView(k.row(12) { addView(android.widget.ProgressBar(a).apply { indeterminateTintList = android.content.res.ColorStateList.valueOf(look.work) }, k.lp(k.dp(28), k.dp(28))); addView(k.text(desk.busy + "…", 17, face = k.bold), k.lp(0, WRAP_CONTENT, 1f)); addView(k.button("Stop") { desk.claude.stop() }, k.lp(WRAP_CONTENT)) }); return true }

    private fun item(b: Int, i: Int) { val first = store.current.blocks[b].items[i]
        desk.hold(); k.sheet(first.name, { desk.release(); fill() }) { d ->
            fun now() = store.current.blocks[b].items[i]
            fun set(f: (Item) -> Item) = desk.edit { it.item(b, i, f) }
            addView(FigureView(a, true).tint(look.work, look.ink, look.line, look.line).show(first.name), k.lp(MATCH_PARENT, k.dp(150)))
            (first.tip.ifEmpty { Moves.find(first.name)?.tip.orEmpty() }).let { if (it.isNotEmpty()) addView(k.text(it, 17)) }
            addView(k.stepper("Work", { clock(now().work) }) { n -> set { it.copy(work = (it.work + 5 * n).coerceIn(10, 300)) } }); addView(k.stepper("Rest after", { clock(now().rest) }) { n -> set { it.copy(rest = (it.rest + 5 * n).coerceIn(0, 120)) } })
            addView(k.button("Swap for another move") { choose("Swap ${first.name}", first.name) { n -> set { it.copy(name = n, tip = "") }; d.dismiss() } })
            addView(k.row(8) { gravity = Gravity.CENTER
                fun shift(by: Int) { desk.edit { p -> p.block(b) { x -> val to = i + by; if (to !in x.items.indices) x else x.copy(items = x.items.toMutableList().apply { add(to, removeAt(i)) }) } }; d.dismiss() }
                addView(k.icon(Glyph.UP, "Move earlier", go = { shift(-1) })); addView(k.icon(Glyph.DOWN, "Move later", go = { shift(1) }))
                addView(k.icon(Glyph.BIN, "Take it out", color = look.warn, go = { val p = store.current; if (p.blocks.sumOf { it.items.size } == 1) a.toast("A plan needs at least one move") else { desk.edit { q -> q.copy(blocks = q.blocks.mapIndexed { n, x -> if (n == b) x.copy(items = x.items.filterIndexed { m, _ -> m != i }) else x }.filter { it.items.isNotEmpty() }) }; d.dismiss() } })) })
            addView(k.button("Done", main = true) { d.dismiss() })
        } }
    private fun block(b: Int) { desk.hold(); k.sheet(store.current.blocks[b].name, { desk.release(); fill() }) { d ->
        fun now() = store.current.blocks[b]
        fun set(f: (Block) -> Block) = desk.edit { it.block(b, f) }
        addView(k.stepper("Rounds", { "${now().rounds}" }) { n -> set { it.copy(rounds = (it.rounds + n).coerceIn(1, 8)) } }); addView(k.stepper("Break between rounds", { clock(now().gap) }) { n -> set { it.copy(gap = (it.gap + 5 * n).coerceIn(0, 180)) } })
        if (b > 0) addView(k.stepper("Break before it", { clock(now().lead) }) { n -> set { it.copy(lead = (it.lead + 5 * n).coerceIn(0, 180)) } })
        addView(k.button("Add a move") { choose("Add a move", "") { n -> if (now().items.size < 14) set { it.copy(items = it.items + Item(n, 40, 20)) }; d.dismiss() } }); addView(k.button("Done", main = true) { d.dismiss() })
    } }
    private fun choose(name: String, not: String, got: (String) -> Unit) { lateinit var d: Dialog; d = k.sheet(name) { dd -> val near = if (not.isEmpty()) emptyList() else Moves.swaps(not); (near + Moves.all.map { it.name }).distinct().filter { it != not }.forEach { n -> addView(k.pick(n) { dd.dismiss(); got(n) }) } } }

    // ---- planner ----
    private fun LinearLayout.plan() {
        head("Plan a new workout"); var w = store.wish
        fun set(x: Wish) { w = x; store.wish = x }
        addView(k.card {
            fun <T> row(label: String, all: List<T>, now: T, show: (T) -> String, pick: (T) -> Unit) { addView(k.text(label, 16, face = k.bold)); addView(k.flow(*all.map { o -> k.chip(show(o), o == now) { pick(o); a.hideKeys(); fill() } }.toTypedArray()), k.lp(top = -6)) }
            row("How long", Planner.minutes, w.minutes, { "$it min" }) { set(w.copy(minutes = it)) }; row("Focus", Planner.focuses, w.focus, { it }) { set(w.copy(focus = it)) }; row("Effort", Planner.efforts, w.effort, { it }) { set(w.copy(effort = it)) }
            if (desk.claude.ready) { addView(k.text("Anything else today?", 16, face = k.bold)); addView(k.field(w.ask, "My wrists are tired", 2, 600) { set(w.copy(ask = it)) }, k.lp(top = -6)); addView(k.text("Always keep in mind", 16, face = k.bold)); addView(k.field(w.keep, "Two of us, no equipment, low ceiling", 2, 600) { set(w.copy(keep = it)) }, k.lp(top = -6)) }
            if (!working()) addView(k.button(if (desk.claude.ready) "Plan it with Claude" else "Make a plan", main = true, size = 18) { a.hideKeys(); desk.plan { if (desk.trouble.isEmpty() || a.tab == Tab.PLAN) a.go(Tab.TODAY) } }.apply { minHeight = k.dp(58); background = k.press(look.work, 29, over = look.onWork) })
            trouble()
            addView(k.soft(if (desk.claude.ready) "Claude also reads how your last workouts went. These are general exercise ideas, so stop any move that hurts." else "This uses the built-in planner. Add your own Claude key in Settings to plan with Claude. These are general exercise ideas, so stop any move that hurts."))
        })
        addView(k.title("Your plans"), k.lp(top = 10)); val all = store.plans; val now = store.current.id
        addView(k.card { all.forEach { p -> addView(k.row(8) { addView(k.col { addView(k.text(p.title, 17, face = k.bold)); addView(k.text("${minutes(p.seconds)} min" + if (p.id == now) ", open now" else "", 15, if (p.id == now) look.work else look.soft)); minimumHeight = k.dp(52); gravity = Gravity.CENTER_VERTICAL; background = k.press(0, 12); with(k) { tap { store.open(p.id); desk.before = null; a.go(Tab.TODAY) } } }, k.lp(0, WRAP_CONTENT, 1f)); if (all.size > 1) addView(k.icon(Glyph.BIN, "Delete ${p.title}", color = look.soft, back = 0) { sure("Delete ${p.title}?", "Delete it") { store.drop(p.id); fill() } }) }) } })
    }
    private fun sure(q: String, yes: String, go: () -> Unit) = k.sheet(q) { d -> addView(k.button(yes, main = true) { d.dismiss(); go() }); addView(k.button("Keep it") { d.dismiss() }) }

    // ---- what's been done ----
    private fun LinearLayout.log() {
        head("What you've done"); val all = store.log; val day = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }; val short = SimpleDateFormat("EEE", Locale.getDefault())
        val week = (0..6).map { back -> val from = (day.clone() as Calendar).apply { add(Calendar.DATE, back - 6) }; val to = (from.clone() as Calendar).apply { add(Calendar.DATE, 1) }; short.format(from.time) to minutes(all.filter { it.at >= from.timeInMillis && it.at < to.timeInMillis }.sumOf { it.seconds }) }
        addView(k.card { addView(k.row(10) { addView(k.text("${week.sumOf { it.second }}", 64, look.work, k.big)); addView(k.text("minutes in the last 7 days", 17, look.soft, k.bold), k.lp(0, WRAP_CONTENT, 1f)) }); addView(WeekView(a, look, k.bold, week), k.lp(MATCH_PARENT, k.dp(170))) })
        if (all.isEmpty()) { addView(k.soft("Your workouts will be listed here.")); return }
        addView(k.card { all.take(40).forEach { r -> addView(k.row(8) { addView(k.col { addView(k.text(r.title, 17, face = k.bold)); addView(k.soft("${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(r.at))}, ${minutes(r.seconds)} min" + (if (r.rate.isEmpty()) "" else ", ${r.rate.lowercase()}"))); if (r.note.isNotEmpty()) addView(k.soft(r.note)) }, k.lp(0, WRAP_CONTENT, 1f)); addView(k.icon(Glyph.BIN, "Delete this entry", color = look.soft, back = 0) { sure("Delete this entry?", "Delete it") { store.forget(r.id); fill() } }) }) } })
    }
    private fun LinearLayout.done(r: Done) {
        head(if (r.whole) "Done. Good work" else "Stopped early")
        addView(k.card { addView(k.row(12) { addView(k.text("${minutes(r.seconds)}", 96, look.work, k.big)); addView(k.col { addView(k.text("minutes", 24, face = k.bold)); addView(k.soft("of ${minutes(r.planned)}, ${r.title}")) }, k.lp(0, WRAP_CONTENT, 1f)) })
            addView(k.text("How was it?", 16, face = k.bold)); addView(k.flow(*listOf("Too easy", "Just right", "Too hard").map { t -> k.chip(t, r.rate == t) { val n = r.copy(rate = if (r.rate == t) "" else t, note = a.session.ended?.note ?: r.note); store.record(n); a.session.ended = n; fill() } }.toTypedArray()), k.lp(top = -6))
            addView(k.text("Anything to change next time?", 16, face = k.bold)); addView(k.field(r.note, "Longer rests after push-ups", 2, 200) { a.session.ended?.copy(note = it)?.let { n -> a.session.ended = n; store.record(n) } }, k.lp(top = -6)) })
        addView(k.button("Plan the next one", main = true) { a.session.ended = null; a.go(Tab.PLAN) }); addView(k.button("Back to the plan") { a.session.ended = null; a.hideKeys(); a.go(Tab.TODAY) })
    }

    // ---- settings ----
    private fun LinearLayout.settings() {
        head("Settings"); val o = store.options
        fun set(n: Options) { store.options = n; a.app.voice.changed() }
        fun LinearLayout.flip(t: String, under: String, on: Boolean, go: (Boolean) -> Unit) = addView(k.row(12) { addView(k.col { addView(k.text(t, 17, face = k.bold)); if (under.isNotEmpty()) addView(k.soft(under)) }, k.lp(0, WRAP_CONTENT, 1f))
            addView(Switch(a).apply { isChecked = on; contentDescription = t; minHeight = k.dp(48); thumbTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(look.work, look.soft)); trackTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(look.work and 0xFFFFFF or 0x66000000, look.line)); setOnCheckedChangeListener { _, v -> go(v) } }, k.lp(WRAP_CONTENT)) })
        addView(k.card { addView(k.title("Look", 24)); addView(k.flow(*listOf("auto" to "Same as phone", "light" to "Light", "dark" to "Dark").map { (v, t) -> k.chip(t, o.look == v) { set(store.options.copy(look = v)); a.build() } }.toTypedArray())) })
        addView(k.card { addView(k.title("Sound", 24)); flip("Voice", "Says each move, how long, and what's next", o.voice) { set(store.options.copy(voice = it)) }; flip("Halfway and 10-second calls", "", o.calls) { set(store.options.copy(calls = it)) }; flip("Beeps", "3, 2, 1, and when to start or rest", o.beeps) { set(store.options.copy(beeps = it)) }
            val voices = a.app.voice.voices(); addView(k.row(8) { addView(k.button("Try it") { a.app.voice.beep(Speaker.Beep.WORK); a.session.say("Go. Shoulder taps, 40 seconds.") }, k.lp(0, WRAP_CONTENT, 1f)); if (voices.size > 1) addView(k.button("Choose a voice") { k.sheet("Choose a voice") { d -> voices.take(24).forEachIndexed { i, v -> addView(k.button("${v.locale.displayCountry.ifEmpty { "English" }}, voice ${i + 1}", main = v.name == store.options.voiceName) { set(store.options.copy(voiceName = v.name)); a.session.say("Go. Shoulder taps, 40 seconds."); d.dismiss() }) } } }, k.lp(0, WRAP_CONTENT, 1f)) }) })
        addView(k.card { addView(k.title("Talk to it", 24)); flip("Listen during a workout", "Only acts when you say “Dumlo” first. It listens on your phone, and nothing you say is saved or sent.", o.listen) { on -> if (!on) set(store.options.copy(listen = false)) else a.microphone { yes -> set(store.options.copy(listen = yes)); if (!yes) a.toast("Dumlo needs the microphone for this"); fill() } }; if (o.listen) addView(k.text(Command.entries.joinToString("\n") { it.say }, 16, look.soft)) })
        addView(k.card { addView(k.title("Claude", 24)); val v = a.app.vault
            if (v.has) { addView(k.text("Your key is on this phone: ${v.masked}", 17, face = k.bold)); addView(k.soft("It's encrypted, and only goes to Claude when you plan, change or ask something. Claude's API charges your own account for that.")); addView(k.button("Remove the key") { sure("Remove your key?", "Remove it") { v.remove(); fill(); a.toast("Key removed") } }) }
            else { addView(k.soft("Claude can plan workouts, change them and answer questions. It needs your own Claude API key, and its use is charged to your account. Everything else works without one."))
                val box = k.field("", "Paste your key, sk-ant-…", limit = 400, secret = true); val say = k.text("", 16, look.warn, k.bold).apply { visibility = View.GONE }; addView(box); addView(say)
                addView(k.button("Save the key", main = true) { val key = Vault.clean(box.text.toString()); say.visibility = View.VISIBLE
                    if (key == null) say.text = "That doesn't look like a Claude API key. It starts with sk-ant-." else { a.hideKeys(); say.setTextColor(look.soft); say.text = "Checking it with Claude…"
                        desk.check(key) { y -> when (y) { Why.BAD_KEY -> { say.setTextColor(look.warn); say.text = "Claude didn't accept this key, so it isn't saved." }
                            else -> { val ok = runCatching { v.save(key) }.isSuccess; box.text.clear(); if (ok) { forgetClip(key); a.toast(if (y == null) "Key saved. Claude is ready." else "Key saved, but I couldn't check it just now."); fill() } else { say.setTextColor(look.warn); say.text = "This phone couldn't store the key safely, so it isn't saved." } } } } } })
                addView(k.button("Get a key") { runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.claude.com/settings/keys"))) }.onFailure { a.toast("No browser on this phone") } }) } })
        addView(k.soft("Plans, workouts and settings stay on this phone. Version ${runCatching { a.packageManager.getPackageInfo(a.packageName, 0).versionName }.getOrNull()}"))
    }
    /** Takes the key off the clipboard once it is stored. */
    private fun forgetClip(key: String) { runCatching { val c = a.getSystemService(ClipboardManager::class.java); if (c.primaryClip?.getItemAt(0)?.text?.toString()?.contains(key) == true && Build.VERSION.SDK_INT >= 28) c.clearPrimaryClip() } }
}
private fun LinearLayout.spaced(k: Kit, gap: Int) = with(k) { this@spaced.spaced(gap) }
