package io.github.andreiculeva.dropframe.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** The ways one scene can turn into the next. The numbers match transition.frag. */
enum class Morph(val calm: Boolean) {
    MELT(true), ZOOM(false), SWIRL(true), CELLS(false), WHIP(false), BLOOM(true), FOLD(false), RIPPLE(true), SLICES(false)
}

/** How the camera moves for as long as one view lasts. */
enum class Flight(val out: Boolean) {
    /** Onwards through the scene. */
    FORWARD(false),
    /** A slow push in. */
    PUSH(false),
    /** The same way back: everything recedes. */
    BACK(true),
    /** One long zoom out, from a detail to the whole. */
    PULL(true),
    /** Zooms out in snaps, one on every bar. */
    STEPS(true),
}

/** One scene on screen. During a transition there are two. */
class Layer {
    var scene = Scene.SHAPES
    val seed = FloatArray(4)
    /** Beats since the scene started to appear. */
    var beats = 0f
    var lens = Lens.PLAIN
    var tone = Tone.PLAIN
    val lensSeed = FloatArray(2)
    /** A second scene worked into this one, unless [fuse] is NONE. */
    var fuse = Fuse.NONE
    var mate = Scene.SHAPES
    val mateSeed = FloatArray(4)
    /** Linear light: background, main, second, highlight. */
    val colors = FloatArray(12)
    /** The camera's move, and what it comes to right now: 1 onwards or -1 backwards, and how close it is, 1 or more. */
    var flight = Flight.FORWARD
    var flow = 1
    var zoom = 1f
    /** Where this view stands in its own time, 0 to 1, transitions included, and how many beats that time is. */
    var age = 0f
    var span = 32f
    /** Distance covered since this view began. */
    var gone = 0f
    /** How much longer than usual the scene's own camera rests before it looks somewhere else; [STILL] for the whole view. */
    var hold = 1f
    /** The distance the scene is told: [Frame.travel], or what is left of the whole road when going backwards. */
    var road = 0f

    companion object { const val STILL = 100f }
}

/** Moves of the whole picture on a hit. The numbers match move() in riff.frag, where 0 is none. */
enum class Move(val odds: Float, val decay: Float) {
    PUNCH(1.6f, 0.15f), RIBBONS(1.4f, 0.12f), FOLD(1f, 0.22f), COPIES(1.1f, 0.17f), ROLL(0.7f, 0.16f), STREAKS(1.1f, 0.15f), SHOCK(1.3f, 0.26f),
    WHIRL(0.9f, 0.18f), TILES(1.2f, 0.13f), ZIGZAG(1f, 0.13f), KALEIDOSCOPE(1f, 0.24f), SPLIT(1f, 0.14f), BULGE(1f, 0.18f), SLATS(0.8f, 0.14f)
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
    /** All four colours, blended across transitions. */
    val colors = FloatArray(12)

    /** The hit that just landed and the one about to. 0 is none, otherwise a [Move] plus one. */
    val move = IntArray(2)
    val moveNow = FloatArray(2)
    val moveWas = FloatArray(2)
    val moveSeed = FloatArray(4)
    /** Part of the picture in negative. */
    var flip = 0f
    val flipSeed = FloatArray(2)
    /** Everything printed in the palette's own colours. */
    var ink = 0f
    /** Which club lights are on, 0 for none. */
    var rig = 0
    var lights = 0f
    val rigSeed = FloatArray(2)
    var contrast = 0f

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
        val beat: Float, val scene: Scene, val seed: FloatArray, val palette: Palette, val swap: Boolean, val turn: Float,
        val lens: Lens, val tone: Tone, val lensSeed: FloatArray, val fuse: Fuse, val mate: Scene, val mateSeed: FloatArray,
        val morph: Morph, val morphSeed: Float, val drop: Boolean,
        /** True where a new world begins; false for another view of the one that is on. */
        val opens: Boolean = true,
        val flight: Flight = Flight.FORWARD,
    ) {
        /** The transition into this scene runs from beat - [lead] to beat + [tail]. */
        var lead = 0f
        var tail = 0f
        /** From the first trace of this view to the last, in beats, and the distance covered when it began. */
        var from = 0f
        var to = 0f
        var gone = 0f
    }

    val cuts: List<Cut> = plan()

    /** One hit of a [Move], at its loudest at [at] seconds. */
    class Hit(val at: Float, val move: Move, val strength: Float, val seed0: Float, val seed1: Float)
    private class Flip(val from: Float, val to: Float, val seed0: Float, val seed1: Float)
    private class Rig(val from: Float, val to: Float, val kind: Int, val strength: Float, val seed0: Float, val seed1: Float)

    private val flips = ArrayList<Flip>()
    private val inks = ArrayList<Flip>()
    private val rigs = ArrayList<Rig>()
    val hits: List<Hit> = perform()

    /**
     * The performance on top of the scenes. A pattern of moves holds for four bars, the way a
     * drum loop does, then changes: busy enough to feel wild, regular enough to feel played.
     */
    private fun perform(): List<Hit> {
        val rnd = Random(look.seed xor 0x5EED)
        val out = ArrayList<Hit>()
        val recent = ArrayDeque<Move>()
        val recentRigs = ArrayDeque<Int>()
        fun pick(): Move {
            val free = Move.entries.filter { it !in recent }
            var r = rnd.nextFloat() * free.sumOf { it.odds.toDouble() }.toFloat()
            val m = free.firstOrNull { r -= it.odds; r <= 0f } ?: free.last()
            recent.addLast(m); if (recent.size > 6) recent.removeFirst()
            return m
        }
        fun kick(beat: Float): Float {
            val t = a.timeOfBeat(beat.toDouble())
            val i = a.kicks.lastAt(t + 0.06f)
            return if (i >= 0 && a.kicks.times[i] > t - 0.06f) a.kicks.strengths[i] else 0f
        }
        for (s in a.sections) {
            val length = s.toBeat - s.fromBeat
            var at = 0
            while (at < length) {
                val end = min(length, at + 16)
                // The new worlds move by themselves and light themselves. The older drawings need the help.
                val breed = cuts[cutAt(s.fromBeat + at + 2f)].scene.breed
                val older = breed == Breed.OLDER
                val hard = when (s.type) { SectionType.CALM -> 0.22f; SectionType.BUILD -> 0.7f; SectionType.GROOVE -> 0.8f; SectionType.DROP -> 1f }
                // Far up the slider the wild moves come out all the time; below that, only around drops and fills
                val wild = if (older) 1f else ((look.chaos - 0.6f) / 0.4f).coerceIn(0f, 1f)
                // One bar in eight half-beat steps: which move, if any, falls on each
                val main = pick(); val answer = pick(); val spice = pick()
                val steps = arrayOfNulls<Move>(8)
                val tame = GENTLE.random(rnd)
                fun usual(m: Move) = if (rnd.nextFloat() < wild) m else tame
                if (s.type == SectionType.CALM) { if (older || rnd.nextFloat() < 0.5f + wild) steps[0] = usual(main) }
                else {
                    steps[0] = usual(main)
                    if (older || rnd.nextFloat() < look.chaos * (0.5f + 0.5f * wild)) steps[4] = usual(answer)
                    if (rnd.nextFloat() < wild) steps[6] = if (rnd.nextFloat() < 0.5f) answer else spice
                    if (older || rnd.nextFloat() < 0.6f * wild) steps[2] = answer
                    for (i in intArrayOf(1, 3, 5, 7)) if (rnd.nextFloat() < (0.12f + 0.38f * look.chaos) * hard * hard * wild * if (older) 1f else 0.6f) steps[i] = spice
                }
                val s0 = FloatArray(8) { rnd.nextFloat() }; val s1 = FloatArray(8) { rnd.nextFloat() }
                for (b in at until end) for (half in 0..1) {
                    val beat = s.fromBeat + b + half * 0.5f
                    val left = length - b - half * 0.5f
                    val i = (b % 4) * 2 + half
                    var m = steps[i]
                    var push = (if (half == 0) 0.45f + 0.55f * kick(beat) else 0.55f) * hard * (0.45f + 0.55f * wild)
                    if (s.type == SectionType.BUILD) {
                        // The last bars before a drop fill up
                        if (left <= 4f + 4f * wild && m == null) m = spice
                        push *= 0.45f + 0.75f * (1f - left / length)
                    }
                    if (s.type == SectionType.DROP && b < 8) {
                        // A drop lands with everything there is, then lets the scene speak
                        if (half == 0) m = if (b % 4 == 0) main else if (b % 2 == 0) answer else m
                        push = max(push, (0.95f - 0.07f * b) * (0.6f + 0.4f * kick(beat)))
                        if (b == 0 && half == 0) push = 1.25f
                    }
                    // The last two beats of a phrase break out of the pattern
                    val fill = if (wild > 0.5f) 16 else 32
                    if (b % fill >= fill - 2 && s.type != SectionType.CALM) { m = Move.entries[(b * 5 + half * 3 + (s0[0] * 50).toInt()) % Move.entries.size]; push = max(push * 1.1f, 0.6f * hard) }
                    if (m == null || look.chaos < 0.02f) continue
                    out.add(Hit(a.timeOfBeat(beat.toDouble()), m, look.chaos * push, s0[i], s1[i]))
                    if (s.type == SectionType.BUILD && left <= 2f)
                        out.add(Hit(a.timeOfBeat(beat + 0.25), answer, look.chaos * push * 0.8f, s1[i], s0[i]))
                }
                if (s.type != SectionType.CALM) {
                    // At most one colour flip every two beats
                    val first = 1 + rnd.nextInt(2) * 2
                    if (rnd.nextFloat() < when (breed) { Breed.OLDER -> 0.75f; Breed.KEPT -> 0.2f; Breed.GRAPHIC -> 0.2f; Breed.PLACE -> 0f } * look.chaos * hard * (0.4f + 0.6f * wild)) for (b in at + first until end step if (rnd.nextFloat() < 0.4f) 4 else 8)
                        flips.add(Flip(s.fromBeat + b.toFloat(), s.fromBeat + b + (if (rnd.nextFloat() < 0.6f) 0.5f else 1f), rnd.nextFloat(), rnd.nextFloat()))
                    if (older && rnd.nextFloat() < 0.55f * look.chaos * hard) {
                        val from = s.fromBeat + at + 4f * rnd.nextInt(3)
                        inks.add(Flip(from, from + 4f, 0f, 0f))
                    }
                }
                val kinds = if (s.type == SectionType.CALM) listOf(1, 3, 6) else listOf(1, 2, 3, 4, 5, 6)
                val k = (kinds.filter { it !in recentRigs }.ifEmpty { kinds }).random(rnd)
                recentRigs.addLast(k); if (recentRigs.size > 3) recentRigs.removeFirst()
                val own = when (breed) { Breed.OLDER -> 1f; Breed.KEPT -> 0.7f; Breed.PLACE -> 0.45f; Breed.GRAPHIC -> 0f } * if (cuts[cutAt(s.fromBeat + at + 2f)].scene == Scene.CITY) 0f else 1f
                if (own > 0f && (older || rnd.nextFloat() < 0.5f)) rigs.add(Rig((s.fromBeat + at).toFloat(), (s.fromBeat + end).toFloat(), k, when (s.type) { SectionType.CALM -> 0.45f; SectionType.DROP -> 1f; else -> 0.8f } * own, rnd.nextFloat(), rnd.nextFloat()))
                at = end
            }
        }
        out.sortBy { it.at }
        return out
    }

    /** Strength of a hit at [t]: it swells for a moment, lands, and is gone before the next. */
    private fun swell(h: Hit, next: Float, t: Float): Float {
        val into = t - h.at
        if (into < 0f) return h.strength * ease(1f + into / RISE)
        val room = ease((next - t) / 0.12f)
        return h.strength * exp(-into / h.move.decay) * room
    }

    private fun ease(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

    /** Fades something in and out over [edge] beats at both ends. */
    private fun window(beat: Float, from: Float, to: Float, edge: Float) = ease((beat - from + edge) / edge) * ease((to - beat) / edge)

    private fun performAt(t: Float, beat: Float, f: Frame) {
        var lo = 0
        var hi = hits.size - 1
        var last = -1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; if (hits[mid].at <= t) { last = mid; lo = mid + 1 } else hi = mid - 1 }
        for (slot in 0..1) {
            val h = hits.getOrNull(last + slot)
            if (h == null) { f.move[slot] = 0; f.moveNow[slot] = 0f; f.moveWas[slot] = 0f; continue }
            val next = hits.getOrNull(last + slot + 1)?.at ?: (h.at + 9f)
            f.move[slot] = h.move.ordinal + 1
            f.moveNow[slot] = swell(h, next, t)
            f.moveWas[slot] = swell(h, next, t - 0.014f)
            f.moveSeed[slot * 2] = h.seed0
            f.moveSeed[slot * 2 + 1] = h.seed1
        }
        f.flip = 0f
        for (x in flips) if (beat > x.from - 0.2f && beat < x.to) { f.flip = window(beat, x.from, x.to, 0.18f); f.flipSeed[0] = x.seed0; f.flipSeed[1] = x.seed1 }
        f.ink = 0f
        for (x in inks) if (beat > x.from - 0.5f && beat < x.to) f.ink = 0.85f * window(beat, x.from, x.to, 0.5f)
        f.rig = 0
        f.lights = 0f
        val r = rigs.lastOrNull { it.from <= beat && beat < it.to } ?: return
        f.rig = r.kind
        f.lights = look.lights * r.strength * ease((beat - r.from) / 0.5f) * ease((r.to - beat) / 0.5f)
        f.rigSeed[0] = r.seed0
        f.rigSeed[1] = r.seed1
    }

    /** Loudness of one band between two beats, compared with the whole track. 1 is average. */
    private class Band(private val curve: FloatArray, private val rate: Float) {
        private val sum = DoubleArray(curve.size + 1).also { s -> for (i in curve.indices) s[i + 1] = s[i] + curve[i] }
        private val mean = (sum[curve.size] / max(1, curve.size)).coerceAtLeast(1e-4)
        fun between(t0: Float, t1: Float): Float {
            val i = (t0 * rate).toInt().coerceIn(0, curve.size)
            val j = (t1 * rate).toInt().coerceIn(i, curve.size)
            return if (j <= i) 1f else ((sum[j] - sum[i]) / (j - i) / mean).toFloat().coerceIn(0f, 2.5f)
        }
    }

    private fun plan(): List<Cut> {
        val rnd = Random(look.seed)
        val pool = look.scenes.ifEmpty { Scene.entries.toSet() }.toList()
        val out = ArrayList<Cut>()
        val low = Band(a.low, a.rate); val mid = Band(a.mid, a.rate); val high = Band(a.high, a.rate)
        val lastUse = HashMap<Scene, Int>()
        var used = 0
        val colors = ArrayList<Palette>()
        var palette = look.palette
        val recentLens = ArrayDeque<Lens>()
        val recentTone = ArrayDeque<Tone>()
        var lastMorph: Morph? = null
        var drops = 0

        fun <T> draw(items: List<T>, weight: (T) -> Float): T {
            val w = FloatArray(items.size) { max(0f, weight(items[it])) }
            var r = rnd.nextFloat() * w.sum()
            for (i in items.indices) { r -= w[i]; if (r <= 0f && w[i] > 0f) return items[i] }
            return items[w.indices.maxByOrNull { w[it] } ?: 0]
        }

        /** Picks a scene that suits the next stretch of music and has not been seen for a long time. */
        fun choose(hardness: Float, from: Float, to: Float, except: Scene? = null): Scene {
            val t0 = a.timeOfBeat(from.toDouble()); val t1 = a.timeOfBeat(to.toDouble())
            val l = low.between(t0, t1) - 1f; val m = mid.between(t0, t1) - 1f; val h = high.between(t0, t1) - 1f
            val s = draw(if (except != null && pool.size > 1) pool - except else pool) { x ->
                val fit = x.calm + (x.hard - x.calm) * hardness
                val ears = exp(1.5f * (x.low * l + x.mid * m + x.high * h))
                val ago = lastUse[x]?.let { (used - it) / (pool.size * 0.85f) } ?: 1f
                (fit * fit * fit + 0.004f) * ears * (min(1f, ago).pow(9) + 1e-7f)
            }
            lastUse[s] = used++
            return s
        }

        /** Colours for [scene]. When they are left to the app every world gets its own, and some worlds are best in black and white. */
        fun colorsFor(scene: Scene): Palette {
            if (look.palette.id != Palette.MIX) return look.palette
            if (rnd.nextFloat() < scene.mono) return Palette.mono
            if (scene == Scene.CITY) return Palette.evening.filter { it != palette }.random(rnd)
            if (colors.isEmpty()) { colors.addAll(Palette.stage.shuffled(rnd)); if (colors.last() == palette) colors.add(0, colors.removeAt(colors.size - 1)) }
            palette = colors.removeAt(colors.size - 1)
            return palette
        }

        // Camera moves come from a deck, so that zooming out never goes missing for long
        val deck = ArrayList<Flight>()
        var lastFlight: Flight? = null
        fun flight(type: SectionType, length: Float): Flight {
            if (length < 7.9f) return Flight.FORWARD
            if (deck.isEmpty()) deck.addAll(DECK)
            val x = draw(deck.distinct()) { f ->
                val fits = when (type) {
                    SectionType.CALM -> when (f) { Flight.PULL -> 2.5f; Flight.PUSH -> 1.5f; Flight.STEPS -> 0.2f; else -> 1f }
                    SectionType.BUILD -> when (f) { Flight.PUSH -> 2.5f; Flight.STEPS -> 0.6f; else -> 1f }
                    SectionType.DROP -> when (f) { Flight.STEPS -> 2f; Flight.PUSH -> 0.6f; else -> 1.2f }
                    SectionType.GROOVE -> 1f
                }
                if (f == lastFlight && deck.distinct().size > 1) 0f else fits * deck.count { it == f }
            }
            deck.remove(x)
            lastFlight = x
            return if (x == Flight.STEPS && length < 15.9f) Flight.PULL else x
        }

        fun cut(beat: Float, length: Float, type: SectionType, scene: Scene, paint: Palette, swap: Boolean, seed: FloatArray, opens: Boolean, drop: Boolean) {
            val hardness = hard(type)
            var fuse = Fuse.NONE
            var mate = scene
            var tone = Tone.PLAIN
            var lens = Lens.PLAIN
            if (scene.usual) {
                // These are complete pictures. Now and then one is mirrored, but only after it has been seen as it is.
                if (!opens && rnd.nextFloat() < 0.18f * look.variety) lens = draw(MIRRORS) { if (it == recentLens.lastOrNull()) 0f else it.odds }
            } else {
                if (length >= 4f && rnd.nextFloat() < (0.25f + 0.35f * hardness * look.chaos) * look.variety && pool.size > 1) {
                    fuse = draw(Fuse.entries) { if (it == Fuse.NONE) 0f else if (it.busy) 1.6f * hardness * look.chaos else if (it == Fuse.EXPOSURE) 0.4f else 1f }
                    mate = choose(hardness, beat, beat + length, except = scene)
                }
                if (rnd.nextFloat() < 0.42f * look.variety) tone = draw(Tone.entries) { if (it in recentTone) 0f else it.odds }
                if (rnd.nextFloat() < (if (fuse == Fuse.NONE) 0.70f else 0.25f) * look.variety)
                    // Fine print over a busy frame turns to mush, so only one of the two at a time
                    lens = draw(Lens.entries) { if (it in recentLens || (it.busy && (tone.fine || fuse != Fuse.NONE))) 0f else it.odds }
            }
            if (tone != Tone.PLAIN) { recentTone.addLast(tone); if (recentTone.size > 3) recentTone.removeFirst() }
            if (lens != Lens.PLAIN) { recentLens.addLast(lens); if (recentLens.size > 6) recentLens.removeFirst() }
            // Another view of the same world melts in, as if the camera had only moved. A new world may arrive with more noise.
            val options = (if (opens) Morph.entries.filter { hardness > 0.3f || it.calm } else SOFT).filter { it != lastMorph }
            val m = options[rnd.nextInt(options.size)]
            lastMorph = m
            out.add(
                Cut(
                    beat, scene,
                    seed = seed,
                    palette = paint,
                    swap = swap,
                    turn = if (look.colorMode == ColorMode.DROPS) drops * 137.5f else 0f,
                    lens = lens, tone = tone, lensSeed = FloatArray(2) { rnd.nextFloat() },
                    fuse = fuse, mate = mate, mateSeed = FloatArray(4) { rnd.nextFloat() },
                    morph = m, morphSeed = rnd.nextFloat(), drop = drop, opens = opens, flight = flight(type, length),
                )
            )
        }

        var worlds = 0
        /**
         * One world, from one beat to another, whatever happens in the music meanwhile. It stays on
         * for as long as asked and moves on in [views]: the same place from somewhere else, or in
         * another of its shapes. Now and then one of them is a visit to a second world.
         */
        fun world(views: List<Float>, end: Float) {
            val from = views[0]
            var weight = 0f
            for (s in a.sections) weight += hard(s.type) * max(0f, min(end, s.toBeat.toFloat()) - max(from, s.fromBeat.toFloat()))
            val hardness = if (end > from) weight / (end - from) else 0.5f
            val scene = choose(hardness, from, end)
            val paint = colorsFor(scene)
            val swap = look.colorMode != ColorMode.FIXED && worlds % 2 == 1
            val start = FloatArray(4) { rnd.nextFloat() }
            val visit = if (views.size >= 4 && pool.size > 2 && rnd.nextFloat() < 0.48f * look.variety) 1 + rnd.nextInt(views.size - 2) else -1
            val guest = if (visit > 0) choose(hardness, from, end, except = scene) else scene
            val guestPaint = if (visit > 0) colorsFor(guest) else paint
            for ((i, at) in views.withIndex()) {
                val away = i == visit
                val s = a.sectionAt(at + 0.5)
                val drop = s?.type == SectionType.DROP && s.fromBeat.toFloat() == at
                if (drop) drops++
                // Steps of the golden ratio: every new view is far from the ones before it
                val seed = FloatArray(4) { k -> (start[k] + i * GOLD * (k + 1)).let { x -> x - floor(x) } }
                cut(at, (if (i + 1 < views.size) views[i + 1] else end) - at, s?.type ?: SectionType.GROOVE, if (away) guest else scene, if (away) guestPaint else paint, swap, seed,
                    opens = i == 0 || away || i - 1 == visit, drop = drop)
            }
            worlds++
        }

        // Where something may change: at the start of every part of the track and on its phrase lines
        val phrase = if (look.stay == Stay.S15) 16 else 32
        class Line(val beat: Float, val part: Boolean, val drop: Boolean)
        val lines = ArrayList<Line>()
        for (s in a.sections) for (b in s.fromBeat until s.toBeat step phrase)
            // What is left at the end of a part is not worth a line of its own
            if (b == s.fromBeat || s.toBeat - b >= phrase / 2) lines.add(Line(b.toFloat(), b == s.fromBeat, b == s.fromBeat && s.type == SectionType.DROP))
        val end = a.sections.lastOrNull()?.toBeat?.toFloat() ?: 0f
        fun seconds(from: Float, to: Float) = a.timeOfBeat(to.toDouble()) - a.timeOfBeat(from.toDouble())
        val openings = ArrayList<Float>()
        for (l in lines) {
            val last = openings.lastOrNull()
            if (last == null) { openings.add(l.beat); continue }
            val on = seconds(last, l.beat) / look.stay.seconds
            // A drop may bring the next world early, but not so often that the choice means nothing
            // Just before a drop is the wrong moment: the new world comes with the drop itself
            val soon = !l.drop && lines.any { it.drop && it.beat > l.beat && it.beat <= l.beat + 16f }
            if ((on >= 0.85f && !soon && seconds(l.beat, end) > 0.3f * look.stay.seconds) || (l.drop && on >= 0.6f)) openings.add(l.beat)
        }
        for ((i, from) in openings.withIndex()) {
            val to = openings.getOrNull(i + 1) ?: end
            val views = arrayListOf(from)
            for (s in a.sections) {
                if (s.toBeat <= from || s.fromBeat >= to) continue
                val every = if (look.stay == Stay.S15 && s.type == SectionType.DROP) 8f else look.stay.view
                var b = s.fromBeat.toFloat()
                while (b < min(to, s.toBeat.toFloat())) {
                    val since = b - views.last()
                    // A drop always gets a view of its own, and the one before it is not cut short for nothing
                    val soon = a.sections.any { it.type == SectionType.DROP && it.fromBeat > b && it.fromBeat < min(to, b + 0.4f * every) }
                    if (b > from && (since >= 0.75f * every && to - b >= 0.5f * every && !soon || since >= 4f && s.type == SectionType.DROP && b == s.fromBeat.toFloat())) views.add(b)
                    b += every
                }
            }
            world(views, to)
        }
        if (out.isEmpty()) world(listOf(0f), 16f)
        for (i in 1 until out.size) {
            // Less than half of each neighbour, so every scene has a moment to itself
            val before = (out[i].beat - out[i - 1].beat) * 0.43f
            val after = ((if (i + 1 < out.size) out[i + 1].beat else out[i].beat + 16f) - out[i].beat) * 0.43f
            val c = out[i]
            val beats = look.blend.beats * if (c.opens) 1f else 0.62f
            c.lead = min(before, beats * if (c.drop) 1.5f else 1f)
            c.tail = min(after, beats * if (c.drop) 0.6f else 1f)
        }
        val last = max(out.last().beat + 1f, a.beatAt(a.duration).toFloat())
        for ((i, c) in out.withIndex()) {
            c.from = if (i == 0) min(0f, a.beatAt(0f).toFloat()) else c.beat - c.lead
            c.to = out.getOrNull(i + 1)?.let { it.beat + it.tail } ?: last
            c.gone = a.curve(a.travel, a.timeOfBeat(c.from.toDouble()))
        }
        return out
    }

    private fun hard(type: SectionType) = when (type) { SectionType.CALM -> 0.2f; SectionType.BUILD -> 0.8f; SectionType.GROOVE -> 0.9f; SectionType.DROP -> 1f }

    /** Eases in and out over a tenth at each end and runs evenly in between. */
    private fun even(x: Float): Float {
        val e = 0.1f
        val v = 1f / (1f - e)
        return when {
            x <= 0f -> 0f
            x >= 1f -> 1f
            x < e -> v * x * x / (2f * e)
            x > 1f - e -> 1f - v * (1f - x) * (1f - x) / (2f * e)
            else -> v * (x - e / 2f)
        }
    }

    /** Where the camera of [c] is at [beat]. */
    private fun fly(l: Layer, c: Cut, beat: Float, travel: Float) {
        l.flight = c.flight
        l.flow = if (c.flight.out) -1 else 1
        l.span = max(1f, c.to - c.from)
        l.age = ((beat - c.from) / l.span).coerceIn(0f, 1f)
        l.gone = max(0f, travel - c.gone)
        // One long move needs a scene that does not look around by itself meanwhile
        l.hold = if (c.flight != Flight.FORWARD) Layer.STILL else if (look.stay >= Stay.M1) 4f else 2f
        // Backwards means from the far end of the road: it stays positive and just as smooth
        l.road = if (l.flow > 0) travel else a.travel.last() + 50f - travel
        // The skull is a picture of its own size, so it is not looked at from as close
        val near = if (c.scene == Scene.SKULL || c.fuse != Fuse.NONE && c.mate == Scene.SKULL) 1.7f else 3.5f
        // A short view has no time for a long way
        val far = ln(near) * min(1f, l.span / 24f)
        l.zoom = when (c.flight) {
            Flight.FORWARD -> 1f + 0.05f * l.age
            Flight.PUSH -> exp(0.40f * min(1f, l.span / 24f) * even(l.age))
            Flight.BACK -> exp(0.16f * (1f - even(l.age)))
            // The same share of the way every second feels like a constant speed
            Flight.PULL -> exp(far * (1f - even(l.age)))
            Flight.STEPS -> {
                val steps = min(5, ((c.to - c.beat) / 4f - 1f).toInt()).coerceAtLeast(1)
                var done = 0f
                for (i in 1..steps) { val x = beat - c.beat - 4f * i + 0.12f; if (x > 0f) done += 1f - exp(-x * 3.4f) * (1f + x * 3.4f) }
                exp(0.92f * far * (1f - done / steps).coerceAtLeast(0f))
            }
        }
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

    private fun paint(l: Layer, c: Cut, beat: Float, travel: Float) {
        l.scene = c.scene
        fly(l, c, beat, travel)
        c.seed.copyInto(l.seed)
        l.beats = max(0f, beat - (c.beat - c.lead))
        l.lens = c.lens
        l.tone = c.tone
        c.lensSeed.copyInto(l.lensSeed)
        l.fuse = c.fuse
        l.mate = c.mate
        c.mateSeed.copyInto(l.mateSeed)
        if (look.colorMode != ColorMode.BEAT) { tint(c, false, l.colors); return }
        // Every other bar the two colours trade places, on the beat. Black and white have nothing to trade.
        val at = (beat + 0.15f) / 8f
        val step = floor(at).toInt()
        val g = ease((at - step) * 8f / 0.3f)
        val trades = c.palette.id != Palette.mono.id && c.scene != Scene.CITY   // street lamps keep their colour
        tint(c, trades && step % 2 != 0, l.colors)
        if (g < 1f && trades) {
            tint(c, step % 2 == 0, before)
            for (i in 3..8) l.colors[i] = before[i] + (l.colors[i] - before[i]) * g
        }
    }

    private val before = FloatArray(12)

    /** The colours of [c], turned round the colour circle and kept apart from one another. */
    private fun tint(c: Cut, trade: Boolean, out: FloatArray) {
        val p = c.palette
        val swap = c.swap != trade && p.id != Palette.mono.id && !(c.scene == Scene.CITY && look.palette.id == Palette.MIX)
        Tint.linear(p.bg, out, 0)
        Tint.linear(if (swap) p.second else p.main, out, 3)
        Tint.linear(if (swap) p.main else p.second, out, 6)
        Tint.linear(p.light, out, 9)
        if (c.turn != 0f) {
            Tint.rotate(out, 3, c.turn)
            Tint.rotate(out, 6, c.turn)
        }
        if (p.id != Palette.CUSTOM) Tint.separate(out)
    }

    fun fill(t: Float, f: Frame) {
        val beat = a.beatAt(t + 0.004f).toFloat()
        val index = cutAt(beat)
        val c = cuts[index]
        val s = a.sectionAt(beat.toDouble())
        f.time = t
        f.beat = beat
        f.travel = a.curve(a.travel, t)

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
            paint(f.from, cuts[index - 1], beat, f.travel)
            paint(f.to, c, beat, f.travel)
            f.morph = c.morph
            f.morphSeed = c.morphSeed
            swell = 16f * u * u * (1f - u) * (1f - u)
        } else {
            f.mix = 0f
            paint(f.from, c, beat, f.travel)
            swell = 0f
        }
        for (i in 0..11) f.colors[i] = if (f.mix > 0f) f.from.colors[i] * (1f - f.mix) + f.to.colors[i] * f.mix else f.from.colors[i]
        for (i in 0..2) f.light[i] = f.colors[9 + i]
        performAt(t + 0.004f, beat, f)
        // A scene change is an effect of its own, so the moves step back for it
        for (i in 0..1) { f.moveNow[i] *= 1f - 0.5f * swell; f.moveWas[i] *= 1f - 0.5f * swell }
        f.contrast = look.contrast

        f.kick = a.kickAt(t + 0.004f)
        f.hat = a.hatAt(t + 0.004f)
        f.bass = a.curve(a.low, t)
        f.mid = a.curve(a.mid, t)
        f.high = a.curve(a.high, t)
        f.energy = a.curve(a.energy, t)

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
        f.glitch = look.glitch * min(1f, 0.22f * swell + fill + 0.8f * f.drop + 0.35f * f.build * f.build * f.kick + (if (s?.type == SectionType.CALM) 0f else 0.45f * look.chaos * f.hat * f.energy))
        f.smear = look.smear * min(1f, 0.32f * swell + 0.35f * fill + 0.25f * f.drop)
        f.glow = look.glow * (0.75f + 0.35f * f.kick + 0.5f * f.drop + 0.25f * swell)
        f.grain = look.grain

        // Flashes stay at one per beat (about two a second) unless the slider is pushed past 70 %
        val strobe = if (look.flash > 0.7f) 2f else 1f
        val pulse = exp(-(beat * strobe - floor(beat * strobe)) * 5f)
        val rising = if (s?.type == SectionType.BUILD) f.build * f.build * f.build else 0f
        f.flash = look.flash * min(1f, hit * 1.1f + 0.45f * rising * pulse)

        val lift = look.punch * (0.10f * f.kick * (0.4f + 0.6f * f.energy) + 0.10f * f.drop)
        f.zoom = 1f + lift - look.punch * 0.06f * f.build * f.build
        val sh = look.punch * (0.030f * f.drop + 0.012f * f.kick * f.energy)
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

    private companion object {
        /** Seconds a move takes to swell. */
        const val RISE = 0.075f
        const val GOLD = 0.618034f
        /** Five of these twelve go backwards or zoom out. */
        val DECK = List(4) { Flight.FORWARD } + List(3) { Flight.PUSH } + Flight.BACK + List(2) { Flight.PULL } + List(2) { Flight.STEPS }
        /** Transitions between two views of one world. */
        val SOFT = listOf(Morph.MELT, Morph.ZOOM, Morph.BLOOM)
        /** Moves that only lean in, for everyday kicks. */
        val GENTLE = listOf(Move.PUNCH, Move.PUNCH, Move.BULGE)
        /** Frames that make a second picture out of a complete one without muddying it. */
        val MIRRORS = listOf(Lens.MIRROR, Lens.QUAD, Lens.KALEIDOSCOPE)
    }
}
