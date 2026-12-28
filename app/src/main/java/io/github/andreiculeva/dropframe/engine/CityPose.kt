package io.github.andreiculeva.dropframe.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The camera over Manhattan. Metres: x runs across the avenues towards the East River, z up the
 * avenues towards the park, y is height, and the Empire State Building stands at the origin.
 * Every view is one flight from start to end, slow enough to look around and never through a wall.
 */
class CityPose {
    val eye = FloatArray(3)
    val right = FloatArray(3)
    val up = FloatArray(3)
    val ahead = FloatArray(3)
    /** 1 / tan of half the angle that the short side of the picture sees. */
    var lens = 1f

    private val to = FloatArray(3)

    /** [age] runs from 0 to 1 through the view, [back] flies it the other way round, [span] is its length in beats. */
    fun set(age: Float, span: Float, back: Boolean, seed: FloatArray, kick: Float) {
        val a = age.coerceIn(0f, 1f)
        val pick = seed[0]
        val u = seed[1]; val w = seed[2]
        // A little push on every kick, as if the pilot heard it too
        val far = (if (back) 1f - a else a)
        var roll = 0f
        when {
            // Down an avenue between the towers
            pick < 0.26f -> {
                val x = AVENUES[(u * AVENUES.size).toInt().coerceAtMost(AVENUES.size - 1)]
                val length = (13f * span).coerceIn(220f, 1250f)
                val from = mix(-620f, 1650f - length, w)
                val z = from + length * far
                val h = mix(46f, 105f, frac(seed[3] * 7f))
                val sway = sin(far * 2.2f * PI.toFloat() + u * 6f)
                eye(x + 3.5f * sway, h + 9f * sin(far * PI.toFloat()), z)
                look(x - 3f * sway, h - 6f + 34f * frac(seed[3] * 3f), z + 260f)
                roll = -0.05f * cos(far * 2.2f * PI.toFloat() + u * 6f)
                lens = 1.05f
            }
            // Up from an avenue until the whole island lies below; flown backwards it is a dive
            pick < 0.44f -> {
                val x = AVENUES[(u * AVENUES.size).toInt().coerceAtMost(AVENUES.size - 1)]
                val rise = if (back) 1f - far else far
                val s = rise * rise * (3f - 2f * rise)
                val z = mix(-560f, 700f, w)
                eye(x, 44f * exp(s * 2.45f), z - 560f * s)
                look(mix(x, 0f, s * 0.5f), mix(75f, 0f, s), z + 330f - 170f * s)
                lens = 1.1f
            }
            // Round one of the famous towers
            pick < 0.64f -> {
                val t = TOWERS[(u * TOWERS.size).toInt().coerceAtMost(TOWERS.size - 1)]
                val turn = w * 2f * PI.toFloat() + (if (seed[3] < 0.5f) 1f else -1f) * far * (0.5f + 0.006f * span)
                // Going round it while drawing closer, or away from it
                val r = mix(560f, 260f, far)
                eye(t[0] + r * cos(turn), mix(t[2] * 1.12f, t[2] * 0.92f, far).coerceAtLeast(270f), t[1] + r * sin(turn))
                look(t[0], t[2] * 0.42f, t[1])
                roll = 0.05f * sin(turn)
                lens = 1.42f
            }
            // Straight down on the grid of streets
            pick < 0.78f -> {
                val x = mix(-560f, 560f, u); val z = mix(-250f, 1350f, w)
                eye(x + 160f * (far - 0.5f), 470f * exp(0.62f * (1f - far)), z + 220f * (far - 0.5f))
                look(eye[0] + 1f, 0f, eye[2] + 26f)
                roll = (seed[3] - 0.5f) * 1.6f + 0.35f * (far - 0.5f)
                lens = 1.45f
            }
            // Low over the roofs towards the towers
            else -> {
                val side = if (u < 0.5f) -1f else 1f
                val x0 = side * mix(900f, 1200f, w); val z0 = mix(-650f, 1500f, seed[3])
                val x1 = -side * 150f; val z1 = mix(350f, 900f, w)
                val dx = x1 - x0; val dz = z1 - z0; val l = sqrt(dx * dx + dz * dz)
                val go = (15f * span).coerceIn(260f, l * 0.62f) * far
                eye(x0 + dx / l * go, mix(255f, 300f, w) + 40f * far, z0 + dz / l * go)
                look(eye[0] + dx / l * 420f, 60f, eye[2] + dz / l * 420f)
                roll = 0.05f * side * sin(far * PI.toFloat())
                lens = 1.3f
            }
        }
        // Flights above the roofs climb over the few towers that reach higher
        if (pick >= 0.44f) for (t in PEAKS) {
            val dx = eye[0] - t[0]; val dz = eye[2] - t[1]
            val over = max(0f, t[2] + 25f - eye[1]) * exp(-(dx * dx + dz * dz) / (120f * 120f))
            eye[1] += over; to[1] += over * 0.5f
        }
        lens *= 1f + 0.045f * kick
        frame(roll)
    }

    private fun eye(x: Float, y: Float, z: Float) { eye[0] = x; eye[1] = y; eye[2] = z }
    private fun look(x: Float, y: Float, z: Float) { to[0] = x; to[1] = y; to[2] = z }

    private fun frame(roll: Float) {
        for (i in 0..2) ahead[i] = to[i] - eye[i]
        norm(ahead)
        // up x ahead
        right[0] = ahead[2]; right[1] = 0f; right[2] = -ahead[0]
        norm(right)
        up[0] = ahead[1] * right[2] - ahead[2] * right[1]
        up[1] = ahead[2] * right[0] - ahead[0] * right[2]
        up[2] = ahead[0] * right[1] - ahead[1] * right[0]
        val c = cos(roll); val s = sin(roll)
        for (i in 0..2) { val r = right[i]; right[i] = r * c + up[i] * s; up[i] = up[i] * c - r * s }
    }

    private fun norm(v: FloatArray) { val l = 1f / max(1e-6f, sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])); for (i in 0..2) v[i] *= l }
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun frac(x: Float) = x - floor(x)

    companion object {
        /** The middle of the avenues that run dead straight between tall buildings: 8th, 7th, 6th, 5th, 3rd. */
        val AVENUES = floatArrayOf(-780f, -506f, -231f, 80f, 702f)
        /** x, z and height of everything above 250 metres that a flight could meet. */
        private val PEAKS = arrayOf(floatArrayOf(0f, 18f, 444f), floatArrayOf(-287f, 746f, 369f), floatArrayOf(-408f, 747f, 342f), floatArrayOf(588f, 748f, 310f), floatArrayOf(-429f, 1945f, 302f), floatArrayOf(603f, 1618f, 284f), floatArrayOf(1104f, 1150f, 262f), floatArrayOf(308f, 1861f, 262f), floatArrayOf(-109f, 1305f, 261f))
        /** x, z and height: Empire State, Bank of America, Chrysler, One57, Citigroup, Rockefeller Center, MetLife, New York Times. */
        val TOWERS = arrayOf(
            floatArrayOf(0f, 18f, 400f), floatArrayOf(-287f, 746f, 330f), floatArrayOf(588f, 748f, 300f), floatArrayOf(-429f, 1945f, 300f),
            floatArrayOf(603f, 1618f, 280f), floatArrayOf(-109f, 1305f, 260f), floatArrayOf(390f, 868f, 260f), floatArrayOf(-741f, 579f, 260f),
        )
    }
}
