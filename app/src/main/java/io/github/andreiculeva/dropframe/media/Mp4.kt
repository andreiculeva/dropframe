package io.github.andreiculeva.dropframe.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import android.view.Surface
import io.github.andreiculeva.dropframe.engine.RateKeeper
import io.github.andreiculeva.dropframe.gl.EncoderSurface
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException

/** Something that takes a while and ends in a video. */
interface Job {
    var cancelled: Boolean
    /** Length of the video. */
    val seconds: Float
    fun run(progress: (Float) -> Unit): ExportResult
}

/** [before] is the size of the video this one was made from, or 0. */
class ExportResult(val uri: Uri, val name: String, val bytes: Long, val before: Long = 0)

/** H.265 makes smaller files; H.264 plays on everything. */
enum class Codec(val mime: String) { H265(MediaFormat.MIMETYPE_VIDEO_HEVC), H264(MediaFormat.MIMETYPE_VIDEO_AVC) }

object Encoders {
    private val all by lazy { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder } }

    private fun MediaCodecInfo.fits(mime: String, w: Int, h: Int, fps: Int) = supportedTypes.any { it.equals(mime, true) } &&
        runCatching { getCapabilitiesForType(mime).videoCapabilities?.areSizeAndRateSupported(w, h, fps.toDouble()) == true }.getOrDefault(false)

    /** H.265 without a chip for it would take many hours, so only the phone's own encoder counts. */
    fun find(codec: Codec, w: Int, h: Int, fps: Int): MediaCodecInfo? =
        all.firstOrNull { it.isHardwareAccelerated && it.fits(codec.mime, w, h, fps) } ?: if (codec == Codec.H264) all.firstOrNull { it.fits(codec.mime, w, h, fps) } else null

    /** The encoder that comes with Android: slower than the phone maker's, but the same everywhere. */
    fun plain(): MediaCodecInfo? = all.firstOrNull { c -> c.isSoftwareOnly && c.supportedTypes.any { it.equals(Codec.H264.mime, true) } }
}

/** Puts encoded picture and sound into one file, holding back what arrives before every track is known. */
internal class Sink(private val muxer: MediaMuxer, private val tracks: Int = 2) {
    private class Packet(val track: Int, val data: ByteBuffer, val info: MediaCodec.BufferInfo)

    private val ids = intArrayOf(-1, -1)
    private val waiting = ArrayList<Packet>()
    var started = false
        private set

    fun format(track: Int, f: MediaFormat) {
        ids[track] = muxer.addTrack(f)
        if (ids.count { it >= 0 } == tracks) {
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

/** A video encoder with a surface to draw on. [plain] picks Android's own encoder, for when the phone's fails. */
internal class VideoEncoder(private val w: Int, private val h: Int, private val fps: Int, private val bitrate: Int, codec: Codec, plain: Boolean, private val sink: Sink) {
    private val encoder: MediaCodec
    val surface: EncoderSurface
    private val info = MediaCodec.BufferInfo()
    private val keeper = RateKeeper(bitrate)

    init {
        val mime = if (plain) Codec.H264.mime else codec.mime
        val with = if (plain) Encoders.plain() else Encoders.find(codec, w, h, fps)
        var ready: Pair<MediaCodec, Surface>? = null
        var problem: Exception? = null
        // First with everything that helps, then with the bare minimum
        for (extras in listOf(true, false)) {
            val c = if (with != null) MediaCodec.createByCodecName(with.name) else MediaCodec.createEncoderByType(mime)
            try {
                c.configure(format(mime, if (extras) c.codecInfo.getCapabilitiesForType(mime) else null), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                val s = c.createInputSurface()
                c.start()
                ready = c to s
                break
            } catch (e: Exception) {
                Log.w("Dropframe", "${c.name} refused ${w} x $h at $bitrate, extras: $extras", e)
                problem = e
                c.release()
            }
        }
        val r = ready ?: throw IllegalStateException("No encoder accepts this video", problem)
        encoder = r.first
        surface = try { EncoderSurface(r.second) } catch (e: Exception) { encoder.release(); throw e }
        Log.i("Dropframe", "Encoding with ${encoder.name} at ${bitrate / 1000} kbps")
    }

    private fun format(mime: String, can: MediaCodecInfo.CodecCapabilities?) = MediaFormat.createVideoFormat(mime, w, h).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 3)
        setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
        setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
        setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        if (can == null) return@apply
        // As fast as it goes, rather than at the speed of playback
        setInteger(MediaFormat.KEY_PRIORITY, 1)
        setInteger(MediaFormat.KEY_OPERATING_RATE, 1000)
        if (can.encoderCapabilities?.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR) == true)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
        // Left alone, many H.264 encoders use the oldest and least efficient profile
        val high = MediaCodecInfo.CodecProfileLevel.AVCProfileHigh
        if (mime == Codec.H264.mime && can.profileLevels.any { it.profile == high }) setInteger(MediaFormat.KEY_PROFILE, high)
    }

    /** Moves finished packets to the file; with [toEnd], waits for the last one. */
    fun drain(toEnd: Boolean) {
        if (toEnd) encoder.signalEndOfInputStream()
        var idle = 0
        while (true) {
            val o = encoder.dequeueOutputBuffer(info, if (toEnd) 20_000 else 0)
            when {
                o >= 0 -> {
                    idle = 0
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0) {
                        sink.write(0, encoder.getOutputBuffer(o)!!, info)
                        val ask = keeper.wrote(info.size, info.presentationTimeUs)
                        if (ask > 0) runCatching { encoder.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, ask) }) }
                    }
                    encoder.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> sink.format(0, encoder.outputFormat)
                else -> {
                    if (!toEnd) return
                    if (++idle > 1500) error("The video encoder stopped responding")
                }
            }
        }
    }

    fun release() {
        runCatching { surface.release() }
        runCatching { encoder.stop() }
        encoder.release()
    }
}

/** Creates a video in Movies/Dropframe, lets [write] fill it, and shows it in the gallery once it is whole. */
internal fun saveVideo(context: Context, job: Job, name: String, before: Long, write: (MediaMuxer, Boolean) -> Unit): ExportResult {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Dropframe")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("The gallery did not accept a new video")
    fun attempt(plain: Boolean) = resolver.openFileDescriptor(uri, "rwt")!!.use { fd: ParcelFileDescriptor ->
        val muxer = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try { write(muxer, plain) } finally { runCatching { muxer.release() } }
    }
    try {
        try {
            attempt(false)
        } catch (e: IllegalStateException) {
            // CancellationException is one of these too
            if (job.cancelled || e is CancellationException) throw e
            Log.w("Dropframe", "It stopped, starting over with Android's own encoder", e)
            attempt(true)
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        val bytes = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
        return ExportResult(uri, name, bytes, before)
    } catch (e: Throwable) {
        runCatching { resolver.delete(uri, null, null) }
        throw e
    }
}
