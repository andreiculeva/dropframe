package io.github.andreiculeva.dropframe.media

import android.content.Context
import android.os.Handler
import android.os.Looper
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
        /** [speed] is how many seconds of video are done per second, or 0 while that is not clear yet. */
        class Running(val progress: Float, val secondsLeft: Int, val speed: Float) : State()
        class Done(val result: ExportResult, val took: Int) : State()
        class Failed(val message: Int) : State()
    }

    private val main = Handler(Looper.getMainLooper())
    private var job: Job? = null

    /** Whether this is a finished video being made smaller, rather than a new one. */
    val compressing get() = job is Compressor

    var state: State = State.Idle
        private set
    var onChange: (() -> Unit)? = null

    fun start(context: Context, e: Job) {
        if (state is State.Running) return
        val app = context.applicationContext
        job = e
        set(State.Running(0f, -1, 0f))
        WorkService.start(app)
        Thread({
            // Without this, Android may move the work to the slowest cores once the app is hidden
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
            val began = SystemClock.elapsedRealtime()
            val end: State = try {
                fun spent() = (SystemClock.elapsedRealtime() - began) / 1000f
                var shown = 0L
                val made = e.run { p ->
                    // A few times a second is enough, however fast the frames go by
                    val now = SystemClock.elapsedRealtime()
                    if (now - shown < 200 && p < 1f) return@run
                    shown = now
                    val clear = spent() > 4f && p * e.seconds > 2f
                    val left = if (clear) (spent() / p * (1 - p)).toInt() else -1
                    main.post { if (job === e) set(State.Running(p, left, if (clear) p * e.seconds / spent() else 0f)) }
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
