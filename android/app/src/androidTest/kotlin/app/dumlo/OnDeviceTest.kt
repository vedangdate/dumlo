package app.dumlo

import android.app.ActivityManager
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs the real app on a phone or an emulator, and takes the pictures used to look it over. Claude is a stand-in, the key a fake. */
@RunWith(AndroidJUnit4::class)
class OnDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation(); private val ui: UiAutomation = ins.uiAutomation; private val ctx: Context = ins.targetContext; private val app get() = DumloApp.of(ctx)
    private val fake = "sk-ant-fake-000000000000000000000000wxyz"; private lateinit var a: MainActivity
    private val made = """{"title":"Easy core","note":"Kind to your wrists, with longer rests.","blocks":[{"name":"Warm-up","lead":0,"rounds":1,"gap":0,"items":[{"n":"March on the spot","s":60,"r":0,"tip":""},{"n":"Hip circles","s":60,"r":0,"tip":""},{"n":"Slow squats","s":45,"r":0,"tip":""}]},{"name":"Core","lead":30,"rounds":3,"gap":60,"items":[{"n":"Dead bugs","s":40,"r":25,"tip":""},{"n":"Glute bridges","s":40,"r":25,"tip":""},{"n":"Bird dogs","s":40,"r":25,"tip":""},{"n":"Side leg lifts","s":40,"r":25,"tip":""}]},{"name":"Stretch","lead":20,"rounds":1,"gap":0,"items":[{"n":"Child's pose","s":60,"r":10,"tip":""},{"n":"Lying twist","s":60,"r":10,"tip":""},{"n":"Seated forward fold","s":60,"r":0,"tip":""}]}]}"""
    private fun says(t: String) = Reply(200, JSONObject().put("stop_reason", "end_turn").put("content", JSONArray().put(JSONObject().put("type", "text").put("text", t))).toString())
    private inner class Stand(val f: (String?) -> Reply) : Wire { override fun send(path: String, key: String, body: String?) = f(body) }

    private fun <T> main(f: () -> T): T { var r: Result<T>? = null; ins.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }
    private fun rest(ms: Long = 500) { ins.waitForIdleSync(); SystemClock.sleep(ms) }
    private fun shell(c: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(c)).use { it.readBytes().decodeToString() }
    private fun shot(n: String) { rest(700); val b = ui.takeScreenshot() ?: return; File(ctx.filesDir, "shots").apply { mkdirs() }.let { File(it, "$n.webp") }.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 84, it) } }
    private fun open() { a = ins.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity; rest() }
    private fun find(t: String): AccessibilityNodeInfo? { fun walk(n: AccessibilityNodeInfo?, press: Boolean): AccessibilityNodeInfo? { n ?: return null; if ((n.text?.toString() == t || n.contentDescription?.toString() == t) && (!press || n.isClickable)) return n; for (i in 0 until n.childCount) walk(n.getChild(i), press)?.let { return it }; return null }; return walk(ui.rootInActiveWindow, true) ?: walk(ui.rootInActiveWindow, false) }
    private fun see(t: String, ms: Long = 5000): AccessibilityNodeInfo { val end = SystemClock.uptimeMillis() + ms; while (SystemClock.uptimeMillis() < end) { find(t)?.let { return it }; SystemClock.sleep(100) }; shot("missing-${t.take(20).replace(' ', '-')}"); throw AssertionError("Not on the screen: $t") }
    private fun tap(t: String) { var n: AccessibilityNodeInfo? = see(t); while (n != null && !n.isClickable) n = n.parent; assertNotNull(t, n); n!!.performAction(AccessibilityNodeInfo.ACTION_CLICK); rest(400) }
    private fun state() = main { app.session.timer?.let { Triple(it.index, it.seconds, it.paused) } }

    @Before fun fresh() {
        shell("input keyevent KEYCODE_WAKEUP"); shell("wm dismiss-keyguard"); main { if (app.session.timer != null) app.session.finish(); app.session.ended = null }
        listOf("dumlo", "vault").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() }; app.wire = Stand { throw java.io.IOException("no network in tests") }
    }
    @After fun tidy() { main { if (app.session.timer != null) app.session.finish() }; ctx.stopService(Intent(ctx, WorkoutService::class.java)); if (::a.isInitialized) main { a.finish() }; rest() }

    private fun history() { val day = 86_400_000L; val now = System.currentTimeMillis(); listOf(Triple(1, 1500, "Just right"), Triple(2, 1180, "Too hard"), Triple(4, 1800, "Just right"), Triple(6, 900, "")).forEach { (d, s, r) -> app.store.record(Done("log-$d", if (d % 2 == 0) "Whole body, 30 min" else "Core, 20 min", now - d * day, s, 1800, s > 1000, rate = r)) } }
    private fun look(l: String) = main { app.store.options = app.store.options.copy(look = l) }

    @Test fun picturesInBothLooks() {
        for (l in listOf("dark", "light")) {
            fresh(); look(l); history(); val p = Planner.build(30, "Whole body", "Gentle"); app.store.keep(p); app.store.open(p.id); app.vault.save(fake); open()
            shot("$l-1-workout"); tap("Plan"); shot("$l-2-plan"); tap("History"); shot("$l-3-history"); tap("Settings"); shot("$l-4-settings"); main { app.vault.remove() }; tap("Settings"); rest(); main { val s = find1(a.window.decorView); s?.scrollTo(0, 100_000) }; shot("$l-5-key")
            main { app.vault.save(fake) }; tap("Workout"); tap("Start"); rest(1500); shot("$l-6-ready"); main { repeat(12) { app.session.skip() } }; main { while (app.session.timer!!.now.kind != Period.Kind.WORK) app.session.skip() }; rest(9000); shot("$l-7-work"); main { while (app.session.timer!!.now.kind != Period.Kind.REST) app.session.skip() }; rest(6000); shot("$l-8-rest"); tap("Pause"); shot("$l-9-paused")
            tap("Swap"); shot("$l-10-swap"); tap("Keep ${main { app.session.timer!!.next()!!.name }}"); tap("Resume"); main { a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }; rest(2500); shot("$l-11-sideways"); main { a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }; rest(2000)
            main { repeat(8) { app.session.skip() } }; main { app.session.finish() }; main { app.session.ended = Done("x", p.title, System.currentTimeMillis(), 1810, p.seconds, true); a.refill() }; shot("$l-12-ended"); main { a.finish() }; rest()
        }
    }
    private fun find1(v: android.view.View): android.widget.ScrollView? { if (v is android.widget.ScrollView) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find1(v.getChildAt(i))?.let { return it }; return null }

    @Test fun aWorkoutKeepsGoingWithTheScreenOff() {
        open(); tap("Start"); rest(12_000); val (i, s) = state()!!; assertEquals(1, i); assertTrue("$s", s in 55..60)
        @Suppress("DEPRECATION") val up = ctx.getSystemService(ActivityManager::class.java).getRunningServices(50).filter { it.service.className == WorkoutService::class.java.name }; assertTrue(up.single().foreground)
        ins.sendKeyDownUpSync(KeyEvent.KEYCODE_UNKNOWN); shell("input keyevent KEYCODE_HOME"); rest(4000); val b = state()!!; assertTrue("${b.second} after $s", s - b.second in 3..8)
        shell("input keyevent KEYCODE_SLEEP"); rest(8000); val c = state()!!; assertTrue("${c.second} after ${b.second}", b.second - c.second in 7..13); assertTrue(shell("dumpsys power").contains("dumlo:workout"))
        shell("cmd media_session dispatch pause"); rest(1500); assertTrue("paused from the lock screen", state()!!.third); shell("cmd media_session dispatch next"); rest(1500); assertEquals(2, state()!!.first)
        shell("input keyevent KEYCODE_WAKEUP"); rest(2000); shot("lock-screen")
    }
    @Test fun aWholeShortWorkoutEndsAndIsLogged() {
        val p = Plan("t", "Quick check", "", listOf(Block("Only", 0, 1, 0, listOf(Item("Calf raises", 35, 10), Item("Side leg lifts", 35))))); app.store.keep(p); app.store.open("t"); open(); tap("Start"); val from = SystemClock.elapsedRealtime(); see("Done. Good work", 110_000); val took = (SystemClock.elapsedRealtime() - from) / 1000
        assertTrue("$took", took in 86..94); val d = app.store.log.single(); assertEquals(80, d.seconds); assertTrue(d.whole); tap("Just right"); assertEquals("Just right", app.store.log.single().rate); rest(1500)
        @Suppress("DEPRECATION") assertTrue(ctx.getSystemService(ActivityManager::class.java).getRunningServices(50).none { it.service.className == WorkoutService::class.java.name })
    }
    @Test fun editingAPlanByHand() { open(); tap("March on the spot, 1 minute. Change"); shot("edit-move"); tap("More: Work"); tap("More: Work"); tap("Done"); assertEquals(70, app.store.current.blocks[0].items[0].work); tap("Undo"); assertEquals(60, app.store.current.blocks[0].items[0].work) }

    @Test fun addingUsingAndRemovingAKey() {
        val sent = mutableListOf<String?>(); app.wire = Stand { sent += it; if (it == null) Reply(200, "{\"data\":[]}") else { SystemClock.sleep(1500); says(made) } }; open(); tap("Settings"); val box = see("Paste your key, sk-ant-…")
        box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "nonsense") }); tap("Save the key"); see("That doesn't look like a Claude API key. It starts with sk-ant-."); assertFalse(app.vault.has)
        find(box.text?.toString() ?: "")?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, fake) }) ?: main { edit(a.window.decorView)!!.setText(fake) }
        rest(); main { assertEquals(fake, edit(a.window.decorView)!!.text.toString()) }; shot("key-typed"); tap("Save the key"); see("Your key is on this phone: sk-ant-…wxyz"); assertEquals(listOf<String?>(null), sent)
        assertFalse("the key is stored scrambled", File(ctx.dataDir, "shared_prefs/vault.xml").readText().contains("fake")); assertEquals(fake, Vault(ctx).read())
        tap("Plan"); tap("Plan it with Claude"); shot("planning"); see("Easy core"); shot("planned"); assertEquals("Easy core", app.store.current.title)
        tap("Settings"); tap("Remove the key"); tap("Remove it"); see("Save the key"); assertFalse(app.vault.has); assertNull(app.vault.read())
    }
    private fun edit(v: android.view.View): android.widget.EditText? { if (v is android.widget.EditText) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) edit(v.getChildAt(i))?.let { return it }; return null }

    @Test fun theRealClaudeTurnsAFakeKeyDown() { app.vault.save(fake); val e = runCatching { Claude(app.vault, Https()).check(fake) }.exceptionOrNull() as? ClaudeError; assumeTrue("needs a connection", e?.why != Why.OFFLINE); assertEquals(Why.BAD_KEY, e?.why); val f = runCatching { Claude(app.vault, Https()).ask("Hello", "low") }.exceptionOrNull() as? ClaudeError; assertEquals(Why.BAD_KEY, f?.why) }

    private fun wav(n: String): FloatArray { val b = ins.context.assets.open("said/$n.wav").readBytes(); val s = ByteBuffer.wrap(b, 44, b.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); return FloatArray(5000) + FloatArray(s.remaining()) { s.get(it) / 32768f } + FloatArray(16_000) }
    @Test fun itHearsItsNameAndNothingElse() {
        val s = Spotter(ctx); fun hear(n: String) = wav(n).toList().chunked(1600).mapNotNull { s.hear(it.toFloatArray()) }
        for (c in listOf(Command.PAUSE, Command.SKIP, Command.LEFT, Command.BACK)) assertEquals(c.name, listOf(c), hear(c.name)); for (o in listOf("other-1", "other-2")) assertEquals(o, emptyList<Command>(), hear(o)); s.close()
    }
    @Test fun listeningDuringAWorkout() {
        ui.grantRuntimePermission(ctx.packageName, android.Manifest.permission.RECORD_AUDIO); main { app.store.options = app.store.options.copy(listen = true) }; open(); tap("Start"); rest(4000); see("Say “Dumlo, pause”")
        assertTrue(shell("dumpsys activity services ${ctx.packageName}").contains("WorkoutService")); tap("Pause"); tap("Resume"); assertFalse(state()!!.third); shot("listening")
    }

    /** The phone page, in a real web view. */
    @Test fun thePhonePage() {
        fun read(f: String) = ins.context.assets.open("page/$f").readBytes().decodeToString()
        val html = read("index.html").replace(Regex("""<link[^>]*href="(?:\./)?style\.css"[^>]*>""")) { "<style>" + read("style.css") + "</style>" }.replace(Regex("""<script src="(?:\./)?([\w-]+\.js)"></script>""")) { "<script>" + read(it.groupValues[1]) + "</script>" }
        open(); lateinit var w: WebView; val errors = mutableListOf<String>()
        fun js(s: String): String { val l = CountDownLatch(1); var r = ""; main { w.evaluateJavascript(s) { r = it; l.countDown() } }; l.await(10, TimeUnit.SECONDS); return r }
        for (l in listOf("dark", "light")) {
            val done = CountDownLatch(1); main { w = WebView(a).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true; webViewClient = object : WebViewClient() { override fun onPageFinished(v: WebView?, u: String?) = done.countDown() }; webChromeClient = object : android.webkit.WebChromeClient() { override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean { if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) errors += m.message(); return true } } }; val f = android.widget.FrameLayout(a).apply { addView(w); insets { x, t, r, b -> setPadding(x, t, r, b) }; setBackgroundColor(Look(l == "dark").bg) }; a.setContentView(f); f.requestApplyInsets(); w.loadDataWithBaseURL("https://dumlo.invalid/", html, "text/html", "utf-8", null) }
            assertTrue(done.await(20, TimeUnit.SECONDS)); rest(); assertEquals(emptyList<String>(), errors.filterNot { it.contains("ERR_") }); js("document.documentElement.dataset.look='$l'"); rest(1500); shot("page-$l-1-home"); assertEquals("\"ok\"", js("document.documentElement.scrollWidth<=innerWidth?'ok':'too wide '+document.documentElement.scrollWidth"))
            js("document.getElementById('start').click()"); rest(3000); shot("page-$l-2-ready"); js("document.getElementById('skip').click()"); rest(7000); shot("page-$l-3-work"); js("for(let i=0;i<9&&__wt.state().now.k!=='rest';i++)document.getElementById('skip').click()"); rest(3000); shot("page-$l-4-rest"); assertEquals("false", js("__wt.state().paused")); js("document.getElementById('pp').click()"); shot("page-$l-5-paused"); assertEquals("true", js("__wt.state().paused"))
        }
        assertEquals(emptyList<String>(), errors.filterNot { it.contains("ERR_") || it.contains("fonts.g") })
    }
}
