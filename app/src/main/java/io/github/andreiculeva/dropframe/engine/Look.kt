package io.github.andreiculeva.dropframe.engine

import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The visual worlds. [calm] and [hard] say how well each one suits breakdowns and drops;
 * the timeline uses them as odds when it picks what to show.
 */
enum class Scene(val id: String, val calm: Float, val hard: Float) {
    SHAPES("shapes", 0.45f, 1.0f),
    BLOCKS("blocks", 0.12f, 1.0f),
    TUNNEL("tunnel", 0.30f, 1.0f),
    DOTS("dots", 1.00f, 0.55f),
    MACHINE("machine", 0.90f, 0.60f),
    IRIS("iris", 1.00f, 0.35f),
    BARS("bars", 0.04f, 0.70f),
    LIQUID("liquid", 1.00f, 0.45f),
    ORB("orb", 0.50f, 0.90f),
    CORRIDOR("corridor", 0.20f, 1.0f);

    companion object {
        fun byId(id: String) = entries.firstOrNull { it.id == id }
    }
}

/** Four sRGB colours, 0xRRGGBB: background, main, second and highlight. */
data class Palette(val id: String, val bg: Int, val main: Int, val second: Int, val light: Int) {
    companion object {
        const val CUSTOM = "custom"
        val all = listOf(
            Palette("redline", 0x050304, 0xFF1D0F, 0x4DA3C7, 0xF4F7F8),
            Palette("voltage", 0x030304, 0xFFE600, 0xFF2BE0, 0xFFFFFF),
            Palette("mono", 0x040404, 0xF2F2F0, 0x7C7F82, 0xFFFFFF),
            Palette("deepsea", 0x02060C, 0x1E6BFF, 0x19E3C2, 0xD9F6FF),
            Palette("acid", 0x040603, 0xB6FF1A, 0x12A150, 0xF6FFD8),
            Palette("sodium", 0x080402, 0xFF7A00, 0xC21E00, 0xFFE9BF),
            Palette("ultraviolet", 0x06030D, 0x7A2BFF, 0xFF2F7E, 0xE6D8FF),
            Palette("infrared", 0x08020A, 0xFF1466, 0xFF9A1F, 0xFFE1EC),
            Palette("glacier", 0x04080B, 0x9FD8EE, 0x2C6E91, 0xFFFFFF),
            Palette("toxic", 0x030807, 0x00F0A0, 0xE8FF3D, 0xE9FFF6),
            Palette("copper", 0x070504, 0xD9793F, 0x2F8F8A, 0xFFE4CF),
        )
        val default = all[0]
        fun byId(id: String) = all.firstOrNull { it.id == id }
    }
}

enum class ColorMode { FIXED, SWAP, DROPS }
enum class CutRate(val factor: Float) { SLOW(2f), NORMAL(1f), FAST(0.5f) }
/** How long scenes take to turn into each other, in beats before and after the beat they meet on. */
enum class Blend(val beats: Float) { SHORT(0.75f), MEDIUM(1.75f), LONG(3.5f) }
enum class TextPlace { BACK, CORNER }

/** Every choice that changes the picture. Sliders are 0..1. */
data class Look(
    val scenes: Set<Scene> = Scene.entries.toSet(),
    val palette: Palette = Palette.default,
    val colorMode: ColorMode = ColorMode.SWAP,
    val cutRate: CutRate = CutRate.NORMAL,
    val blend: Blend = Blend.MEDIUM,
    val glitch: Float = 0.5f,
    val smear: Float = 0.45f,
    val glow: Float = 0.5f,
    val punch: Float = 0.5f,
    val flash: Float = 0.35f,
    val grain: Float = 0.35f,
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
