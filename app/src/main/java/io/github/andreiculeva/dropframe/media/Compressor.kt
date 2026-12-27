package io.github.andreiculeva.dropframe.media

import android.app.ActivityManager
import android.content.ContentUris
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.GLES11Ext
import android.opengl.GLES30 as GL
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.view.Surface
import io.github.andreiculeva.dropframe.engine.Budget
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** A finished video on the phone. */
class VideoFile(
    val uri: Uri, val name: String, val bytes: Long, val seconds: Float,
    val width: Int, val height: Int, val fps: Int, val soundRate: Int,
) {
    /** Bits per second of the picture alone. */
    val bitrate: Int get() = ((bytes * 8.0 / seconds.coerceAtLeast(0.1f)) - soundRate).coerceIn(50_000.0, 400_000_000.0).toInt()

    companion object {
        /** The videos this app has made, newest first. Android shows an app its own files without asking. */
        fun mine(context: Context): List<VideoFile> = runCatching {
            val m = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val out = ArrayList<VideoFile>()
            val columns = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.SIZE, MediaStore.Video.Media.DURATION, MediaStore.Video.Media.WIDTH, MediaStore.Video.Media.HEIGHT)
            context.contentResolver.query(m, columns, "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0", arrayOf("Movies/Dropframe%"), "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
                while (c.moveToNext() && out.size < 40)
                    out.add(VideoFile(ContentUris.withAppendedId(m, c.getLong(0)), c.getString(1) ?: "", c.getLong(2), c.getLong(3) / 1000f, c.getInt(4), c.getInt(5), 30, 0))
            }
            out
        }.onFailure { Log.w("Dropframe", "Could not list videos", it) }.getOrDefault(emptyList())

        /** Reads what the slider needs to know. Null if this is not a video that can be compressed. */
        fun read(context: Context, uri: Uri): VideoFile? {
            val x = MediaExtractor()
            try {
                x.setDataSource(context, uri, null)
                val formats = (0 until x.trackCount).map { x.getTrackFormat(it) }
                val v = formats.firstOrNull { it.mime().startsWith("video/") } ?: return null
                val a = formats.firstOrNull { it.mime().startsWith("audio/") }
                var name = ""
                var bytes = 0L
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) { name = c.getString(0) ?: ""; bytes = c.getLong(1) }
                }
                if (bytes <= 0) bytes = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
                val us = if (v.containsKey(MediaFormat.KEY_DURATION)) v.getLong(MediaFormat.KEY_DURATION) else 0L
                val seconds = us / 1e6f
                if (seconds < 0.5f || bytes <= 0) return null
                val fps = frames(context, uri, seconds) ?: v.number(MediaFormat.KEY_FRAME_RATE) ?: 30
                val sound = a?.number(MediaFormat.KEY_BIT_RATE) ?: if (a != null) 256_000 else 0
                return VideoFile(uri, name, bytes, seconds, v.getInteger(MediaFormat.KEY_WIDTH), v.getInteger(MediaFormat.KEY_HEIGHT), fps.coerceIn(10, 120), sound)
            } catch (e: Exception) {
                Log.w("Dropframe", "Cannot read the video $uri", e)
                return null
            } finally {
                x.release()
            }
        }

        private fun frames(context: Context, uri: Uri, seconds: Float): Int? {
            val r = MediaMetadataRetriever()
            return try {
                r.setDataSource(context, uri)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull()?.let { (it / seconds + 0.5f).toInt() }?.takeIf { it > 0 }
            } catch (_: Exception) { null } finally { runCatching { r.release() } }
        }
    }
}

internal fun MediaFormat.mime() = getString(MediaFormat.KEY_MIME) ?: ""

/** Some files store whole numbers as fractions. */
private fun MediaFormat.number(key: String): Int? =
    if (!containsKey(key)) null else runCatching { getInteger(key) }.getOrElse { runCatching { (getFloat(key) + 0.5f).toInt() }.getOrNull() }

class SoundNotSupported(mime: String) : Exception("Cannot copy $mime sound")

/**
 * Makes a finished video smaller: the picture is decoded and encoded again with less data, the
 * sound is copied as it is. The original file is only read.
 *
 * One stream of frames leaves a phone's video chips idle most of the time, so the video is cut at
 * key frames into parts, several parts are worked on at once, and the results are joined in order.
 */
class Compressor(private val context: Context, private val file: VideoFile, private val codec: Codec, private val bitrate: Int, private val suffix: String) : Job {
    @Volatile override var cancelled = false
    override val seconds get() = file.seconds
    override val meter = Meter()

    override fun run(progress: (Float) -> Unit): ExportResult {
        val base = file.name.substringBeforeLast('.').ifEmpty { "Video" }.take(90)
        return saveVideo(context, this, "$base ($suffix).mp4", file.bytes, 3) { muxer, attempt ->
            // First several parts side by side, then one at a time, and last with Android's own encoder
            convert(muxer, if (attempt == 0) crew() else 1, attempt == 0, attempt == 2, progress)
        }
    }

    private fun open(kind: String): Pair<MediaExtractor, MediaFormat>? {
        val x = MediaExtractor()
        try {
            x.setDataSource(context, file.uri, null)
            for (i in 0 until x.trackCount) {
                val f = x.getTrackFormat(i)
                if (f.mime().startsWith(kind)) { x.selectTrack(i); return x to f }
            }
        } catch (e: Throwable) { x.release(); throw e }
        x.release()
        return null
    }

    /**
     * As fast as the phone goes if it lets us ask for that, or else at its usual speed. Unlike the
     * encoder, the decoder must not be given a low priority: many phones then run it slowly.
     */
    private fun decoder(format: MediaFormat, to: Surface, hands: Int): MediaCodec {
        for (share in listOf(1f, 0.5f, 0f)) {
            val c = MediaCodec.createDecoderByType(format.mime())
            try {
                val most = runCatching { c.codecInfo.getCapabilitiesForType(format.mime()).videoCapabilities!!.getSupportedFrameRatesFor(file.width, file.height).upper }.getOrDefault(240.0)
                // What a chip made for 8K can do in all, shared between the parts
                val rate = minOf(most, 1.4e9 / (file.width * file.height) / hands) * share
                format.setFloat(MediaFormat.KEY_OPERATING_RATE, maxOf(rate.toFloat(), file.fps.toFloat()))
                c.configure(format, to, null, 0)
                c.start()
                Log.i("Dropframe", "Decoding with ${c.name} at up to ${rate.toInt()} frames a second")
                return c
            } catch (e: Exception) {
                c.release()
                if (share == 0f) throw e
                Log.w("Dropframe", "The decoder will not hurry", e)
            }
        }
        error("No decoder")
    }

    /** How many parts to work on at once: as many as the codecs and the memory allow, up to three. */
    private fun crew(): Int {
        if (Build.VERSION.SDK_INT < 31) return 1
        val encoders = Encoders.find(codec, file.width, file.height, file.fps)?.let { runCatching { it.getCapabilitiesForType(codec.mime).maxSupportedInstances }.getOrNull() } ?: 1
        val memory = context.getSystemService(ActivityManager::class.java).memoryClass
        val most = if (file.width * file.height > 1920 * 1088 || memory < 192) 2 else 3
        return minOf(most, encoders).coerceAtLeast(1)
    }

    /** Where the hands get the packets of the picture from. */
    private interface Source {
        val format: MediaFormat
        /** When the packet that comes next is shown. */
        val time: Long
        fun seek(us: Long)
        /** Puts the next packet into [to] and moves on. Returns its size, or -1 at the end. */
        fun read(to: ByteBuffer): Int
        fun close()
    }

    /** Android's own reader, which understands every kind of file. */
    private class Ordinary(private val x: MediaExtractor, override val format: MediaFormat) : Source {
        override val time get() = x.sampleTime
        override fun seek(us: Long) = x.seekTo(us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        override fun read(to: ByteBuffer): Int { val n = x.readSampleData(to, 0); if (n >= 0) x.advance(); return n }
        override fun close() = x.release()
    }

    /** Reads an ordinary MP4 without a detour. Several of these can share one [table]. */
    private class Direct(private val table: Table, override val format: MediaFormat) : Source {
        private var i = 0
        override val time get() = if (i < table.index.count) table.index.times[i] + table.shift else -1L
        override fun seek(us: Long) { i = table.index.keyAt(us - table.shift) }
        override fun read(to: ByteBuffer): Int = if (i < table.index.count) table.index.read(table.channel, i++, to) else -1
        override fun close() = Unit
    }

    /** An open file and where its packets are. [shift] is what the file's edit list adds to every time. */
    private class Table(private val fd: ParcelFileDescriptor, val index: Mp4Index, val shift: Long) {
        val channel: FileChannel = FileInputStream(fd.fileDescriptor).channel
        fun close() { runCatching { fd.close() } }
    }

    /** Opens the file for direct reading, but only if that gives exactly what Android's own reader gives. */
    private fun table(x: MediaExtractor): Table? {
        var fd: ParcelFileDescriptor? = null
        try {
            fd = context.contentResolver.openFileDescriptor(file.uri, "r") ?: return null
            val channel = FileInputStream(fd.fileDescriptor).channel
            val index = Mp4Index.read(channel) ?: return null.also { fd.close() }
            val mine = ByteBuffer.allocateDirect(index.largest)
            val theirs = ByteBuffer.allocateDirect(index.largest + 1024)
            x.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val shift = x.sampleTime - index.times[0]
            for (k in 0..7) {
                val key = index.keys[(index.keys.size - 1) * k / 7]
                x.seekTo(index.times[key] + shift + 2, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                for (i in key until minOf(key + 3, index.count)) {
                    val n = index.read(channel, i, mine)
                    theirs.clear()
                    val m = x.readSampleData(theirs, 0)
                    mine.position(0).limit(n)
                    theirs.position(0).limit(maxOf(0, m))
                    if (m != n || abs(x.sampleTime - index.times[i] - shift) > 2 || mine != theirs) {
                        Log.w("Dropframe", "Packet $i differs: $m against $n bytes, ${x.sampleTime} against ${index.times[i] + shift}")
                        fd.close()
                        return null
                    }
                    x.advance()
                }
            }
            return Table(fd, index, shift)
        } catch (e: Exception) {
            Log.w("Dropframe", "Cannot read the file directly", e)
            runCatching { fd?.close() }
            return null
        }
    }

    /** Key frames at which to cut the video, beginning with its first frame. */
    private fun cuts(x: MediaExtractor, table: Table?): List<Long> {
        // About sixteen megabytes each, so that a few of them fit in memory
        val part = (16e6 * 8 / bitrate).coerceIn(10.0, 45.0).coerceAtMost(maxOf(1.0, file.seconds / 6.0))
        val span = (part * 1e6).toLong()
        val length = (file.seconds * 1e6).toLong()
        if (table != null) {
            val keys = table.index.keys.map { table.index.times[it] + table.shift }
            val out = arrayListOf(maxOf(0L, keys[0]))
            for (k in keys) if (k >= out.last() + span && k < length - span / 2) out.add(k)
            return out
        }
        x.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val out = arrayListOf(maxOf(0L, x.sampleTime))
        var t = out[0] + span
        while (t < length - span / 2) {
            x.seekTo(t, MediaExtractor.SEEK_TO_NEXT_SYNC)
            val at = x.sampleTime
            if (at < 0) break
            if (at > out.last() && x.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) out.add(at)
            t = maxOf(t, at) + span
        }
        return out
    }

    private fun convert(muxer: MediaMuxer, hands: Int, fast: Boolean, plain: Boolean, progress: (Float) -> Unit) {
        val sound = open("audio/")
        var table: Table? = null
        val crew = ArrayList<Hand>()
        try {
            val sink = Sink(muxer, if (sound != null) 2 else 1)
            if (sound != null) {
                if (sound.second.mime() != MediaFormat.MIMETYPE_AUDIO_AAC) throw SoundNotSupported(sound.second.mime())
                sink.format(1, sound.second)
            }
            val (x, format) = open("video/") ?: error("No picture in this file")
            val cuts = try { if (fast) table = table(x); cuts(x, table) } finally { x.release() }
            // Keep a turn as a note in the file instead of turning every frame
            if (format.containsKey(MediaFormat.KEY_ROTATION)) muxer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION))

            val work = Work(cuts, minOf(hands, cuts.size), plain, table, format)
            Log.i("Dropframe", "Compressing ${cuts.size} parts, ${work.hands} at a time, reading ${if (table != null) "directly" else "through Android"}")
            repeat(work.hands) { crew.add(Hand(work, it).apply { start() }) }
            val copy = Copier(sound, sink)
            val length = (file.seconds * 1e6f).coerceAtLeast(1f)
            var known: MediaFormat? = null
            for (i in cuts.indices) {
                var p: Parcel? = null
                while (p == null) {
                    if (cancelled || Thread.interrupted()) throw CancellationException()
                    progress((work.done.get() / length).coerceIn(0f, 0.999f))
                    p = try { work.parts[i].get(150, TimeUnit.MILLISECONDS) } catch (_: TimeoutException) { null } catch (e: ExecutionException) { throw IllegalStateException("Part $i failed", e.cause) }
                }
                val k = known ?: p.format!!.also { known = it; sink.format(0, it) }
                check(p.fits(k)) { "Part $i does not fit the others" }
                p.pour { data, info ->
                    copy.upTo(info.presentationTimeUs + 500_000)
                    sink.write(0, data, info)
                }
                work.parts[i] = CompletableFuture()      // lets go of the memory
                work.room.release()
            }
            copy.finish()
            muxer.stop()
            progress(1f)
        } finally {
            crew.forEach { it.quit = true; it.interrupt() }
            crew.forEach { it.join(8000) }
            table?.close()
            sound?.first?.release()
        }
    }

    /** What the hands share: the list of parts, who is next, and what is ready. */
    private inner class Work(val cuts: List<Long>, val hands: Int, val plain: Boolean, val table: Table?, val format: MediaFormat) {
        fun source(): Source = if (table != null) Direct(table, format) else open("video/")?.let { Ordinary(it.first, it.second) } ?: error("No picture in this file")

        val next = AtomicInteger()
        val parts = Array(cuts.size) { CompletableFuture<Parcel>() }
        val done = AtomicLong()
        val room = Semaphore(hands + 1)
        val budget = Budget(bitrate, hands)
    }

    /** Takes one part after another. A part that fails is tried again: codecs are shared with other apps. */
    private inner class Hand(private val work: Work, n: Int) : Thread("compress-$n") {
        @Volatile var quit = false

        override fun run() {
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
            val boost = Boost(context)
            var source: Source? = null
            try {
                while (!quit) {
                    work.room.acquire()
                    val i = work.next.getAndIncrement()
                    if (i >= work.cuts.size) return
                    var tries = 0
                    while (true) {
                        val counted = AtomicLong()
                        try {
                            val s = source ?: work.source().also { source = it }
                            work.parts[i].complete(part(s, work.cuts[i], work.cuts.getOrElse(i + 1) { Long.MAX_VALUE }, counted, boost))
                            break
                        } catch (e: Throwable) {
                            work.done.addAndGet(-counted.get())
                            source?.close()
                            source = null
                            if (quit || cancelled || e is InterruptedException || e is CancellationException || ++tries == 3) { work.parts[i].completeExceptionally(e); return }
                            Log.w("Dropframe", "Part $i failed, try $tries", e)
                            sleep(500L * tries)
                        }
                    }
                }
            } catch (_: InterruptedException) {
                // Told to stop
            } finally {
                boost.close()
                source?.close()
            }
        }

        /** Decodes and encodes the frames from [from] up to, but not including, [to]. */
        private fun part(source: Source, from: Long, to: Long, counted: AtomicLong, boost: Boost): Parcel {
            val format = MediaFormat(source.format)
            val out = Parcel()
            val keeper = work.budget.keeper(from)
            var encoder: VideoEncoder? = null
            var decoder: MediaCodec? = null
            var screen: Screen? = null
            val clock = meter.Clock()
            try {
                source.seek(from)
                encoder = VideoEncoder(file.width, file.height, file.fps, bitrate, codec, work.plain, out, keeper, work.hands)
                screen = Screen()
                if (format.containsKey(MediaFormat.KEY_ROTATION)) format.setInteger(MediaFormat.KEY_ROTATION, 0)
                format.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 0)
                if (Build.VERSION.SDK_INT >= 31) format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                decoder = decoder(format, screen.surface, work.hands)

                val info = MediaCodec.BufferInfo()
                var fed = false
                var ended = false
                var last = from - 1
                var expected = 0
                var shown = 0
                // Frames the decoder has let go of and that are not drawn yet. Several at once keep every
                // chip busy; where Android might drop one, or if that went wrong before, it is one at a time.
                val room = if (Build.VERSION.SDK_INT >= 31 && work.hands > 1) 4 else 1
                val under = ArrayDeque<Long>()
                var alive = System.nanoTime()
                clock.to(Meter.Part.STARTING)
                while (!ended || under.isNotEmpty()) {
                    if (quit || cancelled) throw CancellationException()
                    // Asking the codecs costs time too, so not more often than needed
                    while (!fed && (under.size < 2 || shown % 2 == 0)) {
                        val i = decoder.dequeueInputBuffer(0)
                        if (i < 0) break
                        val time = source.time
                        val n = source.read(decoder.getInputBuffer(i)!!)
                        if (n < 0) { decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                        else { decoder.queueInputBuffer(i, 0, n, time, 0); if (time in from until to) expected++ }
                    }
                    clock.to(Meter.Part.READING)
                    while (!ended && under.size < room) {
                        val o = decoder.dequeueOutputBuffer(info, if (under.isEmpty()) 10_000 else 0)
                        if (o < 0) break
                        alive = System.nanoTime()
                        val time = info.presentationTimeUs
                        // Frames come out in the order they are shown, so the first one past the end is the end
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || info.size > 0 && time >= to) ended = true
                        val show = info.size > 0 && time > last && time < to
                        if (show) { last = time; shown++; under.addLast(time) }
                        decoder.releaseOutputBuffer(o, show)
                    }
                    clock.to(Meter.Part.DECODER)
                    if (under.isEmpty()) {
                        encoder.drain(false)
                        check(ended || System.nanoTime() - alive < 60_000_000_000L) { "The video decoder stopped responding" }
                        continue
                    }
                    val time = under.removeFirst()
                    val before = encoder.surface.let { it.waitedToDraw to it.waitedToEncode }
                    screen.await()
                    clock.to(Meter.Part.DECODER)
                    screen.draw(file.width, file.height)
                    encoder.surface.submit(time * 1000)
                    clock.split(encoder.surface.waitedToDraw - before.first, encoder.surface.waitedToEncode - before.second, Meter.Part.DRAWING)
                    if (shown % 2 == 0) encoder.drain(false)
                    clock.to(Meter.Part.COLLECTING)
                    boost.frame()
                    val gone = time - from
                    work.done.addAndGet(gone - counted.getAndSet(gone))
                }
                check(last >= from) { "The video could not be decoded" }
                check(shown >= expected - maxOf(2, expected / 100)) { "Only $shown of $expected frames were decoded" }
                encoder.drain(true)
                clock.to(Meter.Part.ENCODER)
                checkNotNull(out.format) { "The encoder produced no video" }
                work.budget.settle(keeper, last - from + 1_000_000L / file.fps)
                return out
            } finally {
                runCatching { decoder?.stop() }
                decoder?.release()
                runCatching { screen?.release() }
                encoder?.release()
                clock.to(Meter.Part.STARTING)
            }
        }
    }

    /** Copies the sound packet by packet, in step with the picture. */
    private class Copier(sound: Pair<MediaExtractor, MediaFormat>?, private val sink: Sink) {
        private val x = sound?.first
        private val length = sound?.second?.let { if (it.containsKey(MediaFormat.KEY_DURATION)) it.getLong(MediaFormat.KEY_DURATION) else 0L } ?: 0L
        private val info = MediaCodec.BufferInfo()
        private val buffer: ByteBuffer = ByteBuffer.allocateDirect(maxOf(64 * 1024, sound?.second?.number(MediaFormat.KEY_MAX_INPUT_SIZE) ?: 0))
        private var last = 0L

        fun upTo(us: Long) {
            val x = x ?: return
            // Times can be negative: many programs begin with a packet that is not meant to be heard
            while (x.sampleTrackIndex >= 0) {
                val t = x.sampleTime
                if (t > us) return
                if (t >= 0) {
                    buffer.clear()
                    val n = x.readSampleData(buffer, 0)
                    if (n < 0) return
                    info.set(0, n, t, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    sink.write(1, buffer, info)
                    last = t
                }
                x.advance()
            }
        }

        /** Copies the rest, and makes sure that none of the sound is missing. */
        fun finish() {
            upTo(Long.MAX_VALUE)
            check(x == null || last >= length - 1_000_000L) { "The sound breaks off at $last of $length" }
        }
    }

    /** Where the decoder shows its frames. Each is waited for and drawn once, so none is lost or doubled. */
    private class Screen : SurfaceTexture.OnFrameAvailableListener {
        private val thread = HandlerThread("frames").apply { start() }
        private val ready = Semaphore(0)
        private val tex = IntArray(1)
        private val picture: SurfaceTexture
        val surface: Surface
        private val program: Int
        private val turnAt: Int
        private val turn = FloatArray(16)
        private val corners = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

        init {
            GL.glGenTextures(1, tex, 0)
            GL.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0])
            GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR)
            GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL.GL_TEXTURE_MAG_FILTER, GL.GL_LINEAR)
            GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL.GL_TEXTURE_WRAP_S, GL.GL_CLAMP_TO_EDGE)
            GL.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL.GL_TEXTURE_WRAP_T, GL.GL_CLAMP_TO_EDGE)
            picture = SurfaceTexture(tex[0])
            picture.setOnFrameAvailableListener(this, Handler(thread.looper))
            surface = Surface(picture)
            program = GL.glCreateProgram()
            for ((type, code) in listOf(GL.GL_VERTEX_SHADER to VERTEX, GL.GL_FRAGMENT_SHADER to FRAGMENT)) {
                val s = GL.glCreateShader(type)
                GL.glShaderSource(s, code)
                GL.glCompileShader(s)
                GL.glAttachShader(program, s)
                GL.glDeleteShader(s)
            }
            GL.glBindAttribLocation(program, 0, "aPos")
            GL.glLinkProgram(program)
            val ok = IntArray(1)
            GL.glGetProgramiv(program, GL.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "The copy shader did not link: ${GL.glGetProgramInfoLog(program)}" }
            // Nothing else draws in this context, so all this stays as it is for every frame
            GL.glUseProgram(program)
            GL.glUniform1i(GL.glGetUniformLocation(program, "uPicture"), 0)
            turnAt = GL.glGetUniformLocation(program, "uTurn")
            GL.glActiveTexture(GL.GL_TEXTURE0)
            GL.glEnableVertexAttribArray(0)
            GL.glVertexAttribPointer(0, 2, GL.GL_FLOAT, false, 0, corners)
        }

        override fun onFrameAvailable(s: SurfaceTexture) = ready.release()

        fun await() = check(ready.tryAcquire(20, TimeUnit.SECONDS)) { "A decoded frame never arrived" }

        fun draw(w: Int, h: Int) {
            picture.updateTexImage()
            picture.getTransformMatrix(turn)
            GL.glViewport(0, 0, w, h)
            GL.glUniformMatrix4fv(turnAt, 1, false, turn, 0)
            GL.glDrawArrays(GL.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun release() {
            surface.release()
            picture.release()
            GL.glDeleteTextures(1, tex, 0)
            GL.glDeleteProgram(program)
            thread.quitSafely()
        }

        private companion object {
            const val VERTEX = "attribute vec2 aPos;\nuniform mat4 uTurn;\nvarying vec2 vUv;\nvoid main() { vUv = (uTurn * vec4(aPos * 0.5 + 0.5, 0.0, 1.0)).xy; gl_Position = vec4(aPos, 0.0, 1.0); }"
            const val FRAGMENT = "#extension GL_OES_EGL_image_external : require\nprecision highp float;\nvarying vec2 vUv;\nuniform samplerExternalOES uPicture;\nvoid main() { gl_FragColor = vec4(texture2D(uPicture, vUv).rgb, 1.0); }"
        }
    }
}
