package io.github.andreiculeva.dropframe.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import io.github.andreiculeva.dropframe.engine.Analysis
import io.github.andreiculeva.dropframe.engine.Frame
import io.github.andreiculeva.dropframe.engine.Look
import io.github.andreiculeva.dropframe.engine.Timeline
import io.github.andreiculeva.dropframe.gl.EncoderSurface
import io.github.andreiculeva.dropframe.gl.Overlay
import io.github.andreiculeva.dropframe.gl.VisualEngine
import java.nio.ByteBuffer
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
)

class ExportResult(val uri: Uri, val name: String, val bytes: Long)

/** Renders every frame, encodes picture and sound, and saves an MP4 to Movies/Dropframe. */
class VideoExporter(private val context: Context, private val spec: ExportSpec) {
    @Volatile var cancelled = false

    fun run(progress: (Float) -> Unit): ExportResult {
        val resolver = context.contentResolver
        val name = fileName(spec.title)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Dropframe")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("The gallery did not accept a new video")
        try {
            try {
                write(uri, false, progress)
            } catch (e: IllegalStateException) {
                // CancellationException is one of these too
                if (cancelled || e is CancellationException) throw e
                Log.w("Dropframe", "The export stopped, starting over with Android's own encoder", e)
                write(uri, true, progress)
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            val bytes = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
            return ExportResult(uri, name, bytes)
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun write(uri: Uri, plain: Boolean, progress: (Float) -> Unit) {
        context.contentResolver.openFileDescriptor(uri, "rwt")!!.use { fd ->
            val muxer = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            encode(muxer, plain, progress)
        }
    }

    /** The encoder that comes with Android: slower than the phone maker's, but the same everywhere. */
    private fun plainEncoder(): String? = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { c ->
        c.isEncoder && c.isSoftwareOnly && c.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) }
    }?.name

    private class Packet(val track: Int, val data: ByteBuffer, val info: MediaCodec.BufferInfo)

    private class Sink(private val muxer: MediaMuxer) {
        private val ids = intArrayOf(-1, -1)
        private val waiting = ArrayList<Packet>()
        var started = false
            private set

        fun format(track: Int, f: MediaFormat) {
            ids[track] = muxer.addTrack(f)
            if (ids[0] >= 0 && ids[1] >= 0) {
                muxer.start()
                started = true
                for (p in waiting.sortedBy { it.info.presentationTimeUs }) muxer.writeSampleData(ids[p.track], p.data, p.info)
                waiting.clear()
            }
        }

        fun write(track: Int, data: ByteBuffer, info: MediaCodec.BufferInfo) {
            if (started) { muxer.writeSampleData(ids[track], data, info); return }
            val copy = ByteBuffer.allocate(info.size)
            data.position(info.offset)
            data.limit(info.offset + info.size)
            copy.put(data).flip()
            val i = MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) }
            waiting.add(Packet(track, copy, i))
        }
    }

    private fun encode(muxer: MediaMuxer, plain: Boolean, progress: (Float) -> Unit) {
        val sink = Sink(muxer)
        val total = (spec.length * spec.fps).toInt().coerceAtLeast(1)
        val videoFormat = videoFormat(spec.width, spec.height, spec.fps)
        val codecName = (if (plain) plainEncoder() else null) ?: MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(videoFormat)
        val video = if (codecName != null) MediaCodec.createByCodecName(codecName)
        else MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var audio: AudioFeed? = null
        var surface: EncoderSurface? = null
        var engine: VisualEngine? = null
        Log.i("Dropframe", "Encoding with ${video.name}")
        try {
            video.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = EncoderSurface(video.createInputSurface())
            video.start()
            audio = AudioFeed(spec, sink)
            engine = VisualEngine(context.assets).apply { create(); setOverlay(spec.overlay) }

            val timeline = Timeline(spec.analysis, spec.look)
            val end = spec.analysis.beatAt(spec.start + spec.length)
            engine.warm(timeline.cuts.filter { it.beat <= end + 4 }.flatMap { listOf(it.scene, it.mate) }.toSet())
            val frame = Frame()
            val info = MediaCodec.BufferInfo()
            for (i in 0 until total) {
                if (cancelled || Thread.interrupted()) throw CancellationException()
                val t = i.toDouble() / spec.fps
                timeline.fill((spec.start + t).toFloat(), frame)
                engine.draw(frame, spec.width, spec.height)
                surface.submit((t * 1_000_000_000L).toLong())
                drain(video, info, sink, false)
                audio.upTo(t + 0.5)
                if (i % 5 == 0) progress(i / total.toFloat())
                if (i % 30 == 0) Log.i("Dropframe", "Exported $i of $total frames at ${spec.width} x ${spec.height}")
            }
            video.signalEndOfInputStream()
            drain(video, info, sink, true)
            audio.finish()
            check(sink.started) { "The encoder produced no video" }
            muxer.stop()
            progress(1f)
        } finally {
            runCatching { engine?.release() }
            runCatching { surface?.release() }
            audio?.release()
            runCatching { video.stop() }
            video.release()
            runCatching { muxer.release() }
        }
    }

    private fun drain(codec: MediaCodec, info: MediaCodec.BufferInfo, sink: Sink, toEnd: Boolean) {
        var idle = 0
        while (true) {
            val o = codec.dequeueOutputBuffer(info, if (toEnd) 20_000 else 0)
            when {
                o >= 0 -> {
                    idle = 0
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0) sink.write(0, codec.getOutputBuffer(o)!!, info)
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> sink.format(0, codec.outputFormat)
                else -> {
                    if (!toEnd) return
                    if (++idle > 1500) error("The video encoder stopped responding")
                }
            }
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
            f.setInteger(MediaFormat.KEY_BIT_RATE, if (pcm.rate < 32000) 128_000 else 256_000)
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        }

        fun upTo(seconds: Double) {
            while (!ended && sent < seconds * pcm.rate) if (!step(2_000)) break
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

        fun videoFormat(w: Int, h: Int, fps: Int): MediaFormat =
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate(w, h, fps))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }

        /** Fast cuts, grain and hard edges need far more data than ordinary footage. */
        fun bitrate(w: Int, h: Int, fps: Int): Int {
            val pixels = w.toDouble() * h / (1920.0 * 1080.0)
            val rate = 18_000_000 * Math.pow(pixels, 0.8) * if (fps > 30) 1.55 else 1.0
            return rate.toInt()
        }

        fun supported(w: Int, h: Int, fps: Int): Boolean = runCatching {
            val f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h)
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } &&
                    info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
                        ?.areSizeAndRateSupported(w, h, fps.toDouble()) == true
            } && f.getInteger(MediaFormat.KEY_WIDTH) == w
        }.getOrDefault(false)

        private fun fileName(title: String): String {
            val clean = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
            return "${clean.ifEmpty { "Track" }} - Dropframe.mp4"
        }
    }
}
