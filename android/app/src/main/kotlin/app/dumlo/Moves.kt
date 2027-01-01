package app.dumlo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** One exercise. Poses are joint angles: torso, then upper and lower arm (near, far), then thigh and shin (near, far). */
class Move(
    val name: String, val group: String, val tip: String, val poses: List<FloatArray>,
    val front: Boolean = false, val shrug: Boolean = false, val sides: Boolean = false, val wall: Boolean = false,
    val chair: Boolean = false, val toes: Boolean = false, val bend: FloatArray? = null, val look: FloatArray? = null,
    val alt: List<String> = emptyList(),
)

object Moves {
    val all: List<Move> get() = MOVE_DATA
    private val byName by lazy { MOVE_DATA.associateBy { it.name.lowercase() } }
    fun find(name: String): Move? = byName[name.trim().lowercase()]
    /** Sensible swaps: the ones named for the move first, then others of its kind. */
    fun swaps(name: String): List<String> {
        val m = find(name)
        return ((m?.alt ?: emptyList()) + all.filter { it.group == (m?.group ?: "strength") }.map { it.name }).distinct().filter { it != name }.take(6)
    }
}

/** A drawn piece of a figure, in a space 140 wide and 112 high (y runs from -12 to 100). */
class Stroke(val kind: Kind, val points: List<FloatArray>, val closed: Boolean = false, val curve: Boolean = false) {
    enum class Kind { FAR, NEAR, ARM, TORSO, BODY, HEAD, PROP }
}

object Figure {
    private const val TORSO = 27f; private const val NECK = 12f; private const val UPPER = 14f; private const val FORE = 14f; private const val THIGH = 21f; private const val SHIN = 21f

    private class Body(val h: FloatArray, val n: FloatArray, val p: FloatArray, val s1: FloatArray, val s2: FloatArray, val mid: FloatArray,
                       val a: List<FloatArray>, val b: List<FloatArray>, val c: List<FloatArray>, val e: List<FloatArray>) {
        fun outline() = listOf(n, p) + a + b + c + e
        fun everything() = listOf(h, n, p, s1, s2, mid) + a + b + c + e
    }

    private fun go(p: FloatArray, angle: Float, len: Float): FloatArray {
        val r = (angle - 90) * PI / 180
        return floatArrayOf(p[0] + (cos(r) * len).toFloat(), p[1] + (sin(r) * len).toFloat())
    }

    private fun body(m: Move, i: Int): Body {
        val q = m.poses[i]; val p = floatArrayOf(0f, 0f); val n = go(p, q[0], TORSO)
        val sw = if (m.front) 7f else 0f; val hw = if (m.front) 4f else 0f; val up = if (m.shrug && i > 0) -4f else 0f
        val h = go(n, m.look?.get(i.coerceAtMost(1)) ?: q[0], NECK)
        fun limb(x: Float, y: Float, a: Float, b: Float, l1: Float, l2: Float): List<FloatArray> { val o = floatArrayOf(x, y); val j = go(o, a, l1); return listOf(o, j, go(j, b, l2)) }
        return Body(h, n, p, floatArrayOf(n[0] + sw, n[1] + 2 + up), floatArrayOf(n[0] - sw, n[1] + 2 + up),
            floatArrayOf((n[0] + p[0]) / 2, (n[1] + p[1]) / 2 + (m.bend?.get(i)?.times(2) ?: 0f)),
            limb(n[0] + sw, n[1] + 2 + up, q[1], q[2], UPPER, FORE), limb(n[0] - sw, n[1] + 2 + up, q[3], q[4], UPPER, FORE),
            limb(hw, 0f, q[5], q[6], THIGH, SHIN), limb(-hw, 0f, q[7], q[8], THIGH, SHIN))
    }

    /** One list of strokes for each pose, standing on the floor at y = 92 and centred on x = 70. */
    fun frames(m: Move): List<List<Stroke>> {
        val bodies = m.poses.indices.map { body(m, it) }
        var anchor = 0f
        bodies.forEachIndexed { i, d ->
            val foot = if (m.front) d.p[0] else d.c[2][0]
            if (i == 0) anchor = foot
            val dx = if (i == 0) 0f else anchor - foot
            val dy = 92 - d.outline().maxOf { it[1] } - if (m.toes && i > 0) 5 else 0
            d.everything().forEach { it[0] += dx; it[1] += dy }
        }
        val xs = bodies.flatMap { d -> (d.outline() + listOf(d.h)).map { it[0] } }
        val ox = 70 - (xs.min() + xs.max()) / 2
        bodies.forEach { d -> d.everything().forEach { it[0] += ox } }
        val props = buildList {
            if (m.wall) { val x = bodies.maxOf { maxOf(it.a[2][0], it.b[2][0]) } + 5; add(Stroke(Stroke.Kind.PROP, listOf(floatArrayOf(x, 6f), floatArrayOf(x, 96f)))) }
            if (m.chair) { val s = bodies[1].p; val x = s[0]; add(Stroke(Stroke.Kind.PROP, listOf(floatArrayOf(x - 13, s[1] - 20), floatArrayOf(x - 13, 96f)))); add(Stroke(Stroke.Kind.PROP, listOf(floatArrayOf(x - 13, s[1] + 6), floatArrayOf(x + 7, s[1] + 6), floatArrayOf(x + 7, 96f)))) }
        }
        return bodies.mapIndexed { i, d -> props + draw(m, d, i) }
    }

    private fun draw(m: Move, d: Body, i: Int): List<Stroke> {
        val far = if (m.front) Stroke.Kind.NEAR else Stroke.Kind.FAR
        fun foot(k: List<FloatArray>, kind: Stroke.Kind): Stroke? {
            if (m.front) return null
            val a = k[2]; if (sin(atan2(a[1] - k[1][1], a[0] - k[1][0])) <= .5f) return null
            return Stroke(kind, listOf(a, floatArrayOf(a[0] + 6, a[1] + if (m.toes && i > 0) 5 else 0)))
        }
        return listOfNotNull(
            Stroke(far, d.e), Stroke(far, d.b), foot(d.e, Stroke.Kind.FAR), Stroke(Stroke.Kind.NEAR, d.c), foot(d.c, Stroke.Kind.NEAR),
            if (m.front) Stroke(Stroke.Kind.BODY, listOf(d.s1, d.s2, floatArrayOf(d.p[0] - 4, d.p[1]), floatArrayOf(d.p[0] + 4, d.p[1])), closed = true)
            else Stroke(Stroke.Kind.TORSO, listOf(d.n, d.mid, d.p), curve = true),
            Stroke(Stroke.Kind.ARM, d.a), Stroke(Stroke.Kind.HEAD, listOf(d.h)),
        ).filter { s -> s.points.all { p -> abs(p[0]) < 1000 && abs(p[1]) < 1000 } }
    }
}
