package io.github.andreiculeva.dropframe.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The ways one scene can turn into the next. The numbers match transition.frag. */
enum class Morph(val calm: Boolean) {
    MELT(true), ZOOM(false), SWIRL(true), CELLS(false), WHIP(false), BLOOM(true), FOLD(false), RIPPLE(true), SLICES(false)
}

/** One scene on screen. During a transition there are two. */
class Layer {
    var scene = Scene.SHAPES
    val seed = FloatArray(4)
    /** Beats since the scene started to appear. */
    var beats = 0f
    /** Linear light: background, main, second, highlight. */
    val colors = FloatArray(12)
}

/** What to draw at one instant. Reused between frames; [Timeline.fill] overwrites everything. */
class Frame {
    val from = Layer()
    val to = Layer()
    /** 0 shows only [from], 1 only [to]; in between, [morph] blends them. */
    var mix = 0f
    var morph = Morph.MELT
    var morphSeed = 0f
    /** Beats since the start of the track. */
    var beat = 0f
    /** Distance travelled; moves faster with energy and jumps on kicks. */
    var travel = 0f
    var kick = 0f
    var bass = 0f
    var mid = 0f
    var high = 0f
    var hat = 0f
    var energy = 0f
    var build = 0f
    var drop = 0f

    /** Highlight colour for flashes and text, blended across transitions. */
    val light = FloatArray(3)

    var glitch = 0f
    var smear = 0f
    var glow = 0f
    var flash = 0f
    var zoom = 1f
    var shakeX = 0f
    var shakeY = 0f
    var grain = 0f
    var time = 0f
}

/**
 * Plans the whole video for a track: which scene is on when, and how hard each effect hits.
 * It is a pure function of its inputs, so the preview and the exported file always match.
 */
class Timeline(private val a: Analysis, private val look: Look) {
    class Cut(
        val beat: Float, val scene: Scene, val seed: FloatArray, val swap: Boolean, val turn: Float,
        val morph: Morph, val morphSeed: Float, val drop: Boolean,
    ) {
        /** The transition into this scene runs from beat - [lead] to beat + [tail]. */
        var lead = 0f
        var tail = 0f
    }

    val cuts: List<Cut> = plan()

    private fun plan(): List<Cut> {
        val rnd = Random(look.seed)
        val pool = look.scenes.ifEmpty { Scene.entries.toSet() }.toList()
        val out = ArrayList<Cut>()
        var lastScene: Scene? = null
        var recent: List<Scene> = emptyList()
        var drops = 0

        fun choose(count: Int, hardness: Float): List<Scene> {
            val left = pool.toMutableList()
            val picked = ArrayList<Scene>()
            while (picked.size < count && left.isNotEmpty()) {
                val w = left.map { s ->
                    val fit = s.calm + (s.hard - s.calm) * hardness
                    var x = fit * fit + 0.01f
                    if (s in recent) x *= 0.12f
                    if (picked.isEmpty() && s == lastScene) x *= 0.02f
                    x
                }
                var r = rnd.nextFloat() * w.sum()
                var k = 0
                while (k < left.size - 1 && r > w[k]) { r -= w[k]; k++ }
                picked.add(left.removeAt(k))
            }
            recent = picked
            return picked
        }

        var lastMorph: Morph? = null
        fun cut(beat: Float, scene: Scene, hardness: Float, drop: Boolean = false) {
            val options = Morph.entries.filter { it != lastMorph && (hardness > 0.3f || it.calm) }
            val m = options[rnd.nextInt(options.size)]
            lastMorph = m
            out.add(
                Cut(
                    beat, scene,
                    FloatArray(4) { rnd.nextFloat() },
                    swap = look.colorMode != ColorMode.FIXED && out.size % 2 == 1,
                    turn = if (look.colorMode == ColorMode.DROPS) drops * 137.5f else 0f,
                    morph = m, morphSeed = rnd.nextFloat(), drop = drop,
                )
            )
            lastScene = scene
        }

        for (s in a.sections) {
            val length = s.toBeat - s.fromBeat
            if (length <= 0) continue
            if (s.type == SectionType.DROP) drops++
            val hardness = when (s.type) {
                SectionType.CALM -> 0f
                SectionType.BUILD -> 0.6f
                SectionType.GROOVE -> 0.65f
                SectionType.DROP -> 1f
            }
            if (s.type == SectionType.BUILD) {
                // Scenes change faster and faster until the drop
                val set = choose(4, hardness)
                val floorLen = if (look.cutRate == CutRate.FAST) 1f else 2f
                var at = 0f
                var k = 0
                while (at < length - 0.01f) {
                    val left = length - at
                    var len = when {
                        left > 8 -> 4f
                        else -> 2f
                    } * look.cutRate.factor
                    len = min(max(len, floorLen), left)
                    cut(s.fromBeat + at, set[k % set.size], hardness)
                    at += len
                    k++
                }
                continue
            }
            var at = 0f
            while (at < length - 0.01f) {
                // One phrase of 32 beats uses a small set of scenes and keeps coming back to the first
                val set = choose(if (s.type == SectionType.CALM) 2 else 3, hardness)
                val end = min(length.toFloat(), at + 32f)
                var k = 0
                while (at < end - 0.01f) {
                    val base = when (s.type) {
                        SectionType.CALM -> 16f
                        SectionType.DROP -> if (at < 16f) 4f else 8f
                        else -> 8f
                    }
                    var len = max(1f, base * look.cutRate.factor)
                    len = min(len, end - at)
                    if (length - at - len < 2f) len = length - at
                    val pick = if (k % 2 == 0) set[0] else set[(1 + (k / 2) % max(1, set.size - 1)) % set.size]
                    cut(s.fromBeat + at, pick, hardness, s.type == SectionType.DROP && at == 0f)
                    at += len
                    k++
                }
            }
        }
        if (out.isEmpty()) cut(0f, pool.first(), 0f)
        for (i in 1 until out.size) {
            // Less than half of each neighbour, so every scene has a moment to itself
            val before = (out[i].beat - out[i - 1].beat) * 0.43f
            val after = ((if (i + 1 < out.size) out[i + 1].beat else out[i].beat + 16f) - out[i].beat) * 0.43f
            val c = out[i]
            c.lead = min(before, look.blend.beats * if (c.drop) 1.5f else 1f)
            c.tail = min(after, look.blend.beats * if (c.drop) 0.6f else 1f)
        }
        return out
    }

    /** The last scene whose transition has begun. */
    private fun cutAt(beat: Float): Int {
        var lo = 0
        var hi = cuts.size - 1
        var found = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cuts[mid].beat - cuts[mid].lead <= beat) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        return found
    }

    private fun paint(l: Layer, c: Cut, beat: Float) {
        l.scene = c.scene
        c.seed.copyInto(l.seed)
        l.beats = max(0f, beat - (c.beat - c.lead))
        val p = look.palette
        Tint.linear(p.bg, l.colors, 0)
        Tint.linear(if (c.swap) p.second else p.main, l.colors, 3)
        Tint.linear(if (c.swap) p.main else p.second, l.colors, 6)
        Tint.linear(p.light, l.colors, 9)
        if (c.turn != 0f) {
            Tint.rotate(l.colors, 3, c.turn)
            Tint.rotate(l.colors, 6, c.turn)
        }
    }

    fun fill(t: Float, f: Frame) {
        val beat = a.beatAt(t + 0.004f).toFloat()
        val index = cutAt(beat)
        val c = cuts[index]
        val s = a.sectionAt(beat.toDouble())
        f.time = t
        f.beat = beat

        // Halfway through falls exactly on the beat, and that is also where it moves fastest
        val span = beat - c.beat
        val u = when {
            index == 0 -> 1f
            span < 0f -> 0.5f + 0.5f * span / max(c.lead, 0.01f)
            else -> 0.5f + 0.5f * span / max(c.tail, 0.01f)
        }.coerceIn(0f, 1f)
        val swell: Float
        if (u < 1f) {
            f.mix = 0.5f - 0.5f * cos(PI.toFloat() * u)
            paint(f.from, cuts[index - 1], beat)
            paint(f.to, c, beat)
            f.morph = c.morph
            f.morphSeed = c.morphSeed
            swell = 16f * u * u * (1f - u) * (1f - u)
        } else {
            f.mix = 0f
            paint(f.from, c, beat)
            swell = 0f
        }
        for (i in 0..2) f.light[i] = if (f.mix > 0f) f.from.colors[9 + i] * (1f - f.mix) + f.to.colors[9 + i] * f.mix else f.from.colors[9 + i]

        f.kick = a.kickAt(t + 0.004f)
        f.hat = a.hatAt(t + 0.004f)
        f.bass = a.curve(a.low, t)
        f.mid = a.curve(a.mid, t)
        f.high = a.curve(a.high, t)
        f.energy = a.curve(a.energy, t)
        f.travel = a.curve(a.travel, t)

        f.build = 0f
        f.drop = 0f
        var hit = 0f
        for (x in a.sections) {
            if (beat < x.fromBeat) break
            val into = beat - x.fromBeat
            if (x.type == SectionType.BUILD) {
                // Rises through the build-up, then lets go over a beat instead of snapping back
                val len = (x.toBeat - x.fromBeat).toFloat()
                f.build = max(f.build, if (into <= len) into / len else exp(-(into - len) * 3f))
            } else if (x.type == SectionType.DROP && into < 40f) {
                val rise = (into / 0.3f).coerceAtMost(1f).let { it * it * (3f - 2f * it) }
                f.drop = max(f.drop, x.strength * rise * exp(-into / 2.2f))
                hit = max(hit, x.strength * rise * exp(-into * 1.6f))
            }
        }

        // Transitions carry their own distortion, so glitches only season them; plus a fill on the last beat of every fourth bar
        val inPhrase = Math.floorMod(floor(beat).toInt(), 16)
        val frac = beat - floor(beat)
        val fill = if (inPhrase == 15 && s != null && s.type != SectionType.CALM) 0.6f * sin(PI.toFloat() * frac) else 0f
        f.glitch = look.glitch * min(1f, 0.22f * swell + fill + 0.8f * f.drop + 0.35f * f.build * f.build * f.kick)
        f.smear = look.smear * min(1f, 0.30f * swell + 0.28f * f.kick * f.energy + 0.35f * fill)
        f.glow = look.glow * (0.75f + 0.35f * f.kick + 0.5f * f.drop + 0.25f * swell)
        f.grain = look.grain

        // Flashes stay at one per beat (about two a second) unless the slider is pushed past 70 %
        val strobe = if (look.flash > 0.7f) 2f else 1f
        val pulse = exp(-(beat * strobe - floor(beat * strobe)) * 5f)
        val rising = if (s?.type == SectionType.BUILD) f.build * f.build * f.build else 0f
        f.flash = look.flash * min(1f, hit * 1.1f + 0.45f * rising * pulse)

        val lift = look.punch * (0.055f * f.kick * (0.4f + 0.6f * f.energy) + 0.10f * f.drop)
        f.zoom = 1f + lift - look.punch * 0.10f * f.build * f.build
        val sh = look.punch * (0.022f * f.drop + 0.0035f * f.kick)
        f.shakeX = sh * noise(t * 23f)
        f.shakeY = sh * noise(t * 19f + 71f)
    }

    private fun noise(x: Float): Float {
        val i = floor(x)
        val u = x - i
        val s = u * u * (3 - 2 * u)
        return hash(i) * (1 - s) + hash(i + 1) * s
    }

    private fun hash(x: Float): Float {
        var h = x.toInt() * 374761393 + 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 32767.5f - 1f
    }
}
