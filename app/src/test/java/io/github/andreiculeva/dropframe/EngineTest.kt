package io.github.andreiculeva.dropframe

import io.github.andreiculeva.dropframe.engine.Analysis
import io.github.andreiculeva.dropframe.engine.Analyzer
import io.github.andreiculeva.dropframe.engine.Blend
import io.github.andreiculeva.dropframe.engine.Breed
import io.github.andreiculeva.dropframe.engine.Budget
import io.github.andreiculeva.dropframe.engine.ColorMode
import io.github.andreiculeva.dropframe.engine.Frame
import io.github.andreiculeva.dropframe.engine.Layer
import io.github.andreiculeva.dropframe.engine.Lens
import io.github.andreiculeva.dropframe.engine.Look
import io.github.andreiculeva.dropframe.engine.Palette
import io.github.andreiculeva.dropframe.engine.RateKeeper
import io.github.andreiculeva.dropframe.engine.Rates
import io.github.andreiculeva.dropframe.engine.Scene
import io.github.andreiculeva.dropframe.engine.SectionType
import io.github.andreiculeva.dropframe.engine.Stay
import io.github.andreiculeva.dropframe.engine.Timeline
import io.github.andreiculeva.dropframe.engine.Tint
import io.github.andreiculeva.dropframe.engine.demoAnalysis
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EngineTest {
    private val rate = 44100

    /** Kick on every beat, hats between them, no kick from bar 8 to bar 16. */
    private fun track(bpm: Float, lead: Float = 0.21f, bars: Int = 28): FloatArray {
        val beat = 60f / bpm
        val x = FloatArray(((lead + bars * 4 * beat + 0.5f) * rate).toInt())
        val rnd = Random(3)
        fun add(at: Float, len: Float, f: (Float) -> Float) {
            val i0 = (at * rate).toInt()
            for (i in 0 until (len * rate).toInt()) if (i0 + i < x.size) x[i0 + i] += f(i / rate.toFloat())
        }
        for (b in 0 until bars * 4) {
            val at = lead + b * beat
            if (b !in 32 until 64) add(at, 0.3f) { t -> 0.85f * exp(-t * 11) * sin(2 * PI.toFloat() * (48 * t + 2.7f * (1 - exp(-38 * t)))) }
            add(at + beat / 2, 0.06f) { t -> 0.18f * exp(-t * 60) * (rnd.nextFloat() * 2 - 1) }
            add(at, beat) { t -> 0.05f * sin(2 * PI.toFloat() * 440 * t) }
        }
        return x
    }

    private fun analyse(x: FloatArray, sampleRate: Int = rate, block: Int = 4096): Analysis {
        val a = Analyzer(sampleRate)
        var i = 0
        val buf = FloatArray(block)
        while (i < x.size) {
            val n = minOf(block, x.size - i)
            x.copyInto(buf, 0, i, i + n)
            a.push(buf, n)
            i += n
        }
        return a.finish()
    }

    @Test fun findsTempoAndBeats() {
        for (bpm in listOf(100f, 118f, 126f, 132f, 140f, 174f)) {
            val a = analyse(track(bpm))
            assertEquals(bpm, a.bpm, 0.1f, "tempo")
            for (b in 0 until 28 * 4) {
                val want = 0.21f + b * 60f / bpm
                val off = a.beats.minOf { abs(it - want) }
                assertTrue(off < 0.012f, "beat $b at $bpm BPM is off by ${off * 1000} ms")
            }
        }
    }

    @Test fun fileSizesCanBeChosen() {
        val hours3 = 3 * 3600f
        fun gb(level: Float) = Rates.bitrate(level, 1280, 720, 30).let { Rates.bytes(it, Rates.sound(it, rate), hours3) / 1e9 }
        assertTrue(gb(0f) < 1.5, "the smallest three hour video is ${gb(0f)} GB")
        assertTrue(gb(1f) > 17, "the largest three hour video is ${gb(1f)} GB")
        assertTrue(abs(gb(Rates.usual) - 6.0) < 0.3, "the usual three hour video is ${gb(Rates.usual)} GB")
        for (q in listOf(720, 1080, 1440)) for (fps in listOf(30, 60)) {
            val w = q * 16 / 9
            var before = 0
            for (i in 0..100) {
                val b = Rates.bitrate(i / 100f, w, q, fps)
                assertTrue(b > before)
                assertEquals(i / 100f, Rates.level(b, w, q, fps), 0.001f)
                before = b
            }
            assertEquals(4, Rates.quality(before, w, q, fps, true))
            assertEquals(3, Rates.quality(Rates.bitrate(Rates.usual, w, q, fps), w, q, fps, true))
        }
        assertEquals(0f, Rates.grain(1_300_000, 1280, 720, 30, true))
        assertEquals(1f, Rates.grain(6_000_000, 1280, 720, 30, true))
    }

    /** Whatever an encoder makes of the bitrate it is given, the file ends up the size that was promised. */
    @Test fun filesKeepToTheChosenSize() {
        for (target in listOf(1_300_000, 4_200_000, 12_000_000)) for (habit in listOf(0.85, 1.0, 1.35, 1.9)) {
            val keeper = RateKeeper(target)
            val rnd = Random(9)
            var asked = target
            var bytes = 0L
            val fps = 30
            val frames = 10 * 60 * fps
            for (i in 0 until frames) {
                val busy = 1 + 0.5 * sin(i / 900.0) + 0.3 * (rnd.nextDouble() - 0.5)
                val size = (asked * habit * busy / 8 / fps * if (i % 90 == 0) 5.0 else 0.955).toInt()
                bytes += size
                val ask = keeper.wrote(size, i * 1_000_000L / fps)
                if (ask > 0) asked = ask
            }
            val got = bytes * 8.0 / (frames / fps)
            assertTrue(got < target * 1.04 && got > target * 0.90, "asked for $target with habit $habit, got ${got.toInt()}")
        }
    }

    /** The same for a video whose parts are encoded side by side, each by an encoder that starts afresh. */
    @Test fun partsKeepToTheChosenSizeTogether() {
        for (target in listOf(1_300_000, 6_000_000)) for (habit in listOf(0.85, 1.35, 1.9)) for (hands in 1..3) {
            val budget = Budget(target, hands)
            val fps = 30
            val part = 30
            val parts = 40
            var bytes = 0L
            for (first in 0 until parts step hands) {
                val keepers = (first until minOf(parts, first + hands)).map { it to budget.keeper(it * part * 1_000_000L) }
                for ((n, keeper) in keepers) {
                    var asked = keeper.opening
                    for (i in 0 until part * fps) {
                        val at = n * part * fps + i
                        val busy = 1 + 0.5 * sin(at / 900.0)
                        val size = (asked * habit * busy / 8 / fps * if (i % 90 == 0) 5.0 else 0.955).toInt()
                        bytes += size
                        val ask = keeper.wrote(size, at * 1_000_000L / fps)
                        if (ask > 0) asked = ask
                    }
                    budget.settle(keeper, part * 1_000_000L)
                }
            }
            val got = bytes * 8.0 / (parts * part)
            assertTrue(got < target * 1.05 && got > target * 0.90, "asked for $target with habit $habit and $hands at once, got ${got.toInt()}")
        }
    }

    @Test fun findsTheDrop() {
        val a = analyse(track(126f))
        val drop = a.sections.first { it.type == SectionType.DROP }
        assertEquals(0.21f + 64 * 60f / 126f, a.timeOfBeat(drop.fromBeat.toDouble()), 0.03f)
        assertTrue(a.sections.any { it.type == SectionType.BUILD && it.toBeat == drop.fromBeat })
        val start = a.bestStart(15f)
        val at = a.timeOfBeat(drop.fromBeat.toDouble())
        assertTrue(at > start + 2 && at < start + 12, "a 15 second clip should contain the drop")
    }

    /** The kick never stops, the way club tracks are built; only the bass leaves and returns. */
    @Test fun findsTheReturnOfTheBass() {
        val x = track(129f, bars = 48)
        val beat = 60f / 129f
        for (i in x.indices) x[i] *= 0.5f
        for (b in 0 until 48 * 4) {
            val at = 0.21f + b * beat
            val i0 = (at * rate).toInt()
            for (i in 0 until (0.2f * rate).toInt()) if (i0 + i < x.size) {
                val t = i / rate.toFloat()
                if (b in 32 until 64) x[i0 + i] += 0.12f * exp(-t * 14) * sin(2 * PI.toFloat() * 55 * t)
                if (b < 64 || b in 96 until 156 || b >= 160) x[i0 + i] += 0.5f * exp(-t * 6) * sin(2 * PI.toFloat() * 50 * t)
            }
        }
        val a = analyse(x)
        val drops = a.sections.filter { it.type == SectionType.DROP }.map { it.fromBeat }
        assertTrue(drops.any { abs(a.timeOfBeat(it.toDouble()) - (0.21f + 96 * beat)) < 0.03f }, "no drop where the bass returns: $drops")
        assertTrue(drops.size <= 3, "too many drops: $drops")
    }

    @Test fun blockSizeDoesNotMatter() {
        val x = track(126f, bars = 16)
        assertEquals(analyse(x, block = 4096).beats.toList(), analyse(x, block = 777).beats.toList())
    }

    @Test fun survivesOddInput() {
        analyse(FloatArray(rate * 3))                                       // silence
        analyse(FloatArray(rate * 2) { Random(it).nextFloat() - 0.5f })     // noise
        analyse(FloatArray(200))                                            // almost nothing
        analyse(track(126f, bars = 8), sampleRate = 8000)
        analyse(track(126f, bars = 8), sampleRate = 48000)
    }

    @Test fun picturesNeverJump() {
        val a = analyse(track(126f))
        val f = Frame()
        for (stay in Stay.entries) for (blend in Blend.entries) for (seed in 1L..3L) {
            val tl = Timeline(a, Look(stay = stay, blend = blend, seed = seed))
            // Two views of one world share a scene, so shots are told apart by their seed as well
            fun shot(l: Layer) = l.scene to l.seed[0]
            var shown: Pair<Scene, Float>? = null
            var mix = 0f
            var next: Pair<Scene, Float>? = null
            // Where the camera of each view was a frame ago: zoom, road, age, distance
            val eyes = HashMap<Pair<Scene, Float>, FloatArray>()
            var t = 0f
            while (t < a.duration) {
                tl.fill(t, f)
                for (l in if (f.mix > 0f) listOf(f.from, f.to) else listOf(f.from)) {
                    val now = floatArrayOf(l.zoom, l.road, l.age, l.gone)
                    assertTrue(now.all { it.isFinite() } && l.zoom >= 1f && l.zoom < 3.6f && l.road >= 0f && l.gone >= 0f && l.age in 0f..1f, "camera of ${l.scene} is off at $t: ${now.toList()}")
                    val was = eyes.put(shot(l), now)
                    if (was != null) {
                        assertTrue(abs(now[0] / was[0] - 1f) < 0.035f, "zoom of ${l.flight} jumped from ${was[0]} to ${now[0]} at $t")
                        val step = (now[1] - was[1]) * l.flow
                        assertTrue(step in -1e-3f..0.4f, "the road of ${l.flight} jumped by $step at $t")
                        assertTrue(now[2] >= was[2] && now[3] >= was[3], "a view went back in time at $t")
                    } else assertTrue(l.age < 0.02f && l.gone < 0.4f, "${l.scene} starts at ${l.age} of its time")
                }
                val s = shown
                if (s != null) {
                    if (shot(f.from) != s) {
                        // The new shot may only take over once it has fully replaced the old one
                        assertEquals(next, shot(f.from))
                        assertTrue(mix > 0.80f, "scene changed at $t with mix $mix")
                    } else if (f.mix > 0f && mix > 0f && shot(f.to) == next) {
                        assertTrue(f.mix >= mix - 1e-4f, "transition went backwards at $t")
                        assertTrue(f.mix - mix < 0.2f, "transition jumped by ${f.mix - mix} at $t")
                    }
                }
                for (v in listOf(f.kick, f.glitch, f.smear, f.glow, f.flash, f.zoom, f.travel, f.mix)) assertTrue(v.isFinite())
                shown = shot(f.from)
                mix = f.mix
                next = shot(if (f.mix > 0f) f.to else f.from)
                t += 1f / 60f
            }
        }
    }

    @Test fun movesSwellAndFade() {
        val a = analyse(track(126f))
        val f = Frame()
        for (seed in 1L..4L) {
            val tl = Timeline(a, Look(seed = seed, chaos = 1f))
            assertTrue(tl.hits.size > 40, "only ${tl.hits.size} hits")
            // The two slots pass a hit from one to the other, so follow each move by what it does in total
            var before = 0f
            var t = 0f
            while (t < a.duration) {
                tl.fill(t, f)
                val now = f.moveNow[0] + f.moveNow[1]
                assertTrue(now.isFinite() && abs(now - before) < 0.75f, "a move jumped by ${now - before} at $t")
                for (v in listOf(f.flip, f.ink, f.lights)) assertTrue(v in 0f..1f, "$v is out of range at $t")
                before = now
                t += 1f / 60f
            }
        }
        assertTrue(Timeline(a, Look(chaos = 0f)).hits.isEmpty())
    }

    /** Nothing may ever melt into one colour: the two that carry the picture always differ in brightness. */
    @Test fun coloursStayApart() {
        val a = analyse(track(126f))
        val f = Frame()
        fun light(c: FloatArray, at: Int) = 0.25f * c[at] + 0.62f * c[at + 1] + 0.13f * c[at + 2]
        for (p in Palette.loud) assertTrue(Tint.apart(p.main, p.second) > 75f, p.id)
        assertTrue(Palette.loud.size >= 9, "only ${Palette.loud.size} palettes in the mix")
        for (p in listOf(Palette.mix) + Palette.all) for (mode in ColorMode.entries) {
            val tl = Timeline(a, Look(palette = p, colorMode = mode))
            var t = 0.5f
            while (t < a.duration) {
                // Halfway between two beats that change colour, when nothing is gliding
                tl.fill(a.timeOfBeat(floor(a.beatAt(t) / 2) * 2 + 1), f)
                val x = light(f.from.colors, 3); val y = light(f.from.colors, 6)
                assertTrue(minOf(x, y) <= maxOf(x, y) * 0.55f, "${p.id} $mode at $t: $x and $y")
                assertTrue(maxOf(x, y) >= 0.18f, "${p.id} $mode is too dark at $t")
                t += 1.9f
            }
        }
    }

    /** A world stays for about as long as asked, may be interrupted once, and then stays away for long. */
    @Test fun worldsStayAndThenStayAway() {
        val a = analyse(track(126f, bars = 240))
        for (stay in Stay.entries) {
            var time = 0f
            var worlds = 0
            var out = 0
            var views = 0
            for (seed in 1L..6L) {
                val cuts = Timeline(a, Look(seed = seed, stay = stay)).cuts
                val last = HashMap<Scene, Int>()
                var home: Scene? = null
                for ((i, c) in cuts.withIndex()) {
                    val guest = cuts.getOrNull(i + 1)?.scene == home && c.scene != home
                    if (c.scene != home && !guest) { worlds++; home = c.scene }
                    val before = last.put(c.scene, i) ?: continue
                    val between = cuts.subList(before + 1, i).map { it.scene }.toSet().size
                    assertTrue(between <= 1 || between >= 7, "${c.scene} came back after $between others")
                    if (before == i - 1) assertTrue(!c.opens, "${c.scene} opens twice")
                }
                time += a.duration
                views += cuts.size
                out += cuts.count { it.flight.out }
                assertTrue(cuts.all { it.scene.usual }, "an older drawing turned up by itself")
                val looks = cuts.map { listOf(it.scene, it.seed[0]) }
                assertEquals(looks.size, looks.toSet().size, "two views look alike")
                val short = cuts.zipWithNext().minOf { (x, y) -> y.beat - x.beat }
                assertTrue(short >= 4f, "a view of $short beats is too short")
                // Inside a world the view changes no more often than promised
                if (stay >= Stay.M1) assertTrue(cuts.size <= a.beats.size / 32 * 1.4f, "${cuts.size} views in ${a.beats.size} beats")
            }
            val each = time / worlds
            assertTrue(each > stay.seconds * 0.7f && each < stay.seconds * 1.45f, "worlds of $stay stay for $each seconds")
            assertTrue(out > views * 0.33f && out < views * 0.62f, "$out of $views views zoom out or go back")
        }
    }

    @Test fun guestsAndMirrorsObeyVariety() {
        val a = analyse(track(126f, bars = 240))
        for (seed in 1L..8L) {
            val cuts = Timeline(a, Look(seed = seed, stay = Stay.M2, variety = 0f)).cuts
            assertTrue(cuts.all { it.lens == Lens.PLAIN }, "mirrored although variety is off")
            // Without guests every change of scene is a world that stays
            for ((x, y) in cuts.filter { it.opens }.zipWithNext()) assertTrue(a.timeOfBeat(y.beat.toDouble()) - a.timeOfBeat(x.beat.toDouble()) > 60f, "${x.scene} left early")
        }
    }

    @Test fun shortTracksWork() {
        val f = Frame()
        for (bars in listOf(1, 3, 9)) for (stay in Stay.entries) {
            val a = analyse(track(126f, bars = bars))
            val tl = Timeline(a, Look(stay = stay))
            var t = 0f
            while (t < a.duration + 0.5f) { tl.fill(t, f); assertTrue(f.from.zoom >= 1f && f.from.zoom.isFinite() && f.from.road.isFinite()); t += 0.05f }
        }
    }

    @Test fun oldPacesStillLoad() {
        assertEquals(Stay.M2, Stay.of(null, "SLOW")); assertEquals(Stay.M1, Stay.of("", "NORMAL")); assertEquals(Stay.S30, Stay.of("", "FAST"))
        assertEquals(Stay.M4, Stay.of("M4", "FAST")); assertEquals(Stay.M1, Stay.of("", ""))
    }

    /** Everyday kicks only lean in; the wild moves belong to drops and fills until the slider is far up. */
    @Test fun kicksAreCalmUnlessAsked() {
        val a = analyse(track(126f, bars = 120))
        fun strength(chaos: Float) = Timeline(a, Look(seed = 2, chaos = chaos)).hits.sumOf { it.strength.toDouble() }
        assertTrue(strength(1f) > 4 * strength(0.5f), "${strength(1f)} against ${strength(0.5f)}")
    }

    @Test fun placesHaveTheirBlocks() {
        val dir = listOf("src/main/assets/shaders", "app/src/main/assets/shaders").map { java.io.File(it) }.first { it.isDirectory }
        for (s in Scene.entries) {
            assertTrue(java.io.File(dir, "${s.id}.frag").isFile, "${s.id} has no shader")
            assertEquals(s.blocks, java.io.File(dir, "${s.id}.solid").isFile, "${s.id} and its blocks")
            if (s.blocks) assertTrue(java.io.File(dir, "${s.id}.solid").readText().startsWith("#define COUNT "), "${s.id} does not say how many blocks it has")
        }
    }

    @Test fun usesOnlyChosenScenes() {
        val only = setOf(Scene.DOTS, Scene.ORB)
        val tl = Timeline(analyse(track(126f)), Look(scenes = only))
        assertTrue(tl.cuts.all { it.scene in only })
        Timeline(demoAnalysis(), Look(scenes = setOf(Scene.EYE))).fill(12f, Frame())
    }
}
