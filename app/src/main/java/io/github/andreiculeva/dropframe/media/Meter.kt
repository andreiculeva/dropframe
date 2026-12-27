package io.github.andreiculeva.dropframe.media

import java.util.concurrent.atomic.AtomicLong

/** Adds up what a long job spends its time waiting for, so that the app can say what holds it up. */
class Meter {
    private val decoder = AtomicLong()
    private val graphics = AtomicLong()
    private val encoder = AtomicLong()
    private val all = AtomicLong()

    fun decoder(nanos: Long) { decoder.addAndGet(nanos) }
    fun graphics(nanos: Long) { graphics.addAndGet(nanos) }
    fun encoder(nanos: Long) { encoder.addAndGet(nanos) }
    fun all(nanos: Long) { all.addAndGet(nanos) }

    /** Percent of the time spent on the decoder, the graphics chip, the encoder and everything else, or null if it is too early to say. */
    fun shares(): IntArray? {
        val sum = all.get()
        if (sum < 3_000_000_000L) return null
        fun part(x: AtomicLong) = (x.get() * 100 / sum).toInt().coerceIn(0, 100)
        val d = part(decoder); val g = part(graphics); val e = part(encoder)
        return intArrayOf(d, g, e, maxOf(0, 100 - d - g - e))
    }
}
