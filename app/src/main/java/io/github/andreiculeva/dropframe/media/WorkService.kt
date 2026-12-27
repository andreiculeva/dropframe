package io.github.andreiculeva.dropframe.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import io.github.andreiculeva.dropframe.MainActivity
import io.github.andreiculeva.dropframe.R
import io.github.andreiculeva.dropframe.Session

/**
 * Keeps the app running while it loads a track or exports a video, whatever is on screen, and
 * shows how far it has got. The work itself is done by [Session] and [Exports].
 */
class WorkService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        channels(this)
        val types = if (Build.VERSION.SDK_INT >= 35) listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        // Each kind has a few hours a day. If even the last one is used up, the work still goes on for as long as the app is open.
        if (types.none { t -> runCatching { startForeground(NOTE, progress(), t) }.onFailure { Log.w("Dropframe", "No foreground service of type $t", it) }.isSuccess }) {
            stopSelf()
            return START_NOT_STICKY
        }
        val now = Exports.running
        if (intent?.action == PAUSE && now != null) Exports.pause(!now.paused)
        if (intent?.action == CANCEL) { if (now != null) Exports.stop(this, now.item); if (Session.state is Session.State.Loading) Session.close() }
        main.removeCallbacks(tick)
        main.post(tick)
        // If the app goes down, Android starts this again, and what was interrupted goes on (see Past)
        return if (now != null || Past.waking) START_STICKY else START_NOT_STICKY
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!busy()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return }
            hold(Exports.running?.paused != true)
            getSystemService(NotificationManager::class.java).notify(NOTE, progress())
            main.postDelayed(this, 700)
        }
    }

    /** Keeps the processor on while there is work, and lets the phone sleep during a pause. */
    private fun hold(on: Boolean) {
        val l = lock ?: getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dropframe:work").also { it.setReferenceCounted(false); lock = it }
        if (on && !l.isHeld) l.acquire(6 * 60 * 60 * 1000L) else if (!on && l.isHeld) l.release()
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        hold(false)
        super.onDestroy()
    }

    /** Android allows six hours of this a day while the app is out of sight. Opening the app starts them afresh. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        main.removeCallbacks(tick)
        Exports.pause(true)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (Exports.running != null) tell(this, getString(R.string.paused), getString(R.string.six_hours))
    }

    private fun progress(): Notification {
        val e = Exports.running
        val l = Session.state
        val title: Int
        val p: Float
        var text = ""
        if (e == null && Past.waking) {
            title = R.string.carrying_on
            p = 0f
        } else if (e != null) {
            title = if (e.paused) R.string.paused else if (e.item.compress) R.string.compressing else R.string.exporting
            p = e.progress
            text = getString(R.string.percent, (p * 100).toInt())
            val left = left(this, e.secondsLeft)
            if (left.isNotEmpty()) text += ", $left"
            if (e.speed > 0f) text += ", " + getString(R.string.speed_short, e.speed)
            if (e.troubled) text = getString(R.string.troubled)
        } else {
            title = R.string.listening
            p = (l as? Session.State.Loading)?.loader?.progress ?: 0f
            text = getString(R.string.percent, (p * 100).toInt())
        }
        val stop = PendingIntent.getService(this, 1, Intent(this, WorkService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(this, PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(title))
            .setContentText(text)
            .setProgress(1000, (p * 1000).toInt(), p <= 0f)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(openApp(this))
        if (e != null) {
            val pause = PendingIntent.getService(this, 3, Intent(this, WorkService::class.java).setAction(PAUSE), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(Notification.Action.Builder(null as Icon?, getString(if (e.paused) R.string.resume else R.string.pause), pause).build())
        }
        b.addAction(Notification.Action.Builder(null as Icon?, getString(if (e != null) R.string.stop else R.string.cancel), stop).build())
        // Otherwise Android 12 and later hold the notification back for ten seconds
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return b.build()
    }

    companion object {
        private const val PROGRESS = "export"
        private const val READY = "ready"
        const val NOTE = 1
        private const val NOTE_READY = 2
        private const val CANCEL = "cancel"
        private const val PAUSE = "pause"

        /** Whether the app is on screen; there is no need to notify someone who is looking at it. */
        var visible = false

        private fun busy() = Exports.running != null || Past.waking || Session.state is Session.State.Loading

        fun start(context: Context) {
            val intent = Intent(context, WorkService::class.java)
            try {
                // The app is on screen here, so an ordinary start is allowed, and the service moves itself to
                // the foreground. Asking for a foreground service instead would let Android crash the app
                // whenever a busy phone takes too long over it.
                context.startService(intent)
            } catch (_: IllegalStateException) {
                runCatching { context.startForegroundService(intent) }.onFailure { Log.w("Dropframe", "Could not start the background service", it) }
            }
        }

        private fun channels(c: Context) {
            val m = c.getSystemService(NotificationManager::class.java)
            m.createNotificationChannel(NotificationChannel(PROGRESS, c.getString(R.string.channel_export), NotificationManager.IMPORTANCE_LOW))
            m.createNotificationChannel(NotificationChannel(READY, c.getString(R.string.channel_ready), NotificationManager.IMPORTANCE_HIGH))
        }

        private fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun left(c: Context, seconds: Int): String = when {
            seconds < 0 -> ""
            seconds < 60 -> c.getString(R.string.left_seconds, maxOf(1, seconds))
            else -> c.resources.getQuantityString(R.plurals.left_minutes, (seconds + 30) / 60, (seconds + 30) / 60)
        }

        /** Why the phone is not going as fast as it can, or an empty text. */
        fun slowed(c: Context): String {
            val p = c.getSystemService(PowerManager::class.java)
            return when {
                p.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> c.getString(R.string.slow_hot)
                p.isPowerSaveMode -> c.getString(R.string.slow_saver)
                p.currentThermalStatus == PowerManager.THERMAL_STATUS_LIGHT -> c.getString(R.string.slow_warm)
                else -> ""
            }
        }

        /** Tells the user that a video is ready, or that it failed, if the app is not on screen. */
        fun finished(c: Context, i: Shelf.Item, made: Exports.Done?, why: Why) {
            if (visible) return
            if (made == null) { tell(c, c.getString(R.string.export_failed), c.getString(why.text)); return }
            channels(c)
            val watch = Intent(Intent.ACTION_VIEW).setDataAndType(made.result.uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            val b = Notification.Builder(c, READY).setSmallIcon(R.drawable.ic_notification).setAutoCancel(true).setContentIntent(openApp(c))
                .setContentTitle(c.getString(R.string.export_done)).setContentText(made.result.name)
                .addAction(Notification.Action.Builder(null as Icon?, c.getString(R.string.watch), PendingIntent.getActivity(c, 2, watch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
            c.getSystemService(NotificationManager::class.java).notify(NOTE_READY, b.build())
        }

        fun loaded(c: Context, title: String) { if (!visible) tell(c, c.getString(R.string.track_ready), title) }

        private fun tell(c: Context, title: String, text: String) {
            channels(c)
            val b = Notification.Builder(c, READY).setSmallIcon(R.drawable.ic_notification).setAutoCancel(true).setContentIntent(openApp(c))
                .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            c.getSystemService(NotificationManager::class.java).notify(NOTE_READY, b.build())
        }

        fun dismiss(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(NOTE_READY)
    }
}
