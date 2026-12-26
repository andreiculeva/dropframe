package io.github.andreiculeva.dropframe.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.pow

/** Colours, type and the few building blocks the screens are made of. */
object Kit {
    const val BG = 0xFF0A0A0B.toInt()
    const val PANEL = 0xFF131315.toInt()
    const val RAISED = 0xFF1E1E21.toInt()
    const val LINE = 0xFF2E2E33.toInt()
    const val TEXT = 0xFFF4F4F2.toInt()
    const val DIM = 0xFFA3A3A8.toInt()

    lateinit var regular: Typeface
        private set
    lateinit var medium: Typeface
        private set
    lateinit var bold: Typeface
        private set
    lateinit var wide: Typeface
        private set

    /** Taken from the palette in use, so the controls match the picture. */
    var accent = 0xFFFF1D0F.toInt()
        private set
    var onAccent = Color.WHITE
        private set

    fun init(c: Context) {
        if (::regular.isInitialized) return
        fun face(w: Int, wdth: Int) = Typeface.Builder(c.assets, "fonts/archivo.ttf")
            .setFontVariationSettings("'wght' $w, 'wdth' $wdth").setWeight(w).build() ?: Typeface.DEFAULT
        regular = face(400, 100)
        medium = face(560, 100)
        bold = face(700, 100)
        wide = face(850, 125)
    }

    /** Dark palette colours are lifted until they stand out from the panel. */
    fun setAccent(rgb: Int) {
        var c = rgb or 0xFF000000.toInt()
        var guard = 0
        while (contrast(c, PANEL) < 4.5f && guard++ < 20) c = mix(c, Color.WHITE, 0.1f)
        accent = c
        onAccent = if (contrast(c, 0xFF0A0A0B.toInt()) >= contrast(c, Color.WHITE)) 0xFF0A0A0B.toInt() else Color.WHITE
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t + 0.5f).toInt() shl s
        return ch(24) or ch(16) or ch(8) or ch(0)
    }

    private fun lum(c: Int): Float {
        fun l(v: Int): Float { val x = v / 255f; return if (x <= 0.03928f) x / 12.92f else ((x + 0.055f) / 1.055f).pow(2.4f) }
        return 0.2126f * l(Color.red(c)) + 0.7152f * l(Color.green(c)) + 0.0722f * l(Color.blue(c))
    }

    fun contrast(a: Int, b: Int): Float {
        val x = lum(a); val y = lum(b)
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }
}

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())
fun View.dp(v: Int): Int = context.dp(v)
fun View.dpf(v: Float): Float = v * resources.displayMetrics.density
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.label(text: CharSequence, size: Float, face: Typeface = Kit.regular, color: Int = Kit.TEXT) = TextView(this).apply {
    this.text = text
    textSize = size
    typeface = face
    setTextColor(color)
    includeFontPadding = false
    setLineSpacing(0f, 1.18f)
}

fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius
    if (stroke > 0) setStroke(stroke, strokeColor)
}

fun rippled(content: Drawable?, radius: Float, tint: Int = 0x33FFFFFF): Drawable =
    RippleDrawable(ColorStateList.valueOf(tint), content, rounded(Color.WHITE, radius))

fun Context.icon(res: Int, color: Int = Kit.TEXT) = ImageView(this).apply {
    setImageResource(res)
    imageTintList = ColorStateList.valueOf(color)
    scaleType = ImageView.ScaleType.CENTER
}

/** A square touch target with an icon. */
fun Context.iconButton(res: Int, description: Int, color: Int = Kit.TEXT, onClick: () -> Unit) = icon(res, color).apply {
    contentDescription = context.getString(description)
    background = rippled(null, dpf(24f))
    minimumWidth = dp(48)
    minimumHeight = dp(48)
    setOnClickListener { onClick() }
}

/** The one filled button on a screen. */
fun Context.primary(text: Int, onClick: () -> Unit) = label(getString(text), 15f, Kit.bold, Kit.onAccent).apply {
    gravity = Gravity.CENTER
    background = rippled(rounded(Kit.accent, dpf(6f)), dpf(6f), 0x33000000)
    setPadding(dp(20), 0, dp(20), 0)
    minHeight = dp(48)
    setOnClickListener { onClick() }
}

fun Context.secondary(text: Int, onClick: () -> Unit) = label(getString(text), 15f, Kit.bold, Kit.TEXT).apply {
    gravity = Gravity.CENTER
    background = rippled(rounded(Kit.RAISED, dpf(6f)), dpf(6f))
    setPadding(dp(20), 0, dp(20), 0)
    minHeight = dp(48)
    setOnClickListener { onClick() }
}

fun Context.row(vararg views: View, block: LinearLayout.() -> Unit = {}) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    views.forEach { addView(it) }
    block()
}

fun Context.column(vararg views: View, block: LinearLayout.() -> Unit = {}) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    views.forEach { addView(it) }
    block()
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun lp(w: Int, h: Int, weight: Float = 0f, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) =
    LinearLayout.LayoutParams(w, h, weight).apply { setMargins(l, t, r, b) }

fun clock(seconds: Float): String {
    val s = seconds.toInt().coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
