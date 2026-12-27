package io.github.andreiculeva.dropframe

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import io.github.andreiculeva.dropframe.engine.Blend
import io.github.andreiculeva.dropframe.engine.ColorMode
import io.github.andreiculeva.dropframe.engine.CutRate
import io.github.andreiculeva.dropframe.engine.Look
import io.github.andreiculeva.dropframe.engine.Palette
import io.github.andreiculeva.dropframe.engine.Rates
import io.github.andreiculeva.dropframe.engine.Scene
import io.github.andreiculeva.dropframe.engine.SectionType
import io.github.andreiculeva.dropframe.engine.TextPlace
import io.github.andreiculeva.dropframe.engine.demoAnalysis
import io.github.andreiculeva.dropframe.media.Codec
import io.github.andreiculeva.dropframe.media.Compressor
import io.github.andreiculeva.dropframe.media.Encoders
import io.github.andreiculeva.dropframe.media.ExportSpec
import io.github.andreiculeva.dropframe.media.Exports
import io.github.andreiculeva.dropframe.media.Past
import io.github.andreiculeva.dropframe.media.Player
import io.github.andreiculeva.dropframe.media.Track
import io.github.andreiculeva.dropframe.media.VideoExporter
import io.github.andreiculeva.dropframe.media.VideoFile
import io.github.andreiculeva.dropframe.media.WorkService
import io.github.andreiculeva.dropframe.ui.AspectBox
import io.github.andreiculeva.dropframe.ui.ColorPicker
import io.github.andreiculeva.dropframe.ui.Kit
import io.github.andreiculeva.dropframe.ui.MATCH
import io.github.andreiculeva.dropframe.ui.PaletteCard
import io.github.andreiculeva.dropframe.ui.PreviewView
import io.github.andreiculeva.dropframe.ui.SceneCard
import io.github.andreiculeva.dropframe.ui.Segmented
import io.github.andreiculeva.dropframe.ui.SliderView
import io.github.andreiculeva.dropframe.ui.TextArt
import io.github.andreiculeva.dropframe.ui.WRAP
import io.github.andreiculeva.dropframe.ui.WaveView
import io.github.andreiculeva.dropframe.ui.clock
import io.github.andreiculeva.dropframe.ui.column
import io.github.andreiculeva.dropframe.ui.dp
import io.github.andreiculeva.dropframe.ui.dpf
import io.github.andreiculeva.dropframe.ui.icon
import io.github.andreiculeva.dropframe.ui.iconButton
import io.github.andreiculeva.dropframe.ui.label
import io.github.andreiculeva.dropframe.ui.lp
import io.github.andreiculeva.dropframe.ui.primary
import io.github.andreiculeva.dropframe.ui.rippled
import io.github.andreiculeva.dropframe.ui.rounded
import io.github.andreiculeva.dropframe.ui.row
import io.github.andreiculeva.dropframe.ui.secondary
import kotlin.random.Random

class MainActivity : Activity() {
    private enum class Tab(val title: Int) {
        STYLE(R.string.tab_style), COLOR(R.string.tab_color), EFFECTS(R.string.tab_effects), TEXT(R.string.tab_text), VIDEO(R.string.tab_video)
    }

    private lateinit var root: FrameLayout
    private lateinit var stage: AspectBox
    private lateinit var preview: PreviewView
    private lateinit var ui: FrameLayout
    private lateinit var sheets: FrameLayout
    private val handler = Handler(Looper.getMainLooper())

    private var player: Player? = null
    private var playerFor: Track? = null
    private val demo by lazy { demoAnalysis() }
    private val demoStart = SystemClock.elapsedRealtime()
    private var tab = Tab.STYLE
    private var insetTop = 0
    private var insetBottom = 0
    private var insetLeft = 0
    private var insetRight = 0
    private var keyboard = 0
    private var barHeight = 0
    private var resumed = false
    private var sheetClose: (() -> Unit)? = null

    // Parts of the editor that change while it is open
    private var wave: WaveView? = null
    private var playButton: android.widget.ImageView? = null
    private var timeLabel: TextView? = null
    private var panel: FrameLayout? = null
    private var tabRow: LinearLayout? = null
    private var exportButton: TextView? = null
    private var sizeLabel: TextView? = null
    private var countLabel: TextView? = null
    private var homeBox: LinearLayout? = null
    private var stageSlot: View? = null
    private var panelHeight = 0
    private val pictures = HashMap<Scene, Bitmap>()
    private var picturesFor: Palette? = null
    private val sceneCards = HashMap<Scene, SceneCard>()
    private var exportUi: ExportUi? = null

    private val dark = 0xFF0A0A0B.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shownConfig = Configuration(resources.configuration)
        Kit.init(this)
        Session.init(this)
        Kit.setAccent(Session.look.palette.main)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else @Suppress("DEPRECATION") {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }

        preview = PreviewView(this).apply { onBroken = { showBroken() } }
        stage = AspectBox(this).apply { addView(preview) }
        ui = FrameLayout(this)
        sheets = FrameLayout(this)
        root = FrameLayout(this).apply {
            setBackgroundColor(Kit.BG)
            // Takes the focus after typing, so that a hardware Enter key does not press a button
            isFocusableInTouchMode = true
            descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            addView(stage, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(ui, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(sheets, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        root.setOnApplyWindowInsetsListener { _, w -> takeInsets(w); w }
        setContentView(root)
        root.viewTreeObserver.addOnGlobalLayoutListener { alignStage() }

        build()
        listen()
        if (savedInstanceState == null) incoming(intent)
        askForPictures()
    }

    private val onState = { build(); stayAwake() }
    private val onLook = { look() }
    private val onExport = { exportChanged() }
    private val onPast = { tellPast() }

    /** The window that was opened last is the one that is kept up to date. */
    private fun listen() {
        Session.onState = onState
        Session.onLook = onLook
        Exports.onChange = onExport
        Past.onKnown = onPast
        exportChanged()
        tellPast()
    }

    private fun takeInsets(w: WindowInsets) {
        val t: Int; val b: Int; val l: Int; val r: Int; val k: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val i = w.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            t = i.top; b = i.bottom; l = i.left; r = i.right
            k = maxOf(0, w.getInsets(WindowInsets.Type.ime()).bottom - i.bottom)
        } else @Suppress("DEPRECATION") {
            // Android 10 reports one bottom inset for both the navigation bar and the keyboard
            t = w.systemWindowInsetTop; l = w.systemWindowInsetLeft; r = w.systemWindowInsetRight
            val all = w.systemWindowInsetBottom
            if (all < dp(120)) barHeight = all
            b = barHeight
            k = maxOf(0, all - barHeight)
        }
        if (t == insetTop && b == insetBottom && l == insetLeft && r == insetRight && k == keyboard) return
        insetTop = t; insetBottom = b; insetLeft = l; insetRight = r; keyboard = k
        applyInsets()
        exportUi?.box?.setPadding(dp(20), dp(22), dp(20), dp(20) + insetBottom)
    }

    /** The picture lives behind the interface. This keeps it lined up with the gap left for it. */
    private fun alignStage() {
        val v = stageSlot ?: return
        if (v.width == 0 || !v.isAttachedToWindow) return
        val at = IntArray(2)
        val base = IntArray(2)
        v.getLocationInWindow(at)
        root.getLocationInWindow(base)
        val x = at[0] - base[0]
        val y = at[1] - base[1]
        val p = stage.layoutParams as FrameLayout.LayoutParams
        if (p.width != v.width || p.height != v.height || p.leftMargin != x || p.topMargin != y)
            stage.layoutParams = FrameLayout.LayoutParams(v.width, v.height).apply { leftMargin = x; topMargin = y }
    }

    /** On the start screen the dark fade runs behind the navigation bar; everywhere else nothing does. */
    private fun applyInsets() {
        // While typing, keep just the text field so that the picture stays in view
        val p = panel
        if (p != null && panelHeight > 0) {
            val h = if (keyboard > 0) dp(108) else panelHeight
            if (p.layoutParams.height != h) { p.layoutParams.height = h; p.requestLayout() }
        }
        val home = homeBox
        if (home != null) {
            ui.setPadding(insetLeft, 0, insetRight, 0)
            home.setPadding(dp(24), dp(120), dp(24), dp(24) + insetBottom)
        } else ui.setPadding(insetLeft, insetTop, insetRight, insetBottom + keyboard)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); incoming(intent) }

    /** Opens audio shared from, or opened in, another app. */
    private fun incoming(i: Intent?) {
        if (i?.type?.startsWith("video/") == true) {
            val v: Uri? = if (i.action == Intent.ACTION_VIEW) i.data else if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            if (v != null) { if (Exports.state is Exports.State.Running) exportChanged() else readVideo(v) }
            return
        }
        val uri: Uri? = when (i?.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> null
        }
        if (uri != null) load(uri)
    }

    private fun load(uri: Uri) {
        stopPlayer()
        Session.open(uri)
    }

    private fun choose() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "application/ogg", "video/mp4"))
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(i, PICK) }
    }

    @Deprecated("Platform callback")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        val uri = data?.data ?: return
        if (request == PICK) load(uri) else if (request == PICK_VIDEO) readVideo(uri)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        WorkService.visible = true
        WorkService.dismiss(this)
        preview.onResume()
        refreshClock()
        if (picturesFor != Session.look.palette) askForPictures()
        stayAwake()
        exportUi?.kind = null      // a permission may have been given
        listen()
        // Android may have ended the service in the meantime; from here it can be started again
        if (Exports.state is Exports.State.Running) WorkService.start(this)
        Choreographer.getInstance().postFrameCallback(tick)
    }

    override fun onPause() {
        resumed = false
        WorkService.visible = false
        blacken(false)
        stayAwake()
        pause()
        preview.run(false)
        preview.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (isFinishing) stopPlayer()
        // Another window may already have taken over
        if (Session.onState === onState) Session.onState = null
        if (Session.onLook === onLook) Session.onLook = null
        if (Exports.onChange === onExport) Exports.onChange = null
        if (Past.onKnown === onPast) Past.onKnown = null
        super.onDestroy()
    }

    private var shownConfig: Configuration? = null

    /** Rebuilds the screen when its shape changes, but not when, say, a keyboard is plugged in. */
    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        val changed = shownConfig?.diff(c) ?: -1
        shownConfig = Configuration(c)
        if (changed and SHAPE_CHANGES != 0) build()
    }

    @Deprecated("Platform callback")
    override fun onBackPressed() {
        val close = sheetClose
        if (blackView != null) { blacken(false); return }
        if (Exports.state is Exports.State.Running) { moveTaskToBack(true); return }
        if (close != null) { close(); return }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    // ---- playback --------------------------------------------------------------------------

    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { if (it < 0) handler.post { pause() } }
            .build()
    }

    private fun play() {
        val p = player ?: return
        if (Exports.state is Exports.State.Running) return
        getSystemService(AudioManager::class.java).requestAudioFocus(focus)
        p.play()
        preview.run(true)
        root.keepScreenOn = true
        paintPlay()
    }

    private fun pause() {
        val p = player ?: return
        if (p.playing) {
            p.pause()
            getSystemService(AudioManager::class.java).abandonAudioFocusRequest(focus)
        }
        preview.run(false)
        root.keepScreenOn = false
        paintPlay()
    }

    private fun stopPlayer() { player?.pause(); player = null; playerFor = null }

    private fun paintPlay() {
        val on = player?.playing == true
        playButton?.setImageResource(if (on) R.drawable.ic_pause else R.drawable.ic_play)
        playButton?.contentDescription = getString(if (on) R.string.pause else R.string.play)
    }

    /** Gives the preview the right clock for what is on screen. */
    private fun refreshClock() {
        if (!resumed) return
        val p = player
        // A moving picture behind a long job would only heat the phone and slow the job down
        val busy = Exports.state is Exports.State.Running || Session.state is Session.State.Loading
        if (p != null) {
            preview.clock = { p.position() }
            preview.run(p.playing)
        } else {
            preview.clock = { (SystemClock.elapsedRealtime() - demoStart) / 1000f % demo.duration }
            preview.run(!busy)
        }
    }

    private val tick = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!resumed) return
            val s = Session.state
            if (s is Session.State.Ready) {
                val t = player?.position() ?: 0f
                wave?.let { if (it.position != t) { it.position = t; it.invalidate() } }
                val text = getString(R.string.time_of, clock(t), clock(s.track.pcm.duration))
                timeLabel?.let { if (it.text != text) it.text = text }
            } else if (s is Session.State.Loading) {
                wave?.let { it.wave = s.loader.wave; it.loading = s.loader.progress; it.invalidate() }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    // ---- screens ---------------------------------------------------------------------------

    private fun build() {
        wave = null; playButton = null; timeLabel = null; panel = null; tabRow = null; exportButton = null; sizeLabel = null
        sceneCards.clear()
        homeBox = null
        stageSlot = null
        panelHeight = 0
        ui.removeAllViews()
        when (val s = Session.state) {
            is Session.State.Ready -> editor(s.track)
            else -> home(s)
        }
        applyInsets()
        look()
    }

    private fun look() {
        val l = Session.look
        Kit.setAccent(l.palette.main)
        val t = Session.track
        if (t != null) preview.show(t.analysis, l, TextArt.overlay(l, t.analysis.bpm))
        else preview.show(demo, Look(palette = l.palette, scenes = l.scenes, chaos = 0.55f, lights = 0.6f, glitch = 0.35f, flash = 0f, seed = demoStart), TextArt.overlay(Look(), 0f))
        exportButton?.let { it.background = rippled(rounded(Kit.accent, dpf(6f)), dpf(6f), 0x33000000); it.setTextColor(Kit.onAccent) }
        wave?.invalidate()
        paintTabs()
        panel?.let { repaint(it) }
        if (picturesFor != l.palette) askForPictures()
    }

    private fun repaint(v: View) {
        v.invalidate()
        if (v is ViewGroup) for (i in 0 until v.childCount) repaint(v.getChildAt(i))
    }

    /** Draws the scene pictures one after another, leaving room for the preview in between. */
    private val requestPictures = Runnable {
        val p = Session.look.palette
        picturesFor = p
        nextPicture(p, 0)
    }

    private fun nextPicture(p: Palette, i: Int) {
        if (!resumed || working) { picturesFor = null; return }   // onResume or the end of the job starts over
        val s = Scene.entries.getOrNull(i) ?: return
        val colors = if (p.id == Palette.MIX) Palette.loud[i * 5 % Palette.loud.size] else p
        preview.thumbnail(s, colors, 248, 140) { b ->
            if (picturesFor != p || isDestroyed) return@thumbnail
            if (b == null) { picturesFor = null; return@thumbnail }
            pictures[s] = b
            sceneCards[s]?.picture = b
            handler.postDelayed({ if (picturesFor == p) nextPicture(p, i + 1) }, 40)
        }
    }

    private fun askForPictures() {
        handler.removeCallbacks(requestPictures)
        if (!resumed || working || picturesFor == Session.look.palette) return
        handler.postDelayed(requestPictures, 250)
    }

    private fun showBroken() {
        ui.removeAllViews()
        ui.addView(label(getString(R.string.error_graphics), 16f).apply { gravity = Gravity.CENTER; setPadding(dp(32), 0, dp(32), 0) }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** Before a track is ready: the visuals run full screen behind a title and one button. */
    private fun home(s: Session.State) {
        stage.ratio = 0f
        stage.layoutParams = FrameLayout.LayoutParams(MATCH, MATCH)
        refreshClock()
        val box = column {
            gravity = Gravity.BOTTOM
            background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(dark, 0xE60A0A0B.toInt(), 0x000A0A0B))
        }
        homeBox = box
        box.addView(label(getString(R.string.app_name), 40f, Kit.wide).apply { letterSpacing = -0.03f }, lp(MATCH, WRAP))
        when (s) {
            is Session.State.Loading -> {
                box.addView(label(getString(R.string.listening), 16f, Kit.regular, 0xFFD6D6D4.toInt()), lp(MATCH, WRAP, t = dp(10)))
                val w = WaveView(this).apply { loading = 0f; canTrim = false }
                wave = w
                box.addView(w, lp(MATCH, dp(64), t = dp(18)))
                box.addView(secondary(R.string.cancel) { Session.close() }, lp(MATCH, WRAP, t = dp(18)))
            }
            else -> {
                val text = if (s is Session.State.Failed) getString(s.message, s.arg) else getString(R.string.home_line)
                box.addView(label(text, 16f, Kit.regular, 0xFFD6D6D4.toInt()), lp(MATCH, WRAP, t = dp(10)))
                box.addView(primary(R.string.choose_track) { choose() }.apply { minHeight = dp(54) }, lp(MATCH, WRAP, t = dp(24)))
                box.addView(secondary(R.string.compress_video) { chooseVideo() }, lp(MATCH, WRAP, t = dp(10)))
            }
        }
        ui.addView(box, FrameLayout.LayoutParams(minOf(MATCH, if (resources.configuration.screenWidthDp > 600) dp(480) else MATCH), WRAP, Gravity.BOTTOM or Gravity.START))
    }

    private fun editor(t: Track) {
        if (playerFor !== t) {
            stopPlayer()
            player = Player(t.pcm).also { it.setLoop(Session.clipStart, Session.clipStart + Session.clipLength); it.seek(Session.clipStart) }
            playerFor = t
        }
        stage.ratio = Session.output.shape.ratio
        refreshClock()
        val wideScreen = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val slot = View(this).apply {
            contentDescription = getString(R.string.preview)
            setOnClickListener { if (player?.playing == true) pause() else play() }
        }
        stageSlot = slot

        val a = t.analysis
        val drops = a.sections.count { it.type == SectionType.DROP }
        val facts = resources.getQuantityString(R.plurals.track_facts, drops, (a.bpm + 0.5f).toInt(), drops)
        val top = row(
            iconButton(R.drawable.ic_folder, R.string.change_track) { pause(); choose() },
            column(
                label(t.title, 15f, Kit.bold).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                label(facts, 12.5f, Kit.regular, Kit.DIM).apply { setPadding(0, dp(3), 0, 0); maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
            ).apply { layoutParams = lp(0, WRAP, 1f, l = dp(4), r = dp(10)) },
            primary(R.string.export) { export() }.apply { minHeight = dp(40); exportButton = this },
        ).apply { setPadding(dp(4), dp(4), dp(12), dp(4)) }

        val w = WaveView(this).apply {
            wave = t.wave
            duration = t.pcm.duration
            from = Session.clipStart
            to = Session.clipStart + Session.clipLength
            this.drops = a.sections.filter { it.type == SectionType.DROP }.map { a.timeOfBeat(it.fromBeat.toDouble()) to a.timeOfBeat(it.toBeat.toDouble()) }
            contentDescription = getString(R.string.waveform)
            onSeek = { player?.seek(it); preview.requestRender() }
            onClip = { f, e, done ->
                Session.setClip(f, e - f)
                paintSize()
                if (done) {
                    player?.setLoop(f, e)
                    val now = player?.position() ?: f
                    if (now < f || now > e) player?.seek(f)
                    preview.requestRender()
                }
            }
        }
        wave = w
        playButton = iconButton(R.drawable.ic_play, R.string.play) { if (player?.playing == true) pause() else play() }
        timeLabel = label("", 12f, Kit.medium, Kit.DIM).apply { fontFeatureSettings = "tnum" }
        val transport = column(
            row(playButton!!, w.apply { layoutParams = lp(0, dp(54), 1f, r = dp(4)) }).apply { setPadding(dp(4), dp(6), dp(8), 0) },
            timeLabel!!.apply { layoutParams = lp(WRAP, WRAP, l = dp(64), t = dp(5), b = dp(8)) },
        ).apply { setBackgroundColor(Kit.BG) }

        val tabs = row { setBackgroundColor(Kit.PANEL); setPadding(dp(6), 0, dp(6), 0) }
        for (x in Tab.entries) tabs.addView(label(getString(x.title), 14f, Kit.medium).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            setOnClickListener { if (tab != x) { tab = x; showPanel() } }
        }, lp(0, dp(48), 1f))
        tabRow = tabs
        val p = FrameLayout(this).apply { setBackgroundColor(Kit.PANEL) }
        panel = p

        if (wideScreen) {
            ui.addView(row {
                gravity = Gravity.FILL_VERTICAL
                addView(column {
                    addView(top.apply { setBackgroundColor(Kit.BG) }, lp(MATCH, WRAP))
                    addView(slot, lp(MATCH, 0, 1f))
                    addView(transport, lp(MATCH, WRAP))
                }, lp(0, MATCH, 1f))
                addView(column { addView(tabs, lp(MATCH, WRAP)); addView(p, lp(MATCH, 0, 1f)) }, lp(dp(if (resources.configuration.screenWidthDp > 900) 400 else 340), MATCH))
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        } else {
            panelHeight = dp((resources.configuration.screenHeightDp * 0.36f).toInt().coerceIn(210, 340))
            ui.addView(column {
                addView(top.apply { setBackgroundColor(Kit.BG) }, lp(MATCH, WRAP))
                addView(slot, lp(MATCH, 0, 1f))
                addView(transport, lp(MATCH, WRAP))
                addView(tabs, lp(MATCH, WRAP))
                addView(p, lp(MATCH, panelHeight))
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        paintPlay()
        showPanel()
    }

    private fun paintTabs() {
        val r = tabRow ?: return
        for (x in Tab.entries) (r.getChildAt(x.ordinal) as TextView).apply {
            val on = x == tab
            isSelected = on
            setTextColor(if (on) Kit.TEXT else Kit.DIM)
            typeface = if (on) Kit.bold else Kit.medium
            background = object : android.graphics.drawable.ColorDrawable(0) {
                val p = android.graphics.Paint()
                override fun draw(c: android.graphics.Canvas) {
                    if (!on) return
                    p.color = Kit.accent
                    val b = bounds
                    c.drawRect(b.left + dpf(10f), b.bottom - dpf(3f), b.right - dpf(10f), b.bottom.toFloat(), p)
                }
            }
        }
    }

    // ---- panels ----------------------------------------------------------------------------

    private fun showPanel() {
        val p = panel ?: return
        hideKeyboard()
        p.removeAllViews()
        sceneCards.clear()
        sizeLabel = null
        countLabel = null
        paintTabs()
        val body = column { setPadding(0, dp(16), 0, dp(20)) }
        when (tab) {
            Tab.STYLE -> stylePanel(body)
            Tab.COLOR -> colorPanel(body)
            Tab.EFFECTS -> effectsPanel(body)
            Tab.TEXT -> textPanel(body)
            Tab.VIDEO -> videoPanel(body)
        }
        p.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun LinearLayout.heading(text: Int, first: Boolean = false, extra: View? = null) {
        val h = label(getString(text), 14f, Kit.bold)
        val side = dp(16)
        if (extra == null) addView(h, lp(MATCH, WRAP, l = side, r = side, t = if (first) 0 else dp(22), b = dp(10)))
        else addView(row(h.apply { layoutParams = lp(0, WRAP, 1f) }, extra), lp(MATCH, WRAP, l = side, r = dp(4), t = if (first) -dp(8) else dp(10), b = dp(2)))
    }

    private fun LinearLayout.choice(options: List<Int>, selected: Int, onPick: (Int) -> Unit): Segmented {
        val s = Segmented(context, options.map { getString(it) }, selected, onPick)
        addView(s, lp(MATCH, WRAP, l = dp(16), r = dp(16)))
        return s
    }

    private fun strip(views: List<View>): HorizontalScrollView = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        setPadding(dp(16), 0, dp(6), 0)
        addView(row { gravity = Gravity.TOP; views.forEach { addView(it, lp(WRAP, WRAP, r = dp(10))) } })
    }

    private fun stylePanel(b: LinearLayout) {
        val shuffle = row(
            icon(R.drawable.ic_shuffle, Kit.TEXT).apply { layoutParams = lp(dp(18), dp(18), r = dp(8)); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER },
            label(getString(R.string.shuffle), 14f, Kit.medium),
        ).apply {
            background = rippled(null, dpf(6f))
            setPadding(dp(12), 0, dp(12), 0)
            minimumHeight = dp(44)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                Session.setLook(Session.look.copy(seed = Random.nextLong()))
            }
        }
        b.heading(R.string.scenes, first = true, extra = shuffle)
        val cards = Scene.entries.map { s ->
            SceneCard(this, getString(sceneName(s))).apply {
                picture = pictures[s]
                on = s in Session.look.scenes
                sceneCards[s] = this
                setOnClickListener {
                    val now = Session.look.scenes
                    val next = if (s in now) now - s else now + s
                    if (next.isEmpty()) { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); return@setOnClickListener }
                    pickScenes(next)
                }
                setOnLongClickListener {
                    pickScenes(if (Session.look.scenes == setOf(s)) Scene.entries.toSet() else setOf(s))
                    true
                }
            }
        }
        // Two rows that scroll sideways together
        b.addView(strip(cards.chunked(2).map { pair -> column { pair.forEachIndexed { i, c -> addView(c, lp(WRAP, WRAP, t = if (i == 0) 0 else dp(6))) } } }), lp(MATCH, WRAP))
        val count = label("", 12.5f, Kit.regular, Kit.DIM)
        countLabel = count
        b.addView(row(
            column(count, label(getString(R.string.scenes_hint), 12.5f, Kit.regular, Kit.DIM).apply { setPadding(0, dp(3), 0, 0) }).apply { layoutParams = lp(0, WRAP, 1f, r = dp(12)) },
            secondary(R.string.all_scenes) { pickScenes(Scene.entries.toSet()) }.apply { minHeight = dp(44); textSize = 14f },
        ), lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(8)))
        paintCount()

        b.heading(R.string.presets)
        b.addView(strip(presets.map { (name, apply) ->
            label(getString(name), 14f, Kit.medium).apply {
                gravity = Gravity.CENTER
                background = rippled(rounded(Kit.RAISED, dpf(6f)), dpf(6f))
                setPadding(dp(16), 0, dp(16), 0)
                minHeight = dp(44)
                setOnClickListener { Session.setLook(apply(Session.look)); showPanel() }
            }
        }), lp(MATCH, WRAP))

        b.addView(SliderView(this, getString(R.string.variety), Session.look.variety) { Session.setLook(Session.look.copy(variety = it)) }, lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(22)))
        b.addView(label(getString(R.string.variety_hint), 12.5f, Kit.regular, Kit.DIM), lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(4)))

        b.heading(R.string.transitions)
        b.choice(listOf(R.string.blend_quick, R.string.blend_smooth, R.string.blend_long), Session.look.blend.ordinal) {
            Session.setLook(Session.look.copy(blend = Blend.entries[it]))
        }
        b.heading(R.string.pace)
        b.choice(listOf(R.string.pace_slow, R.string.pace_normal, R.string.pace_fast), Session.look.cutRate.ordinal) {
            Session.setLook(Session.look.copy(cutRate = CutRate.entries[it]))
        }
    }

    private fun pickScenes(set: Set<Scene>) {
        Session.setLook(Session.look.copy(scenes = set))
        for ((s, c) in sceneCards) c.on = s in set
        paintCount()
    }

    private fun paintCount() { countLabel?.text = getString(R.string.scenes_on, Session.look.scenes.size, Scene.entries.size) }

    private fun sceneName(s: Scene) = when (s) {
        Scene.SPEAKERS -> R.string.scene_speakers
        Scene.DOODLES -> R.string.scene_doodles
        Scene.LASERS -> R.string.scene_lasers
        Scene.AURORA -> R.string.scene_aurora
        Scene.VINYL -> R.string.scene_vinyl
        Scene.SKULL -> R.string.scene_skull
        Scene.CRAWLER -> R.string.scene_crawler
        Scene.JELLY -> R.string.scene_jelly
        Scene.SWARM -> R.string.scene_swarm
        Scene.SMOKE -> R.string.scene_smoke
        Scene.ARC -> R.string.scene_arc
        Scene.CORAL -> R.string.scene_coral
        Scene.SHATTER -> R.string.scene_shatter
        Scene.CIRCUIT -> R.string.scene_circuit
        Scene.HELIX -> R.string.scene_helix
        Scene.PLANET -> R.string.scene_planet
        Scene.WARP -> R.string.scene_warp
        Scene.STAIRS -> R.string.scene_stairs
        Scene.GEARS -> R.string.scene_gears
        Scene.DIGITS -> R.string.scene_digits
        Scene.SCOPE -> R.string.scene_scope
        Scene.RIBBONS -> R.string.scene_ribbons
        Scene.BLOBS -> R.string.scene_blobs
        Scene.FRACTAL -> R.string.scene_fractal
        Scene.JULIA -> R.string.scene_julia
        Scene.FLOWER -> R.string.scene_flower
        Scene.HIGHWAY -> R.string.scene_highway
        Scene.RAIN -> R.string.scene_rain
        Scene.BOUNCE -> R.string.scene_bounce
        Scene.FACADE -> R.string.scene_facade
        Scene.ECLIPSE -> R.string.scene_eclipse
        Scene.SCALES -> R.string.scene_scales
        Scene.INKBLOT -> R.string.scene_inkblot
        Scene.TERRAIN -> R.string.scene_terrain
        Scene.CONSOLE -> R.string.scene_console
        Scene.CODE -> R.string.scene_code
        Scene.TRAILS -> R.string.scene_trails
        Scene.SHROOMS -> R.string.scene_shrooms
        Scene.MOTH -> R.string.scene_moth
        Scene.CUBES -> R.string.scene_cubes
        Scene.CASSETTE -> R.string.scene_cassette
        Scene.KEYS -> R.string.scene_keys
        Scene.PENDULUM -> R.string.scene_pendulum
        Scene.CLOCK -> R.string.scene_clock
        Scene.KNOT -> R.string.scene_knot
        Scene.OCEAN -> R.string.scene_ocean
        Scene.PIPES -> R.string.scene_pipes
        Scene.BALLOONS -> R.string.scene_balloons
        Scene.CONFETTI -> R.string.scene_confetti
        Scene.DOMINOES -> R.string.scene_dominoes
        Scene.SHAPES -> R.string.scene_shapes
        Scene.BLOCKS -> R.string.scene_blocks
        Scene.TUNNEL -> R.string.scene_tunnel
        Scene.DOTS -> R.string.scene_dots
        Scene.MACHINE -> R.string.scene_machine
        Scene.IRIS -> R.string.scene_iris
        Scene.BARS -> R.string.scene_bars
        Scene.LIQUID -> R.string.scene_liquid
        Scene.ORB -> R.string.scene_orb
        Scene.CORRIDOR -> R.string.scene_corridor
    }

    private fun named(id: String) = Palette.byId(id)!!

    private val presets: List<Pair<Int, (Look) -> Look>> = listOf(
        R.string.preset_all to { l -> Look(text = l.text, textPlace = l.textPlace, timecode = l.timecode, seed = l.seed) },
        R.string.preset_club to { l ->
            l.copy(scenes = setOf(Scene.LASERS, Scene.DOODLES, Scene.SPEAKERS, Scene.VINYL, Scene.CONSOLE, Scene.CASSETTE, Scene.ORB, Scene.KEYS, Scene.HIGHWAY, Scene.CONFETTI, Scene.ARC, Scene.WARP, Scene.SCOPE), palette = Palette.mix)
        },
        R.string.preset_neon to { l ->
            l.copy(scenes = setOf(Scene.SHAPES, Scene.TUNNEL, Scene.DOTS, Scene.CORRIDOR, Scene.ARC, Scene.RIBBONS, Scene.TRAILS, Scene.HIGHWAY, Scene.LASERS, Scene.WARP, Scene.CIRCUIT, Scene.SCOPE), palette = named("voltage"), colorMode = ColorMode.SWAP, glow = 0.8f, grain = 0.15f)
        },
        R.string.preset_industrial to { l ->
            l.copy(scenes = setOf(Scene.BLOCKS, Scene.MACHINE, Scene.GEARS, Scene.PIPES, Scene.CRAWLER, Scene.SPEAKERS, Scene.CONSOLE, Scene.FRACTAL, Scene.CODE, Scene.CIRCUIT, Scene.CUBES, Scene.BARS, Scene.SKULL), palette = named("redline"), colorMode = ColorMode.FIXED, glitch = 0.65f, glow = 0.3f, punch = 0.7f, grain = 0.5f)
        },
        R.string.preset_dream to { l ->
            l.copy(scenes = setOf(Scene.LIQUID, Scene.AURORA, Scene.SMOKE, Scene.JELLY, Scene.OCEAN, Scene.RIBBONS, Scene.FLOWER, Scene.PLANET, Scene.ECLIPSE, Scene.MOTH, Scene.BLOBS, Scene.RAIN, Scene.SWARM, Scene.BALLOONS, Scene.TERRAIN), palette = named("ultraviolet"), blend = Blend.LONG, cutRate = CutRate.SLOW, colorMode = ColorMode.SWAP, chaos = 0.15f, lights = 0.3f, contrast = 0.4f, glitch = 0.1f, smear = 0.55f, glow = 0.6f, punch = 0.35f, flash = 0.1f, grain = 0.2f)
        },
        R.string.preset_creepy to { l ->
            l.copy(scenes = setOf(Scene.SKULL, Scene.CRAWLER, Scene.IRIS, Scene.MOTH, Scene.INKBLOT, Scene.JELLY, Scene.SMOKE, Scene.CLOCK, Scene.STAIRS, Scene.SCALES, Scene.ECLIPSE), palette = named("infrared"), colorMode = ColorMode.FIXED, grain = 0.6f)
        },
        R.string.preset_mono to { l -> l.copy(scenes = Scene.entries.toSet(), palette = named("mono"), colorMode = ColorMode.FIXED, grain = 0.6f) },
        R.string.preset_broken to { l ->
            l.copy(scenes = Scene.entries.toSet(), variety = 1f, chaos = 1f, lights = 1f, contrast = 1f, colorMode = ColorMode.BEAT, glitch = 1f, smear = 1f, glow = 0.5f, punch = 0.8f, grain = 0.7f, timecode = true, cutRate = CutRate.FAST)
        },
        R.string.preset_clean to { l -> l.copy(variety = 0.25f, chaos = 0f, lights = 0f, contrast = 0.5f, colorMode = ColorMode.SWAP, glitch = 0f, smear = 0f, flash = 0f, grain = 0f, glow = 0.45f, punch = 0.4f, timecode = false) },
    )

    private fun colorPanel(b: LinearLayout) {
        b.heading(R.string.palettes, first = true)
        val cards = ArrayList<Pair<Palette, PaletteCard>>()
        fun mark() { for ((p, c) in cards) c.on = p.id == Session.look.palette.id }
        val views = ArrayList<View>()
        val own = PaletteCard(this, getString(R.string.palette_custom), Session.custom).apply {
            setOnClickListener { Session.setCustom(Session.custom); mark(); customColors(this) }
        }
        for (p in listOf(Palette.mix) + Palette.all) {
            val c = PaletteCard(this, getString(paletteName(p.id)), p).apply {
                setOnClickListener { Session.setLook(Session.look.copy(palette = p)); mark() }
            }
            cards.add(p to c)
            views.add(c)
            if (p.id == Palette.MIX) { cards.add(Session.custom to own); views.add(own) }
        }
        mark()
        b.addView(strip(views), lp(MATCH, WRAP))
        b.heading(R.string.color_changes)
        b.choice(listOf(R.string.color_fixed, R.string.color_swap, R.string.color_drops, R.string.color_beat), Session.look.colorMode.ordinal) {
            Session.setLook(Session.look.copy(colorMode = ColorMode.entries[it]))
        }
    }

    private fun paletteName(id: String) = when (id) {
        Palette.MIX -> R.string.palette_mix
        "redline" -> R.string.palette_redline
        "voltage" -> R.string.palette_voltage
        "mono" -> R.string.palette_mono
        "deepsea" -> R.string.palette_deepsea
        "acid" -> R.string.palette_acid
        "sodium" -> R.string.palette_sodium
        "ultraviolet" -> R.string.palette_ultraviolet
        "infrared" -> R.string.palette_infrared
        "glacier" -> R.string.palette_glacier
        "toxic" -> R.string.palette_toxic
        "clash" -> R.string.palette_clash
        "poison" -> R.string.palette_poison
        "overheat" -> R.string.palette_overheat
        "laser" -> R.string.palette_laser
        "siren" -> R.string.palette_siren
        "battery" -> R.string.palette_battery
        "candy" -> R.string.palette_candy
        "riot" -> R.string.palette_riot
        "venom" -> R.string.palette_venom
        "frost" -> R.string.palette_frost
        else -> R.string.palette_copper
    }

    /** Four colours, one picker. The preview above keeps playing while they change. */
    private fun customColors(card: PaletteCard) {
        val names = listOf(R.string.color_main, R.string.color_second, R.string.color_light, R.string.color_bg)
        var which = 0
        fun get(p: Palette, i: Int) = when (i) { 0 -> p.main; 1 -> p.second; 2 -> p.light; else -> p.bg }
        lateinit var chips: List<View>
        fun paint() = chips.forEachIndexed { i, v ->
            v.background = rounded(get(Session.custom, i) or 0xFF000000.toInt(), dpf(6f), dp(if (i == which) 3 else 1), if (i == which) Kit.TEXT else Kit.LINE)
            v.isSelected = i == which
        }
        val picker = ColorPicker(this) { rgb ->
            val p = Session.custom
            Session.setCustom(when (which) { 0 -> p.copy(main = rgb); 1 -> p.copy(second = rgb); 2 -> p.copy(light = rgb); else -> p.copy(bg = rgb) })
            card.palette = Session.custom
            paint()
        }
        val line = row { gravity = Gravity.TOP }
        chips = names.mapIndexed { i, n ->
            val chip = View(this).apply { contentDescription = getString(n) }
            line.addView(column(chip.apply { layoutParams = lp(MATCH, dp(44)) }, label(getString(n), 12.5f, Kit.medium, Kit.DIM).apply { setPadding(0, dp(6), 0, 0); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }).apply {
                setOnClickListener { which = i; picker.color = get(Session.custom, i); paint() }
            }, lp(0, WRAP, 1f, r = if (i < 3) dp(10) else 0))
            chip
        }
        paint()
        picker.color = Session.custom.main
        sheet(scrim = false, column(
            row(label(getString(R.string.palette_custom), 17f, Kit.bold).apply { layoutParams = lp(0, WRAP, 1f) }, secondary(R.string.done) { sheetClose?.invoke() }.apply { minHeight = dp(44) }),
            line.apply { layoutParams = lp(MATCH, WRAP, t = dp(16)) },
            picker.apply { layoutParams = lp(MATCH, dp(190), t = dp(14)) },
        ))
    }

    private fun effectsPanel(b: LinearLayout) {
        val l = Session.look
        fun strobes() = Session.look.run { flash > 0.7f || chaos > 0.3f }
        val warning = row(
            icon(R.drawable.ic_warning, Kit.TEXT).apply { layoutParams = lp(dp(22), dp(22), r = dp(12)); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER },
            label(getString(R.string.flash_warning), 13f).apply { layoutParams = lp(0, WRAP, 1f) },
        ).apply {
            background = rounded(Kit.RAISED, dpf(6f))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            visibility = if (strobes()) View.VISIBLE else View.GONE
        }
        fun add(name: Int, v: Float, set: Look.(Float) -> Look) = b.addView(
            SliderView(this, getString(name), v) { Session.setLook(Session.look.set(it)); warning.visibility = if (strobes()) View.VISIBLE else View.GONE },
            lp(MATCH, WRAP, l = dp(16), r = dp(16), b = dp(8)),
        )
        add(R.string.fx_chaos, l.chaos) { copy(chaos = it) }
        add(R.string.fx_lights, l.lights) { copy(lights = it) }
        add(R.string.fx_contrast, l.contrast) { copy(contrast = it) }
        add(R.string.fx_glitch, l.glitch) { copy(glitch = it) }
        add(R.string.fx_smear, l.smear) { copy(smear = it) }
        add(R.string.fx_glow, l.glow) { copy(glow = it) }
        add(R.string.fx_punch, l.punch) { copy(punch = it) }
        add(R.string.fx_flash, l.flash) { copy(flash = it) }
        add(R.string.fx_grain, l.grain) { copy(grain = it) }
        b.addView(warning, lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(6), b = dp(12)))
    }

    private fun textPanel(b: LinearLayout) {
        val edit = EditText(this).apply {
            setText(Session.look.text)
            hint = getString(R.string.text_hint)
            setTextColor(Kit.TEXT)
            setHintTextColor(0xFF8A8A90.toInt())
            typeface = Kit.medium
            textSize = 16f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_FULLSCREEN
            filters = arrayOf(InputFilter.LengthFilter(40))
            background = rounded(Kit.RAISED, dpf(6f))
            setPadding(dp(14), 0, dp(14), 0)
            minHeight = dp(50)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) { Session.setLook(Session.look.copy(text = s.toString())) }
            })
            setOnEditorActionListener { _, _, _ -> hideKeyboard(); true }
        }
        b.heading(R.string.your_text, first = true)
        b.addView(edit, lp(MATCH, WRAP, l = dp(16), r = dp(16)))
        b.heading(R.string.text_place)
        b.choice(listOf(R.string.place_back, R.string.place_corner), Session.look.textPlace.ordinal) {
            Session.setLook(Session.look.copy(textPlace = TextPlace.entries[it]))
        }
        b.heading(R.string.timecode)
        b.choice(listOf(R.string.off, R.string.on), if (Session.look.timecode) 1 else 0) { Session.setLook(Session.look.copy(timecode = it == 1)) }
    }

    private fun videoPanel(b: LinearLayout) {
        val o = Session.output
        b.heading(R.string.part, first = true)
        val length = Session.track?.pcm?.duration ?: 0f
        val parts = Segmented(this, listOf(getString(R.string.whole_track), "60 s", "30 s", "15 s"), o.part.ordinal) {
            Session.setOutput(Session.output.copy(part = Part.entries[it]))
            val from = Session.clipStart
            val to = from + Session.clipLength
            wave?.let { w -> w.from = from; w.to = to; w.invalidate() }
            player?.setLoop(from, to)
            player?.seek(from)
            preview.requestRender()
            paintSize()
        }
        parts.enabledAt = { it == 0 || Part.entries[it].seconds < length }
        b.addView(parts, lp(MATCH, WRAP, l = dp(16), r = dp(16)))
        b.addView(label(getString(R.string.part_hint), 12.5f, Kit.regular, Kit.DIM), lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(8)))

        b.heading(R.string.shape)
        lateinit var quality: Segmented
        lateinit var speed: Segmented
        val sizes = listOf(720, 1080, 1440)
        fun ok(q: Int, fps: Int): Boolean { val (w, h) = Session.output.shape.size(q); return VideoExporter.supported(w, h, fps) }
        lateinit var size: SliderView
        lateinit var note: TextView
        lateinit var format: Segmented
        fun refresh() {
            quality.enabledAt = { ok(sizes[it], 30) }
            speed.enabledAt = { it == 0 || ok(Session.output.quality, 60) }
            if (Session.output.fps == 60 && !ok(Session.output.quality, 60)) { Session.setOutput(Session.output.copy(fps = 30)); speed.selected = 0 }
            val (w, h) = Session.output.shape.size(Session.output.quality)
            val hevc = Encoders.find(Codec.H265, w, h, Session.output.fps) != null
            format.enabledAt = { it == 1 || hevc }
            format.selected = if (codec() == Codec.H265) 0 else 1
            size.invalidate()
            note.text = qualityNote(bitrate(), w, h, Session.output.fps, codec())
            paintSize()
        }
        val shapes = Segmented(this, Shape.entries.map { it.label }, o.shape.ordinal) {
            Session.setOutput(Session.output.copy(shape = Shape.entries[it]))
            stage.ratio = Session.output.shape.ratio
            refresh()
        }
        b.addView(shapes, lp(MATCH, WRAP, l = dp(16), r = dp(16)))
        b.heading(R.string.quality)
        quality = Segmented(this, sizes.map { "${it}p" }, sizes.indexOf(o.quality).coerceAtLeast(0)) { Session.setOutput(Session.output.copy(quality = sizes[it])); refresh() }
        b.addView(quality, lp(MATCH, WRAP, l = dp(16), r = dp(16)))
        b.heading(R.string.fps)
        speed = Segmented(this, listOf("30", "60"), if (o.fps == 60) 1 else 0) { Session.setOutput(Session.output.copy(fps = if (it == 1) 60 else 30)); refresh() }
        b.addView(speed, lp(MATCH, WRAP, l = dp(16), r = dp(16)))
        size = SliderView(this, getString(R.string.file_size), o.size, { sizeText(bytes()) }) { Session.setOutput(Session.output.copy(size = it)); refresh() }
        b.addView(size, lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(24)))
        note = label("", 12.5f, Kit.regular, Kit.DIM)
        b.addView(note, lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(4)))
        b.heading(R.string.format)
        format = Segmented(this, listOf(getString(R.string.format_small), getString(R.string.format_all)), if (codec() == Codec.H265) 0 else 1) { Session.setOutput(Session.output.copy(codec = Codec.entries[it])); refresh() }
        b.addView(format, lp(MATCH, WRAP, l = dp(16), r = dp(16)))
        sizeLabel = label("", 13f, Kit.regular, Kit.DIM)
        b.addView(sizeLabel, lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(16)))
        b.addView(secondary(R.string.compress_video) { pause(); chooseVideo() }, lp(MATCH, WRAP, l = dp(16), r = dp(16), t = dp(22)))
        refresh()
    }

    /** H.265 only where the phone has a chip for it. */
    private fun codec(): Codec {
        val o = Session.output
        val (w, h) = o.shape.size(o.quality)
        return if (o.codec == Codec.H265 && Encoders.find(Codec.H265, w, h, o.fps) != null) Codec.H265 else Codec.H264
    }

    private fun bitrate(): Int { val o = Session.output; val (w, h) = o.shape.size(o.quality); return Rates.bitrate(o.size, w, h, o.fps) }

    private fun bytes(): Long = Rates.bytes(bitrate(), Rates.sound(bitrate(), Session.track?.pcm?.rate ?: 44_100), Session.clipLength)

    private fun sizeText(bytes: Long): String =
        if (bytes >= 999_500_000L) getString(R.string.size_gb, bytes / 1e9) else getString(R.string.size_mb, ((bytes + 500_000L) / 1_000_000L).coerceAtLeast(1).toInt())

    /** What this much data does to the picture, in plain words. */
    private fun qualityNote(bitrate: Int, w: Int, h: Int, fps: Int, codec: Codec): String {
        val words = intArrayOf(R.string.look_blocky, R.string.look_soft, R.string.look_softer, R.string.look_close, R.string.look_same)
        return getString(words[Rates.quality(bitrate, w, h, fps, codec == Codec.H265)]) + " " + getString(R.string.mbps, bitrate / 1e6)
    }

    private fun summary(): String {
        val o = Session.output
        val (w, h) = o.shape.size(o.quality)
        return getString(R.string.summary, w, h, o.fps, clock(Session.clipLength), sizeText(bytes()))
    }

    private fun paintSize() { sizeLabel?.text = summary() }

    // ---- export ----------------------------------------------------------------------------

    private fun export() {
        val t = Session.track ?: return
        if (Exports.state is Exports.State.Running) { exportChanged(); return }
        pause()
        hideKeyboard()
        val o = Session.output
        var fps = o.fps
        var q = o.quality
        while (true) {
            val (w, h) = o.shape.size(q)
            if (VideoExporter.supported(w, h, fps)) break
            if (fps == 60) fps = 30 else if (q > 720) q = if (q > 1080) 1080 else 720 else break
        }
        if (q != o.quality || fps != o.fps) Session.setOutput(o.copy(quality = q, fps = fps))
        if (Environment.getExternalStorageDirectory().usableSpace < bytes() + 100_000_000L) {
            Exports.clear()
            showExport(Exports.State.Failed(R.string.error_disk_full))
            return
        }
        if (askToNotify { export() }) return
        val (w, h) = o.shape.size(q)
        val rate = bitrate()
        val codec = codec()
        val l = Session.look.let { it.copy(grain = it.grain * Rates.grain(rate, w, h, fps, codec == Codec.H265)) }
        Exports.start(this, VideoExporter(this, ExportSpec(
            t.pcm, t.analysis, l, TextArt.overlay(l, t.analysis.bpm), Session.clipStart, Session.clipLength, w, h, fps, t.title,
            codec, rate, Rates.sound(rate, t.pcm.rate),
        )))
    }

    private var afterAnswer: (() -> Unit)? = null

    /** Asks once, before the first long job, and does [next] after the answer, so that the notification shows from the start. */
    private fun askToNotify(next: () -> Unit): Boolean {
        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT < 33 || prefs.getBoolean("asked", false) || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return false
        prefs.edit().putBoolean("asked", true).apply()
        afterAnswer = next
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFY)
        return true
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<out String>, results: IntArray) {
        if (request == NOTIFY) afterAnswer?.also { afterAnswer = null }?.invoke()
    }

    // ---- making finished videos smaller -----------------------------------------------------

    private var reading = 0

    /** Lists the videos made here. Others can be picked with the phone's own file picker. */
    private fun chooseVideo() {
        if (Exports.state is Exports.State.Running) { exportChanged(); return }
        val mine = VideoFile.mine(this)
        if (mine.isEmpty()) { pickVideo(); return }
        val list = column()
        for (v in mine) list.addView(column(
            label(v.name, 15f, Kit.medium).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END },
            label(listOf(sizeText(v.bytes), clock(v.seconds)).joinToString(", "), 12.5f, Kit.regular, Kit.DIM).apply { setPadding(0, dp(4), 0, 0) },
        ).apply {
            background = rippled(null, dpf(6f))
            setPadding(dp(12), dp(11), dp(12), dp(11))
            minimumHeight = dp(48)
            setOnClickListener { readVideo(v.uri) }
        }, lp(MATCH, WRAP))
        val most = (resources.displayMetrics.heightPixels * 0.42f).toInt()
        val scroll = object : ScrollView(this) {
            override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(most, View.MeasureSpec.AT_MOST))
        }.apply { isVerticalScrollBarEnabled = false; addView(list) }
        sheet(scrim = true, column(
            label(getString(R.string.compress_which), 20f, Kit.bold),
            scroll.apply { layoutParams = lp(MATCH, WRAP, l = -dp(12), r = -dp(12), t = dp(12)) },
            secondary(R.string.compress_other) { pickVideo() }.apply { layoutParams = lp(MATCH, WRAP, t = dp(14)) },
        ))
    }

    private fun pickVideo() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*")
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(i, PICK_VIDEO) }
    }

    private fun readVideo(uri: Uri) {
        val turn = ++reading
        Thread {
            val v = VideoFile.read(this, uri)
            handler.post { if (turn == reading && !isDestroyed) if (v == null) refuse(R.string.error_video) else compressSheet(v) }
        }.start()
    }

    private fun refuse(message: Int) = sheet(scrim = true, column(
        label(getString(message), 16f),
        secondary(R.string.close) { sheetClose?.invoke() }.apply { layoutParams = lp(MATCH, WRAP, t = dp(20)) },
    ))

    private fun compressSheet(v: VideoFile) {
        val fast = Encoders.find(Codec.H265, v.width, v.height, v.fps) != null
        if (!fast && Encoders.find(Codec.H264, v.width, v.height, v.fps) == null) { refuse(R.string.error_video); return }
        val least = Rates.least(v.width, v.height, v.fps)
        val most = (v.bitrate * 0.85).toInt()
        if (most < least * 1.15) { refuse(R.string.already_small); return }
        var codec = if (fast) Codec.H265 else Codec.H264
        var level = 0.5f
        fun rate() = Rates.between(level, least, most)
        fun bytes() = Rates.bytes(rate(), v.soundRate, v.seconds)
        // Start at the usual quality if that is a saving, or else halfway
        val usual = Rates.bitrate(Rates.usual, v.width, v.height, v.fps)
        if (usual < most) level = (kotlin.math.ln(usual.toDouble() / least) / kotlin.math.ln(most.toDouble() / least)).toFloat().coerceIn(0f, 1f)
        val note = label("", 12.5f, Kit.regular, Kit.DIM)
        fun paint() { note.text = qualityNote(rate(), v.width, v.height, v.fps, codec) }
        val slider = SliderView(this, getString(R.string.new_size), level, { sizeText(bytes()) }) { level = it; paint() }
        val format = Segmented(this, listOf(getString(R.string.format_small), getString(R.string.format_all)), codec.ordinal) { codec = Codec.entries[it]; paint() }
        format.enabledAt = { it == 1 || fast }
        paint()
        sheet(scrim = true, column(
            label(getString(R.string.compress_video), 20f, Kit.bold),
            label(v.name, 14f, Kit.regular, 0xFFC6C6C8.toInt()).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.MIDDLE; layoutParams = lp(MATCH, WRAP, t = dp(8)) },
            label(getString(R.string.compress_now, sizeText(v.bytes), clock(v.seconds), v.width, v.height), 12.5f, Kit.regular, Kit.DIM).apply { layoutParams = lp(MATCH, WRAP, t = dp(4)) },
            slider.apply { layoutParams = lp(MATCH, WRAP, t = dp(22)) },
            note.apply { layoutParams = lp(MATCH, WRAP, t = dp(4)) },
            format.apply { layoutParams = lp(MATCH, WRAP, t = dp(18)) },
            label(getString(R.string.compress_keeps), 12.5f, Kit.regular, Kit.DIM).apply { layoutParams = lp(MATCH, WRAP, t = dp(14)) },
            row {
                addView(primary(R.string.compress) { compress(v, codec, rate(), bytes()) }, lp(0, WRAP, 1f, r = dp(10)))
                addView(secondary(R.string.cancel) { sheetClose?.invoke() }, lp(0, WRAP, 1f))
            }.apply { layoutParams = lp(MATCH, WRAP, t = dp(18)) },
        ))
    }

    private fun compress(v: VideoFile, codec: Codec, rate: Int, bytes: Long) {
        if (askToNotify { compress(v, codec, rate, bytes) }) return
        pause()
        sheetClose?.invoke()
        if (Environment.getExternalStorageDirectory().usableSpace < bytes + 100_000_000L) { refuse(R.string.error_disk_full); return }
        Exports.start(this, Compressor(this, v, codec, rate, getString(R.string.small_suffix)))
    }

    // ---- what went wrong the last time -------------------------------------------------------

    private var tellingPast = false

    /** If the app went down while nobody was looking, says so, why, and what can be done about it. */
    private fun tellPast() {
        val end = Past.ending ?: return
        if (tellingPast || !resumed || Exports.state !is Exports.State.Idle || Session.state is Session.State.Loading) return
        tellingPast = true
        val job = end.job
        val source = job?.source
        sheet(scrim = true, column {
            addView(label(getString(if (job != null) R.string.ended_job else R.string.ended_title), 20f, Kit.bold))
            if (job != null) addView(label(getString(R.string.ended_at, job.title, job.percent), 14f, Kit.regular, 0xFFC6C6C8.toInt()), lp(MATCH, WRAP, t = dp(8)))
            addView(label(getString(end.reason), 14f, Kit.regular, 0xFFC6C6C8.toInt()), lp(MATCH, WRAP, t = dp(8)))
            if (end.details.isNotEmpty()) {
                val copy = secondary(R.string.ended_copy) {}
                copy.setOnClickListener {
                    getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Dropframe", end.details))
                    copy.text = getString(R.string.ended_copied)
                }
                addView(copy, lp(MATCH, WRAP, t = dp(18)))
            }
            addView(row {
                if (source != null) addView(primary(R.string.start_again) { sheetClose?.invoke(); readVideo(source) }, lp(0, WRAP, 1f, r = dp(10)))
                addView(secondary(R.string.close) { sheetClose?.invoke() }, lp(0, WRAP, 1f))
            }, lp(MATCH, WRAP, t = dp(10)))
        }) { tellingPast = false; Past.told() }
    }

    private var working = false

    private fun exportChanged() {
        val s = Exports.state
        val now = s is Exports.State.Running
        if (now != working) { working = now; refreshClock(); stayAwake(); if (!now) askForPictures() }
        if (s is Exports.State.Idle) blacken(false)
        showExport(s)
    }

    private class ExportUi(val box: LinearLayout, val title: TextView, val detail: TextView, val bar: ProgressBar, val extra: LinearLayout, val buttons: LinearLayout) { var kind: String? = null }

    /** What a long job spends its time on, the slowest first. */
    private fun whereTimeGoes(): String {
        val s = Exports.shares
        if (s.isEmpty()) return ""
        return getString(R.string.time_goes, s.joinToString(", ") { (part, share) -> getString(part.label) + " " + getString(R.string.percent, share) })
    }

    /** Only touches the screen when there is something new. */
    private fun TextView.say(t: String) { if (text.toString() != t) text = t }

    private fun showExport(s: Exports.State) {
        if (s is Exports.State.Idle) { if (exportUi != null) sheetClose?.invoke(); return }
        val e = exportUi ?: run {
            val title = label("", 20f, Kit.bold)
            val detail = label("", 14f, Kit.regular, 0xFFC6C6C8.toInt())
            val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000
                progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(
                    rounded(Kit.LINE, dpf(3f)),
                    android.graphics.drawable.ClipDrawable(rounded(Kit.accent, dpf(3f)), Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL),
                )).apply { setId(0, android.R.id.background); setId(1, android.R.id.progress) }
            }
            val extra = column()
            val buttons = row()
            val box = column(title, detail.apply { layoutParams = lp(MATCH, WRAP, t = dp(8)) }, bar.apply { layoutParams = lp(MATCH, dp(6), t = dp(20)) }, extra, buttons.apply { layoutParams = lp(MATCH, WRAP, t = dp(12)) })
            sheet(scrim = true, box) { exportUi = null; if (Exports.state !is Exports.State.Running) Exports.clear() }
            ExportUi(box, title, detail, bar, extra, buttons).also { exportUi = it }
        }
        if (s is Exports.State.Running) {
            e.bar.progress = (s.progress * 1000).toInt()
            val left = WorkService.left(this, s.secondsLeft)
            val speed = if (s.speed > 0f) getString(R.string.speed, s.speed, s.average) + (if (s.dark > 0f) ", " + getString(R.string.speed_dark, s.dark) else "") else ""
            blackText?.say(listOf(getString(if (Exports.compressing) R.string.compressing else R.string.exporting), getString(R.string.percent, (s.progress * 100).toInt()), left).filter { it.isNotEmpty() }.joinToString("\n"))
            val rescued = if (s.rescues > 0) resources.getQuantityString(R.plurals.rescued, s.rescues, s.rescues) else ""
            val percent = getString(R.string.percent, (s.progress * 100).toInt())
            val lines = if (s.paused) listOf(percent, if (s.troubled) getString(R.string.troubled) else "", rescued, getString(R.string.paused_hint))
            else listOf(listOf(percent, left).filter { it.isNotEmpty() }.joinToString(", "), speed, whereTimeGoes(), rescued, WorkService.slowed(this), getString(R.string.export_hint))
            e.detail.say(lines.filter { it.isNotEmpty() }.joinToString("\n"))
        }
        val kind = s.javaClass.name + (s as? Exports.State.Running)?.paused
        if (e.kind == kind) return
        e.kind = kind
        stayAwake()
        e.buttons.removeAllViews()
        e.extra.removeAllViews()
        if (s !is Exports.State.Running) blackText?.text = getString(if (s is Exports.State.Done) R.string.export_done else R.string.export_failed)
        when (s) {
            is Exports.State.Running -> {
                e.title.text = getString(if (s.paused) R.string.paused else if (Exports.compressing) R.string.compressing else R.string.exporting)
                e.bar.visibility = View.VISIBLE
                if (!getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName))
                    e.extra.addView(secondary(R.string.allow_background) { askForBackground() }, lp(MATCH, WRAP, t = dp(16)))
                if (!s.paused) e.extra.addView(secondary(R.string.black_screen) { blacken(true) }, lp(MATCH, WRAP, t = dp(10)))
                e.buttons.addView(if (s.paused) primary(R.string.resume) { Exports.pause(false) } else secondary(R.string.pause) { Exports.pause(true) }, lp(0, WRAP, 1f, r = dp(10)))
                e.buttons.addView(secondary(R.string.cancel) { Exports.cancel(this) }, lp(0, WRAP, 1f))
            }
            is Exports.State.Done -> {
                e.title.text = getString(R.string.export_done)
                val r = s.result
                val sizes = if (r.before > 0) getString(R.string.size_change, sizeText(r.before), sizeText(r.bytes)) else getString(R.string.size_is, sizeText(r.bytes))
                e.detail.text = getString(R.string.saved_to) + "\n" + sizes + " " + getString(R.string.took, clock(s.took.toFloat()))
                e.bar.visibility = View.GONE
                e.buttons.addView(primary(R.string.watch) { open(s.result.uri) }, lp(0, WRAP, 1f, r = dp(10)))
                e.buttons.addView(secondary(R.string.share) { share(s.result.uri) }, lp(0, WRAP, 1f, r = dp(10)))
                e.buttons.addView(secondary(R.string.done) { sheetClose?.invoke() }, lp(0, WRAP, 1f))
            }
            is Exports.State.Failed -> {
                e.title.text = getString(R.string.export_failed)
                e.detail.text = getString(s.message)
                e.bar.visibility = View.GONE
                e.buttons.addView(secondary(R.string.done) { sheetClose?.invoke() }, lp(0, WRAP, 1f))
            }
            else -> Unit
        }
    }

    /** Without this, Samsung phones among others may put the app to sleep once the screen is off. */
    @SuppressLint("BatteryLife")
    private fun askForBackground() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        runCatching { startActivity(direct) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
    }

    // ---- a black screen that stays on --------------------------------------------------------

    private var blackView: View? = null
    private var blackText: TextView? = null
    private val goBlack = Runnable { blacken(true) }
    private val wander = object : Runnable {
        override fun run() {
            // Moves now and then, so that nothing burns into the screen
            val t = blackText ?: return
            t.translationX = (Math.random().toFloat() - 0.5f) * root.width * 0.4f
            t.translationY = (Math.random().toFloat() - 0.5f) * root.height * 0.6f
            handler.postDelayed(this, 30_000)
        }
    }

    /**
     * Phones slow down work a lot while the screen is off. So during a long job the screen stays on
     * as long as the app is open, and turns black by itself when nobody touches it.
     */
    private fun stayAwake() {
        handler.removeCallbacks(goBlack)
        val busy = working && (Exports.state as? Exports.State.Running)?.paused != true
        if (resumed && (busy || Session.state is Session.State.Loading)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            // Emulators, where the tests run, need much longer for everything
            if (busy && blackView == null) handler.postDelayed(goBlack, if (Encoders.emulator) 300_000 else 90_000)
        } else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onUserInteraction() { super.onUserInteraction(); if (working) stayAwake() }

    private fun blacken(on: Boolean) {
        if (on == (blackView != null) || on && !working) return
        window.attributes = window.attributes.apply { screenBrightness = if (on) 0.08f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.let {
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) it.hide(WindowInsets.Type.systemBars()) else it.show(WindowInsets.Type.systemBars())
        }
        handler.removeCallbacks(wander)
        if (on) {
            val text = label("", 22f, Kit.medium, 0xFFB4B4B8.toInt()).apply { gravity = Gravity.CENTER }
            val hint = label(getString(R.string.black_hint), 14f, Kit.regular, 0xFF8A8A8F.toInt()).apply { gravity = Gravity.CENTER; setPadding(dp(32), 0, dp(32), 0) }
            blackText = text
            blackView = FrameLayout(this).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                contentDescription = getString(R.string.black_hint)
                addView(text, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
                addView(hint, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { bottomMargin = dp(48) })
                setOnClickListener { blacken(false) }
            }.also { root.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)) }
            handler.postDelayed(wander, 30_000)
            showExport(Exports.state)
        } else {
            root.removeView(blackView)
            blackView = null
            blackText = null
        }
        stayAwake()
    }

    private fun open(uri: Uri) {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(i) }
    }

    private fun share(uri: Uri) {
        val i = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(Intent.createChooser(i, null)) }
    }

    // ---- sheets ----------------------------------------------------------------------------

    private fun sheet(scrim: Boolean, content: LinearLayout, onClosed: () -> Unit = {}) {
        sheetClose?.invoke()
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        content.apply {
            background = GradientDrawable().apply { setColor(Kit.PANEL); cornerRadii = floatArrayOf(dpf(12f), dpf(12f), dpf(12f), dpf(12f), 0f, 0f, 0f, 0f) }
            setPadding(dp(20), dp(22), dp(20), dp(20) + insetBottom)
            isClickable = true
        }
        val back = View(this).apply {
            if (scrim) setBackgroundColor(0xB3000000.toInt())
            contentDescription = getString(R.string.close)
            setOnClickListener { if (Exports.state !is Exports.State.Running) sheetClose?.invoke() }
        }
        sheets.addView(back, FrameLayout.LayoutParams(MATCH, MATCH))
        val p = FrameLayout.LayoutParams(if (wide) dp(440) else MATCH, WRAP, Gravity.BOTTOM or if (wide) Gravity.END else Gravity.CENTER_HORIZONTAL)
        sheets.addView(content, p)
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            content.translationY = dpf(60f)
            content.alpha = 0f
            content.animate().translationY(0f).alpha(1f).setDuration(180).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
        sheetClose = {
            sheetClose = null
            sheets.removeAllViews()
            onClosed()
        }
    }

    private fun hideKeyboard() {
        val v = currentFocus ?: return
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(v.windowToken, 0)
        v.clearFocus()
    }

    private companion object {
        const val PICK = 1
        const val NOTIFY = 2
        const val PICK_VIDEO = 3
        const val SHAPE_CHANGES = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or
            ActivityInfo.CONFIG_SCREEN_LAYOUT or ActivityInfo.CONFIG_DENSITY or ActivityInfo.CONFIG_FONT_SCALE
    }
}
