package app.dumlo

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max

/** The colours of one phase of a workout: the empty screen, the part still to go, and what sits on them. */
class Phase(val base: Int, val fill: Int, val ink: Int, val soft: Int, val key: Int, val onKey: Int)

/** Dumlo's colours. Green is work and blue is rest, everywhere, in the dark and in the light. */
class Look(val dark: Boolean) {
    private fun c(night: Long, day: Long) = (if (dark) night else day).toInt()
    val bg = c(0xFF0A0D0C, 0xFFF3F6F4); val card = c(0xFF161B19, 0xFFFFFFFF); val raised = c(0xFF242B28, 0xFFE7EDE9)
    val ink = c(0xFFF2F7F4, 0xFF0D1713); val soft = c(0xFFA3B0AA, 0xFF53625B); val line = c(0xFF2A322F, 0xFFDCE4DF)
    val work = c(0xFF35E67E, 0xFF0A7F42); val onWork = c(0xFF03200F, 0xFFFFFFFF); val rest = c(0xFF6FB1FF, 0xFF1F66C9); val warn = c(0xFFFFB59C, 0xFFA8330F)
    val working = Phase(c(0xFF08391F, 0xFFD3F6DF), c(0xFF0E7A40, 0xFF8FE5AE), c(0xFFFFFFFF, 0xFF042B16), c(0xFFC9F2D8, 0xFF12502C), c(0xFFFFFFFF, 0xFF063A1E), c(0xFF06331B, 0xFFFFFFFF))
    val resting = Phase(c(0xFF0A2450, 0xFFDCEAFF), c(0xFF1555B4, 0xFF9FC8FF), c(0xFFFFFFFF, 0xFF061E44), c(0xFFCFE2FF, 0xFF17406F), c(0xFFFFFFFF, 0xFF08295C), c(0xFF0A2450, 0xFFFFFFFF))
    val paused = Phase(c(0xFF0A0D0C, 0xFFF3F6F4), c(0xFF242B28, 0xFFDDE5E0), ink, soft, work, onWork)
}

enum class Glyph { PLAY, PAUSE, NEXT, BACK, CLOSE, TUNE, UP, DOWN, BIN, MORE, DONE }

/** Simple line icons, drawn in code so they are always sharp and always in the right colour. */
class GlyphDrawable(private val g: Glyph, color: Int, private val size: Int) : Drawable() {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = size * .1f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val full = Paint(line).apply { style = Paint.Style.FILL_AND_STROKE }
    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun draw(c: Canvas) {
        val s = size.toFloat(); val x = bounds.exactCenterX() - s / 2; val y = bounds.exactCenterY() - s / 2
        fun l(vararg p: Float, fill: Boolean = false, close: Boolean = false) { val path = Path(); for (i in p.indices step 2) { val a = x + p[i] * s; val b = y + p[i + 1] * s; if (i == 0) path.moveTo(a, b) else path.lineTo(a, b) }; if (close) path.close(); c.drawPath(path, if (fill) full else line) }
        when (g) {
            Glyph.PLAY -> l(.28f, .18f, .8f, .5f, .28f, .82f, fill = true, close = true)
            Glyph.PAUSE -> { l(.28f, .2f, .36f, .2f, .36f, .8f, .28f, .8f, fill = true, close = true); l(.64f, .2f, .72f, .2f, .72f, .8f, .64f, .8f, fill = true, close = true) }
            Glyph.NEXT -> { l(.2f, .24f, .62f, .5f, .2f, .76f, fill = true, close = true); l(.82f, .22f, .82f, .78f) }
            Glyph.BACK -> { l(.8f, .24f, .38f, .5f, .8f, .76f, fill = true, close = true); l(.18f, .22f, .18f, .78f) }
            Glyph.CLOSE -> { l(.22f, .22f, .78f, .78f); l(.78f, .22f, .22f, .78f) }
            Glyph.TUNE -> { l(.14f, .32f, .86f, .32f); l(.14f, .68f, .86f, .68f); c.drawCircle(x + .64f * s, y + .32f * s, s * .1f, full); c.drawCircle(x + .36f * s, y + .68f * s, s * .1f, full) }
            Glyph.UP -> { l(.5f, .84f, .5f, .18f); l(.22f, .46f, .5f, .18f, .78f, .46f) }
            Glyph.DOWN -> { l(.5f, .16f, .5f, .82f); l(.22f, .54f, .5f, .82f, .78f, .54f) }
            Glyph.BIN -> { l(.16f, .26f, .84f, .26f); l(.26f, .26f, .32f, .86f, .68f, .86f, .74f, .26f); l(.4f, .12f, .6f, .12f) }
            Glyph.MORE -> l(.36f, .2f, .68f, .5f, .36f, .8f)
            Glyph.DONE -> l(.16f, .54f, .4f, .76f, .84f, .26f)
        }
    }
    override fun setAlpha(a: Int) { line.alpha = a; full.alpha = a }
    override fun setColorFilter(f: ColorFilter?) { line.colorFilter = f; full.colorFilter = f }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Lays children out in rows, like words in a sentence. */
class Flow(c: Context, private val gap: Int) : ViewGroup(c) {
    override fun onMeasure(w: Int, h: Int) { val width = MeasureSpec.getSize(w); setMeasuredDimension(width, place(width, false)) }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { place(r - l, true) }
    private fun place(width: Int, put: Boolean): Int {
        var x = 0; var y = 0; var high = 0
        for (i in 0 until childCount) { val v = getChildAt(i)
            if (!put) v.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED)
            if (x > 0 && x + v.measuredWidth > width) { x = 0; y += high + gap; high = 0 }
            if (put) v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
            x += v.measuredWidth + gap; high = max(high, v.measuredHeight)
        }
        return y + high
    }
}

/** Builds the app's views, all in one look. */
@SuppressLint("SetTextI18n")
class Kit(val ctx: Activity, val look: Look) {
    val d = ctx.resources.displayMetrics.density
    fun dp(v: Number) = (v.toFloat() * d + .5f).toInt()
    val plain = font(ctx, "Barlow-Regular"); val bold = font(ctx, "Barlow-SemiBold"); val big = font(ctx, "BarlowCondensed-Bold")

    fun box(color: Int, r: Number = 18, edge: Int = 0) = GradientDrawable().apply { setColor(color); cornerRadius = r.toFloat() * d; if (edge != 0) setStroke(dp(1.5), edge) }
    fun press(color: Int, r: Number = 18, edge: Int = 0, over: Int = look.ink) = RippleDrawable(ColorStateList.valueOf(over and 0xFFFFFF or 0x2E000000), box(color, r, edge), box(Color.WHITE, r))
    fun lp(w: Int = MATCH_PARENT, h: Int = WRAP_CONTENT, weight: Float = 0f, top: Number = 0, left: Number = 0) = LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top); marginStart = dp(left) }

    inline fun col(gap: Number = 0, f: LinearLayout.() -> Unit) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; spaced(gap); f() }
    inline fun row(gap: Number = 0, f: LinearLayout.() -> Unit) = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; spaced(gap); f() }
    fun LinearLayout.spaced(gap: Number) { if (dp(gap) > 0) { showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE; dividerDrawable = GradientDrawable().apply { setColor(0); setSize(dp(gap), dp(gap)) } } }
    fun flow(vararg v: View) = Flow(ctx, dp(8)).apply { v.forEach(::addView) }

    fun text(s: CharSequence, size: Number = 16, color: Int = look.ink, face: Typeface = plain) = TextView(ctx).apply { text = s; textSize = size.toFloat(); setTextColor(color); typeface = face; includeFontPadding = face !== big; setLineSpacing(0f, if (face === big) .92f else 1.12f) }
    fun soft(s: CharSequence) = text(s, 15, look.soft)
    fun title(s: CharSequence, size: Number = 30) = text(s, size, look.ink, big).apply { if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }
    fun button(s: String, main: Boolean = false, quiet: Boolean = false, size: Number = 16, go: () -> Unit) = text(s, size, if (main) look.onWork else look.ink, bold).apply {
        gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(18), dp(10), dp(18), dp(10)); background = press(if (main) look.work else if (quiet) 0 else look.raised, 24, over = if (main) look.onWork else look.ink); tap(go)
    }
    fun chip(s: String, on: Boolean, go: () -> Unit) = text(s, 16, if (on) look.bg else look.ink, bold).apply { gravity = Gravity.CENTER; minHeight = dp(44); setPadding(dp(16), dp(8), dp(16), dp(8)); background = press(if (on) look.ink else look.raised, 22); isSelected = on; tap(go) }
    fun icon(g: Glyph, what: String, size: Number = 48, color: Int = look.ink, back: Int = look.raised, part: Number = 22, go: () -> Unit) = View(ctx).apply {
        layoutParams = lp(dp(size), dp(size)); background = press(back, size.toFloat() / 2, over = color); foreground = GlyphDrawable(g, color, dp(part)); foregroundGravity = Gravity.CENTER; contentDescription = what; tap(go)
    }
    fun View.tap(go: () -> Unit) { isClickable = true; isFocusable = true; setOnClickListener { go() }; accessibilityDelegate = object : View.AccessibilityDelegate() { override fun onInitializeAccessibilityNodeInfo(v: View, i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(v, i); i.className = "android.widget.Button" } } }
    fun field(value: String, hint: String, lines: Int = 1, limit: Int = 400, secret: Boolean = false, change: (String) -> Unit = {}) = EditText(ctx).apply {
        setText(value); this.hint = hint; textSize = 16f; typeface = plain; setTextColor(look.ink); setHintTextColor(look.soft); background = box(look.bg, 14, look.line); setPadding(dp(14), dp(12), dp(14), dp(12)); minHeight = dp(48)
        filters = arrayOf(android.text.InputFilter.LengthFilter(limit)); gravity = if (lines > 1) Gravity.TOP else Gravity.CENTER_VERTICAL
        inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        typeface = plain; minLines = lines; if (secret) { isSaveEnabled = false; importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO; imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or android.view.inputmethod.EditorInfo.IME_ACTION_DONE }
        addTextChangedListener(object : TextWatcher { override fun afterTextChanged(e: Editable) = change(e.toString()); override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {} ; override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {} })
    }
    fun card(f: LinearLayout.() -> Unit) = col(14) { background = box(look.card, 28); setPadding(dp(20), dp(20), dp(20), dp(20)); f() }
    fun one(t: TextView) = t.apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    /** A label, its value, and a button on each side of it. */
    fun stepper(label: String, value: () -> String, change: (Int) -> Unit) = row(8) {
        addView(text(label, 16), lp(0, WRAP_CONTENT, 1f)); val v = text(value(), 24, look.ink, big).apply { gravity = Gravity.CENTER; minWidth = dp(64) }
        addView(button("−", size = 22) { change(-1); v.text = value() }.apply { contentDescription = "Less: $label" }, lp(dp(52), dp(48))); addView(v, lp(WRAP_CONTENT)); addView(button("+", size = 22) { change(1); v.text = value() }.apply { contentDescription = "More: $label" }, lp(dp(52), dp(48)))
    }

    /** A panel that slides up from the bottom. */
    fun sheet(name: String, closed: () -> Unit = {}, f: LinearLayout.(Dialog) -> Unit): Dialog = Dialog(ctx).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val body = col(14) { setPadding(dp(22), dp(24), dp(22), dp(24)); addView(title(name)); f(this@apply) }
        setContentView(ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; background = GradientDrawable().apply { setColor(look.card); val r = 28 * d; cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }; addView(body); insets { _, _, _, b -> body.setPadding(dp(22), dp(24), dp(22), dp(24) + b) } })
        window?.apply { if (android.os.Build.VERSION.SDK_INT >= 30) setDecorFitsSystemWindows(false); setBackgroundDrawable(null); setGravity(Gravity.BOTTOM); setLayout(minOf(ctx.resources.displayMetrics.widthPixels, dp(560)), WRAP_CONTENT); setDimAmount(.55f); setWindowAnimations(android.R.style.Animation_InputMethod); setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
        setOnDismissListener { closed() }; show()
    }
    companion object {
        private val faces = HashMap<String, Typeface>()
        fun font(c: Context, n: String): Typeface = faces.getOrPut(n) { runCatching { Typeface.createFromAsset(c.assets, "fonts/$n.ttf") }.getOrDefault(Typeface.DEFAULT_BOLD) }
    }
}

/** Calls back with the room taken by the status bar, cut-outs, the navigation bar and the keyboard. */
@Suppress("DEPRECATION")
fun View.insets(f: (Int, Int, Int, Int) -> Unit) = setOnApplyWindowInsetsListener { _, w ->
    if (android.os.Build.VERSION.SDK_INT >= 30) { val i = w.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout() or android.view.WindowInsets.Type.ime()); f(i.left, i.top, i.right, i.bottom) }
    else f(w.systemWindowInsetLeft, w.systemWindowInsetTop, w.systemWindowInsetRight, w.systemWindowInsetBottom)
    w
}
