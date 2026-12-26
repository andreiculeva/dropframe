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
        class Running(val progress: Float, val secondsLeft: Int) : State()
        class Done(val result: ExportResult) : State()
        class Failed(val message: Int) : State()
    }

    private val main = Handler(Looper.getMainLooper())
    private var exporter: VideoExporter? = null

    var state: State = State.Idle
        private set
    var onChange: (() -> Unit)? = null

    fun start(context: Context, spec: ExportSpec) {
        if (state is State.Running) return
        val app = context.applicationContext
        val e = VideoExporter(app, spec)
        exporter = e
        set(State.Running(0f, -1))
        WorkService.start(app)
        Thread({
            // Without this, Android may move the work to the slowest cores once the app is hidden
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
            val began = SystemClock.elapsedRealtime()
            val end: State = try {
                State.Done(e.run { p ->
                    val spent = (SystemClock.elapsedRealtime() - began) / 1000f
                    val left = if (p > 0.02f && spent > 2f) (spent / p * (1 - p)).toInt() else -1
                    main.post { if (exporter === e) set(State.Running(p, left)) }
                })
            } catch (_: CancellationException) {
                State.Idle
            } catch (x: Throwable) {
                Log.e("Dropframe", "Export failed", x)
                State.Failed(if (isFull(x)) R.string.error_disk_full else R.string.error_export)
            }
            main.post {
                exporter = null
                set(end)
                WorkService.finished(app, end)
            }
        }, "export").start()
    }

    fun cancel() { exporter?.cancelled = true }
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
