package app.dumlo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

const val FAKE = "sk-ant-fake-000000000000000000000000wxyz"

/** Stands in for the Claude API: gives set replies and remembers what was asked. */
class Stand(var reply: (String?) -> Reply) : Wire {
    val sent = mutableListOf<Triple<String, String, String?>>()
    override fun send(path: String, key: String, body: String?): Reply { sent += Triple(path, key, body); return reply(body) }
    companion object { fun says(text: String, stop: String = "end_turn") = Reply(200, JSONObject().put("stop_reason", stop).put("content", JSONArray().put(JSONObject().put("type", "thinking").put("thinking", "")).put(JSONObject().put("type", "text").put("text", text))).toString())
        fun fails(code: Int, type: String, message: String = "no") = Reply(code, JSONObject().put("type", "error").put("error", JSONObject().put("type", type).put("message", message)).toString()) }
}
class Ear : Speaker { val said = mutableListOf<String>(); val beeps = mutableListOf<Speaker.Beep>(); override fun say(text: String) { said += text }; override fun beep(b: Speaker.Beep) { beeps += b }; override fun hush() { said += "-" } }

@RunWith(RobolectricTestRunner::class) @ConscryptMode(ConscryptMode.Mode.OFF) @Config(sdk = [35], application = android.app.Application::class)
class AppTest {
    private val ctx: Context = RuntimeEnvironment.getApplication(); private lateinit var store: Store; private val lock = Lock { SecretKeySpec(ByteArray(32) { 7 }, "AES") }; private val vault = Vault(ctx, lock)
    private var t = 1_000L; private val ear = Ear(); private lateinit var s: Session
    @Before fun fresh() { listOf("dumlo", "vault").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() }; store = Store(ctx); s = Session(store, ear, { t }) }
    private fun go(n: Int) = repeat(n * 5) { t += 200; s.tick() }

    // ---- a workout ----
    @Test fun `a whole first session is spoken, beeped and recorded`() {
        s.begin(store.current); assertEquals("Get ready. First, March on the spot.", ear.said[0]); go(store.current.seconds + 11)
        assertNull(s.timer); assertEquals("Done. Good work.", ear.said.last()); assertEquals(Speaker.Beep.END, ear.beeps.last()); assertNull(store.live)
        val d = store.log.single(); assertTrue(d.whole); assertEquals(store.current.seconds, d.seconds); assertEquals(d, s.ended)
    }
    @Test fun `voice commands do what the buttons do`() {
        s.begin(store.current); go(15); val at = { s.timer!!.index }
        s.hear(Command.PAUSE); assertFalse(s.running); s.hear(Command.RESUME); assertTrue(s.running); val i = at(); s.hear(Command.SKIP); assertEquals(i + 1, at()); s.hear(Command.BACK); assertEquals(i, at())
        val left = s.timer!!.seconds; s.hear(Command.MORE); assertEquals(left + 15, s.timer!!.seconds); ear.said.clear(); s.hear(Command.LEFT); assertTrue(ear.said.single(), ear.said.single().contains("to the end.")); s.hear(Command.HOW); assertEquals(s.tip(), ear.said.last())
    }
    @Test fun `silence settings are kept to`() { store.options = Options(beeps = false, calls = false); s.begin(store.current); go(75); assertTrue(ear.beeps.isEmpty()); assertFalse(ear.said.any { it.startsWith("Halfway") || it.startsWith("10 seconds") }) }
    @Test fun `a cut-off workout can be carried on, and a short one isn't logged`() {
        s.begin(store.current); go(100); val w = s.timer!!; val again = Session(Store(ctx), ear, { 50_000_000 }); assertTrue(again.carryOn(Store(ctx).live!!)); assertEquals(w.now.name, again.timer!!.now.name); assertTrue(kotlin.math.abs(w.seconds - again.timer!!.seconds) <= 2)
        s.begin(store.current); go(30); s.finish(); assertTrue(store.log.isEmpty()); assertNull(store.live); assertNull(s.ended)
    }
    @Test fun `plans and settings survive a restart, and the last plan can't be lost`() {
        val p = Planner.build(20, "Core", "Gentle"); store.keep(p); store.open(p.id); store.wish = Wish(20, "Core", ask = "a", keep = "b"); store.options = Options(listen = true, look = "dark")
        val n = Store(ctx); assertEquals(p, n.current); assertEquals("b", n.wish.keep); assertEquals("dark", n.options.look); n.drop(p.id); n.drop("first"); assertEquals("First session", n.current.title)
    }

    // ---- the key ----
    @Test fun `the key is stored scrambled, shown masked, and can be removed`() {
        vault.save(FAKE); assertEquals(FAKE, vault.read()); assertEquals("sk-ant-…wxyz", vault.masked); val raw = ctx.getSharedPreferences("vault", 0).all.toString(); assertFalse(raw.contains("fake")); val one = raw; vault.save(FAKE); assertNotEquals(one, ctx.getSharedPreferences("vault", 0).all.toString())
        assertNull(Vault(ctx) { SecretKeySpec(ByteArray(32) { 8 }, "AES") }.read()); vault.remove(); assertFalse(vault.has); assertNull(vault.read()); assertTrue(ctx.getSharedPreferences("vault", 0).all.isEmpty())
    }
    @Test fun `only something shaped like a key is taken`() { assertEquals(FAKE, Vault.clean("  $FAKE\n")); listOf("", "hello", "sk-proj-123456789012345678901234567890", "sk-ant-short", "sk-ant-" + "é".repeat(30)).forEach { assertNull(it, Vault.clean(it)) } }

    // ---- Claude, with a stand-in ----
    private val made = """{"title":"Easy core","note":"Kind to your wrists.","blocks":[{"name":"Warm-up","lead":0,"rounds":1,"gap":0,"items":[{"n":"Hip circles","s":60,"r":0,"tip":""}]},{"name":"Core","lead":30,"rounds":3,"gap":60,"items":[{"n":"Dead bugs","s":40,"r":20,"tip":""},{"n":"Made up move","s":40,"r":20,"tip":"Go slowly."}]},{"name":"Stretch","lead":20,"rounds":1,"gap":0,"items":[{"n":"Child's pose","s":60,"r":0,"tip":""}]}]}"""
    private fun why(w: Wire): Why { vault.save(FAKE); try { Claude(vault, w).ask("x", "low") } catch (e: ClaudeError) { assertFalse(e.toString().contains("sk-ant")); return e.why }; fail("no error"); throw Error() }
    @Test fun `a plan is asked for with the person's own key and checked`() {
        vault.save(FAKE); val w = Stand { Stand.says(made) }; store.record(Done("1", "Old one", System.currentTimeMillis(), 600, 1200, false, listOf("Dead bugs"), "Too hard", "slower"))
        val p = Coach(store, Claude(vault, w)).plan(Wish(20, "Core", "Gentle", "sore wrists", "low ceiling"), store.current); assertEquals("Easy core", p.title); assertTrue("${p.seconds}", kotlin.math.abs(p.seconds - 1200) <= 60); assertEquals("Go slowly.", p.blocks[1].items[1].tip)
        val (path, key, body) = w.sent.single(); assertEquals("/v1/messages", path); assertEquals(FAKE, key); assertFalse(body!!.contains(FAKE)); val o = JSONObject(body); assertEquals("claude-opus-5-6", o.getString("model")); assertEquals("json_schema", o.getJSONObject("output_config").getJSONObject("format").getString("type")); listOf("temperature", "top_p", "thinking").forEach { assertFalse(o.has(it)) }
        val q = o.getJSONArray("messages").getJSONObject(0).getString("content"); listOf("sore wrists", "low ceiling", "Too hard", "slower", "skipped Dead bugs").forEach { assertTrue(it, q.contains(it)) }
    }
    @Test fun `a change keeps the plan's place`() { vault.save(FAKE); val p = Coach(store, Claude(vault, Stand { Stand.says(made) })).change(store.current, "easier", Wish()); assertEquals("first", p.id) }
    @Test fun `every kind of trouble is told plainly`() {
        assertEquals(Why.BAD_KEY, why(Stand { Stand.fails(401, "authentication_error") })); assertEquals(Why.NO_CREDIT, why(Stand { Stand.fails(400, "invalid_request_error", "Your credit balance is too low to access the Anthropic API") })); assertEquals(Why.NO_CREDIT, why(Stand { Stand.fails(402, "billing_error") }))
        assertEquals(Why.LIMIT, why(Stand { Stand.fails(429, "rate_limit_error") })); assertEquals(Why.BUSY, why(Stand { Stand.fails(529, "overloaded_error") })); assertEquals(Why.OFFLINE, why(Stand { throw IOException("x") })); assertEquals(Why.REFUSED, why(Stand { Stand.says("", "refusal") })); assertEquals(Why.ODD, why(Stand { Stand.says("{", "schema_enforcement_failed") })); assertEquals(Why.ODD, why(Stand { Reply(200, "<html>") }))
        vault.save(FAKE); for (bad in listOf("not json", "{}", """{"blocks":[]}""")) try { Coach(store, Claude(vault, Stand { Stand.says(bad) })).plan(Wish(), store.current); fail(bad) } catch (e: ClaudeError) { assertEquals(Why.ODD, e.why) }
    }
    @Test fun `nothing is sent without a key`() { val w = Stand { Stand.says(made) }; try { Coach(store, Claude(vault, w)).plan(Wish(), store.current); fail() } catch (e: ClaudeError) { assertEquals(Why.NO_KEY, e.why) }; assertTrue(w.sent.isEmpty()) }
    private fun settle(d: Desk) { repeat(200) { Thread.sleep(10); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (d.busy.isEmpty()) return } }
    @Test fun `the planner always gives a plan, with Claude or without`() {
        val w = Stand { Stand.says(made) }; val d = Desk(store, Claude(vault, w)); d.plan(); assertEquals("Whole body, 30 min", store.current.title); assertTrue(w.sent.isEmpty())
        vault.save(FAKE); d.plan(); settle(d); assertEquals("Easy core", store.current.title); w.reply = { throw IOException() }; d.plan(); settle(d); assertEquals("Whole body, 30 min", store.current.title); assertTrue(d.trouble, d.trouble.contains("built-in planner"))
        val before = store.current; d.change("x"); settle(d); assertEquals(before, store.current); w.reply = { Stand.says(made) }; d.change("x"); settle(d); assertEquals("Easy core", store.current.title); d.undo(); assertEquals(before, store.current)
    }

    // ---- listening and sound ----
    @Test fun `every phrase starts with Dumlo`() { val l = Spotter.phrases().trim().lines(); Command.entries.forEach { c -> assertTrue(l.any { it.endsWith("@${c.name}") }) }; assertTrue(l.all { it.matches(Regex("(D|DH|d) .*(OW|UW|óu).* .*@[A-Z]+")) }); assertEquals(l.size, l.toSet().size) }
    @Test fun `beeps start and end in silence`() { val c = Voice.clip(listOf(740 to 100, 0 to 50, 900 to 100)); assertEquals(6000, c.size); assertTrue(c.maxOrNull()!! > 10_000); assertTrue(kotlin.math.abs(c.first().toInt()) < 400 && kotlin.math.abs(c.last().toInt()) < 400) }
}
