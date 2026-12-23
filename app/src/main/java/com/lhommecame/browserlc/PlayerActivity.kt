package com.lhommecame.browserlc

import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.SubtitleView

/**
 * Lecteur multimédia natif de BrowserLC (Media3 / ExoPlayer).
 * Reçoit une adresse (extra "url") ou un fichier local (data), avec en option
 * le titre, la page d'origine (Referer), l'agent utilisateur et les cookies.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : Activity() {

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_REFERER = "referer"
        const val EXTRA_UA = "ua"
        const val EXTRA_COOKIE = "cookie"
        const val EXTRA_ACCENT = "accent"
        const val EXTRA_TYPE = "type"
    }

    private val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f, 5f)

    private lateinit var prefs: SharedPreferences
    private lateinit var player: ExoPlayer
    private lateinit var root: FrameLayout
    private lateinit var surface: SurfaceView
    private lateinit var aspect: AspectRatioFrameLayout
    private lateinit var subtitles: SubtitleView
    private lateinit var overlay: FrameLayout
    private lateinit var playBtn: ImageView
    private lateinit var seek: SeekBar
    private lateinit var timeTv: TextView
    private lateinit var durTv: TextView
    private lateinit var speedBtn: TextView
    private lateinit var lockBtn: TextView
    private lateinit var unlockChip: TextView
    private lateinit var indicator: TextView
    private lateinit var spinner: ProgressBar

    private val handler = Handler(Looper.getMainLooper())
    private var accent = 0xFF7B2FF7.toInt()
    private var mediaKey = ""
    private var locked = false
    private var controlsVisible = true
    private var dragging = false
    private var inPip = false
    private var orientationSet = false
    private var brightness = -1f
    private var volumeF = 0f

    private val hideControls = Runnable { setControls(false) }
    private val hideIndicator = Runnable { indicator.visibility = View.GONE }
    private val hideUnlock = Runnable { unlockChip.visibility = View.GONE }
    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("browserlc", MODE_PRIVATE)
        accent = intent.getIntExtra(EXTRA_ACCENT, accent)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val urlExtra = intent.getStringExtra(EXTRA_URL)
        val uri: Uri? = intent.data ?: (if (urlExtra != null && urlExtra.isNotEmpty()) Uri.parse(urlExtra) else null)
        if (uri == null) {
            Toast.makeText(this, "Aucun média à lire", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        mediaKey = "pos_" + uri.toString().hashCode()

        buildUi(intent.getStringExtra(EXTRA_TITLE) ?: "")
        initPlayer(uri)
        hideBars()
    }

    // ---------- Interface ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(0xFFFFFFFF.toInt())
        t.gravity = Gravity.CENTER
        return t
    }

    private fun roundBg(color: Int, radiusDp: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radiusDp).toFloat()
        return g
    }

    private fun buildUi(title: String) {
        root = FrameLayout(this)
        root.setBackgroundColor(0xFF000000.toInt())

        surface = SurfaceView(this)
        aspect = AspectRatioFrameLayout(this)
        aspect.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        aspect.addView(surface, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(aspect, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))

        subtitles = SubtitleView(this)
        root.addView(subtitles, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Couche des gestes
        val touch = View(this)
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (locked) {
                    unlockChip.visibility = View.VISIBLE
                    handler.removeCallbacks(hideUnlock)
                    handler.postDelayed(hideUnlock, 2500)
                } else {
                    setControls(!controlsVisible)
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (locked) return true
                if (e.x < root.width / 2f) seekBy(-10000) else seekBy(10000)
                return true
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                if (locked || e1 == null) return false
                if (Math.abs(distanceY) < Math.abs(distanceX)) return false
                val delta = distanceY / root.height.toFloat()
                if (e1.x < root.width / 2f) changeBrightness(delta) else changeVolume(delta)
                return true
            }
        })
        touch.setOnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            true
        }
        root.addView(touch, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        spinner = ProgressBar(this)
        spinner.visibility = View.GONE
        root.addView(spinner, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))

        buildOverlay(title)
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        indicator = label("", 18f)
        indicator.background = roundBg(0xCC000000.toInt(), 16)
        indicator.setPadding(dp(18), dp(10), dp(18), dp(10))
        indicator.visibility = View.GONE
        root.addView(indicator, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.TOP).also { it.topMargin = dp(90) })

        unlockChip = label("🔓  Déverrouiller", 15f)
        unlockChip.background = roundBg(0xCC000000.toInt(), 22)
        unlockChip.setPadding(dp(18), dp(12), dp(18), dp(12))
        unlockChip.visibility = View.GONE
        unlockChip.setOnClickListener {
            locked = false
            unlockChip.visibility = View.GONE
            lockBtn.text = "🔒"
            setControls(true)
        }
        root.addView(unlockChip, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL or Gravity.START).also { it.leftMargin = dp(24) })

        setContentView(root)
    }

    private fun buildOverlay(title: String) {
        overlay = FrameLayout(this)

        // Barre du haut
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setBackgroundColor(0x99000000.toInt())
        top.setPadding(dp(8), dp(8), dp(8), dp(8))
        val back = label("←", 24f)
        back.setPadding(dp(12), dp(6), dp(12), dp(6))
        back.setOnClickListener { finish() }
        top.addView(back)
        val titleTv = label(title, 16f)
        titleTv.gravity = Gravity.CENTER_VERTICAL
        titleTv.maxLines = 1
        titleTv.ellipsize = android.text.TextUtils.TruncateAt.END
        top.addView(titleTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        fun topButton(text: String, action: () -> Unit): TextView {
            val b = label(text, 15f)
            b.setPadding(dp(11), dp(8), dp(11), dp(8))
            b.setOnClickListener {
                action()
                scheduleHide()
            }
            top.addView(b)
            return b
        }
        topButton("CC") { trackDialog(C.TRACK_TYPE_TEXT, "Sous-titres", true) }
        topButton("♪") { trackDialog(C.TRACK_TYPE_AUDIO, "Piste audio", false) }
        speedBtn = topButton("1x") { speedDialog() }
        topButton("↻") { rotate() }
        topButton("PiP") { enterPip() }
        overlay.addView(top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        // Boutons centraux
        val center = LinearLayout(this)
        center.orientation = LinearLayout.HORIZONTAL
        center.gravity = Gravity.CENTER
        fun roundButton(text: String, action: () -> Unit): TextView {
            val b = label(text, 16f)
            b.typeface = android.graphics.Typeface.DEFAULT_BOLD
            b.background = roundBg(0x66000000, 40)
            b.setOnClickListener {
                action()
                scheduleHide()
            }
            val lp = LinearLayout.LayoutParams(dp(60), dp(60))
            lp.setMargins(dp(22), 0, dp(22), 0)
            center.addView(b, lp)
            return b
        }
        roundButton("−10") { seekBy(-10000) }
        playBtn = ImageView(this)
        playBtn.setImageResource(R.drawable.ic_pause)
        playBtn.background = roundBg(0x88000000.toInt(), 44)
        playBtn.setPadding(dp(14), dp(14), dp(14), dp(14))
        playBtn.setOnClickListener {
            togglePlay()
            scheduleHide()
        }
        center.addView(playBtn, LinearLayout.LayoutParams(dp(88), dp(88)))
        roundButton("+10") { seekBy(10000) }
        overlay.addView(center, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        // Barre du bas
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        bottom.setBackgroundColor(0x99000000.toInt())
        bottom.setPadding(dp(14), dp(8), dp(8), dp(12))
        timeTv = label("0:00", 13f)
        bottom.addView(timeTv)
        seek = SeekBar(this)
        seek.max = 1000
        seek.progressTintList = ColorStateList.valueOf(accent)
        seek.thumbTintList = ColorStateList.valueOf(accent)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val d = player.duration
                    if (d > 0) timeTv.text = fmt(d * progress / 1000)
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                dragging = true
                handler.removeCallbacks(hideControls)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                dragging = false
                val d = player.duration
                if (d > 0 && sb != null) player.seekTo(d * sb.progress / 1000)
                scheduleHide()
            }
        })
        bottom.addView(seek, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        durTv = label("0:00", 13f)
        bottom.addView(durTv)
        lockBtn = label("🔒", 20f)
        lockBtn.setPadding(dp(14), dp(4), dp(10), dp(4))
        lockBtn.setOnClickListener {
            locked = true
            lockBtn.text = "🔓"
            setControls(false)
            unlockChip.visibility = View.VISIBLE
            handler.removeCallbacks(hideUnlock)
            handler.postDelayed(hideUnlock, 2500)
        }
        bottom.addView(lockBtn)
        overlay.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    // ---------- Lecteur ----------

    private fun initPlayer(uri: Uri) {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
        val ua = intent.getStringExtra(EXTRA_UA)
        if (ua != null && ua.isNotEmpty()) http.setUserAgent(ua)
        val headers = HashMap<String, String>()
        val referer = intent.getStringExtra(EXTRA_REFERER)
        if (referer != null && referer.isNotEmpty()) {
            headers["Referer"] = referer
            try {
                val r = Uri.parse(referer)
                if (r.scheme != null && r.host != null) headers["Origin"] = r.scheme + "://" + r.host
            } catch (e: Exception) {
                // ignoré
            }
        }
        val cookie = intent.getStringExtra(EXTRA_COOKIE)
        if (cookie != null && cookie.isNotEmpty()) headers["Cookie"] = cookie
        http.setDefaultRequestProperties(headers)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .build()
        player.setVideoSurfaceView(surface)

        val lower = uri.toString().lowercase()
        val b = MediaItem.Builder().setUri(uri)
        val hint = intent.getStringExtra(EXTRA_TYPE) ?: ""
        if (hint == "hls" || lower.contains(".m3u8")) {
            b.setMimeType(MimeTypes.APPLICATION_M3U8)
        } else if (hint == "dash" || lower.contains(".mpd")) {
            b.setMimeType(MimeTypes.APPLICATION_MPD)
        }

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playBtn.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
                if (isPlaying) scheduleHide()
            }

            override fun onPlaybackStateChanged(state: Int) {
                spinner.visibility = if (state == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                if (state == Player.STATE_ENDED) {
                    prefs.edit().remove(mediaKey).apply()
                    setControls(true)
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspect.setAspectRatio(videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height)
                    if (!orientationSet && videoSize.width >= videoSize.height) {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                subtitles.setCues(cueGroup.cues)
            }

            override fun onPlayerError(error: PlaybackException) {
                showError(error)
            }
        })

        val start = prefs.getLong(mediaKey, 0L)
        player.setMediaItem(b.build(), if (start > 5000L) start else 0L)
        val sp = prefs.getFloat("player_speed", 1f)
        player.setPlaybackSpeed(sp)
        speedBtn.text = speedLabel(sp) + "x"
        player.prepare()
        player.playWhenReady = true
    }

    private fun showError(error: PlaybackException) {
        val cause = error.cause
        var detail = error.errorCodeName
        if (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
            detail = "le serveur a répondu " + cause.responseCode
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Lecture impossible")
            .setMessage(
                "Ce média n'a pas pu être lu (" + detail + ").\n\n" +
                    "Le format n'est peut-être pas pris en charge par ton téléphone, ou le lien a expiré."
            )
            .setPositiveButton("Réessayer") { _, _ ->
                player.prepare()
                player.play()
            }
            .setNegativeButton("Fermer") { _, _ -> finish() }
            .show()
    }

    // ---------- Commandes ----------

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%d:%02d", m, sec)
    }

    private fun speedLabel(f: Float): String =
        if (f == f.toInt().toFloat()) f.toInt().toString() else f.toString().replace('.', ',')

    private fun togglePlay() {
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0)
            player.play()
        } else if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    private fun seekBy(deltaMs: Long) {
        val d = player.duration
        var t = player.currentPosition + deltaMs
        if (t < 0) t = 0
        if (d > 0 && t > d) t = d
        player.seekTo(t)
        showIndicator(if (deltaMs < 0) "⏪ 10 s" else "10 s ⏩")
    }

    private fun showIndicator(text: String) {
        indicator.text = text
        indicator.visibility = View.VISIBLE
        handler.removeCallbacks(hideIndicator)
        handler.postDelayed(hideIndicator, 800)
    }

    private fun changeBrightness(delta: Float) {
        val lp = window.attributes
        if (brightness < 0f) brightness = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
        brightness = (brightness + delta * 1.3f).coerceIn(0.02f, 1f)
        lp.screenBrightness = brightness
        window.attributes = lp
        showIndicator("Luminosité " + (brightness * 100).toInt() + " %")
    }

    private fun changeVolume(delta: Float) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (volumeF <= 0f) volumeF = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        volumeF = (volumeF + delta * max * 1.3f).coerceIn(0f, max.toFloat())
        am.setStreamVolume(AudioManager.STREAM_MUSIC, volumeF.toInt(), 0)
        showIndicator("Volume " + (volumeF * 100 / max).toInt() + " %")
    }

    private fun setControls(show: Boolean) {
        controlsVisible = show
        overlay.visibility = if (show && !locked && !inPip) View.VISIBLE else View.GONE
        handler.removeCallbacks(hideControls)
        if (show) scheduleHide()
    }

    private fun scheduleHide() {
        handler.removeCallbacks(hideControls)
        if (player.isPlaying && !dragging) handler.postDelayed(hideControls, 3500)
    }

    private fun updateProgress() {
        val d = player.duration
        if (d > 0 && !dragging) {
            seek.progress = (player.currentPosition * 1000 / d).toInt()
            seek.secondaryProgress = player.bufferedPercentage * 10
            timeTv.text = fmt(player.currentPosition)
            durTv.text = fmt(d)
        } else if (d <= 0 && !dragging) {
            timeTv.text = fmt(player.currentPosition)
            durTv.text = "direct"
        }
    }

    private fun speedDialog() {
        val names = Array(speeds.size) { speedLabel(speeds[it]) + "x" }
        var idx = 2
        val cs = player.playbackParameters.speed
        for (k in speeds.indices) {
            if (Math.abs(speeds[k] - cs) < 0.01f) idx = k
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Vitesse de lecture")
            .setSingleChoiceItems(names, idx) { d, i ->
                player.setPlaybackSpeed(speeds[i])
                speedBtn.text = names[i]
                prefs.edit().putFloat("player_speed", speeds[i]).apply()
                d.dismiss()
            }.show()
    }

    private fun trackDialog(type: Int, title: String, allowOff: Boolean) {
        val groups = ArrayList<Tracks.Group>()
        for (g in player.currentTracks.groups) {
            if (g.type == type) groups.add(g)
        }
        val names = ArrayList<String>()
        val refs = ArrayList<IntArray>()
        val groupIdx = ArrayList<Int>()
        if (allowOff) {
            names.add("Désactivés")
            refs.add(intArrayOf(-1, -1))
        }
        var checked = 0
        for (gi in groups.indices) {
            val g = groups[gi]
            for (i in 0 until g.length) {
                val f = g.getTrackFormat(i)
                val lang = f.language
                val lbl = f.label
                val n: String = if (lbl != null && lbl.isNotEmpty()) {
                    lbl
                } else if (lang != null && lang != "und") {
                    lang.uppercase()
                } else {
                    "Piste " + (names.size + 1)
                }
                if (g.isTrackSelected(i)) checked = names.size
                names.add(n)
                refs.add(intArrayOf(gi, i))
            }
        }
        if (groups.isEmpty()) {
            Toast.makeText(this, "Aucune piste disponible", Toast.LENGTH_SHORT).show()
            return
        }
        if (allowOff && player.trackSelectionParameters.disabledTrackTypes.contains(type)) checked = 0
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setSingleChoiceItems(names.toTypedArray(), checked) { d, which ->
                val r = refs[which]
                val b = player.trackSelectionParameters.buildUpon()
                if (r[0] < 0) {
                    b.setTrackTypeDisabled(type, true)
                } else {
                    b.clearOverridesOfType(type)
                    b.setTrackTypeDisabled(type, false)
                    b.addOverride(TrackSelectionOverride(groups[r[0]].mediaTrackGroup, r[1]))
                }
                player.trackSelectionParameters = b.build()
                d.dismiss()
            }.show()
    }

    private fun rotate() {
        orientationSet = true
        requestedOrientation =
            if (requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val vs = player.videoSize
            val ratio = if (vs.width > 0 && vs.height > 0) Rational(vs.width, vs.height) else Rational(16, 9)
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build())
        } catch (e: Exception) {
            Toast.makeText(this, "Image dans l'image indisponible", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- Cycle de vie ----------

    @Suppress("DEPRECATION")
    private fun hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val c = window.insetsController
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars())
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        setControls(!isInPictureInPictureMode)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (::player.isInitialized && player.isPlaying) enterPip()
    }

    override fun onStart() {
        super.onStart()
        if (::player.isInitialized) handler.post(ticker)
    }

    private fun savePos() {
        if (!::player.isInitialized) return
        val d = player.duration
        val pos = player.currentPosition
        if (d > 0 && pos > 5000L && pos < d - 8000L) {
            prefs.edit().putLong(mediaKey, pos).apply()
        } else {
            prefs.edit().remove(mediaKey).apply()
        }
    }

    override fun onPause() {
        savePos()
        if (::player.isInitialized && !inPip) player.pause()
        super.onPause()
    }

    override fun onStop() {
        handler.removeCallbacks(ticker)
        savePos()
        if (inPip) {
            if (::player.isInitialized) player.pause()
            finish()
        }
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::player.isInitialized) player.release()
        super.onDestroy()
    }
}
