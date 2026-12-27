package io.github.andreiculeva.dropframe.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import io.github.andreiculeva.dropframe.engine.Analysis
import io.github.andreiculeva.dropframe.engine.Frame
import io.github.andreiculeva.dropframe.engine.Look
import io.github.andreiculeva.dropframe.engine.Timeline
import io.github.andreiculeva.dropframe.gl.Overlay
import io.github.andreiculeva.dropframe.gl.VisualEngine
import java.util.concurrent.CancellationException

class ExportSpec(
    val pcm: Pcm,
    val analysis: Analysis,
    val look: Look,
    val overlay: Overlay,
    val start: Float,
    val length: Float,
    val width: Int,
    val height: Int,
    val fps: Int,
    val title: String,
    val codec: Codec,
    val bitrate: Int,
    val soundRate: Int,
)

/** Renders every frame, encodes picture and sound, and saves an MP4 to Movies/Dropframe. */
class VideoExporter(private val context: Context, private val spec: ExportSpec) : Job {
    @Volatile override var cancelled = false
    override val seconds get() = spec.length
    override val meter = Meter()

    override fun run(progress: (Float) -> Unit): ExportResult =
        saveVideo(context, this, fileName(spec.title), 0, 2) { muxer, attempt -> encode(muxer, attempt > 0, progress) }

    private fun encode(muxer: MediaMuxer, plain: Boolean, progress: (Float) -> Unit) {
        val sink = Sink(muxer)
        val total = (spec.length * spec.fps).toInt().coerceAtLeast(1)
        var video: VideoEncoder? = null
        var audio: AudioFeed? = null
        var engine: VisualEngine? = null
        val boost = Boost(context)
        try {
            video = VideoEncoder(spec.width, spec.height, spec.fps, spec.bitrate, spec.codec, plain, sink)
            audio = AudioFeed(spec, sink)
            engine = VisualEngine(context.assets).apply { create(); setOverlay(spec.overlay) }

            val timeline = Timeline(spec.analysis, spec.look)
            val end = spec.analysis.beatAt(spec.start + spec.length)
            engine.warm(timeline.cuts.filter { it.beat <= end + 4 }.flatMap { listOf(it.scene, it.mate) }.toSet())
            val frame = Frame()
            val clock = meter.Clock()
            var drew = 0L
            var encoded = 0L
            for (i in 0 until total) {
                if (cancelled || Thread.interrupted()) throw CancellationException()
                val t = i.toDouble() / spec.fps
                timeline.fill((spec.start + t).toFloat(), frame)
                engine.draw(frame, spec.width, spec.height)
                video.surface.submit((t * 1_000_000_000L).toLong())
                clock.split(video.surface.waitedToDraw - drew, video.surface.waitedToEncode - encoded, Meter.Part.DRAWING)
                drew = video.surface.waitedToDraw
                encoded = video.surface.waitedToEncode
                video.drain(false)
                clock.to(Meter.Part.COLLECTING)
                audio.upTo(t)
                clock.to(Meter.Part.SOUND)
                boost.frame()
                if (i % 5 == 0) progress(i / total.toFloat())
                if (i % 30 == 0) Log.i("Dropframe", "Exported $i of $total frames at ${spec.width} x ${spec.height}")
            }
            video.drain(true)
            audio.finish()
            check(sink.started) { "The encoder produced no video" }
            muxer.stop()
            progress(1f)
        } finally {
            boost.close()
            runCatching { engine?.release() }
            audio?.release()
            video?.release()
        }
    }

    /** Reads the selected part of the track and encodes it as AAC, a little ahead of the picture. */
    private class AudioFeed(spec: ExportSpec, private val sink: Sink) {
        private val pcm = spec.pcm
        private val reader = pcm.open()
        private val from = (spec.start.toDouble() * pcm.rate).toLong()
        private val count = (spec.length.toDouble() * pcm.rate).toLong()
        private val codec: MediaCodec
        private val info = MediaCodec.BufferInfo()
        private var sent = 0L
        private var ended = false
        private var drained = false
        private var buf = ByteArray(0)
        private val fade = pcm.rate / 100

        init {
            val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, pcm.rate, 2)
            f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            f.setInteger(MediaFormat.KEY_BIT_RATE, spec.soundRate)
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        }

        /** Works ahead of the picture when the sound encoder has room, and waits for it only after falling behind. */
        fun upTo(seconds: Double) {
            while (!ended && sent < (seconds + 0.5) * pcm.rate) if (!step(if (sent < (seconds - 1.0) * pcm.rate) 5_000 else 0)) break
            take(0)
        }

        fun finish() {
            var guard = 0
            while (!ended) { step(20_000); check(++guard < 4_000_000) { "The audio encoder stopped responding" } }
            guard = 0
            while (!drained) { take(20_000); check(++guard < 1500) { "The audio encoder stopped responding" } }
        }

        private fun step(wait: Long): Boolean {
            val i = codec.dequeueInputBuffer(wait)
            if (i < 0) { take(0); return false }
            val b = codec.getInputBuffer(i)!!
            b.clear()
            val n = minOf((b.capacity() / 4).toLong(), 1024L, count - sent).toInt()
            val us = sent * 1_000_000L / pcm.rate
            if (n <= 0) {
                codec.queueInputBuffer(i, 0, 0, us, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                ended = true
                return true
            }
            if (buf.size < n * 4) buf = ByteArray(n * 4)
            reader.read(from + sent + LEAD, buf, n)
            soften(n)
            b.put(buf, 0, n * 4)
            codec.queueInputBuffer(i, 0, n * 4, us, 0)
            sent += n
            take(0)
            return true
        }

        /** Ten milliseconds of fade at both ends, so a clip cut mid-sound does not click. */
        private fun soften(n: Int) {
            for (k in 0 until n) {
                val at = sent + k
                val g = minOf(at, count - 1 - at)
                if (g >= fade) continue
                val v = g / fade.toFloat()
                for (c in 0..1) {
                    val p = (k * 2 + c) * 2
                    val s = ((buf[p].toInt() and 255) or (buf[p + 1].toInt() shl 8)) * v
                    val q = s.toInt()
                    buf[p] = q.toByte(); buf[p + 1] = (q shr 8).toByte()
                }
            }
        }

        /** Moves finished packets to the file. */
        private fun take(wait: Long) {
            while (!drained) {
                val o = codec.dequeueOutputBuffer(info, wait)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { sink.format(1, codec.outputFormat); continue }
                if (o < 0) return
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0) sink.write(1, codec.getOutputBuffer(o)!!, info)
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) drained = true
            }
        }

        fun release() {
            runCatching { codec.stop() }
            codec.release()
            reader.close()
        }
    }

    companion object {
        /**
         * Samples by which Android's AAC encoder delays the sound. The file does not say so and players
         * do not correct for it, so the sound is fed in that much early. Measured on an exported video.
         */
        private const val LEAD = 2048

        fun supported(w: Int, h: Int, fps: Int): Boolean = Encoders.find(Codec.H264, w, h, fps) != null

        private fun fileName(title: String): String {
            val clean = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
            return "${clean.ifEmpty { "Track" }} - Dropframe.mp4"
        }
    }
}
