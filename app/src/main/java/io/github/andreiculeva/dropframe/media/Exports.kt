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
        /** [speed] is how many seconds of video are done per second right now, [average] since the start, [dark] while the screen was off; 0 while that is not clear yet. */
        class Running(val progress: Float, val secondsLeft: Int, val speed: Float, val average: Float, val dark: Float) : State()
        class Done(val result: ExportResult, val took: Int) : State()
        class Failed(val message: Int) : State()
    }

    private val main = Handler(Looper.getMainLooper())
    private var job: Job? = null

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
        job = e
        set(State.Running(0f, -1, 0f, 0f, 0f))
        WorkService.start(app)
        Thread({
            // Without this, Android may move the work to the slowest cores once the app is hidden
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
            val began = SystemClock.elapsedRealtime()
            val end: State = try {
                fun spent() = (SystemClock.elapsedRealtime() - began) / 1000f
                var shown = 0L
                val marks = ArrayDeque<Pair<Float, Float>>()     // time and progress over the last twenty seconds
                val power = app.getSystemService(PowerManager::class.java)
                var darkTime = 0f
                var darkDone = 0f
                var before = 0f to 0f
                var wasDark = false
                val made = e.run { p ->
                    // A few times a second is enough, however fast the frames go by
                    val now = SystemClock.elapsedRealtime()
                    if (now - shown < 200 && p < 1f) return@run
                    shown = now
                    val clear = spent() > 4f && p * e.seconds > 2f
                    val at = spent()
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
                    main.post { if (job === e) set(State.Running(p, left, if (clear) speed else 0f, if (clear) p * e.seconds / at else 0f, if (darkTime > 5f) darkDone * e.seconds / darkTime else 0f)) }
                }
                State.Done(made, spent().toInt())
            } catch (_: CancellationException) {
                State.Idle
            } catch (x: Throwable) {
                Log.e("Dropframe", "Export failed", x)
                State.Failed(when {
                    isFull(x) -> R.string.error_disk_full
                    x is SoundNotSupported -> R.string.error_sound
                    e is Compressor -> R.string.error_compress
                    else -> R.string.error_export
                })
            }
            main.post {
                set(end)
                WorkService.finished(app, end)
                job = null
            }
        }, "export").start()
    }

    fun cancel() { job?.cancelled = true }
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
