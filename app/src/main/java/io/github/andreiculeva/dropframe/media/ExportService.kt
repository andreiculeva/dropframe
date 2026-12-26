package io.github.andreiculeva.dropframe.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import io.github.andreiculeva.dropframe.MainActivity
import io.github.andreiculeva.dropframe.R
import java.util.concurrent.CancellationException

/** The current export, if any. Observed by the screen and the notification. Main thread only. */
object Exports {
    sealed class State {
        object Idle : State()
        class Running(val progress: Float, val secondsLeft: Int) : State()
        class Done(val result: ExportResult) : State()
        class Failed(val message: Int) : State()
    }

    var state: State = State.Idle
        private set
    var onChange: (() -> Unit)? = null
    internal var pending: ExportSpec? = null
    internal var exporter: VideoExporter? = null

    fun start(context: Context, spec: ExportSpec) {
        if (state is State.Running) return
        pending = spec
        set(State.Running(0f, -1))
        context.startForegroundService(Intent(context, ExportService::class.java))
    }

    fun cancel() { exporter?.cancelled = true }
    fun clear() { if (state !is State.Running) set(State.Idle) }

    internal fun set(s: State) { state = s; onChange?.invoke() }
}

/** Keeps the export alive while the app is in the background or the screen is off. */
class ExportService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var lastNotice = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_export), NotificationManager.IMPORTANCE_LOW)
        )
        val note = running(0f)
        when {
            Build.VERSION.SDK_INT >= 35 -> startForeground(NOTE, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
            else -> startForeground(NOTE, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
        val spec = Exports.pending
        Exports.pending = null
        if (spec == null) {
            if (Exports.state !is Exports.State.Running) stopSelf()
            return START_NOT_STICKY
        }
        val exporter = VideoExporter(this, spec)
        Exports.exporter = exporter
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dropframe:export")
        lock.acquire(6 * 60 * 60 * 1000L)
        Thread({
            val began = SystemClock.elapsedRealtime()
            val end: Exports.State = try {
                val r = exporter.run { p ->
                    val spent = (SystemClock.elapsedRealtime() - began) / 1000f
                    val left = if (p > 0.02f && spent > 2f) (spent / p * (1 - p)).toInt() else -1
                    main.post { if (Exports.exporter === exporter) report(p, left) }
                }
                Exports.State.Done(r)
            } catch (_: CancellationException) {
                Exports.State.Idle
            } catch (e: Throwable) {
                Log.e("Dropframe", "Export failed", e)
                Exports.State.Failed(if (isFull(e)) R.string.error_disk_full else R.string.error_export)
            }
            main.post {
                if (lock.isHeld) lock.release()
                Exports.exporter = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                if (end !is Exports.State.Idle) finished(end)
                Exports.set(end)
                stopSelf()
            }
        }, "export").start()
        return START_NOT_STICKY
    }

    /** Android ends long-running media jobs after six hours. Stop cleanly instead of crashing. */
    override fun onTimeout(startId: Int, fgsType: Int) { Exports.cancel(); stopSelf() }

    private fun report(p: Float, left: Int) {
        Exports.set(Exports.State.Running(p, left))
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotice < 1000) return
        lastNotice = now
        getSystemService(NotificationManager::class.java).notify(NOTE, running(p))
    }

    private fun open(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun running(p: Float): Notification = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(getString(R.string.exporting))
        .setContentText(getString(R.string.percent, (p * 100).toInt()))
        .setProgress(100, (p * 100).toInt(), p == 0f)
        .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open()).build()

    private fun finished(s: Exports.State) {
        val ok = s is Exports.State.Done
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(if (ok) R.string.export_done else R.string.export_failed))
            .setContentText(if (s is Exports.State.Done) s.result.name else getString((s as Exports.State.Failed).message))
            .setAutoCancel(true).setContentIntent(open()).build()
        getSystemService(NotificationManager::class.java).notify(NOTE + 1, n)
    }

    private fun isFull(e: Throwable): Boolean {
        var c: Throwable? = e
        while (c != null) {
            if (c is ErrnoException && c.errno == OsConstants.ENOSPC) return true
            if (c.message?.contains("ENOSPC") == true) return true
            c = c.cause
        }
        return false
    }

    private companion object { const val CHANNEL = "export"; const val NOTE = 1 }
}
