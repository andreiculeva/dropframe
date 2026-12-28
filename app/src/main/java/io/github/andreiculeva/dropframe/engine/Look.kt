package io.github.andreiculeva.dropframe.engine

import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Where a scene comes from, which also says how it is treated. */
enum class Breed {
    /** A place built from solid objects, with a camera in it. */
    PLACE,
    /** Light and hard shapes on black. */
    GRAPHIC,
    /** An earlier drawing that holds its own next to those two. */
    KEPT,
    /** The other earlier drawings. Off unless someone asks for them. */
    OLDER,
}

/**
 * The visual worlds. The numbers say when each one fits the music, and the timeline uses them as
 * odds: [calm] and [hard] for breakdowns and drops, then how much it likes a passage that is heavy
 * in the bass ([low]), in voices and synths ([mid]) or in hats and percussion ([high]). [mono] is
 * how often it comes in black and white when the colours are left to the app.
 */
enum class Scene(
    val id: String, val calm: Float, val hard: Float, val low: Float, val mid: Float, val high: Float,
    val breed: Breed = Breed.OLDER, val mono: Float = 0f,
) {
    CITY("city", 1.1f, 1.25f, 0.3f, 0.2f, 0.1f, Breed.PLACE),
    STAGE("stage", 0.4f, 1.15f, 0.4f, 0.1f, 0.3f, Breed.PLACE),
    ROOM("room", 0.5f, 1f, 0.4f, 0.2f, 0.3f, Breed.GRAPHIC),
    LEDCUBE("ledcube", 0.5f, 1f, 0.5f, 0f, 0.5f, Breed.PLACE),
    HALL("hall", 0.7f, 1f, 0.5f, 0.2f, 0.2f, Breed.PLACE),
    PRISM("prism", 0.3f, 1f, 0.5f, 0f, 0.5f, Breed.GRAPHIC),
    COLUMNS("columns", 0.4f, 1f, 0.9f, 0f, 0.2f, Breed.PLACE),
    SHARDS("shards", 0.8f, 0.9f, 0.4f, 0.3f, 0.2f, Breed.PLACE),
    EYE("eye", 1f, 0.6f, 0.2f, 0.6f, 0f, Breed.GRAPHIC, 0.85f),
    BORE("bore", 0.2f, 1f, 0.7f, 0f, 0.3f, Breed.PLACE, 0.1f),
    SKULL("skull", 0.5f, 1f, 0.7f, 0.2f, -0.2f, Breed.KEPT, 0.1f),
    TRENCH("trench", 0.5f, 1f, 0.5f, 0.1f, 0.3f, Breed.PLACE, 0.25f),
    LAMPS("lamps", 0.2f, 1f, 0.6f, 0f, 0.4f, Breed.GRAPHIC, 0.1f),
    WIRE("wire", 0.7f, 0.8f, 0.1f, 0.3f, 0.6f, Breed.PLACE, 0.15f),
    DEBRIS("debris", 0.5f, 1f, 0.7f, 0.1f, 0.2f, Breed.PLACE),
    FRAMES("frames", 0.5f, 1f, 0.3f, 0f, 0.6f, Breed.GRAPHIC, 0.15f),
    GYRO("gyro", 0.8f, 0.8f, 0.5f, 0.3f, 0f, Breed.PLACE, 0.15f),
    STROBE("strobe", 0.05f, 0.8f, 0.5f, 0f, 0.6f, Breed.GRAPHIC, 0.85f),
    BEAMS("beams", 0.4f, 1f, 0.3f, 0.2f, 0.6f, Breed.GRAPHIC),
    NESTED("nested", 0.7f, 0.8f, 0.4f, 0.3f, 0.1f, Breed.GRAPHIC),
    DEVICES("devices", 0.35f, 0.8f, 0.5f, 0f, 0.3f, Breed.PLACE),
    RADAR("radar", 0.3f, 0.8f, 0.2f, 0f, 0.6f, Breed.GRAPHIC, 0.7f),
    WEBS("webs", 0.9f, 0.6f, 0f, 0.5f, 0.4f, Breed.GRAPHIC),
    CHEVRONS("chevrons", 0.3f, 0.9f, 0.4f, 0f, 0.5f, Breed.GRAPHIC),
    MATRIX("matrix", 0.5f, 0.7f, 0f, 0f, 0.8f, Breed.GRAPHIC),
    LINES("lines", 0.3f, 0.8f, 0.2f, 0f, 0.8f, Breed.GRAPHIC, 0.85f),
    TUNNEL("tunnel", 0.19f, 0.68f, 0.5f, 0f, 0.5f, Breed.KEPT),
    DOTS("dots", 0.68f, 0.38f, 0f, 0.2f, 0.8f, Breed.KEPT),
    ORB("orb", 0.3f, 0.68f, 0.7f, 0.1f, 0.4f, Breed.KEPT),
    CORRIDOR("corridor", 0.15f, 0.68f, 0.5f, 0f, 0.4f, Breed.KEPT),
    TRAILS("trails", 0.45f, 0.6f, 0.2f, 0.2f, 0.5f, Breed.KEPT),
    RIBBONS("ribbons", 0.75f, 0.3f, 0.2f, 0.8f, -0.2f, Breed.KEPT),
    WARP("warp", 0.08f, 0.75f, 0.4f, -0.2f, 0.7f, Breed.KEPT),
    ARC("arc", 0.11f, 0.75f, 0.3f, 0f, 1f, Breed.KEPT),
    LIQUID("liquid", 0.75f, 0.34f, 0.4f, 0.4f, -0.3f, Breed.KEPT),
    FRACTAL("fractal", 0.3f, 1f, 0.5f, 0.2f, 0.2f),
    PIPES("pipes", 0.2f, 0.8f, 0.7f, 0f, 0.1f),
    BLOCKS("blocks", 0.12f, 1f, 0.8f, 0f, 0.2f),
    SPEAKERS("speakers", 0.15f, 1f, 1f, 0f, 0f),
    DOODLES("doodles", 0.3f, 0.35f, 0f, 0.4f, 0.3f),
    LASERS("lasers", 0.15f, 1f, 0.4f, 0.1f, 0.6f),
    AURORA("aurora", 1f, 0.15f, -0.1f, 0.7f, 0f),
    VINYL("vinyl", 0.6f, 0.7f, 0.6f, 0.2f, 0.2f),
    CRAWLER("crawler", 0.2f, 0.8f, 0.6f, -0.2f, 0.4f),
    JELLY("jelly", 1f, 0.2f, 0.2f, 0.4f, -0.4f),
    SWARM("swarm", 0.8f, 0.5f, -0.2f, 0.3f, 0.7f),
    SMOKE("smoke", 1f, 0.2f, 0f, 0.6f, -0.5f),
    CORAL("coral", 0.8f, 0.4f, 0.3f, 0.2f, 0f),
    SHATTER("shatter", 0.4f, 0.8f, 0.1f, 0.2f, 0.7f),
    CIRCUIT("circuit", 0.4f, 0.8f, 0f, 0f, 0.9f),
    HELIX("helix", 0.8f, 0.6f, 0.2f, 0.5f, 0.1f),
    PLANET("planet", 0.7f, 0.15f, 0.3f, 0.5f, -0.4f),
    STAIRS("stairs", 0.7f, 0.6f, 0.3f, 0.2f, 0f),
    GEARS("gears", 0.3f, 0.8f, 0.6f, -0.2f, 0.4f),
    DIGITS("digits", 0.15f, 0.9f, -0.2f, 0f, 1f),
    SCOPE("scope", 0.4f, 0.8f, 0.3f, 0.5f, 0.5f),
    BLOBS("blobs", 0.8f, 0.6f, 0.8f, 0f, -0.4f),
    JULIA("julia", 0.8f, 0.4f, 0f, 0.5f, 0.1f),
    FLOWER("flower", 0.6f, 0.15f, -0.1f, 0.8f, 0f),
    HIGHWAY("highway", 0.4f, 0.9f, 0.7f, 0.2f, 0f),
    RAIN("rain", 0.6f, 0.1f, -0.4f, 0.5f, 0.4f),
    BOUNCE("bounce", 0.3f, 0.9f, 1f, 0f, 0f),
    FACADE("facade", 0.5f, 0.25f, 0.2f, 0.4f, 0.1f),
    ECLIPSE("eclipse", 1f, 0.4f, 0.5f, 0.4f, -0.3f),
    SCALES("scales", 0.7f, 0.5f, 0.3f, 0.1f, 0.3f),
    INKBLOT("inkblot", 0.8f, 0.5f, 0.3f, 0.4f, -0.2f),
    TERRAIN("terrain", 0.9f, 0.5f, 0.4f, 0.3f, -0.1f),
    CONSOLE("console", 0.4f, 0.8f, 0.3f, 0.3f, 0.5f),
    CODE("code", 0.1f, 0.8f, 0f, -0.2f, 0.9f),
    SHROOMS("shrooms", 0.35f, 0.25f, 0.5f, 0.3f, -0.1f),
    MOTH("moth", 0.6f, 0.2f, 0f, 0.6f, 0.2f),
    CUBES("cubes", 0.3f, 0.9f, 0.6f, 0f, 0.4f),
    CASSETTE("cassette", 0.35f, 0.35f, 0.3f, 0.4f, 0.1f),
    KEYS("keys", 0.3f, 0.3f, -0.2f, 1f, 0.2f),
    PENDULUM("pendulum", 0.55f, 0.25f, 0.2f, 0.2f, 0.3f),
    CLOCK("clock", 0.6f, 0.6f, 0.2f, 0f, 0.7f),
    KNOT("knot", 0.7f, 0.7f, 0.5f, 0.3f, 0f),
    OCEAN("ocean", 1f, 0.2f, 0.3f, 0.4f, -0.3f),
    BALLOONS("balloons", 0.35f, 0.12f, 0.2f, 0.6f, -0.1f),
    CONFETTI("confetti", 0.1f, 0.45f, 0.1f, 0.2f, 0.8f),
    DOMINOES("dominoes", 0.2f, 0.35f, 0.4f, 0.1f, 0.4f),
    SHAPES("shapes", 0.3f, 0.7f, 0.4f, 0f, 0.5f),
    MACHINE("machine", 0.9f, 0.6f, 0.5f, 0f, 0.3f),
    IRIS("iris", 1f, 0.4f, 0.2f, 0.6f, -0.1f),
    BARS("bars", 0.04f, 0.7f, 0.3f, -0.2f, 0.7f);

    val usual get() = breed != Breed.OLDER
    /** Built from blocks by a .solid file. The city is the one place with a model of its own. */
    val blocks get() = breed == Breed.PLACE && this != CITY

    companion object {
        fun byId(id: String) = entries.firstOrNull { it.id == id }
        /** The scenes that are on until someone changes that. */
        val usual = entries.filter { it.usual }.toSet()
    }
}

/** Ways to frame a scene. The numbers match lens() in common.glsl; [odds] is how often each is drawn. */
enum class Lens(val odds: Float, val busy: Boolean) {
    PLAIN(0f, false), MIRROR(1.1f, false), QUAD(0.8f, false), KALEIDOSCOPE(1f, true), WALL(1f, true), PANELS(1.2f, false),
    FISHEYE(0.9f, false), TUNNEL(0.7f, true), CLOSE_UP(1.3f, false), PIXELS(0.5f, true), NESTED(1f, true), PORTHOLE(0.8f, false), BANDS(0.9f, true)
}

/** Ways to print a scene. The numbers match tone() in common.glsl. */
enum class Tone(val odds: Float, val fine: Boolean) {
    PLAIN(0f, false), INKS(1.2f, false), OUTLINE(1.1f, false), HALFTONE(0.55f, true), ENGRAVING(0.5f, true), HEAT(1f, false), NEGATIVE(1.1f, false), DITHER(0.35f, true)
}

/** Ways to make one picture out of two scenes. The numbers match fuse.frag, which treats 0 as none. */
enum class Fuse { NONE, THROUGH, GLASS, CUTOUT, EXPOSURE, STRIPS, TILES, RINGS;
    /** The two scenes trade places on the beat. */
    val busy get() = this >= STRIPS
}

/** Four sRGB colours, 0xRRGGBB: background, main, second and highlight. */
data class Palette(val id: String, val bg: Int, val main: Int, val second: Int, val light: Int) {
    companion object {
        const val CUSTOM = "custom"
        /** Not a palette of its own: every phrase of the track gets a different one. */
        const val MIX = "mix"
        /** Pairs that fight each other. "Mix" draws on these most. */
        private val clashing = listOf(
            Palette("clash", 0x020203, 0xFF0048, 0x00F0FF, 0xFFFFFF),
            Palette("poison", 0x030104, 0x39FF14, 0xFF00C8, 0xFFFFFF),
            Palette("overheat", 0x030202, 0xFF5200, 0x0A3CFF, 0xFFFFFF),
            Palette("laser", 0x010103, 0x00FF5E, 0x7A00FF, 0xFFFFFF),
            Palette("siren", 0x020204, 0xFF0A0A, 0x0A2BFF, 0xFFFFFF),
            Palette("battery", 0x030302, 0xFFE800, 0x5B00FF, 0xFFFFFF),
            Palette("candy", 0x040104, 0xFF1FD0, 0xC4FF00, 0xFFFFFF),
            Palette("riot", 0x040202, 0xFF2424, 0x00FFB0, 0xFFFFFF),
            Palette("venom", 0x020302, 0xC8FF00, 0x7000FF, 0xFFFFFF),
            Palette("frost", 0x010204, 0x12B5FF, 0xFF4A00, 0xFFFFFF),
            Palette("neon", 0x020108, 0xFF1FA8, 0x4A2BFF, 0xFFFFFF),
            Palette("pulse", 0x010204, 0x19E3D0, 0xFF2A5F, 0xFFFFFF),
            Palette("night", 0x010206, 0x1E8BFF, 0xFF2F7E, 0xFFFFFF),
            Palette("traffic", 0x020301, 0x3BFF2B, 0xFF2A14, 0xFFFFFF),
        )
        /** Black and white. */
        val mono = Palette("mono", 0x010101, 0xFFFFFF, 0x8A8F96, 0xFFFFFF)
        val all = clashing + listOf(
            Palette("redline", 0x050304, 0xFF1D0F, 0x4DA3C7, 0xF4F7F8),
            Palette("voltage", 0x030304, 0xFFE600, 0xFF2BE0, 0xFFFFFF),
            mono,
            Palette("signal", 0x040101, 0xFF1A14, 0xE8ECF0, 0xFFFFFF),
            Palette("reactor", 0x010304, 0x00F0C0, 0x1450FF, 0xFFFFFF),
            Palette("deepsea", 0x02060C, 0x1E6BFF, 0x19E3C2, 0xD9F6FF),
            Palette("acid", 0x040603, 0xB6FF1A, 0x12A150, 0xF6FFD8),
            Palette("sodium", 0x080402, 0xFF7A00, 0xC21E00, 0xFFE9BF),
            Palette("ultraviolet", 0x06030D, 0x7A2BFF, 0xFF2F7E, 0xE6D8FF),
            Palette("infrared", 0x08020A, 0xFF1466, 0xFF9A1F, 0xFFE1EC),
            Palette("glacier", 0x04080B, 0x9FD8EE, 0x2C6E91, 0xFFFFFF),
            Palette("toxic", 0x030807, 0x00F0A0, 0xE8FF3D, 0xE9FFF6),
            Palette("copper", 0x070504, 0xD9793F, 0x2F8F8A, 0xFFE4CF),
        )
        val mix = all[0].copy(id = MIX)
        /** Everything except the quiet ones. */
        val loud = all.filter { Tint.apart(it.main, it.second) > 75f }
        /** The palettes a mixed video goes through. Red with white belongs there too, although white has no hue. */
        val stage = clashing + all.first { it.id == "signal" }
        /** Colours a real city can have at night. */
        val evening = clashing.filter { it.id in setOf("overheat", "siren", "frost", "neon", "night") }
        fun byId(id: String) = if (id == MIX) mix else all.firstOrNull { it.id == id }
    }
}

enum class ColorMode { FIXED, SWAP, DROPS, BEAT }
/**
 * How long a scene stays before another one takes over. Inside that time it shows a new view of
 * itself every [view] beats.
 */
enum class Stay(val seconds: Float, val view: Float) {
    S15(15f, 16f), S30(30f, 16f), M1(60f, 32f), M2(120f, 32f), M4(240f, 32f);
    companion object {
        /** From a saved name. Older versions had a slow, a normal and a fast pace instead. */
        fun of(name: String?, pace: String? = null): Stay = entries.firstOrNull { it.name == name } ?: when (pace) { "SLOW" -> M2; "FAST" -> S30; else -> M1 }
    }
}
/** How long scenes take to turn into each other, in beats before and after the beat they meet on. */
enum class Blend(val beats: Float) { SHORT(1f), MEDIUM(2.25f), LONG(4.5f) }
enum class TextPlace { BACK, CORNER }

/** Every choice that changes the picture. Sliders are 0..1. */
data class Look(
    val scenes: Set<Scene> = Scene.usual,
    val palette: Palette = Palette.mix,
    val colorMode: ColorMode = ColorMode.BEAT,
    val stay: Stay = Stay.M1,
    val blend: Blend = Blend.MEDIUM,
    /** How often scenes get mirrored or interrupted by another one, and how much is done to the older drawings. */
    val variety: Float = 0.7f,
    /** How hard and how often the beat tears at the whole picture. */
    val chaos: Float = 0.5f,
    /** Beams, lasers and lamps in front of the scenes. */
    val lights: Float = 0.5f,
    val contrast: Float = 0.35f,
    val glitch: Float = 0.35f,
    val smear: Float = 0.45f,
    val glow: Float = 0.5f,
    val punch: Float = 0.5f,
    val flash: Float = 0.5f,
    val grain: Float = 0.2f,
    val timecode: Boolean = false,
    val text: String = "",
    val textPlace: TextPlace = TextPlace.BACK,
    val seed: Long = 1L,
)

/** Colour helpers. Palettes are stored as sRGB and handed to the shaders as linear light. */
object Tint {
    fun linear(rgb: Int, out: FloatArray, at: Int = 0) {
        out[at] = toLinear(rgb shr 16 and 255)
        out[at + 1] = toLinear(rgb shr 8 and 255)
        out[at + 2] = toLinear(rgb and 255)
    }

    private fun light(c: FloatArray, at: Int) = 0.25f * c[at] + 0.62f * c[at + 1] + 0.13f * c[at + 2]

    /** Makes sure the main and second colour differ in brightness, by darkening the darker one. */
    fun separate(c: FloatArray) {
        val a = light(c, 3); val b = light(c, 6)
        val dark = if (a < b) 3 else 6
        val most = maxOf(a, b) * 0.42f
        val least = minOf(a, b)
        if (least > most) for (i in 0..2) c[dark + i] *= most / least
        // Pure blue is nearly black to the eye, so when even the brighter one is that dark it gets some light
        val bright = 9 - dark
        val have = light(c, bright)
        if (have < 0.20f) { val k = (0.20f - have) / (1f - have); for (i in 0..2) c[bright + i] += (1f - c[bright + i]) * k }
    }

    /** Difference in hue between two sRGB colours, 0 to 180 degrees. Greys count as 0. */
    fun apart(x: Int, y: Int): Float {
        fun hue(rgb: Int): Float? {
            val c = FloatArray(3); linear(rgb, c)
            val l = cbrt(0.41222147f * c[0] + 0.53633254f * c[1] + 0.0514460f * c[2])
            val m = cbrt(0.21190350f * c[0] + 0.68069955f * c[1] + 0.1073970f * c[2])
            val s = cbrt(0.08830246f * c[0] + 0.28171884f * c[1] + 0.6299787f * c[2])
            val a = 1.9779985f * l - 2.4285922f * m + 0.4505937f * s
            val b = 0.0259040f * l + 0.7827718f * m - 0.8086758f * s
            return if (a * a + b * b < 0.0016f) null else Math.toDegrees(kotlin.math.atan2(b, a).toDouble()).toFloat()
        }
        val d = kotlin.math.abs((hue(x) ?: return 0f) - (hue(y) ?: return 0f)) % 360f
        return if (d > 180f) 360f - d else d
    }

    private fun toLinear(v: Int): Float {
        val c = v / 255f
        return if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }

    /** Turns a linear colour's hue by [degrees] in OKLab, which keeps its apparent brightness. */
    fun rotate(c: FloatArray, at: Int, degrees: Float) {
        val r = c[at]; val g = c[at + 1]; val b = c[at + 2]
        val l = cbrt(0.41222147f * r + 0.53633254f * g + 0.0514460f * b)
        val m = cbrt(0.21190350f * r + 0.68069955f * g + 0.1073970f * b)
        val s = cbrt(0.08830246f * r + 0.28171884f * g + 0.6299787f * b)
        val li = 0.21045426f * l + 0.7936178f * m - 0.004072f * s
        val a0 = 1.9779985f * l - 2.4285922f * m + 0.4505937f * s
        val b0 = 0.0259040f * l + 0.7827718f * m - 0.8086758f * s
        val rad = degrees * Math.PI.toFloat() / 180f
        val a1 = a0 * cos(rad) - b0 * sin(rad)
        val b1 = a0 * sin(rad) + b0 * cos(rad)
        val l2 = (li + 0.39633778f * a1 + 0.21580376f * b1).let { it * it * it }
        val m2 = (li - 0.10556135f * a1 - 0.06385417f * b1).let { it * it * it }
        val s2 = (li - 0.08948418f * a1 - 1.2914855f * b1).let { it * it * it }
        c[at] = (4.0767417f * l2 - 3.3077116f * m2 + 0.2309699f * s2).coerceIn(0f, 1f)
        c[at + 1] = (-1.2684380f * l2 + 2.6097574f * m2 - 0.3413194f * s2).coerceIn(0f, 1f)
        c[at + 2] = (-0.0041961f * l2 - 0.7034186f * m2 + 1.7076147f * s2).coerceIn(0f, 1f)
    }
}
