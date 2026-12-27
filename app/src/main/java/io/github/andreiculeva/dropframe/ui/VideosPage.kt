package io.github.andreiculeva.dropframe.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.text.TextUtils
import android.util.Size
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import io.github.andreiculeva.dropframe.R
import io.github.andreiculeva.dropframe.media.Exports
import io.github.andreiculeva.dropframe.media.Past
import io.github.andreiculeva.dropframe.media.Shelf
import io.github.andreiculeva.dropframe.media.VideoFile
import io.github.andreiculeva.dropframe.media.Why
import io.github.andreiculeva.dropframe.media.WorkService
import java.util.concurrent.Executors

/** Everything about the videos in one place: what is in the works, what was interrupted, and what is finished. */
@SuppressLint("ViewConstructor")
class VideosPage(context: Context, private val host: Host) : FrameLayout(context) {
    interface Host {
        fun leave()
        fun smaller()
        fun smaller(uri: Uri)
        fun watch(uri: Uri)
        fun share(uri: Uri)
        fun delete(uri: Uri, name: String, then: () -> Unit)
        fun stop(i: Shelf.Item)
        fun black()
        fun allowBackground()
        fun sizeText(bytes: Long): String
        fun source(i: Shelf.Item): Uri?
        var autoBlack: Boolean
    }

    private val main = Handler(Looper.getMainLooper())
    private val content = context.column { setPadding(dp(16), dp(4), dp(16), dp(28)) }
    private val works = context.column()
    private val shelf = context.column()
    private val bar = context.row()
    private var shown = ""
    private var videos: List<VideoFile>? = null
    private var turn = 0
    private val pictures = HashMap<Uri, Bitmap>()
    private val pool = Executors.newSingleThreadExecutor()

    // The parts of the running one that change all the time
    private var percent: TextView? = null
    private var remaining: TextView? = null
    private var progress: ProgressBar? = null
    private var notes: TextView? = null
    private var details: TextView? = null
    private var open = false

    init {
        setBackgroundColor(Kit.BG)
        isClickable = true
        bar.addView(context.iconButton(R.drawable.ic_back, R.string.back) { host.leave() })
        bar.addView(context.label(context.getString(R.string.videos), 20f, Kit.bold), lp(0, WRAP, 1f, l = dp(4)))
        bar.setPadding(dp(4), dp(4), dp(8), dp(4))
        content.addView(works)
        content.addView(context.secondary(R.string.compress_video) { host.smaller() }, lp(MATCH, WRAP, t = dp(4)))
        content.addView(shelf)
        addView(context.column(bar, ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(content); layoutParams = lp(MATCH, 0, 1f) }), LayoutParams(MATCH, MATCH))
        update()
        reload()
    }

    fun insets(l: Int, t: Int, r: Int, b: Int) { setPadding(l, t, r, 0); content.setPadding(dp(16), dp(4), dp(16), dp(28) + b) }

    fun close() { turn++; pool.shutdownNow() }

    /** Shows how things stand. Only rebuilds what is on screen when something appears or disappears. */
    fun update() {
        val now = Exports.running
        val key = Shelf.items.joinToString { "${it.id}${it.state}${it.gentle}${it.why}" } + now?.item?.id + now?.paused + now?.troubled + Exports.done?.item?.id + Past.ending?.why + allowed()
        if (key != shown) { shown = key; build() }
        if (now != null) paint(now)
    }

    /** Looks again when coming back from another app, where a permission may have been given or a video deleted. */
    fun refresh() { shown = ""; update(); reload() }

    private fun allowed() = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    private fun card(block: LinearLayout.() -> Unit) = context.column {
        background = rounded(Kit.PANEL, dpf(10f))
        setPadding(dp(16), dp(16), dp(16), dp(16))
        block()
    }.also { works.addView(it, lp(MATCH, WRAP, b = dp(12))) }

    private fun LinearLayout.line(text: CharSequence, size: Float = 14f, color: Int = 0xFFC6C6C8.toInt(), top: Int = 6) =
        context.label(text, size, Kit.regular, color).also { addView(it, lp(MATCH, WRAP, t = dp(top))) }

    private fun LinearLayout.name(text: String, top: Int = 0) =
        addView(context.label(text, 16f, Kit.bold).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.MIDDLE }, lp(MATCH, WRAP, t = dp(top)))

    /** Buttons side by side, or below each other if there are more than two. */
    private fun LinearLayout.buttons(vararg all: View?) {
        val list = all.filterNotNull()
        if (list.size > 2) list.forEach { addView(it, lp(MATCH, WRAP, t = dp(10))) }
        else addView(context.row { list.forEachIndexed { k, v -> addView(v, lp(0, WRAP, 1f, l = if (k > 0) dp(10) else 0)) } }, lp(MATCH, WRAP, t = dp(14)))
    }

    private fun build() {
        works.removeAllViews()
        percent = null; remaining = null; progress = null; notes = null; details = null
        Exports.done?.let { finished(it) }
        Past.ending?.let { closed(it) }
        val now = Exports.running
        for (i in Shelf.items) when {
            now?.item === i -> running(now)
            i.state == Shelf.State.STOPPED -> stopped(i)
            else -> waiting(i)
        }
    }

    private fun finished(d: Exports.Done) = card {
        line(context.getString(R.string.export_done), 13f, Kit.DIM, 0)
        name(d.result.name, 6)
        val r = d.result
        val sizes = if (r.before > 0) context.getString(R.string.size_change, host.sizeText(r.before), host.sizeText(r.bytes)) else context.getString(R.string.size_is, host.sizeText(r.bytes))
        line(context.getString(R.string.saved_to) + "\n" + sizes + if (d.took > 0) " " + context.getString(R.string.took, clock(d.took.toFloat())) else "")
        buttons(context.primary(R.string.watch) { host.watch(r.uri) }, context.secondary(R.string.share) { host.share(r.uri) })
        val source = if (r.before > 0) host.source(d.item) else null
        buttons(
            if (source != null) context.secondary(R.string.delete_original) { host.delete(source, d.item.title) { Exports.done = null; refresh() } } else null,
            context.secondary(R.string.done) { Exports.done = null; update() },
        )
    }

    /** The app went down. Says so, and why. */
    private fun closed(e: Past.Ending) = card {
        name(context.getString(R.string.ended_title))
        line(context.getString(e.why.text))
        val copy = if (e.details.isEmpty()) null else context.secondary(R.string.ended_copy) {}
        copy?.setOnClickListener {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Dropframe", e.details))
            copy.text = context.getString(R.string.ended_copied)
        }
        buttons(copy, context.secondary(R.string.ok) { Past.told(); update() })
    }

    private fun running(r: Exports.Running) = card {
        val i = r.item
        line(context.getString(if (r.paused) R.string.paused else if (i.compress) R.string.compressing else R.string.exporting), 13f, Kit.DIM, 0)
        name(i.title, 6)
        percent = context.label("", 40f, Kit.wide).apply { fontFeatureSettings = "tnum" }
        remaining = context.label("", 14f, Kit.medium)
        addView(context.row(percent!!, remaining!!.apply { layoutParams = lp(0, WRAP, 1f, l = dp(14)) }), lp(MATCH, WRAP, t = dp(14)))
        progress = context.progressBar()
        addView(progress, lp(MATCH, dp(6), t = dp(12)))
        notes = line("", top = 12)
        buttons(
            if (r.paused) context.primary(R.string.resume) { Exports.pause(false) } else context.secondary(R.string.pause) { Exports.pause(true) },
            context.secondary(R.string.cancel) { host.stop(i) },
        )
        if (r.paused) return@card
        if (!allowed()) {
            line(context.getString(R.string.allow_why), top = 18)
            addView(context.secondary(R.string.allow_background) { host.allowBackground() }, lp(MATCH, WRAP, t = dp(10)))
        }
        line(context.getString(R.string.work_pace), 13f, Kit.DIM, 20)
        addView(Segmented(context, listOf(context.getString(R.string.pace_full), context.getString(R.string.pace_cool)), if (i.gentle) 1 else 0) { i.gentle = it == 1; Shelf.save() }, lp(MATCH, WRAP, t = dp(8)))
        line(context.getString(R.string.black_auto), 13f, Kit.DIM, 20)
        addView(Segmented(context, listOf(context.getString(R.string.on), context.getString(R.string.off)), if (host.autoBlack) 0 else 1) { host.autoBlack = it == 0 }, lp(MATCH, WRAP, t = dp(8)))
        addView(context.secondary(R.string.black_screen) { host.black() }, lp(MATCH, WRAP, t = dp(10)))
        details = line("", 13f, Kit.DIM, 0).apply { visibility = if (open) View.VISIBLE else View.GONE }
        val more = context.label(context.getString(if (open) R.string.less else R.string.more), 14f, Kit.medium, Kit.TEXT).apply {
            gravity = Gravity.CENTER; minHeight = dp(48); background = rippled(null, dpf(6f))
        }
        more.setOnClickListener { open = !open; more.text = context.getString(if (open) R.string.less else R.string.more); details?.visibility = if (open) View.VISIBLE else View.GONE; update() }
        addView(more, lp(MATCH, WRAP, t = dp(6)))
    }

    /** Only touches the screen when there is something new. */
    private fun TextView.say(t: String) { if (text.toString() != t) text = t }

    private fun paint(r: Exports.Running) {
        val i = r.item
        percent?.say(context.getString(R.string.percent, (r.progress * 100).toInt()))
        remaining?.say(if (r.paused) "" else WorkService.left(context, r.secondsLeft).ifEmpty { context.getString(R.string.measuring) })
        progress?.progress = (r.progress * 1000).toInt()
        val again = if (i.carriedOn != Why.NONE) context.getString(R.string.carried_on, context.getString(i.carriedOn.text)) else ""
        val rescued = if (r.rescues > 0) resources.getQuantityString(R.plurals.rescued, r.rescues, r.rescues) else ""
        val lines = if (r.paused) listOf(if (r.troubled) context.getString(R.string.troubled) else "", rescued, context.getString(R.string.paused_hint))
        else listOf(if (r.speed > 0f) context.getString(R.string.speed_now, r.speed) else "", WorkService.slowed(context), again, rescued, context.getString(R.string.leave_hint))
        notes?.say(lines.filter { it.isNotEmpty() }.joinToString("\n"))
        if (open) {
            val s = Exports.shares
            details?.say(listOf(
                if (r.average > 0f) context.getString(R.string.speed_average, r.average) else "",
                if (r.dark > 0f) context.getString(R.string.speed_dark, r.dark) else "",
                if (s.isEmpty()) "" else context.getString(R.string.time_goes, s.joinToString(", ") { (part, share) -> context.getString(part.label) + " " + context.getString(R.string.percent, share) }),
            ).filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { context.getString(R.string.measuring) })
        }
    }

    private fun stopped(i: Shelf.Item) = card {
        line(context.getString(R.string.stopped_at, i.percent), 13f, Kit.DIM, 0)
        name(i.title, 6)
        line(if (i.why == Why.NONE) context.getString(R.string.stopped_hint) else context.getString(i.why.text))
        buttons(
            context.primary(R.string.carry_on) { Exports.go(context, i) },
            context.secondary(R.string.delete) { host.stop(i) },
        )
        if (i.parts > 0) {
            val keep = context.secondary(R.string.keep_part) {}
            keep.setOnClickListener { keep.isEnabled = false; keep.text = context.getString(R.string.saving); Exports.keep(context, i) { reload(); if (!it) { shown = ""; update() } } }
            addView(keep, lp(MATCH, WRAP, t = dp(10)))
        }
    }

    private fun waiting(i: Shelf.Item) = card {
        line(context.getString(R.string.waiting), 13f, Kit.DIM, 0)
        name(i.title, 6)
        buttons(context.secondary(R.string.remove) { Exports.cancel(context, i) })
    }

    // ---- finished videos -----------------------------------------------------------------------

    /** Reads the list of finished videos on a thread of its own. */
    fun reload() {
        val t = ++turn
        Thread {
            val v = VideoFile.mine(context)
            main.post { if (t == turn) { videos = v; list() } }
        }.start()
    }

    private fun list() {
        shelf.removeAllViews()
        val v = videos ?: return
        shelf.addView(context.label(context.getString(R.string.finished_videos), 14f, Kit.bold), lp(MATCH, WRAP, t = dp(28), b = dp(6)))
        if (v.isEmpty()) { shelf.line(context.getString(R.string.no_videos)); return }
        for (x in v) shelf.addView(entry(x), lp(MATCH, WRAP))
    }

    private fun entry(v: VideoFile): View {
        val picture = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(Kit.RAISED, dpf(6f)); clipToOutline = true }
        val known = pictures[v.uri]
        if (known != null) picture.setImageBitmap(known)
        else if (!pool.isShutdown) pool.execute {
            val b = runCatching { context.contentResolver.loadThumbnail(v.uri, Size(320, 180), null) }.getOrNull() ?: return@execute
            main.post { pictures[v.uri] = b; picture.setImageBitmap(b) }
        }
        val head = context.row(
            picture.apply { layoutParams = lp(dp(88), dp(50), r = dp(14)) },
            context.column(
                context.label(v.name, 15f, Kit.medium).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.MIDDLE },
                context.label(listOf(host.sizeText(v.bytes), clock(v.seconds)).joinToString(", "), 12.5f, Kit.regular, Kit.DIM).apply { setPadding(0, dp(4), 0, 0) },
            ).apply { layoutParams = lp(0, WRAP, 1f) },
        ).apply { setPadding(0, dp(9), 0, dp(9)); minimumHeight = dp(64); background = rippled(null, dpf(6f)) }
        val box = context.column(head)
        var tools: View? = null
        head.setOnClickListener {
            val t = tools
            if (t != null) { box.removeView(t); tools = null } else {
                tools = context.column {
                    addView(context.row(
                        context.primary(R.string.watch) { host.watch(v.uri) }.apply { layoutParams = lp(0, WRAP, 1f, r = dp(10)) },
                        context.secondary(R.string.share) { host.share(v.uri) }.apply { layoutParams = lp(0, WRAP, 1f) },
                    ), lp(MATCH, WRAP, t = dp(4)))
                    addView(context.row(
                        context.secondary(R.string.make_smaller) { host.smaller(v.uri) }.apply { layoutParams = lp(0, WRAP, 1f, r = dp(10)) },
                        context.secondary(R.string.delete) { host.delete(v.uri, v.name) { reload() } }.apply { layoutParams = lp(0, WRAP, 1f) },
                    ), lp(MATCH, WRAP, t = dp(10), b = dp(14)))
                }.also { box.addView(it) }
            }
        }
        return box
    }
}

/** A flat bar in the colour of the palette, out of 1000. */
fun Context.progressBar() = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
    max = 1000
    progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(
        rounded(Kit.LINE, dpf(3f)),
        android.graphics.drawable.ClipDrawable(rounded(Kit.accent, dpf(3f)), Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL),
    )).apply { setId(0, android.R.id.background); setId(1, android.R.id.progress) }
}
