package app.dumlo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.Toast

enum class Tab(val label: String) { TODAY("Workout"), PLAN("Plan"), LOG("History"), SETTINGS("Settings") }

/** The app's one window. Each screen is a small class that builds its views; this decides which one shows. */
class MainActivity : Activity() {
    val app get() = DumloApp.of(this); val store get() = app.store; val session get() = app.session; val desk get() = app.desk
    lateinit var kit: Kit; private set
    private lateinit var root: FrameLayout; private var run: RunScreen? = null; private var tabs: TabScreen? = null; private var pad = intArrayOf(0, 0, 0, 0)
    var tab = Tab.TODAY; private set
    private var granted: (Boolean) -> Unit = {}
    private val watch: () -> Unit = ::show

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); b?.getString("tab")?.let { tab = Tab.valueOf(it) }; build()
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { if (!back()) finish() }
        session.watch(watch); desk.changed = { tabs?.fill() }; app.voice.warm()
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putString("tab", tab.name) }
    override fun onDestroy() { session.unwatch(watch); desk.changed = {}; super.onDestroy() }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); build() }
    override fun onStart() { super.onStart(); show() }

    /** Starts the views afresh, after a turn of the phone or a change of colours. */
    fun build() {
        val night = when (store.options.look) { "dark" -> true; "light" -> false; else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
        kit = Kit(this, Look(night)); run = null; tabs = null; root = FrameLayout(this).apply { setBackgroundColor(kit.look.bg) }; edge(!night); setContentView(root)
        root.insets { l, t, r, b -> val p = intArrayOf(l, t, r, b); if (!p.contentEquals(pad)) { pad = p; room() } }; show()
    }
    private fun room() { run?.room(pad); tabs?.room(pad) }
    @Suppress("DEPRECATION") private fun edge(light: Boolean) {
        window.statusBarColor = 0; window.navigationBarColor = 0
        if (Build.VERSION.SDK_INT >= 30) { window.setDecorFitsSystemWindows(false); val on = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; window.decorView.windowInsetsController?.setSystemBarsAppearance(if (light) on else 0, on) }
        else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or if (light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
    }

    /** Puts the right screen up: the workout while one is on, otherwise the tabs. */
    private fun show() {
        val on = session.timer != null
        if (on) { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(on)
        if (on) { tabs = null; val r = run ?: RunScreen(this).also { run = it; root.removeAllViews(); root.addView(it.view); it.room(pad) }; r.paint() }
        else if (run != null || tabs == null) { run?.close(); run = null; tabs = TabScreen(this).also { root.removeAllViews(); root.addView(it.view); it.room(pad); it.fill() } }
    }
    fun go(t: Tab) { hideKeys(); tab = t; if (t != Tab.TODAY) session.ended = null; tabs?.fill(true) }
    fun refill() = tabs?.fill()

    fun begin(p: Plan) { session.begin(p); WorkoutService.start(this) }
    fun carryOn() { store.live?.let { if (session.carryOn(it)) WorkoutService.start(this) else refill() } }
    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    fun hideKeys() { currentFocus?.let { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0); it.clearFocus() } }

    private fun back(): Boolean = when {
        session.timer != null -> { run?.end(); true }
        session.ended != null -> { session.ended = null; refill(); true }
        tab != Tab.TODAY -> { go(Tab.TODAY); true }
        else -> false
    }
    @Deprecated("Deprecated in Java") @SuppressLint("GestureBackNavigation") @Suppress("DEPRECATION") override fun onBackPressed() { if (!back()) super.onBackPressed() }

    fun microphone(then: (Boolean) -> Unit) { if (Ears.allowed(this)) then(true) else { granted = then; requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7) } }
    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { if (c == 7) { granted(r.firstOrNull() == PackageManager.PERMISSION_GRANTED); granted = {} } }
}
