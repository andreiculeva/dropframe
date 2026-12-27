package io.github.andreiculeva.dropframe.media

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import io.github.andreiculeva.dropframe.R
import java.util.concurrent.CancellationException

/**
 * The current export, if any. The work runs on its own thread and belongs to the app, not to the
 * screen: [WorkService] keeps the app alive while it runs. Main thread only.
 */
object Exports {
    sealed class State {
        object Idle : State()
        /**
         * [speed] is how many seconds of video are done per second right now, [average] since the start,
         * [dark] while the screen was off; 0 while that is not clear yet. [rescues] counts how often
         * something got stuck and was started again; [troubled] is set if that did not help.
         */
        class Running(
            val progress: Float, val secondsLeft: Int, val speed: Float, val average: Float, val dark: Float,
            val paused: Boolean, val troubled: Boolean, val rescues: Int,
        ) : State()
        class Done(val result: ExportResult, val took: Int) : State()
        class Failed(val message: Int) : State()
    }

    private val main = Handler(Looper.getMainLooper())
    private var job: Job? = null
    private var worker: Thread? = null
    @Volatile private var pulse = 0L

    /** Whether this is a finished video being made smaller, rather than a new one. */
    val compressing get() = job is Compressor

    /** What the time goes to, in percent. */
    val shares get() = job?.meter?.shares() ?: emptyList()

    var state: State = State.Idle
        private set
    var onChange: (() -> Unit)? = null

    fun start(context: Context, e: Job) {
        if (state is State.Running) return
        val app = context.applicationContext
        val before = worker
        job = e
        Past.started(app, e.title, e.source)
        noted = 0
        set(State.Running(0f, -1, 0f, 0f, 0f, false, false, 0))
        WorkService.start(app)
        pulse = SystemClock.uptimeMillis()
        worker = Thread({
            // Without this, Android may move the work to the slowest cores once the app is hidden
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
            // A cancelled job may still be putting its tools away
            runCatching { before?.join(8000) }
            val gauge = Gauge(app, e)
            val end: State = try {
                val made = e.run { p ->
                    pulse = SystemClock.uptimeMillis()
                    gauge.read(p)?.let { s -> main.post { if (job === e) { note(app, p); set(s) } } }
                }
                Log.i("Dropframe", "Finished ${made.name}, ${made.bytes / 1000} kB, in ${gauge.worked().toInt()} s")
                State.Done(made, gauge.worked().toInt())
            } catch (_: CancellationException) {
                State.Idle
            } catch (x: Throwable) {
                if (!e.cancelled) Log.e("Dropframe", "Export failed", x)
                if (e.cancelled) State.Idle else State.Failed(when {
                    isFull(x) -> R.string.error_disk_full
                    x is SoundNotSupported -> R.string.error_sound
                    e is Compressor -> R.string.error_compress
                    else -> R.string.error_export
                })
            }
            main.post { if (job === e) leave(app, end) }
        }, "export").also { it.start() }
        watch(app, e, SystemClock.uptimeMillis())
    }

    private var noted = 0

    /** Should the app go down, this is how far it had got. */
    private fun note(app: Context, p: Float) {
        val percent = (p * 100).toInt()
        if (percent != noted) { noted = percent; Past.progress(app, percent) }
    }

    private fun leave(app: Context, end: State) {
        Past.ended(app)
        set(end)
        WorkService.finished(app, end)
        job = null
    }

    /** The last resort: if even the thread that watches the others goes silent, the app does not stay locked. */
    private fun watch(app: Context, e: Job, last: Long) {
        main.postDelayed({
            if (job === e) {
                val now = SystemClock.uptimeMillis()
                // This one was late too, so the phone had stopped the whole app for a while
                if (now - last > 20_000) pulse = now
                if (now - pulse > 150_000) {
                    Log.e("Dropframe", "The job itself has stopped answering")
                    e.cancelled = true
                    worker?.interrupt()
                    leave(app, State.Failed(R.string.error_stuck))
                } else watch(app, e, now)
            }
        }, 5000)
    }

    /** Works out how fast a job goes, leaving out the time it was paused. */
    private class Gauge(app: Context, private val e: Job) {
        private val power = app.getSystemService(PowerManager::class.java)
        private val began = SystemClock.elapsedRealtime()
        private val marks = ArrayDeque<Pair<Float, Float>>()     // time and progress over the last twenty seconds
        private var shown = 0L
        private var rest = 0f
        private var pausedAt = -1f
        private var darkTime = 0f
        private var darkDone = 0f
        private var before = 0f to 0f
        private var wasDark = false

        private fun spent() = (SystemClock.elapsedRealtime() - began) / 1000f
        fun worked() = spent() - rest

        fun read(p: Float): State? {
            // A few times a second is enough, however fast the frames go by
            val now = SystemClock.elapsedRealtime()
            if (now - shown < 200 && p < 1f) return null
            shown = now
            if (e.paused) {
                if (pausedAt < 0) pausedAt = spent()
                return State.Running(p, -1, 0f, 0f, 0f, true, e.troubled, e.rescues)
            }
            if (pausedAt >= 0) { rest += spent() - pausedAt; pausedAt = -1f; marks.clear(); before = worked() to p; wasDark = false }
            val at = worked()
            val clear = at > 4f && p * e.seconds > 2f
            // After a pause, unfinished parts are made again, so the progress can step back
            if (marks.isNotEmpty() && p < marks.last().second) marks.clear()
            marks.addLast(at to p)
            // Phones hold back what runs while the screen is off, some of them a lot
            val dark = !power.isInteractive
            if (dark && wasDark && p >= before.second) { darkTime += at - before.first; darkDone += p - before.second }
            before = at to p
            wasDark = dark
            while (marks.size > 2 && marks[1].first < at - 20f) marks.removeFirst()
            val (since, from) = marks.first()
            val speed = if (at - since > 1f) (p - from) * e.seconds / (at - since) else 0f
            val left = if (clear && speed > 0f) ((1 - p) * e.seconds / speed).toInt() else -1
            return State.Running(
                p, left, if (clear) speed else 0f, if (clear) p * e.seconds / at else 0f, if (darkTime > 5f) darkDone * e.seconds / darkTime else 0f,
                false, false, e.rescues,
            )
        }
    }

    /** Takes effect at once, whatever state the work is in. It puts its tools away by itself. */
    fun cancel(context: Context) {
        val e = job ?: return
        e.cancelled = true
        worker?.interrupt()
        leave(context.applicationContext, State.Idle)
    }

    /** Pausing frees the phone's video chips; going on starts them afresh. */
    fun pause(on: Boolean) {
        val e = job ?: return
        val s = state as? State.Running ?: return
        e.troubled = false
        e.paused = on
        set(State.Running(s.progress, -1, 0f, 0f, 0f, on, false, s.rescues))
    }

    fun clear() { if (state !is State.Running) set(State.Idle) }

    private fun set(s: State) { state = s; onChange?.invoke() }

    private fun isFull(e: Throwable): Boolean {
        var c: Throwable? = e
        while (c != null) {
            if (c is ErrnoException && c.errno == OsConstants.ENOSPC) return true
            if (c.message?.contains("ENOSPC") == true) return true
            c = c.cause
        }
        return false
    }
}
