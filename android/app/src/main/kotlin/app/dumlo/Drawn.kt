package app.dumlo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import kotlin.math.min

/** A little person doing the move. Two poses take turns when it is [live]; otherwise it holds the working pose. */
class FigureView(c: Context, private val live: Boolean) : View(c) {
    private var frames: List<List<Stroke>> = emptyList(); private var name = ""
    private var near = 0; private var arm = 0; private var far = 0; private var floor = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    fun tint(main: Int, limb: Int, back: Int, ground: Int) = apply { near = main; arm = limb; far = back; floor = ground; invalidate() }
    fun show(move: String) = apply { if (move != name) { name = move; frames = Moves.find(move)?.let(Figure::frames).orEmpty(); invalidate() } }
    override fun onDraw(c: Canvas) {
        if (frames.isEmpty()) return
        val s = min(width / 140f, height / 112f); c.save(); c.translate((width - 140 * s) / 2, (height - 112 * s) / 2 + 12 * s); c.scale(s, s)
        line(floor, 2.5f); c.drawLine(12f, 96.5f, 128f, 96.5f, p)
        val i = if (live && animated) (SystemClock.uptimeMillis() / 1100 % frames.size).toInt() else frames.lastIndex
        frames[i].forEach { draw(c, it) }; c.restore()
        if (live && animated && frames.size > 1 && isShown) postInvalidateDelayed(1100 - SystemClock.uptimeMillis() % 1100 + 8)
    }
    private fun line(color: Int, w: Float) { p.style = Paint.Style.STROKE; p.color = color; p.strokeWidth = w }
    private fun draw(c: Canvas, s: Stroke) {
        val a = s.points
        when (s.kind) { Stroke.Kind.FAR -> line(far, 6f); Stroke.Kind.NEAR -> line(near, 6.5f); Stroke.Kind.ARM -> line(arm, 6f); Stroke.Kind.TORSO -> line(near, 9f); Stroke.Kind.PROP -> line(floor, 2.5f)
            Stroke.Kind.BODY -> { line(near, 6f); p.style = Paint.Style.FILL_AND_STROKE }
            Stroke.Kind.HEAD -> { p.style = Paint.Style.FILL; p.color = near; c.drawCircle(a[0][0], a[0][1], 6.5f, p); return } }
        path.rewind(); path.moveTo(a[0][0], a[0][1])
        if (s.curve) path.quadTo(a[1][0], a[1][1], a[2][0], a[2][1]) else a.drop(1).forEach { path.lineTo(it[0], it[1]) }
        if (s.closed) path.close(); c.drawPath(path, p)
    }
    private val animated get() = android.animation.ValueAnimator.areAnimatorsEnabled()
}

/** The whole workout at a glance: one tall bar for each move, one short bar for each rest, all to scale. */
class StripView(c: Context, private val look: Look) : View(c) {
    var periods: List<Period> = emptyList(); set(v) { field = v.filter { it.kind != Period.Kind.READY }; invalidate() }
    /** Seconds behind us, or -1 to draw it all as still to come. */
    var done = -1; set(v) { if (v != field) { field = v; invalidate() } }
    var work = look.work; var rest = look.rest; var past = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val r = RectF(); private val d = resources.displayMetrics.density
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onDraw(c: Canvas) {
        val all = periods.sumOf { it.seconds }.toFloat(); if (all <= 0) return
        val gap = min(2.5f * d, width / (periods.size * 3f)); val one = (width - gap * (periods.size - 1)) / all; var x = 0f; var t = 0
        for (q in periods) {
            val w = q.seconds * one; val tall = if (q.kind == Period.Kind.WORK) height.toFloat() else height * .36f; val full = if (q.kind == Period.Kind.WORK) work else rest; val round = min(3 * d, w / 2)
            r.set(x, height - tall, x + w, height.toFloat())
            val gone = if (done < 0) 0f else ((done - t).toFloat() / q.seconds).coerceIn(0f, 1f)
            p.color = full; if (gone > 0) p.alpha = 255; c.drawRoundRect(r, round, round, p)
            if (gone > 0) { c.save(); c.clipRect(x, 0f, x + w * gone, height.toFloat()); p.color = past; c.drawRoundRect(r, round, round, p); c.restore() }
            x += w + gap; t += q.seconds
        }
    }
}

/** The colour behind a workout. It starts full and runs down as the seconds go. */
class TankView(c: Context) : View(c) {
    private var base = 0; private var fill = 0; private var level: () -> Float = { 1f }; private var moving = false
    private val p = Paint()
    fun set(ph: Phase, moving: Boolean, level: () -> Float) { base = ph.base; fill = ph.fill; this.moving = moving; this.level = level; invalidate() }
    override fun onDraw(c: Canvas) {
        c.drawColor(base); p.color = fill; c.drawRect(0f, height * (1 - level()), width.toFloat(), height.toFloat(), p)
        if (moving && isShown) postInvalidateDelayed(40)
    }
}

/** The count, as large as the space allows. */
class CountView(c: Context, face: Typeface) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textAlign = Paint.Align.CENTER; fontFeatureSettings = "tnum" }
    private val b = android.graphics.Rect(); private var s = ""
    fun show(t: String, color: Int) { if (t != s || color != p.color) { s = t; p.color = color; contentDescription = t; invalidate() } }
    override fun onDraw(c: Canvas) {
        if (s.isEmpty() || width == 0 || height == 0) return
        // sized from the shape of the number, not its value, so it doesn't twitch as it counts
        val like = s.map { if (it == ':') ':' else '0' }.joinToString("").let { if (it.length < 2) "00" else it }
        p.textSize = 100f; val w = p.measureText(like); p.getTextBounds("0", 0, 1, b); val k = min(width / w, height / b.height().toFloat()); p.textSize = 100f * k
        p.getTextBounds("0", 0, 1, b); c.drawText(s, width / 2f, height / 2f - b.exactCenterY(), p)
    }
}

/** Minutes done on each of the last seven days. */
class WeekView(c: Context, private val look: Look, face: Typeface, private val days: List<Pair<String, Int>>) : View(c) {
    private val d = resources.displayMetrics.density
    private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textAlign = Paint.Align.CENTER; textSize = 14 * resources.displayMetrics.scaledDensity }; private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { contentDescription = days.joinToString { "${it.first} ${it.second} minutes" } }
    override fun onDraw(c: Canvas) {
        val top = maxOf(days.maxOf { it.second }, 20).toFloat(); val w = width / days.size.toFloat(); val floor = height - 24 * d; val room = floor - 22 * d
        days.forEachIndexed { i, (n, m) ->
            val x = w * i + w / 2; val h = maxOf(m / top * room, 4 * d); val half = min(w * .32f, 18 * d)
            p.color = if (m > 0) look.work else look.line; c.drawRoundRect(x - half, floor - h, x + half, floor, min(6 * d, h / 2), min(6 * d, h / 2), p)
            t.color = look.soft; c.drawText(n, x, height - 5 * d, t); if (m > 0) { t.color = look.ink; c.drawText("$m", x, floor - h - 7 * d, t) }
        }
    }
}
