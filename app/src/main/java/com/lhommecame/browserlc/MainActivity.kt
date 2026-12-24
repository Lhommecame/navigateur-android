package com.lhommecame.browserlc

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.RectF
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.format.Formatter
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import org.json.JSONObject
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

class MainActivity : Activity() {

    private class Palette(val name: String, val accent: Int)
    private class Site(val label: String, val url: String, val icon: Int)

    private class Tab {
        var web: WebView? = null
        var url: String = ""
        var title: String = ""
        var pending: String? = null
        var loading: Boolean = false
        var thumb: Bitmap? = null
        var priv: Boolean = false
        var mediaUrl: String? = null
        var mediaReferer: String? = null
        var mediaScore: Int = 0
        var mediaType: String = ""
        var blocked: Int = 0
        var popup: Boolean = false
    }

    private class MenuItem(val glyph: String, val label: String, val action: () -> Unit)

    private class DlItem(val id: Long, val name: String, val status: Int, val done: Long, val total: Long)

    private val palettes = listOf(
        Palette("Violet LC", 0xFF7B2FF7.toInt()),
        Palette("Cyan néon", 0xFF22D3EE.toInt()),
        Palette("Bleu", 0xFF3B82F6.toInt()),
        Palette("Vert", 0xFF22C55E.toInt()),
        Palette("Rouge", 0xFFEF4444.toInt()),
        Palette("Orange", 0xFFF59E0B.toInt()),
        Palette("Rose", 0xFFEC4899.toInt())
    )

    private val shortcuts = listOf(
        Site("Google", "https://www.google.com", R.drawable.sc_google),
        Site("YouTube", "https://m.youtube.com", R.drawable.sc_youtube),
        Site("TikTok", "https://www.tiktok.com", R.drawable.sc_tiktok),
        Site("WhatsApp", "https://web.whatsapp.com", R.drawable.sc_whatsapp),
        Site("Facebook", "https://m.facebook.com", R.drawable.sc_facebook),
        Site("X", "https://x.com", R.drawable.sc_x),
        Site("Amazon", "https://www.amazon.com", R.drawable.sc_amazon)
    )

    private val popular = listOf(
        Site("Wikipedia", "https://fr.wikipedia.org", R.drawable.pop_wiki),
        Site("France 24", "https://www.france24.com/fr/", R.drawable.pop_france24),
        Site("Netflix", "https://www.netflix.com", R.drawable.pop_netflix),
        Site("Play Store", "https://play.google.com/store", R.drawable.pop_play)
    )

    private val morePopular = listOf(
        Site("Instagram", "https://www.instagram.com", 0),
        Site("LinkedIn", "https://www.linkedin.com", 0),
        Site("Spotify", "https://open.spotify.com", 0),
        Site("GitHub", "https://github.com", 0)
    )

    private class Engine(val name: String, val url: String)

    private val engines = listOf(
        Engine("Google", "https://www.google.com/search?q="),
        Engine("Yahoo", "https://search.yahoo.com/search?p="),
        Engine("Bing", "https://www.bing.com/search?q="),
        Engine("DuckDuckGo", "https://duckduckgo.com/?q="),
        Engine("Ecosia", "https://www.ecosia.org/search?q="),
        Engine("Qwant", "https://www.qwant.com/?q="),
        Engine("Startpage", "https://www.startpage.com/sp/search?query="),
        Engine("Amazon", "https://www.amazon.com/s?k="),
        Engine("eBay", "https://www.ebay.com/sch/i.html?_nkw="),
        Engine("Wikipedia", "https://fr.wikipedia.org/w/index.php?search=")
    )

    companion object {
        private const val REQ_VOICE = 55
        private const val PRIV_PROFILE = "prive"
        private const val REQ_FILE = 56
        private const val REQ_STORAGE = 77

        private val BG = 0xFF020007.toInt()
        private val SEARCH_FILL = 0xFF0E0123.toInt()
        private val CARD_FILL = 0xFF14092E.toInt()
        private val CARD_STROKE = 0xFF2B1B5C.toInt()
        private val NAV_BG = 0xFF0C011C.toInt()
        private val NAV_STROKE = 0xFF2A1A52.toInt()
        private val WHITE = 0xFFF2EEFF.toInt()
        private val GRAY = 0xFFA9A3C0.toInt()
    }

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private lateinit var prefs: SharedPreferences
    private lateinit var root: FrameLayout

    // Couche navigateur
    private lateinit var browserLayer: LinearLayout
    private lateinit var urlField: EditText
    private lateinit var progress: ProgressBar
    private lateinit var webHolder: FrameLayout
    private lateinit var tabBtn: TextView
    private lateinit var tabPanel: FrameLayout
    private lateinit var tabList: ListView
    private lateinit var tabTitle: TextView
    private lateinit var tabFab: TextView
    private lateinit var topBar: LinearLayout
    private lateinit var findBar: LinearLayout
    private lateinit var findField: EditText
    private lateinit var findCount: TextView
    private val findButtons = ArrayList<TextView>()
    private var pageFullscreen = false
    private var managerPrivate = false
    private var jsCount = 0
    private var snifferInfo = "non installé"
    private val mediaLogLines = ArrayList<String>()
    private lateinit var mediaChip: TextView
    private lateinit var adBlock: AdBlocker
    private lateinit var shieldBtn: TextView
    private var heroView: HeroView? = null
    private var privWaves: WavesView? = null
    private lateinit var privLayer: FrameLayout
    private lateinit var privScroll: ScrollView
    private lateinit var privCol: LinearLayout
    private lateinit var privField: EditText
    private val homePulses = ArrayList<ObjectAnimator>()
    private val privPulses = ArrayList<ObjectAnimator>()
    private lateinit var dlPanel: LinearLayout
    private lateinit var dlList: ListView
    private lateinit var dlEmpty: TextView
    private var dlData: List<DlItem> = emptyList()
    private lateinit var sheetLayer: FrameLayout
    private lateinit var sheetScrim: View
    private lateinit var sheetPanel: FrameLayout
    private lateinit var sheetCol: LinearLayout
    private lateinit var tabModeActive: TextView
    private lateinit var tabModePrivate: TextView
    private val tabs = ArrayList<Tab>()
    private var cur = 0
    private var prevScreen = 0
    private val web: WebView get() = tabs[cur].web!!
    private lateinit var bottomBar: LinearLayout
    private lateinit var backBtn: TextView
    private lateinit var fwdBtn: TextView
    private lateinit var reloadBtn: TextView
    private val barButtons = ArrayList<TextView>()

    // Couche accueil / listes
    private lateinit var mainLayer: LinearLayout
    private lateinit var homeScroll: ScrollView
    private lateinit var homeCol: LinearLayout
    private lateinit var homeField: EditText
    private lateinit var shortcutBox: LinearLayout
    private lateinit var popBox: LinearLayout
    private lateinit var listPanel: LinearLayout
    private lateinit var listTitle: TextView
    private lateinit var listAction: TextView
    private lateinit var listView: ListView
    private lateinit var listEmpty: TextView
    private lateinit var nav: LinearLayout
    private val navIcons = ArrayList<ImageView>()
    private val navLabels = ArrayList<TextView>()
    private val navLines = ArrayList<View>()

    private var screen = 0 // 0 accueil, 1 historique, 2 favoris, 3 navigateur
    private var homeAccent = 0
    private var popExpanded = false
    private var loading = false
    private var desktop = false
    private lateinit var mobileUa: String
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private var pendingDl: Array<String?>? = null
    private var listData: List<List<String>> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("browserlc", MODE_PRIVATE)
        adBlock = AdBlocker(this)
        adBlock.load()
        adBlock.autoUpdateIfNeeded()
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        buildUi()
        setupBack()
        restoreTabs()
        applyTheme()
        val start = intent?.data?.toString()
        if (start != null) openUrl(start) else show(0)
    }

    // ================= Outils =================

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(w, h)

    private fun lpw(w: Int, h: Int, weight: Float) = LinearLayout.LayoutParams(w, h, weight)

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun accent(): Int = palettes[prefs.getInt("palette", 0).coerceIn(0, palettes.lastIndex)].accent

    private fun tv(text: CharSequence, size: Float, color: Int, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun img(res: Int): ImageView {
        val v = ImageView(this)
        v.setImageResource(res)
        return v
    }

    private fun rounded(fill: Int, radiusDp: Int, strokeDp: Int, stroke: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(radiusDp).toFloat()
        if (strokeDp > 0) g.setStroke(dp(strokeDp), stroke)
        return g
    }

    private fun clean(s: String): String = s.replace('\t', ' ').replace('\n', ' ')

    private fun loadList(key: String): MutableList<List<String>> {
        val raw = prefs.getString(key, "") ?: ""
        return raw.split("\n").filter { it.isNotBlank() }.map { it.split("\t") }.toMutableList()
    }

    private fun saveList(key: String, l: List<List<String>>) {
        prefs.edit().putString(key, l.joinToString("\n") { it.joinToString("\t") }).apply()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(root.windowToken, 0)
        root.requestFocus()
    }

    // ================= Construction de l'interface =================

    private fun buildUi() {
        root = FrameLayout(this)
        root.isFocusableInTouchMode = true
        buildBrowserLayer()
        buildMainLayer()
        root.addView(mainLayer, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(browserLayer, FrameLayout.LayoutParams(MATCH, MATCH))
        mediaChip = tv("►  Lire", 15f, 0xFFFFFFFF.toInt(), true)
        mediaChip.gravity = Gravity.CENTER
        mediaChip.setPadding(dp(18), dp(12), dp(18), dp(12))
        mediaChip.visibility = View.GONE
        mediaChip.setOnClickListener { playCurrentMedia() }
        val chipLp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END)
        chipLp.setMargins(0, 0, dp(16), dp(72))
        root.addView(mediaChip, chipLp)
        buildSheet()
        root.addView(sheetLayer, FrameLayout.LayoutParams(MATCH, MATCH))

        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(
                    WindowInsets.Type.systemBars() or
                        WindowInsets.Type.displayCutout() or
                        WindowInsets.Type.ime()
                )
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            } else insets
        }
        setContentView(root)
        root.requestFocus()
    }

    private fun buildBrowserLayer() {
        browserLayer = LinearLayout(this)
        browserLayer.orientation = LinearLayout.VERTICAL

        urlField = EditText(this)
        urlField.setSingleLine()
        urlField.hint = "Rechercher ou saisir une adresse"
        urlField.textSize = 15f
        urlField.imeOptions = EditorInfo.IME_ACTION_GO
        urlField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        urlField.setPadding(dp(16), 0, dp(16), 0)
        urlField.setSelectAllOnFocus(true)
        urlField.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER)
            ) {
                openUrl(urlField.text.toString())
                true
            } else false
        }

        topBar = LinearLayout(this)
        topBar.orientation = LinearLayout.HORIZONTAL
        topBar.gravity = Gravity.CENTER_VERTICAL
        topBar.setPadding(dp(8), dp(6), dp(8), dp(6))
        topBar.addView(urlField, lpw(0, dp(44), 1f))
        shieldBtn = tv("⊘ 0", 13f, GRAY, true)
        shieldBtn.gravity = Gravity.CENTER
        shieldBtn.setPadding(dp(10), 0, dp(4), 0)
        shieldBtn.setOnClickListener { openAdDashboard() }
        topBar.addView(shieldBtn, lp(WRAP, dp(44)))

        findBar = LinearLayout(this)
        findBar.orientation = LinearLayout.HORIZONTAL
        findBar.gravity = Gravity.CENTER_VERTICAL
        findBar.setPadding(dp(12), dp(2), dp(4), dp(2))
        findBar.visibility = View.GONE
        findField = EditText(this)
        findField.setSingleLine()
        findField.hint = "Rechercher dans la page"
        findField.textSize = 15f
        findField.imeOptions = EditorInfo.IME_ACTION_SEARCH
        findField.setOnEditorActionListener { _, _, _ ->
            web.findAllAsync(findField.text.toString())
            true
        }
        findBar.addView(findField, lpw(0, dp(44), 1f))
        findCount = tv("", 13f, GRAY, false)
        findCount.setPadding(dp(6), 0, dp(6), 0)
        findBar.addView(findCount, lp(WRAP, WRAP))
        addFindButton("▲") { web.findNext(false) }
        addFindButton("▼") { web.findNext(true) }
        addFindButton("✕") { closeFind() }

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        progress.visibility = View.INVISIBLE

        webHolder = FrameLayout(this)

        val swipeBar = SwipeUpLayout(this)
        swipeBar.onSwipeUp = { showSheet() }
        bottomBar = swipeBar
        bottomBar.orientation = LinearLayout.HORIZONTAL
        backBtn = makeButton("‹") { if (web.canGoBack()) web.goBack() }
        fwdBtn = makeButton("›") { if (web.canGoForward()) web.goForward() }
        reloadBtn = makeButton("↻") { if (loading) web.stopLoading() else web.reload() }
        makeButton("⌂") { show(0) }

        val tabCell = FrameLayout(this)
        tabBtn = TextView(this)
        tabBtn.gravity = Gravity.CENTER
        tabBtn.textSize = 14f
        tabBtn.typeface = Typeface.DEFAULT_BOLD
        tabBtn.text = "1"
        tabBtn.setOnClickListener { openTabManager() }
        tabCell.addView(tabBtn, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        bottomBar.addView(tabCell, lpw(0, dp(48), 1f))

        makeButton("⋮") { showMenu() }

        browserLayer.addView(topBar, lp(MATCH, WRAP))
        browserLayer.addView(findBar, lp(MATCH, WRAP))
        browserLayer.addView(progress, lp(MATCH, dp(3)))
        browserLayer.addView(webHolder, lpw(MATCH, 0, 1f))
        browserLayer.addView(bottomBar, lp(MATCH, WRAP))
    }

    private fun addFindButton(label: String, action: () -> Unit) {
        val b = tv(label, 18f, WHITE, true)
        b.gravity = Gravity.CENTER
        b.setOnClickListener { action() }
        findButtons.add(b)
        findBar.addView(b, lp(dp(40), dp(44)))
    }

    private fun makeButton(label: String, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = label
        b.textSize = 26f
        b.gravity = Gravity.CENTER
        b.setOnClickListener { onClick() }
        barButtons.add(b)
        bottomBar.addView(b, lpw(0, dp(48), 1f))
        return b
    }

    private fun buildMainLayer() {
        mainLayer = LinearLayout(this)
        mainLayer.orientation = LinearLayout.VERTICAL

        val content = FrameLayout(this)

        homeScroll = ScrollView(this)
        homeScroll.isVerticalScrollBarEnabled = false
        homeScroll.overScrollMode = View.OVER_SCROLL_NEVER
        homeCol = LinearLayout(this)
        homeCol.orientation = LinearLayout.VERTICAL
        homeScroll.addView(homeCol, ViewGroup.LayoutParams(MATCH, WRAP))
        content.addView(homeScroll, FrameLayout.LayoutParams(MATCH, MATCH))

        buildListPanel()
        content.addView(listPanel, FrameLayout.LayoutParams(MATCH, MATCH))

        buildTabPanel()
        content.addView(tabPanel, FrameLayout.LayoutParams(MATCH, MATCH))

        buildPrivLayer()
        content.addView(privLayer, FrameLayout.LayoutParams(MATCH, MATCH))
        buildDownloadsPanel()
        content.addView(dlPanel, FrameLayout.LayoutParams(MATCH, MATCH))

        mainLayer.addView(content, lpw(MATCH, 0, 1f))
        buildNav()
        mainLayer.addView(nav, lp(MATCH, WRAP))
    }

    // ---------- Écran d'accueil ----------

    private fun buildHome() {
        val acc = accent()
        for (a in homePulses) a.cancel()
        homePulses.clear()
        homeCol.removeAllViews()

        // En-tête
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(16), dp(14), dp(10), 0)
        val logo = img(R.drawable.img_logo)
        logo.colorFilter = hueFilter(acc)
        header.addView(logo, lp(dp(56), dp(34)))
        pulse(logo, 1.08f, 1600, homePulses)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val title = SpannableStringBuilder("Browser")
        val start = title.length
        title.append("LC")
        title.setSpan(ForegroundColorSpan(acc), start, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        col.addView(tv(title, 24f, WHITE, true))
        col.addView(tv("Navigue. Explore. Sans limites.", 13f, GRAY, false))
        val colLp = lpw(0, WRAP, 1f)
        colLp.leftMargin = dp(10)
        header.addView(col, colLp)

        val moon = img(R.drawable.ic_moon)
        moon.setPadding(dp(8), dp(8), dp(8), dp(8))
        moon.setOnClickListener { cycleMode() }
        header.addView(moon, lp(dp(44), dp(44)))

        val dots = img(R.drawable.ic_dots)
        dots.setPadding(dp(8), dp(8), dp(8), dp(8))
        dots.setOnClickListener { showMenu() }
        header.addView(dots, lp(dp(40), dp(44)))
        homeCol.addView(header, lp(MATCH, WRAP))

        // Image principale animée
        val baseBmp = BitmapFactory.decodeResource(resources, R.drawable.img_hero)
        val glowBmp = BitmapFactory.decodeResource(resources, R.drawable.img_glow)
        val hv = HeroView(this, baseBmp, glowBmp, RectF(190f, 60f, 640f, 340f), hueDelta(acc), acc)
        heroView = hv
        val heroLp = lp(MATCH, WRAP)
        heroLp.topMargin = -dp(24)
        homeCol.addView(hv, heroLp)

        // Barre de recherche
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = rounded(SEARCH_FILL, 28, 2, acc)
        bar.setPadding(dp(18), 0, dp(14), 0)
        bar.addView(img(R.drawable.ic_search), lp(dp(22), dp(22)))

        homeField = EditText(this)
        homeField.background = null
        homeField.setSingleLine()
        homeField.hint = "Rechercher ou saisir une adresse…"
        homeField.textSize = 16f
        homeField.setTextColor(WHITE)
        homeField.setHintTextColor(GRAY)
        homeField.imeOptions = EditorInfo.IME_ACTION_GO
        homeField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        homeField.setPadding(dp(12), 0, dp(8), 0)
        homeField.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER)
            ) {
                val q = homeField.text.toString()
                homeField.setText("")
                openUrl(q)
                true
            } else false
        }
        bar.addView(homeField, lpw(0, MATCH, 1f))

        val mic = img(R.drawable.ic_mic)
        mic.setPadding(dp(4), dp(4), dp(4), dp(4))
        mic.setOnClickListener { startVoice() }
        bar.addView(mic, lp(dp(32), dp(32)))
        val barLp = lp(MATCH, dp(56))
        barLp.setMargins(dp(16), 0, dp(16), dp(22))
        homeCol.addView(bar, barLp)

        // Raccourcis
        shortcutBox = LinearLayout(this)
        shortcutBox.orientation = LinearLayout.VERTICAL
        shortcutBox.setPadding(dp(10), 0, dp(10), 0)
        homeCol.addView(shortcutBox, lp(MATCH, WRAP))
        fillShortcuts()

        // Carte "Naviguez plus rapidement"
        val card = LinearLayout(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.background = rounded(CARD_FILL, 22, 1, CARD_STROKE)
        card.setPadding(dp(16), dp(14), dp(14), dp(14))
        card.addView(img(R.drawable.img_rocket), lp(dp(46), dp(48)))
        val divider = View(this)
        divider.setBackgroundColor(CARD_STROKE)
        val divLp = lp(dp(1), dp(56))
        divLp.setMargins(dp(14), 0, dp(14), 0)
        card.addView(divider, divLp)
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.addView(tv("Naviguez plus rapidement", 16f, WHITE, true))
        texts.addView(tv("BrowserLC est optimisé pour une navigation fluide et sécurisée.", 12f, GRAY, false))
        card.addView(texts, lpw(0, WRAP, 1f))
        val btn = tv("Découvrir →", 14f, 0xFFFFFFFF.toInt(), true)
        btn.gravity = Gravity.CENTER
        btn.background = rounded(acc, 22, 0, 0)
        btn.setPadding(dp(14), dp(10), dp(14), dp(10))
        btn.setOnClickListener { about() }
        val btnLp = lp(WRAP, WRAP)
        btnLp.leftMargin = dp(8)
        card.addView(btn, btnLp)
        val cardLp = lp(MATCH, WRAP)
        cardLp.setMargins(dp(14), dp(4), dp(14), dp(22))
        homeCol.addView(card, cardLp)

        // Sites populaires
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(18), 0, dp(18), dp(8))
        head.addView(img(R.drawable.ic_fire), lp(dp(18), dp(22)))
        val popTitle = tv("Sites populaires", 19f, WHITE, true)
        val popTitleLp = lpw(0, WRAP, 1f)
        popTitleLp.leftMargin = dp(10)
        head.addView(popTitle, popTitleLp)
        val more = tv(if (popExpanded) "Voir moins ‹" else "Voir plus ›", 14f, acc, true)
        more.setOnClickListener {
            popExpanded = !popExpanded
            more.text = if (popExpanded) "Voir moins ‹" else "Voir plus ›"
            fillPopular()
        }
        head.addView(more, lp(WRAP, WRAP))
        homeCol.addView(head, lp(MATCH, WRAP))

        popBox = LinearLayout(this)
        popBox.orientation = LinearLayout.VERTICAL
        popBox.setPadding(dp(11), 0, dp(11), dp(28))
        homeCol.addView(popBox, lp(MATCH, WRAP))
        fillPopular()
    }

    private fun letterTile(label: String, sizeDp: Int): FrameLayout {
        val f = FrameLayout(this)
        f.background = rounded(0xFF140A2B.toInt(), 22, 1, 0xFF4B2E8A.toInt())
        val letter = tv(label.take(1).uppercase(), (sizeDp / 2.4f), WHITE, true)
        letter.gravity = Gravity.CENTER
        f.addView(letter, FrameLayout.LayoutParams(MATCH, MATCH))
        return f
    }

    private fun shortcutCell(label: String, url: String, icon: Int, custom: Boolean): View {
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        val tile: View = if (icon != 0) img(icon) else letterTile(label, 68)
        cell.addView(tile, lp(dp(68), dp(68)))
        val t = tv(label, 14f, WHITE, false)
        t.gravity = Gravity.CENTER
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(dp(4), dp(6), dp(4), 0)
        cell.addView(t, lp(MATCH, WRAP))
        cell.setOnClickListener { openUrl(url) }
        if (custom) {
            cell.setOnLongClickListener {
                confirm("Supprimer le raccourci « $label » ?") { deleteCustom(url) }
                true
            }
        }
        return cell
    }

    private fun addCell(): View {
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        val tile = FrameLayout(this)
        tile.background = rounded(0xFF2A1466.toInt(), 22, 0, 0)
        val plus = tv("+", 34f, 0xFFFFFFFF.toInt(), false)
        plus.gravity = Gravity.CENTER
        tile.addView(plus, FrameLayout.LayoutParams(MATCH, MATCH))
        cell.addView(tile, lp(dp(68), dp(68)))
        val t = tv("Ajouter", 14f, WHITE, false)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(4), dp(6), dp(4), 0)
        cell.addView(t, lp(MATCH, WRAP))
        cell.setOnClickListener { addShortcutDialog() }
        return cell
    }

    private fun fillShortcuts() {
        shortcutBox.removeAllViews()
        val items = ArrayList<View>()
        for (s in shortcuts) items.add(shortcutCell(s.label, s.url, s.icon, false))
        for (c in loadList("custom")) {
            if (c.size >= 2) items.add(shortcutCell(c[1], c[0], 0, true))
        }
        items.add(addCell())
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (j in 0 until 4) {
                val cell: View = if (i + j < items.size) items[i + j] else View(this)
                row.addView(cell, lpw(0, WRAP, 1f))
            }
            val rowLp = lp(MATCH, WRAP)
            rowLp.bottomMargin = dp(14)
            shortcutBox.addView(row, rowLp)
            i += 4
        }
    }

    private fun popularCell(s: Site): View {
        val v: View
        if (s.icon != 0) {
            val im = img(s.icon)
            im.adjustViewBounds = true
            v = im
        } else {
            val f = FrameLayout(this)
            f.background = rounded(0xFF150A2E.toInt(), 22, 1, CARD_STROKE)
            val letter = tv(s.label.take(1).uppercase(), 30f, WHITE, true)
            letter.gravity = Gravity.CENTER_HORIZONTAL
            letter.setPadding(0, dp(14), 0, 0)
            f.addView(letter, FrameLayout.LayoutParams(MATCH, MATCH))
            val name = tv(s.label, 13f, WHITE, false)
            name.gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            name.maxLines = 1
            name.setPadding(dp(2), 0, dp(2), dp(10))
            f.addView(name, FrameLayout.LayoutParams(MATCH, MATCH))
            v = f
        }
        v.setOnClickListener { openUrl(s.url) }
        return v
    }

    private fun fillPopular() {
        popBox.removeAllViews()
        val all = ArrayList<Site>(popular)
        if (popExpanded) all.addAll(morePopular)
        var i = 0
        while (i < all.size) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (j in 0 until 4) {
                val cellLp = lpw(0, WRAP, 1f)
                cellLp.setMargins(dp(3), dp(3), dp(3), dp(3))
                if (i + j < all.size) {
                    val s = all[i + j]
                    if (s.icon == 0) cellLp.height = dp(88)
                    row.addView(popularCell(s), cellLp)
                } else {
                    row.addView(View(this), cellLp)
                }
            }
            popBox.addView(row, lp(MATCH, WRAP))
            i += 4
        }
    }

    private fun addShortcutDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val nameField = EditText(this)
        nameField.hint = "Nom"
        nameField.setSingleLine()
        val urlF = EditText(this)
        urlF.hint = "Adresse (ex : monsite.com)"
        urlF.setSingleLine()
        urlF.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        box.addView(nameField, lp(MATCH, WRAP))
        box.addView(urlF, lp(MATCH, WRAP))
        dialogBuilder().setTitle("Ajouter un raccourci").setView(box)
            .setPositiveButton("Ajouter") { _, _ ->
                val raw = urlF.text.toString().trim()
                if (raw.isEmpty()) {
                    toast("Adresse vide")
                } else {
                    val url = toUrl(raw)
                    var name = nameField.text.toString().trim()
                    if (name.isEmpty()) name = Uri.parse(url).host ?: raw
                    val l = loadList("custom")
                    l.add(listOf(clean(url), clean(name)))
                    saveList("custom", l)
                    fillShortcuts()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun deleteCustom(url: String) {
        val l = loadList("custom")
        l.removeAll { it.isNotEmpty() && it[0] == url }
        saveList("custom", l)
        fillShortcuts()
    }

    // ---------- Barre du bas ----------

    private fun buildNav() {
        val swipeNav = SwipeUpLayout(this)
        swipeNav.onSwipeUp = { showSheet() }
        nav = swipeNav
        nav.orientation = LinearLayout.HORIZONTAL
        val r = dp(24).toFloat()
        val g = GradientDrawable()
        g.setColor(NAV_BG)
        g.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        g.setStroke(dp(1), NAV_STROKE)
        nav.background = g
        nav.setPadding(dp(4), dp(4), dp(4), 0)

        val labels = arrayOf("Accueil", "Historique", "Favoris", "Téléchargements", "Paramètres")
        val icons = intArrayOf(
            R.drawable.nav_home, R.drawable.nav_history, R.drawable.nav_fav,
            R.drawable.nav_dl, R.drawable.nav_set
        )
        for (i in labels.indices) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.setPadding(0, dp(10), 0, dp(8))
            val ic = img(icons[i])
            cell.addView(ic, lp(dp(26), dp(26)))
            val lb = tv(labels[i], 10f, GRAY, false)
            lb.gravity = Gravity.CENTER
            lb.maxLines = 1
            lb.setPadding(0, dp(4), 0, 0)
            cell.addView(lb, lp(WRAP, WRAP))
            val line = View(this)
            val lineLp = lp(dp(26), dp(2))
            lineLp.topMargin = dp(5)
            cell.addView(line, lineLp)
            navIcons.add(ic)
            navLabels.add(lb)
            navLines.add(line)
            cell.setOnClickListener {
                when (i) {
                    0 -> show(0)
                    1 -> show(1)
                    2 -> show(2)
                    3 -> openDownloads()
                    else -> showMenu()
                }
            }
            nav.addView(cell, lpw(0, WRAP, 1f))
        }
    }

    private fun updateNav() {
        val sel = when (screen) {
            0 -> 0
            1 -> 1
            2 -> 2
            5 -> 3
            else -> -1
        }
        val acc = accent()
        for (i in navIcons.indices) {
            val color = if (i == sel) acc else 0xFFD9D4EA.toInt()
            navIcons[i].setColorFilter(color)
            navLabels[i].setTextColor(color)
            navLines[i].setBackgroundColor(acc)
            navLines[i].visibility = if (i == sel) View.VISIBLE else View.INVISIBLE
        }
    }

    // ---------- Historique et favoris ----------

    private fun makeRow(): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.VERTICAL
        row.setPadding(dp(18), dp(12), dp(18), dp(12))
        val t = tv("", 16f, WHITE, false)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        val u = tv("", 12f, GRAY, false)
        u.maxLines = 1
        u.ellipsize = TextUtils.TruncateAt.END
        row.addView(t)
        row.addView(u)
        return row
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount(): Int = listData.size
        override fun getItem(position: Int): Any = listData[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? LinearLayout) ?: makeRow()
            val rec = listData[position]
            val title = if (rec.size > 1 && rec[1].isNotBlank()) rec[1] else rec[0]
            (row.getChildAt(0) as TextView).text = title
            (row.getChildAt(1) as TextView).text = rec[0]
            return row
        }
    }

    private fun buildListPanel() {
        listPanel = LinearLayout(this)
        listPanel.orientation = LinearLayout.VERTICAL

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(18), dp(18), dp(18), dp(10))
        listTitle = tv("", 24f, WHITE, true)
        head.addView(listTitle, lpw(0, WRAP, 1f))
        listAction = tv("", 15f, accent(), true)
        listAction.setPadding(dp(8), dp(8), dp(8), dp(8))
        listAction.setOnClickListener {
            if (screen == 1) {
                confirm("Effacer tout l'historique ?") { clearHistory() }
            } else {
                confirm("Vider tous les favoris ?") {
                    saveList("favs", emptyList())
                    refreshList()
                }
            }
        }
        head.addView(listAction, lp(WRAP, WRAP))
        listPanel.addView(head, lp(MATCH, WRAP))

        listEmpty = tv("Aucun élément", 15f, GRAY, false)
        listEmpty.setPadding(dp(18), dp(24), dp(18), 0)
        listPanel.addView(listEmpty, lp(MATCH, WRAP))

        listView = ListView(this)
        listView.divider = ColorDrawable(0x22FFFFFF)
        listView.dividerHeight = 1
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, pos, _ ->
            if (pos in listData.indices) openUrl(listData[pos][0])
        }
        listView.setOnItemLongClickListener { _, _, pos, _ ->
            confirm("Supprimer cet élément ?") { deleteListItem(pos) }
            true
        }
        listPanel.addView(listView, lpw(MATCH, 0, 1f))
    }

    private fun refreshList() {
        listData = loadList(if (screen == 1) "history" else "favs")
        listTitle.text = if (screen == 1) "Historique" else "Favoris"
        listAction.text = if (screen == 1) "Effacer" else "Vider"
        listAction.setTextColor(accent())
        listEmpty.visibility = if (listData.isEmpty()) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
    }

    private fun deleteListItem(pos: Int) {
        val key = if (screen == 1) "history" else "favs"
        val l = loadList(key)
        if (pos in l.indices) {
            l.removeAt(pos)
            saveList(key, l)
        }
        refreshList()
    }

    private fun addHistory(url: String?, title: String?) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return
        val l = loadList("history")
        l.removeAll { it.isNotEmpty() && it[0] == url }
        l.add(0, listOf(clean(url), clean(title ?: url), System.currentTimeMillis().toString()))
        while (l.size > 200) l.removeAt(l.size - 1)
        saveList("history", l)
    }

    private fun clearHistory() {
        saveList("history", emptyList())
        if (screen == 1) refreshList()
        toast("Historique effacé")
    }

    private fun isFav(): Boolean {
        val u = web.url ?: return false
        return loadList("favs").any { it.isNotEmpty() && it[0] == u }
    }

    private fun toggleFav() {
        val u = web.url ?: return
        val l = loadList("favs")
        if (l.any { it.isNotEmpty() && it[0] == u }) {
            l.removeAll { it.isNotEmpty() && it[0] == u }
            toast("Retiré des favoris")
        } else {
            l.add(0, listOf(clean(u), clean(web.title ?: u)))
            toast("Ajouté aux favoris")
        }
        saveList("favs", l)
    }

    // ================= Écrans =================

    private fun show(s: Int) {
        if (s != 3 && pageFullscreen) setPageFullscreen(false)
        screen = s
        browserLayer.visibility = if (s == 3) View.VISIBLE else View.GONE
        mainLayer.visibility = if (s == 3) View.GONE else View.VISIBLE
        homeScroll.visibility = if (s == 0 && !isPrivHome()) View.VISIBLE else View.GONE
        privLayer.visibility = if (s == 0 && isPrivHome()) View.VISIBLE else View.GONE
        listPanel.visibility = if (s == 1 || s == 2) View.VISIBLE else View.GONE
        tabPanel.visibility = if (s == 4) View.VISIBLE else View.GONE
        dlPanel.visibility = if (s == 5) View.VISIBLE else View.GONE
        if (s == 1 || s == 2) refreshList()
        if (s == 4) refreshTabs()
        if (s == 5) startDlPolling() else stopDlPolling()
        updateNav()
        applyBars()
        updateSecure()
        updateMediaChip()
    }

    private fun toUrl(input: String): String {
        val s = input.trim()
        if (s.isEmpty()) return "https://duckduckgo.com/"
        if (s.startsWith("http://") || s.startsWith("https://")) return s
        val looksLikeHost = !s.contains(" ") && s.contains(".")
        return if (looksLikeHost) "https://$s" else searchBase() + Uri.encode(s)
    }

    private fun openUrl(raw: String) {
        val url = toUrl(raw)
        val host = Uri.parse(url).host ?: ""
        if (host == "web.whatsapp.com" && !desktop) setDesktop(true)
        tabs[cur].url = url
        web.loadUrl(url)
        hideKeyboard()
        show(3)
    }

    // ================= Animations et mode privé =================

    private fun isPrivHome(): Boolean = cur in tabs.indices && tabs[cur].priv

    private fun hueDelta(acc: Int): Float {
        val a = FloatArray(3)
        Color.colorToHSV(acc, a)
        val b = FloatArray(3)
        Color.colorToHSV(0xFF7B2FF7.toInt(), b)
        return a[0] - b[0]
    }

    private fun hueFilter(acc: Int): ColorMatrixColorFilter = ColorMatrixColorFilter(Hue.matrix(hueDelta(acc)))

    private fun pulse(v: View, to: Float, ms: Long, list: ArrayList<ObjectAnimator>) {
        val a = ObjectAnimator.ofPropertyValuesHolder(
            v,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, to),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, to)
        )
        a.duration = ms
        a.repeatCount = ValueAnimator.INFINITE
        a.repeatMode = ValueAnimator.REVERSE
        a.start()
        list.add(a)
    }

    private fun pauseAnims() {
        heroView?.pauseAnim()
        privWaves?.pauseAnim()
        for (a in homePulses) if (a.isRunning) a.pause()
        for (a in privPulses) if (a.isRunning) a.pause()
    }

    private fun resumeAnims() {
        heroView?.startAnim()
        privWaves?.startAnim()
        for (a in homePulses) if (a.isPaused) a.resume()
        for (a in privPulses) if (a.isPaused) a.resume()
    }

    private fun buildPrivLayer() {
        privLayer = FrameLayout(this)
        privScroll = ScrollView(this)
        privScroll.isVerticalScrollBarEnabled = false
        privScroll.overScrollMode = View.OVER_SCROLL_NEVER
        privCol = LinearLayout(this)
        privCol.orientation = LinearLayout.VERTICAL
        privScroll.addView(privCol, ViewGroup.LayoutParams(MATCH, WRAP))
    }

    private fun buildPrivHome() {
        val acc = accent()
        val dim = (acc and 0x00FFFFFF) or 0x99000000.toInt()
        for (a in privPulses) a.cancel()
        privPulses.clear()
        privLayer.removeAllViews()
        val waves = WavesView(this, acc)
        privWaves = waves
        privLayer.addView(waves, FrameLayout.LayoutParams(MATCH, MATCH))
        privLayer.addView(privScroll, FrameLayout.LayoutParams(MATCH, MATCH))
        privCol.removeAllViews()
        val hue = hueFilter(acc)

        // En-tête
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(16), dp(14), dp(10), 0)
        val logo = img(R.drawable.img_logo)
        logo.colorFilter = hue
        header.addView(logo, lp(dp(56), dp(34)))
        val title = SpannableStringBuilder("Browser")
        val ts = title.length
        title.append("LC")
        title.setSpan(ForegroundColorSpan(acc), ts, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val titleLp = lp(WRAP, WRAP)
        titleLp.leftMargin = dp(10)
        header.addView(tv(title, 24f, WHITE, true), titleLp)
        privCol.addView(header, lp(MATCH, WRAP))

        // Puce "Navigation privée", bouton + et menu
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(12), dp(10), dp(6), 0)
        row.addView(View(this), lpw(0, dp(1), 1f))
        val chip = LinearLayout(this)
        chip.orientation = LinearLayout.HORIZONTAL
        chip.gravity = Gravity.CENTER_VERTICAL
        chip.background = rounded(0xFF140A2B.toInt(), 28, 1, dim)
        chip.setPadding(dp(10), dp(6), dp(14), dp(6))
        val hat = img(R.drawable.priv_hat)
        hat.colorFilter = hue
        chip.addView(hat, lp(dp(34), dp(30)))
        val chipText = tv("Navigation privée", 15f, WHITE, false)
        val chipTextLp = lp(WRAP, WRAP)
        chipTextLp.leftMargin = dp(10)
        chip.addView(chipText, chipTextLp)
        val closeX = tv("✕", 16f, GRAY, true)
        closeX.setPadding(dp(12), 0, 0, 0)
        chip.addView(closeX, lp(WRAP, WRAP))
        chip.setOnClickListener {
            confirm("Quitter la navigation privée ? Tous les onglets privés seront fermés.") {
                closeAllTabs(true)
                show(0)
            }
        }
        row.addView(chip, lp(WRAP, dp(48)))
        val plus = tv("+", 30f, WHITE, false)
        plus.gravity = Gravity.CENTER
        plus.background = rounded(0xFF140A2B.toInt(), 12, 1, dim)
        plus.setOnClickListener { openNewTab(true) }
        val plusLp = lp(dp(48), dp(48))
        plusLp.leftMargin = dp(12)
        row.addView(plus, plusLp)
        val dots = img(R.drawable.ic_dots)
        dots.setPadding(dp(8), dp(8), dp(8), dp(8))
        dots.setOnClickListener { showMenu() }
        row.addView(dots, lp(dp(40), dp(48)))
        privCol.addView(row, lp(MATCH, WRAP))

        // Badge
        val badge = img(R.drawable.priv_badge)
        badge.colorFilter = hue
        val badgeLp = lp(dp(170), dp(154))
        badgeLp.gravity = Gravity.CENTER_HORIZONTAL
        badgeLp.topMargin = dp(26)
        privCol.addView(badge, badgeLp)
        pulse(badge, 1.06f, 1800, privPulses)

        // Titre
        val big = SpannableStringBuilder("Mode privé ")
        val bs = big.length
        big.append("activé")
        big.setSpan(ForegroundColorSpan(acc), bs, big.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val bigTv = tv(big, 30f, WHITE, true)
        bigTv.gravity = Gravity.CENTER
        val bigLp = lp(MATCH, WRAP)
        bigLp.topMargin = dp(18)
        privCol.addView(bigTv, bigLp)
        val sub = tv("Votre navigation reste confidentielle", 16f, 0xFFCBC4EA.toInt(), false)
        sub.gravity = Gravity.CENTER
        val subLp = lp(MATCH, WRAP)
        subLp.topMargin = dp(6)
        privCol.addView(sub, subLp)
        val line = View(this)
        line.setBackgroundColor(acc)
        val lineLp = lp(dp(90), dp(2))
        lineLp.gravity = Gravity.CENTER_HORIZONTAL
        lineLp.topMargin = dp(10)
        privCol.addView(line, lineLp)

        // Carte d'informations
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(0xCC0B0418.toInt(), 24, 1, dim)
        card.setPadding(dp(22), dp(14), dp(18), dp(14))
        val icons = intArrayOf(R.drawable.priv_i1, R.drawable.priv_i2, R.drawable.priv_i3, R.drawable.priv_i4)
        val texts = arrayOf(
            "Aucun historique enregistré",
            "Aucun cookie conservé",
            "Aucune donnée de saisie mémorisée",
            "Votre activité n'est pas visible par d'autres utilisateurs de cet appareil"
        )
        for (i in icons.indices) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(0, dp(8), 0, dp(8))
            val ic = img(icons[i])
            r.addView(ic, lp(dp(28), dp(28)))
            val tx = tv(texts[i], 15f, WHITE, false)
            val txLp = lpw(0, WRAP, 1f)
            txLp.leftMargin = dp(18)
            r.addView(tx, txLp)
            card.addView(r, lp(MATCH, WRAP))
        }
        val cardLp = lp(MATCH, WRAP)
        cardLp.setMargins(dp(26), dp(26), dp(26), dp(26))
        privCol.addView(card, cardLp)

        // Barre de recherche
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = rounded(SEARCH_FILL, 28, 2, acc)
        bar.setPadding(dp(18), 0, dp(14), 0)
        bar.addView(img(R.drawable.ic_search), lp(dp(22), dp(22)))
        privField = EditText(this)
        privField.background = null
        privField.setSingleLine()
        privField.hint = "Rechercher ou saisir une adresse…"
        privField.textSize = 16f
        privField.setTextColor(WHITE)
        privField.setHintTextColor(GRAY)
        privField.imeOptions = EditorInfo.IME_ACTION_GO
        privField.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        privField.setPadding(dp(12), 0, dp(8), 0)
        privField.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER)
            ) {
                val q = privField.text.toString()
                privField.setText("")
                openUrl(q)
                true
            } else false
        }
        bar.addView(privField, lpw(0, MATCH, 1f))
        val mic = img(R.drawable.ic_mic)
        mic.setPadding(dp(4), dp(4), dp(4), dp(4))
        mic.setOnClickListener { startVoice() }
        bar.addView(mic, lp(dp(32), dp(32)))
        val barLp = lp(MATCH, dp(56))
        barLp.setMargins(dp(16), 0, dp(16), dp(40))
        privCol.addView(bar, barLp)
    }

    // ================= Téléchargements (dans l'app) =================

    private fun rememberDownload(id: Long, name: String, url: String) {
        val l = loadList("dl")
        l.add(0, listOf(id.toString(), clean(name), clean(url)))
        while (l.size > 100) l.removeAt(l.size - 1)
        saveList("dl", l)
    }

    private fun forgetDownload(id: Long) {
        val l = loadList("dl")
        l.removeAll { it.isNotEmpty() && it[0] == id.toString() }
        saveList("dl", l)
    }

    private val dlRunnable = object : Runnable {
        override fun run() {
            if (screen == 5) {
                refreshDownloads()
                root.postDelayed(this, 1000)
            }
        }
    }

    private fun startDlPolling() {
        root.removeCallbacks(dlRunnable)
        root.post(dlRunnable)
    }

    private fun stopDlPolling() {
        root.removeCallbacks(dlRunnable)
    }

    private fun refreshDownloads() {
        val recs = loadList("dl")
        val items = ArrayList<DlItem>()
        if (recs.isNotEmpty()) {
            val ids = LongArray(recs.size) { recs[it][0].toLongOrNull() ?: -1L }
            val names = HashMap<Long, String>()
            for (r in recs) {
                val id = r[0].toLongOrNull()
                if (id != null) names[id] = if (r.size > 1) r[1] else "Fichier"
            }
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val found = HashMap<Long, DlItem>()
            val c = dm.query(DownloadManager.Query().setFilterById(*ids))
            if (c != null) {
                while (c.moveToNext()) {
                    val id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID))
                    val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    found[id] = DlItem(id, names[id] ?: "Fichier", st, done, total)
                }
                c.close()
            }
            for (id in ids) {
                val d = found[id]
                if (d != null) items.add(d)
            }
            if (items.size != recs.size) {
                val keep = ArrayList<List<String>>()
                for (r in recs) {
                    val id = r[0].toLongOrNull()
                    if (id != null && found.containsKey(id)) keep.add(r)
                }
                saveList("dl", keep)
            }
        }
        dlData = items
        dlEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        dlAdapter.notifyDataSetChanged()
    }

    private fun makeDlRow(): FrameLayout {
        val row = FrameLayout(this)
        row.setPadding(dp(14), dp(5), dp(14), dp(5))
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(CARD_FILL, 18, 1, CARD_STROKE)
        card.setPadding(dp(16), dp(12), dp(16), dp(12))
        val name = tv("", 16f, WHITE, true)
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 100
        val st = tv("", 13f, GRAY, false)
        card.addView(name)
        val barLp = lp(MATCH, dp(4))
        barLp.setMargins(0, dp(8), 0, dp(6))
        card.addView(bar, barLp)
        card.addView(st)
        row.addView(card, FrameLayout.LayoutParams(MATCH, WRAP))
        return row
    }

    private val dlAdapter = object : BaseAdapter() {
        override fun getCount(): Int = dlData.size
        override fun getItem(position: Int): Any = dlData[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? FrameLayout) ?: makeDlRow()
            val card = row.getChildAt(0) as LinearLayout
            val d = dlData[position]
            (card.getChildAt(0) as TextView).text = d.name
            val bar = card.getChildAt(1) as ProgressBar
            val st = card.getChildAt(2) as TextView
            bar.progressTintList = ColorStateList.valueOf(accent())
            val pct = if (d.total > 0) (d.done * 100 / d.total).toInt() else 0
            when (d.status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    bar.visibility = View.GONE
                    st.text = "Terminé · " + Formatter.formatShortFileSize(this@MainActivity, d.total)
                }
                DownloadManager.STATUS_FAILED -> {
                    bar.visibility = View.GONE
                    st.text = "Échec du téléchargement"
                }
                DownloadManager.STATUS_PAUSED -> {
                    bar.visibility = View.VISIBLE
                    bar.progress = pct
                    st.text = "En pause · " + pct + " %"
                }
                DownloadManager.STATUS_PENDING -> {
                    bar.visibility = View.VISIBLE
                    bar.progress = 0
                    st.text = "En attente…"
                }
                else -> {
                    bar.visibility = View.VISIBLE
                    bar.progress = pct
                    val tot = if (d.total > 0) Formatter.formatShortFileSize(this@MainActivity, d.total) else "?"
                    st.text = pct.toString() + " % · " + Formatter.formatShortFileSize(this@MainActivity, d.done) + " / " + tot
                }
            }
            return row
        }
    }

    private fun buildDownloadsPanel() {
        dlPanel = LinearLayout(this)
        dlPanel.orientation = LinearLayout.VERTICAL
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(18), dp(18), dp(18), dp(10))
        head.addView(tv("Téléchargements", 24f, WHITE, true), lpw(0, WRAP, 1f))
        val clear = tv("Vider la liste", 14f, GRAY, true)
        clear.setPadding(dp(8), dp(8), dp(8), dp(8))
        clear.setOnClickListener {
            confirm("Vider la liste ? Les fichiers téléchargés ne sont pas supprimés.") {
                saveList("dl", emptyList())
                refreshDownloads()
            }
        }
        head.addView(clear, lp(WRAP, WRAP))
        dlPanel.addView(head, lp(MATCH, WRAP))
        dlEmpty = tv("Aucun téléchargement", 15f, GRAY, false)
        dlEmpty.setPadding(dp(18), dp(24), dp(18), 0)
        dlPanel.addView(dlEmpty, lp(MATCH, WRAP))
        dlList = ListView(this)
        dlList.divider = null
        dlList.dividerHeight = 0
        dlList.adapter = dlAdapter
        dlList.setOnItemClickListener { _, _, pos, _ ->
            if (pos in dlData.indices) {
                val d = dlData[pos]
                if (d.status == DownloadManager.STATUS_SUCCESSFUL) openDownloadedFile(d) else toast("Téléchargement non terminé")
            }
        }
        dlList.setOnItemLongClickListener { _, _, pos, _ ->
            if (pos in dlData.indices) dlMenu(dlData[pos])
            true
        }
        dlPanel.addView(dlList, lpw(MATCH, 0, 1f))
    }

    private fun dlMenu(d: DlItem) {
        val ok = d.status == DownloadManager.STATUS_SUCCESSFUL
        val labels = if (ok) arrayOf("Ouvrir", "Partager", "Supprimer le fichier") else arrayOf("Annuler et supprimer")
        dialogBuilder().setTitle(d.name).setItems(labels) { _, i ->
            if (ok && i == 0) {
                openDownloadedFile(d)
            } else if (ok && i == 1) {
                shareDownloadedFile(d)
            } else {
                removeDownload(d)
            }
        }.show()
    }

    private fun openDownloadedFile(d: DlItem) {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri = dm.getUriForDownloadedFile(d.id)
        if (uri == null) {
            toast("Fichier introuvable")
            return
        }
        val mime = dm.getMimeTypeForDownloadedFile(d.id) ?: "*/*"
        if (mime.startsWith("video/") || mime.startsWith("audio/")) {
            openPlayerUri(uri, d.name)
            return
        }
        val i = Intent(Intent.ACTION_VIEW)
        i.setDataAndType(uri, mime)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(i)
        } catch (e: Exception) {
            toast("Aucune application pour ouvrir ce fichier")
        }
    }

    private fun shareDownloadedFile(d: DlItem) {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri = dm.getUriForDownloadedFile(d.id)
        if (uri == null) {
            toast("Fichier introuvable")
            return
        }
        val i = Intent(Intent.ACTION_SEND)
        i.type = dm.getMimeTypeForDownloadedFile(d.id) ?: "*/*"
        i.putExtra(Intent.EXTRA_STREAM, uri)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(Intent.createChooser(i, null))
        } catch (e: Exception) {
            toast("Partage impossible")
        }
    }

    private fun removeDownload(d: DlItem) {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.remove(d.id)
        forgetDownload(d.id)
        refreshDownloads()
        toast("Supprimé")
    }

    // ================= Menu du bas (balayage vers le haut) =================

    private fun buildSheet() {
        sheetLayer = FrameLayout(this)
        sheetLayer.visibility = View.GONE
        sheetScrim = View(this)
        sheetScrim.setBackgroundColor(0x99000000.toInt())
        sheetScrim.setOnClickListener { hideSheet() }
        sheetLayer.addView(sheetScrim, FrameLayout.LayoutParams(MATCH, MATCH))

        sheetPanel = FrameLayout(this)
        val r = dp(28).toFloat()
        val g = GradientDrawable()
        g.setColor(0xFF1E1B2B.toInt())
        g.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        sheetPanel.background = g
        sheetPanel.isClickable = true
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        sheetCol = LinearLayout(this)
        sheetCol.orientation = LinearLayout.VERTICAL
        sheetCol.setPadding(dp(16), dp(16), dp(16), dp(28))
        scroll.addView(sheetCol, ViewGroup.LayoutParams(MATCH, WRAP))
        sheetPanel.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        val panelLp = FrameLayout.LayoutParams(MATCH, MATCH)
        panelLp.topMargin = dp(70)
        sheetLayer.addView(sheetPanel, panelLp)
    }

    private fun showSheet() {
        if (sheetLayer.visibility == View.VISIBLE) return
        buildSheetContent()
        sheetLayer.visibility = View.VISIBLE
        sheetScrim.alpha = 0f
        sheetScrim.animate().alpha(1f).setDuration(220).start()
        sheetPanel.translationY = dp(1000).toFloat()
        sheetPanel.animate().translationY(0f).setDuration(260).start()
    }

    private fun hideSheet() {
        if (sheetLayer.visibility != View.VISIBLE) return
        sheetScrim.animate().alpha(0f).setDuration(200).start()
        sheetPanel.animate().translationY(dp(1000).toFloat()).setDuration(230)
            .withEndAction { sheetLayer.visibility = View.GONE }.start()
    }

    private fun sheetAction(action: () -> Unit): () -> Unit = {
        hideSheet()
        action()
    }

    private fun toggleCell(label: String, state: String, on: Boolean, iconRes: Int, glyph: String, onClick: () -> Unit): LinearLayout {
        val acc = accent()
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER_HORIZONTAL
        val box = FrameLayout(this)
        box.background = rounded(if (on) lighten(acc, 0.65f) else 0xFF2E2B3A.toInt(), 30, 0, 0)
        val fg = if (on) 0xFF2B1B5C.toInt() else lighten(acc, 0.55f)
        if (iconRes != 0) {
            val ic = img(iconRes)
            ic.setColorFilter(fg)
            box.addView(ic, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        } else {
            val gl = tv(glyph, 24f, fg, true)
            gl.gravity = Gravity.CENTER
            box.addView(gl, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        cell.addView(box, lp(MATCH, dp(64)))
        val l = tv(label, 13f, WHITE, false)
        l.gravity = Gravity.CENTER
        l.maxLines = 1
        l.ellipsize = TextUtils.TruncateAt.END
        l.setPadding(0, dp(6), 0, 0)
        cell.addView(l, lp(MATCH, WRAP))
        val st = tv(state, 12f, GRAY, false)
        st.gravity = Gravity.CENTER
        cell.addView(st, lp(MATCH, WRAP))
        cell.setOnClickListener { onClick() }
        return cell
    }

    private fun sheetTile(label: String, iconRes: Int, glyph: String, onClick: () -> Unit): LinearLayout {
        val fg = lighten(accent(), 0.55f)
        val t = LinearLayout(this)
        t.orientation = LinearLayout.HORIZONTAL
        t.gravity = Gravity.CENTER_VERTICAL
        t.background = rounded(0xFF2A2738.toInt(), 22, 0, 0)
        t.setPadding(dp(16), dp(18), dp(12), dp(18))
        if (iconRes != 0) {
            val ic = img(iconRes)
            ic.setColorFilter(fg)
            t.addView(ic, lp(dp(26), dp(26)))
        } else {
            val gl = tv(glyph, 22f, fg, true)
            gl.gravity = Gravity.CENTER
            t.addView(gl, lp(dp(26), WRAP))
        }
        val l = tv(label, 15f, WHITE, true)
        l.maxLines = 1
        l.ellipsize = TextUtils.TruncateAt.END
        val ll = lpw(0, WRAP, 1f)
        ll.leftMargin = dp(14)
        t.addView(l, ll)
        t.setOnClickListener { onClick() }
        return t
    }

    private fun sheetRow(glyph: String, title: String, subtitle: String, onClick: () -> Unit): LinearLayout {
        val fg = lighten(accent(), 0.55f)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(4), dp(12), dp(4), dp(12))
        val box = FrameLayout(this)
        box.background = rounded(0xFF2A2738.toInt(), 14, 0, 0)
        val gl = tv(glyph, 22f, fg, true)
        gl.gravity = Gravity.CENTER
        box.addView(gl, FrameLayout.LayoutParams(MATCH, MATCH))
        row.addView(box, lp(dp(50), dp(50)))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(tv(title, 17f, WHITE, false))
        col.addView(tv(subtitle, 14f, GRAY, false))
        val cl = lpw(0, WRAP, 1f)
        cl.leftMargin = dp(16)
        row.addView(col, cl)
        row.setOnClickListener { onClick() }
        return row
    }

    private fun buildSheetContent() {
        val acc = accent()
        val inBrowser = screen == 3
        sheetCol.removeAllViews()

        // Carte BrowserLC
        val card = LinearLayout(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.background = rounded(0xFF2A2738.toInt(), 28, 0, 0)
        card.setPadding(dp(18), dp(18), dp(14), dp(18))
        val logo = img(R.drawable.img_logo)
        logo.colorFilter = hueFilter(acc)
        card.addView(logo, lp(dp(64), dp(40)))
        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.addView(tv("BrowserLC", 20f, WHITE, true))
        info.addView(tv("Navigateur gratuit et sans pub", 13f, GRAY, false))
        val pill = tv("Aucun compte requis", 13f, 0xFFFFFFFF.toInt(), true)
        pill.background = rounded(acc, 20, 0, 0)
        pill.setPadding(dp(14), dp(6), dp(14), dp(6))
        val pillLp = lp(WRAP, WRAP)
        pillLp.topMargin = dp(8)
        info.addView(pill, pillLp)
        val infoLp = lpw(0, WRAP, 1f)
        infoLp.leftMargin = dp(14)
        card.addView(info, infoLp)
        val gear = img(R.drawable.nav_set)
        gear.setColorFilter(0xFFCFCBD8.toInt())
        gear.setPadding(dp(8), dp(8), dp(8), dp(8))
        gear.setOnClickListener {
            hideSheet()
            showMenu()
        }
        card.addView(gear, lp(dp(44), dp(44)))
        sheetCol.addView(card, lp(MATCH, WRAP))

        // Réglages rapides
        val toggles = LinearLayout(this)
        toggles.orientation = LinearLayout.HORIZONTAL
        val dark = isDark()
        val cells = ArrayList<LinearLayout>()
        cells.add(toggleCell("Mode sombre", if (dark) "Oui" else "Non", dark, R.drawable.ic_moon, "") {
            prefs.edit().putInt("mode", if (dark) 2 else 1).apply()
            hideSheet()
            applyTheme()
        })
        cells.add(toggleCell("Version PC", if (desktop) "Oui" else "Non", desktop, 0, "▭") {
            hideSheet()
            setDesktop(!desktop)
            if (screen == 3) web.reload()
        })
        cells.add(toggleCell("Privé", if (tabs[cur].priv) "Actif" else "Non", tabs[cur].priv, R.drawable.priv_hat, "") {
            hideSheet()
            openNewTab(true)
        })
        cells.add(toggleCell("Plein écran", if (pageFullscreen) "Oui" else "Non", pageFullscreen, 0, "▣") {
            hideSheet()
            if (inBrowser) setPageFullscreen(true) else toast("Ouvre d'abord une page")
        })
        cells.add(toggleCell("Pubs", if (adBlock.enabled) "Oui" else "Non", adBlock.enabled, 0, "⊘") {
            adBlock.enabled = !adBlock.enabled
            hideSheet()
            toast(if (adBlock.enabled) "Bloqueur de pubs activé" else "Bloqueur de pubs désactivé")
            updateShield()
            if (screen == 3) web.reload()
        })
        for (c in cells) {
            val cl = lpw(0, WRAP, 1f)
            cl.setMargins(dp(4), 0, dp(4), 0)
            toggles.addView(c, cl)
        }
        val togglesLp = lp(MATCH, WRAP)
        togglesLp.topMargin = dp(16)
        sheetCol.addView(toggles, togglesLp)

        // Raccourcis
        val tiles = ArrayList<LinearLayout>()
        tiles.add(sheetTile("Nouvel onglet", 0, "+", sheetAction { openNewTab(false) }))
        tiles.add(sheetTile("Onglets", 0, "□", sheetAction { openTabManager() }))
        tiles.add(sheetTile("Favoris", R.drawable.nav_fav, "", sheetAction { show(2) }))
        tiles.add(sheetTile("Téléchargements", R.drawable.nav_dl, "", sheetAction { show(5) }))
        tiles.add(sheetTile("Historique", R.drawable.nav_history, "", sheetAction { show(1) }))
        tiles.add(sheetTile("Vidéo locale", 0, "►", sheetAction { pickLocalMedia() }))
        if (inBrowser) {
            if (tabs[cur].mediaUrl != null) tiles.add(sheetTile("Lire la vidéo", 0, "►", sheetAction { playCurrentMedia() }))
            tiles.add(sheetTile("Rechercher", 0, "/", sheetAction { openFind() }))
            tiles.add(sheetTile("Partager", 0, "↗", sheetAction { share() }))
            tiles.add(sheetTile("Traduire", 0, "A", sheetAction { translatePage() }))
            tiles.add(sheetTile("Zoom", 0, "±", sheetAction { zoomDialog() }))
            tiles.add(sheetTile("PDF", 0, "P", sheetAction { savePdf() }))
            tiles.add(sheetTile("Capture d'écran", 0, "◻", sheetAction { screenshot() }))
        }
        var i = 0
        while (i < tiles.size) {
            val rw = LinearLayout(this)
            rw.orientation = LinearLayout.HORIZONTAL
            for (j in 0 until 2) {
                val tl = lpw(0, WRAP, 1f)
                tl.setMargins(dp(4), dp(5), dp(4), dp(5))
                if (i + j < tiles.size) rw.addView(tiles[i + j], tl) else rw.addView(View(this), tl)
            }
            val rwLp = lp(MATCH, WRAP)
            if (i == 0) rwLp.topMargin = dp(14)
            sheetCol.addView(rw, rwLp)
            i += 2
        }

        // Liste
        val listLp = lp(MATCH, WRAP)
        listLp.topMargin = dp(10)
        sheetCol.addView(sheetRow("◐", "Apparence", "Couleur et mode du thème", sheetAction { pickColor() }), listLp)
        sheetCol.addView(
            sheetRow("⊘", "Protection", adBlock.blockedTotal().toString() + " éléments bloqués", sheetAction { openAdDashboard() }),
            lp(MATCH, WRAP)
        )
        sheetCol.addView(
            sheetRow("◎", "Moteur de recherche", engines[engineIndex()].name, sheetAction { pickEngine() }),
            lp(MATCH, WRAP)
        )
        sheetCol.addView(
            sheetRow("✕", "Effacer les données", "Cookies, cache et historique", sheetAction {
                confirm("Effacer les cookies, le cache et l'historique ?") {
                    clearBrowsingData()
                    clearHistory()
                }
            }),
            lp(MATCH, WRAP)
        )
    }

    // ================= Bloqueur de publicités =================

    private fun hostOf(u: String?): String? {
        if (u == null || u.isEmpty()) return null
        return try {
            Uri.parse(u).host
        } catch (e: Exception) {
            null
        }
    }

    private fun injectCosmetic(view: WebView?, url: String?) {
        val script = adBlock.cosmeticScript(hostOf(url))
        if (script != null) view?.evaluateJavascript(script, null)
    }

    private fun updateShield() {
        if (!::shieldBtn.isInitialized || cur !in tabs.indices) return
        shieldBtn.text = "⊘ " + tabs[cur].blocked
        shieldBtn.setTextColor(if (adBlock.enabled) accent() else GRAY)
    }

    private fun openAdDashboard() {
        AdBlockDashboard.show(this, adBlock, hostOf(tabs[cur].url), tabs[cur].blocked, accent()) {
            updateShield()
        }
    }

    private fun closePopupTab(t: Tab) {
        val i = tabs.indexOf(t)
        if (i < 0) return
        closeTab(i)
        if (screen == 3) show(if (tabs[cur].url.isBlank()) 0 else 3)
        toast("Pop-up publicitaire bloqué")
    }

    private fun mediaLog(msg: String) {
        synchronized(mediaLogLines) {
            mediaLogLines.add(if (msg.length > 170) msg.substring(0, 170) else msg)
            while (mediaLogLines.size > 14) mediaLogLines.removeAt(0)
        }
    }

    private fun mediaDiagnostic() {
        val nl = System.lineSeparator()
        val sb = StringBuilder()
        val pkg = try {
            WebView.getCurrentWebViewPackage()
        } catch (e: Exception) {
            null
        }
        sb.append("WebView : ").append(pkg?.versionName ?: "?").append(nl)
        sb.append("Détecteur avancé : ").append(snifferInfo).append(nl)
        sb.append("Messages reçus du site : ").append(jsCount).append(nl)
        val t = tabs[cur]
        sb.append("Page : ").append(t.url).append(nl)
        sb.append("Détecté : ").append(t.mediaUrl ?: "rien").append(nl)
        sb.append("Type : ").append(t.mediaType).append(" / score ").append(t.mediaScore).append(nl)
        sb.append("Référence : ").append(t.mediaReferer ?: "-").append(nl).append(nl)
        sb.append("Derniers événements :").append(nl)
        synchronized(mediaLogLines) {
            for (l in mediaLogLines) sb.append(l).append(nl)
        }
        val text = sb.toString()
        dialogBuilder().setTitle("Diagnostic vidéo").setMessage(text)
            .setPositiveButton("Copier") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("diagnostic", text))
                toast("Copié : colle-le dans la conversation")
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    // ================= Lecteur vidéo natif =================

    private fun sniffMedia(t: Tab, url: String, referer: String?) {
        val lower = url.lowercase()
        var end = lower.length
        val q = lower.indexOf('?')
        if (q >= 0) end = q
        val path = lower.substring(0, end)
        var score = 0
        var type = ""
        if (path.endsWith(".m3u8")) {
            score = 3
            type = "hls"
        } else if (path.endsWith(".mpd")) {
            score = 3
            type = "dash"
        } else {
            val exts = arrayOf(".mp4", ".webm", ".mkv", ".mov", ".mp3", ".m4a", ".aac", ".flac", ".ogg", ".wav")
            for (e in exts) {
                if (path.endsWith(e)) score = 1
            }
        }
        if (score == 0) return
        mediaLog("req " + score + " " + url)
        setMedia(t, url, if (referer != null && referer.isNotEmpty()) referer else t.url, score, type)
    }

    private fun setMedia(t: Tab, url: String, referer: String?, score: Int, type: String) {
        if (t.mediaUrl == url) return
        if (t.mediaUrl != null) {
            if (score < t.mediaScore) return
            if (score == t.mediaScore && type != "") return
        }
        mediaLog("=> " + url + " ref=" + referer)
        t.mediaUrl = url
        t.mediaReferer = referer
        t.mediaScore = score
        t.mediaType = type
        if (isCur(t)) root.post { updateMediaChip() }
    }

    private fun onMediaMessage(t: Tab, data: String?) {
        if (data == null) return
        try {
            val o = JSONObject(data)
            val u = o.getString("u")
            val r = o.optString("r", "")
            val ty = o.optString("t", "").lowercase()
            jsCount++
            mediaLog("js " + ty + " " + u)
            if (!(u.startsWith("http://") || u.startsWith("https://"))) return
            if (ty.contains("mp2t")) return
            var score = 1
            var type = ""
            if (ty.contains("mpegurl")) {
                score = 3
                type = "hls"
            } else if (ty.contains("dash+xml")) {
                score = 3
                type = "dash"
            } else if (ty == "el") {
                score = 2
            }
            setMedia(t, u, if (r.isEmpty()) t.url else r, score, type)
        } catch (e: Exception) {
            // message ignoré
        }
    }

    private val mediaJs = """
(function(){
  if (window.__blcm) return; window.__blcm = 1;
  function post(u, t){
    try {
      if (!u || u.indexOf('blob:') === 0 || u.indexOf('data:') === 0) return;
      blcMedia.postMessage(JSON.stringify({u: new URL(u, location.href).href, r: location.href, t: t || ''}));
    } catch(e) {}
  }
  function isMedia(ct){
    ct = (ct || '').toLowerCase();
    return ct.indexOf('mpegurl') >= 0 || ct.indexOf('dash+xml') >= 0 || ct.indexOf('video/') === 0 || ct.indexOf('audio/') === 0;
  }
  var of = window.fetch;
  if (of) {
    window.fetch = function(){
      var a = arguments;
      return of.apply(this, a).then(function(res){
        try {
          if (isMedia(res.headers.get('content-type'))) {
            post(res.url || (typeof a[0] === 'string' ? a[0] : a[0].url), res.headers.get('content-type'));
          }
        } catch(e) {}
        return res;
      });
    };
  }
  var xo = XMLHttpRequest.prototype.open, xs = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function(m, u){ this.__u = u; return xo.apply(this, arguments); };
  XMLHttpRequest.prototype.send = function(){
    var x = this;
    x.addEventListener('readystatechange', function(){
      if (x.readyState === 2) {
        try {
          var ct = x.getResponseHeader('content-type');
          if (isMedia(ct)) post(x.responseURL || x.__u, ct);
        } catch(e) {}
      }
    });
    return xs.apply(this, arguments);
  };
  document.addEventListener('loadedmetadata', function(e){
    try { var s = e.target.currentSrc || e.target.src; if (s) post(s, 'el'); } catch(x) {}
  }, true);
})();
"""

    private fun installMediaSniffer(w: WebView, t: Tab) {
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) ||
                !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            ) {
                snifferInfo = "non pris en charge par ce WebView"
                return
            }
            WebViewCompat.addWebMessageListener(w, "blcMedia", setOf("*")) { _, message, _, _, _ ->
                onMediaMessage(t, message.data)
            }
            WebViewCompat.addDocumentStartJavaScript(w, mediaJs, setOf("*"))
            snifferInfo = "actif"
        } catch (e: Exception) {
            snifferInfo = "erreur : " + e.toString()
        }
    }

    private fun updateMediaChip() {
        if (!::mediaChip.isInitialized) return
        val show = screen == 3 && !pageFullscreen && cur in tabs.indices && tabs[cur].mediaUrl != null
        mediaChip.visibility = if (show) View.VISIBLE else View.GONE
        if (show) mediaChip.background = rounded(accent(), 24, 0, 0)
    }

    private fun playCurrentMedia() {
        val t = tabs[cur]
        val m = t.mediaUrl
        if (m == null) {
            toast("Aucune vidéo détectée sur cette page")
            return
        }
        web.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(x){try{x.pause()}catch(e){}})", null)
        openPlayer(m, t.title, t.mediaReferer ?: t.url, t.mediaType)
    }

    private fun openPlayer(url: String, title: String?, referer: String?, type: String = "") {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra(PlayerActivity.EXTRA_URL, url)
        i.putExtra(PlayerActivity.EXTRA_TITLE, title ?: "")
        i.putExtra(PlayerActivity.EXTRA_REFERER, referer ?: "")
        i.putExtra(PlayerActivity.EXTRA_TYPE, type)
        i.putExtra(PlayerActivity.EXTRA_UA, web.settings.userAgentString)
        i.putExtra(PlayerActivity.EXTRA_COOKIE, CookieManager.getInstance().getCookie(url) ?: "")
        i.putExtra(PlayerActivity.EXTRA_ACCENT, accent())
        startActivity(i)
    }

    private fun openPlayerUri(uri: Uri, title: String?) {
        val i = Intent(this, PlayerActivity::class.java)
        i.data = uri
        i.putExtra(PlayerActivity.EXTRA_TITLE, title ?: (uri.lastPathSegment ?: ""))
        i.putExtra(PlayerActivity.EXTRA_ACCENT, accent())
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(i)
    }

    private fun pickLocalMedia() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/*", "audio/*"))
        try {
            startActivityForResult(i, 57)
        } catch (e: Exception) {
            toast("Sélecteur de fichiers indisponible")
        }
    }

    // ================= Onglets =================

    private fun isCur(t: Tab): Boolean = cur in tabs.indices && tabs[cur] === t

    private fun restoreTabs() {
        cleanupPrivate()
        for (r in loadList("tabs")) {
            if (r.isNotEmpty() && tabs.size < 19) {
                val t = Tab()
                t.url = r[0]
                t.title = if (r.size > 1) r[1] else ""
                t.pending = r[0]
                tabs.add(t)
            }
        }
        tabs.add(Tab())
        selectTab(tabs.size - 1)
    }

    private fun saveTabs() {
        val l = ArrayList<List<String>>()
        for (t in tabs) {
            if (!t.priv && t.url.startsWith("http")) l.add(listOf(clean(t.url), clean(t.title)))
        }
        saveList("tabs", l)
    }

    private fun selectTab(i: Int) {
        if (i !in tabs.indices) return
        val old = if (cur in tabs.indices) tabs[cur] else null
        if (old != null && old !== tabs[i]) {
            if (screen == 3) captureThumb(old)
            old.web?.onPause()
        }
        cur = i
        val t = tabs[i]
        if (t.web == null) t.web = makeWebView(t)
        val w = t.web!!
        if (w.parent !== webHolder) {
            webHolder.removeAllViews()
            (w.parent as? ViewGroup)?.removeView(w)
            webHolder.addView(w, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        w.onResume()
        val p = t.pending
        if (p != null) {
            t.pending = null
            w.loadUrl(p)
        }
        syncBrowserUi()
    }

    private fun syncBrowserUi() {
        val t = tabs[cur]
        findBar.visibility = View.GONE
        urlField.setText(if (t.url.startsWith("data:")) "" else t.url)
        setLoading(t.loading)
        progress.visibility = View.INVISIBLE
        updateBrowserNav()
        tabBtn.text = tabs.size.toString()
        updateMediaChip()
        updateShield()
        urlField.hint = if (t.priv) "Navigation privée : adresse ou recherche" else "Rechercher ou saisir une adresse"
        updateSecure()
    }

    private fun openNewTab(priv: Boolean = false) {
        if (tabs.size >= 20) {
            toast("Maximum 20 onglets")
            return
        }
        if (priv && !privateSupported()) {
            toast("Onglets privés non pris en charge par le WebView de cet appareil")
            return
        }
        val t = Tab()
        t.priv = priv
        tabs.add(t)
        selectTab(tabs.size - 1)
        show(0)
    }

    private fun privateSupported(): Boolean =
        try {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        } catch (e: Exception) {
            false
        }

    private fun cleanupPrivate() {
        if (tabs.any { it.priv && it.web != null }) return
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().deleteProfile(PRIV_PROFILE)
            }
        } catch (e: Exception) {
            // profil absent ou encore utilisé
        }
    }

    private fun updateSecure() {
        val secure = (cur in tabs.indices && tabs[cur].priv) || (screen == 4 && managerPrivate)
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun visibleTabs(): List<Int> {
        val l = ArrayList<Int>()
        for (i in tabs.indices) {
            if (tabs[i].priv == managerPrivate) l.add(i)
        }
        return l
    }

    private fun destroyTab(t: Tab) {
        rememberClosed(t)
        val w = t.web
        if (w != null) {
            (w.parent as? ViewGroup)?.removeView(w)
            w.destroy()
        }
        t.web = null
    }

    private fun openTabManager() {
        if (screen == 3) captureThumb(tabs[cur])
        prevScreen = if (screen == 4) prevScreen else screen
        managerPrivate = tabs[cur].priv
        show(4)
    }

    private fun closeTab(i: Int) {
        if (i !in tabs.indices) return
        val t = tabs.removeAt(i)
        destroyTab(t)
        if (tabs.isEmpty()) tabs.add(Tab())
        cur = when {
            i < cur -> cur - 1
            i == cur -> minOf(i, tabs.size - 1)
            else -> cur
        }
        selectTab(cur)
        cleanupPrivate()
    }

    private fun closeAllTabs(priv: Boolean) {
        val current = tabs[cur]
        var i = tabs.size - 1
        while (i >= 0) {
            if (tabs[i].priv == priv) {
                destroyTab(tabs[i])
                tabs.removeAt(i)
            }
            i--
        }
        if (tabs.isEmpty()) tabs.add(Tab())
        val idx = tabs.indexOf(current)
        cur = if (idx >= 0) idx else 0
        selectTab(cur)
        cleanupPrivate()
        refreshTabs()
    }

    private fun makeTabRow(): FrameLayout {
        val row = FrameLayout(this)
        row.setPadding(dp(14), dp(5), dp(14), dp(5))
        val card = LinearLayout(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(10), dp(10), dp(6), dp(10))

        val thumb = ImageView(this)
        thumb.scaleType = ImageView.ScaleType.CENTER_CROP
        thumb.setBackgroundColor(0xFF1A1030.toInt())
        thumb.clipToOutline = true
        thumb.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View?, outline: Outline?) {
                outline?.setRoundRect(0, 0, view?.width ?: 0, view?.height ?: 0, dp(14).toFloat())
            }
        }
        card.addView(thumb, lp(dp(64), dp(64)))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val t = tv("", 16f, WHITE, true)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        val u = tv("", 12f, GRAY, false)
        u.maxLines = 1
        u.ellipsize = TextUtils.TruncateAt.END
        col.addView(t)
        col.addView(u)
        val colLp = lpw(0, WRAP, 1f)
        colLp.leftMargin = dp(12)
        card.addView(col, colLp)

        val close = tv("✕", 18f, GRAY, true)
        close.gravity = Gravity.CENTER
        card.addView(close, lp(dp(44), dp(44)))
        row.addView(card, FrameLayout.LayoutParams(MATCH, WRAP))
        return row
    }

    private val tabAdapter = object : BaseAdapter() {
        override fun getCount(): Int = visibleTabs().size
        override fun getItem(position: Int): Any = tabs[visibleTabs()[position]]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? FrameLayout) ?: makeTabRow()
            val card = row.getChildAt(0) as LinearLayout
            val thumb = card.getChildAt(0) as ImageView
            val col = card.getChildAt(1) as LinearLayout
            val close = card.getChildAt(2) as TextView
            val idx = visibleTabs()[position]
            val t = tabs[idx]
            val title = if (t.title.isNotBlank()) t.title else if (t.url.isNotBlank()) t.url else "Nouvel onglet"
            val titleView = col.getChildAt(0) as TextView
            val urlView = col.getChildAt(1) as TextView
            titleView.text = title
            urlView.text = if (t.url.isBlank()) "Page d'accueil" else t.url
            val bmp = t.thumb
            if (bmp != null && !t.priv) thumb.setImageBitmap(bmp) else thumb.setImageDrawable(null)
            val isCurrent = idx == cur
            if (isCurrent) {
                card.background = rounded(lighten(accent(), 0.72f), 18, 0, 0)
                titleView.setTextColor(0xFF1B1030.toInt())
                urlView.setTextColor(0xFF4A3F70.toInt())
                close.setTextColor(0xFF1B1030.toInt())
            } else {
                card.background = rounded(CARD_FILL, 18, 1, CARD_STROKE)
                titleView.setTextColor(WHITE)
                urlView.setTextColor(GRAY)
                close.setTextColor(GRAY)
            }
            close.setOnClickListener {
                closeTab(idx)
                refreshTabs()
            }
            return row
        }
    }

    private fun buildTabPanel() {
        tabPanel = FrameLayout(this)
        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL

        val pill = LinearLayout(this)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER
        pill.background = rounded(0xFF14101F.toInt(), 30, 0, 0)
        pill.setPadding(dp(6), dp(6), dp(6), dp(6))
        tabModeActive = tv("Actifs", 15f, WHITE, true)
        tabModeActive.gravity = Gravity.CENTER
        tabModeActive.setPadding(dp(24), dp(12), dp(24), dp(12))
        tabModeActive.setOnClickListener {
            managerPrivate = false
            refreshTabs()
        }
        tabModePrivate = tv("Privés", 15f, GRAY, true)
        tabModePrivate.gravity = Gravity.CENTER
        tabModePrivate.setPadding(dp(24), dp(12), dp(24), dp(12))
        tabModePrivate.setOnClickListener {
            managerPrivate = true
            refreshTabs()
        }
        pill.addView(tabModeActive, lp(WRAP, WRAP))
        pill.addView(tabModePrivate, lp(WRAP, WRAP))
        val pillRow = LinearLayout(this)
        pillRow.gravity = Gravity.CENTER_HORIZONTAL
        pillRow.setPadding(0, dp(14), 0, dp(6))
        pillRow.addView(pill, lp(WRAP, WRAP))
        column.addView(pillRow, lp(MATCH, WRAP))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(18), dp(6), dp(10), dp(8))
        tabTitle = tv("", 15f, GRAY, true)
        head.addView(tabTitle, lpw(0, WRAP, 1f))
        val recent = tv("Récents", 14f, GRAY, true)
        recent.setPadding(dp(8), dp(8), dp(8), dp(8))
        recent.setOnClickListener { showRecentlyClosed() }
        head.addView(recent, lp(WRAP, WRAP))
        val closeAll = tv("Tout fermer", 14f, GRAY, true)
        closeAll.setPadding(dp(8), dp(8), dp(8), dp(8))
        closeAll.setOnClickListener { confirm("Fermer tous les onglets ?") { closeAllTabs(managerPrivate) } }
        head.addView(closeAll, lp(WRAP, WRAP))
        column.addView(head, lp(MATCH, WRAP))

        tabList = ListView(this)
        tabList.divider = null
        tabList.dividerHeight = 0
        tabList.clipToPadding = false
        tabList.setPadding(0, 0, 0, dp(100))
        tabList.adapter = tabAdapter
        tabList.setOnItemClickListener { _, _, pos, _ ->
            val vis = visibleTabs()
            if (pos in vis.indices) {
                selectTab(vis[pos])
                show(if (tabs[vis[pos]].url.isBlank()) 0 else 3)
            }
        }
        column.addView(tabList, lpw(MATCH, 0, 1f))
        tabPanel.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))

        tabFab = tv("+", 34f, 0xFFFFFFFF.toInt(), true)
        tabFab.gravity = Gravity.CENTER
        tabFab.setOnClickListener { openNewTab(managerPrivate) }
        val fabLp = FrameLayout.LayoutParams(dp(64), dp(64), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        fabLp.bottomMargin = dp(20)
        tabPanel.addView(tabFab, fabLp)
    }

    private fun refreshTabs() {
        val n = visibleTabs().size
        tabTitle.text = if (managerPrivate) n.toString() + " onglet(s) privé(s)" else n.toString() + " onglet(s)"
        val acc = accent()
        tabModeActive.background = if (!managerPrivate) rounded(acc, 24, 0, 0) else rounded(0, 24, 0, 0)
        tabModePrivate.background = if (managerPrivate) rounded(acc, 24, 0, 0) else rounded(0, 24, 0, 0)
        tabModeActive.setTextColor(if (!managerPrivate) 0xFFFFFFFF.toInt() else GRAY)
        tabModePrivate.setTextColor(if (managerPrivate) 0xFFFFFFFF.toInt() else GRAY)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(acc)
        tabFab.background = g
        updateSecure()
        tabAdapter.notifyDataSetChanged()
    }

    private fun lighten(c: Int, f: Float): Int {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val nr = (r + (255 - r) * f).toInt()
        val ng = (g + (255 - g) * f).toInt()
        val nb = (b + (255 - b) * f).toInt()
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun captureThumb(t: Tab) {
        val w = t.web ?: return
        if (w.width <= 0 || w.height <= 0) return
        try {
            val size = 200
            val scale = size.toFloat() / w.width
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            val c = Canvas(bmp)
            c.scale(scale, scale)
            w.draw(c)
            t.thumb = bmp
        } catch (e: Exception) {
            // aperçu non disponible, ce n'est pas grave
        }
    }

    private fun rememberClosed(t: Tab) {
        if (t.priv || !t.url.startsWith("http")) return
        val l = loadList("closed")
        l.removeAll { it.isNotEmpty() && it[0] == t.url }
        l.add(0, listOf(clean(t.url), clean(t.title)))
        while (l.size > 20) l.removeAt(l.size - 1)
        saveList("closed", l)
    }

    private fun showRecentlyClosed() {
        val l = loadList("closed")
        if (l.isEmpty()) {
            toast("Aucun onglet fermé récemment")
            return
        }
        val names = l.map { if (it.size > 1 && it[1].isNotBlank()) it[1] else it[0] }.toTypedArray()
        dialogBuilder().setTitle("Onglets fermés récemment").setItems(names) { _, i ->
            val rec = l[i]
            val rest = loadList("closed")
            rest.removeAll { it.isNotEmpty() && it[0] == rec[0] }
            saveList("closed", rest)
            if (tabs.size >= 20) {
                toast("Maximum 20 onglets")
            } else {
                tabs.add(Tab())
                selectTab(tabs.size - 1)
                openUrl(rec[0])
            }
        }.show()
    }

    // ================= Outils de page =================

    private fun openFind() {
        findBar.visibility = View.VISIBLE
        findField.setText("")
        findCount.text = ""
        findField.requestFocus()
        findField.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(findField, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeFind() {
        findBar.visibility = View.GONE
        web.clearMatches()
        hideKeyboard()
    }

    private fun setPageFullscreen(on: Boolean) {
        pageFullscreen = on
        topBar.visibility = if (on) View.GONE else View.VISIBLE
        bottomBar.visibility = if (on) View.GONE else View.VISIBLE
        setVideoFullscreen(on)
        if (on) toast("Appuie sur Retour pour quitter le plein écran") else applyBars()
    }

    private fun zoomDialog() {
        val values = intArrayOf(50, 75, 100, 125, 150, 175, 200)
        val names = values.map { "$it %" }.toTypedArray()
        val idx = values.indexOf(web.settings.textZoom).let { if (it < 0) 2 else it }
        dialogBuilder().setTitle("Niveau de zoom")
            .setSingleChoiceItems(names, idx) { d, i ->
                web.settings.textZoom = values[i]
                d.dismiss()
            }.show()
    }

    private fun savePdf() {
        try {
            val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
            val name = (web.title ?: "page").take(40)
            pm.print(name, web.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
        } catch (e: Exception) {
            toast("Impossible de créer le PDF")
        }
    }

    @Suppress("DEPRECATION")
    private fun screenshot() {
        val w = web
        if (w.width <= 0 || w.height <= 0) return
        try {
            val bmp = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888)
            w.draw(Canvas(bmp))
            val saved = MediaStore.Images.Media.insertImage(contentResolver, bmp, "BrowserLC", "Capture BrowserLC")
            toast(if (saved != null) "Capture enregistrée dans tes photos" else "Capture impossible")
        } catch (e: Exception) {
            toast("Capture impossible")
        }
    }

    private fun translatePage() {
        val u = web.url ?: return
        openUrl("https://translate.google.com/translate?sl=auto&tl=fr&u=" + Uri.encode(u))
    }

    // ================= Navigation web =================

    @SuppressLint("SetJavaScriptEnabled")
    private fun makeWebView(t: Tab): WebView {
        val w = WebView(this)
        if (t.priv) {
            try {
                WebViewCompat.setProfile(w, PRIV_PROFILE)
            } catch (e: Exception) {
                // profil non disponible
            }
        }
        val s = w.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.javaScriptCanOpenWindowsAutomatically = false
        s.setSupportMultipleWindows(true)
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        val base = s.userAgentString.replace("; wv", "").replace("Version/4.0 ", "")
        if (!::mobileUa.isInitialized) mobileUa = base
        s.userAgentString = if (desktop) desktopUa() else mobileUa
        if (t.priv) {
            try {
                ProfileStore.getInstance().getOrCreateProfile(PRIV_PROFILE).cookieManager.setAcceptThirdPartyCookies(w, true)
            } catch (e: Exception) {
                // ignoré
            }
        } else {
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        }

        w.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            startDownload(url, userAgent, contentDisposition, mimeType)
        }

        w.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
            if (isCur(t)) {
                findCount.text = if (numberOfMatches == 0) "0" else (activeMatchOrdinal + 1).toString() + "/" + numberOfMatches
            }
        }

        installMediaSniffer(w, t)

        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (request == null) return null
                val accept = request.requestHeaders?.get("Accept")
                val u = request.url.toString()
                if (!adBlock.shouldBlock(u, hostOf(t.url), request.isForMainFrame, accept)) {
                    sniffMedia(t, u, request.requestHeaders?.get("Referer"))
                    return null
                }
                t.blocked++
                adBlock.countBlocked()
                if (request.isForMainFrame) {
                    if (t.popup) root.post { closePopupTab(t) }
                    return AdBlocker.blockedPage(u)
                }
                return AdBlocker.emptyResponse()
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                injectCosmetic(view, url)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                return when (uri.scheme) {
                    "http", "https" -> false
                    "tel", "mailto", "sms", "geo" -> {
                        try { startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
                        true
                    }
                    else -> true
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                t.loading = true
                t.blocked = 0
                t.mediaUrl = null
                t.mediaReferer = null
                t.mediaScore = 0
                t.mediaType = ""
                root.post { updateMediaChip() }
                if (url != null && !url.startsWith("data:")) t.url = url
                if (isCur(t)) {
                    setLoading(true)
                    showUrl(url)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                t.loading = false
                if (url != null && !url.startsWith("data:")) t.url = url
                val title = view?.title
                if (title != null) t.title = title
                if (isCur(t)) {
                    setLoading(false)
                    showUrl(url)
                    updateBrowserNav()
                }
                if (!t.priv) addHistory(url, title)
                injectCosmetic(view, url)
                if (isCur(t)) updateShield()
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (url != null && !url.startsWith("data:")) t.url = url
                if (isCur(t)) {
                    showUrl(url)
                    updateBrowserNav()
                }
            }

            override fun onReceivedError(
                view: WebView?, request: WebResourceRequest?, error: WebResourceError?
            ) {
                if (request != null && request.isForMainFrame) {
                    view?.loadDataWithBaseURL(
                        null,
                        errorPage(error?.description?.toString() ?: "Erreur inconnue", request.url.toString()),
                        "text/html", "utf-8", request.url.toString()
                    )
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                handler?.cancel()
                val u = error?.url ?: ""
                view?.loadDataWithBaseURL(
                    null,
                    errorPage("Le certificat de sécurité de ce site n'est pas valide.", u),
                    "text/html", "utf-8", u
                )
            }
        }

        w.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (isCur(t)) {
                    progress.progress = newProgress
                    updateShield()
                    progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (title != null) t.title = title
            }

            override fun onCreateWindow(
                view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?
            ): Boolean {
                if (!isUserGesture || resultMsg == null || tabs.size >= 20) return false
                val nt = Tab()
                nt.priv = t.priv
                nt.popup = true
                tabs.add(nt)
                val nw = makeWebView(nt)
                nt.web = nw
                val transport = resultMsg.obj as WebView.WebViewTransport
                transport.webView = nw
                resultMsg.sendToTarget()
                selectTab(tabs.size - 1)
                show(3)
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                root.post {
                    val i = tabs.indexOfFirst { it.web === window }
                    if (i >= 0) {
                        closeTab(i)
                        if (screen == 3) show(if (tabs[cur].url.isBlank()) 0 else 3)
                        if (screen == 4) refreshTabs()
                    }
                }
            }

            override fun onShowCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
                if (view == null) return
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customCb = callback
                view.setBackgroundColor(0xFF000000.toInt())
                (window.decorView as ViewGroup).addView(view, ViewGroup.LayoutParams(MATCH, MATCH))
                setVideoFullscreen(true)
            }

            override fun onHideCustomView() {
                hideCustomView()
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: WebChromeClient.FileChooserParams?
            ): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = filePathCallback
                val i = fileChooserParams?.createIntent()
                if (i == null) {
                    fileCb = null
                    return false
                }
                return try {
                    startActivityForResult(i, REQ_FILE)
                    true
                } catch (e: Exception) {
                    fileCb?.onReceiveValue(null)
                    fileCb = null
                    false
                }
            }
        }
        return w
    }

    private fun hideCustomView() {
        val v = customView ?: return
        (window.decorView as ViewGroup).removeView(v)
        customView = null
        setVideoFullscreen(false)
        customCb?.onCustomViewHidden()
        customCb = null
        applyBars()
    }

    @Suppress("DEPRECATION")
    private fun setVideoFullscreen(on: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val c = window.insetsController ?: return
            if (on) {
                c.hide(WindowInsets.Type.systemBars())
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                c.show(WindowInsets.Type.systemBars())
            }
        } else {
            window.decorView.systemUiVisibility = if (on) {
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            } else {
                View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
    }

    private fun errorPage(msg: String, url: String): String =
        "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>" +
            "<body style='background:#0B0B14;color:#ECE9F7;font-family:sans-serif;padding:32px'>" +
            "<h2>Page inaccessible</h2><p>${TextUtils.htmlEncode(msg)}</p>" +
            "<p style='color:#A9A3C0;word-break:break-all'>${TextUtils.htmlEncode(url)}</p>" +
            "<p>Vérifie ta connexion puis recharge la page.</p></body></html>"

    private fun showUrl(url: String?) {
        if (url != null && !url.startsWith("data:") && !urlField.hasFocus()) urlField.setText(url)
    }

    private fun setLoading(on: Boolean) {
        loading = on
        reloadBtn.text = if (on) "✕" else "↻"
    }

    private fun updateBrowserNav() {
        backBtn.alpha = if (web.canGoBack()) 1f else 0.35f
        fwdBtn.alpha = if (web.canGoForward()) 1f else 0.35f
    }

    private fun desktopUa(): String =
        mobileUa.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)").replace(" Mobile", "")

    private fun setDesktop(on: Boolean) {
        desktop = on
        val ua = if (on) desktopUa() else mobileUa
        for (t in tabs) t.web?.settings?.userAgentString = ua
    }

    // ================= Téléchargements, voix, fichiers =================

    private fun startDownload(url: String?, ua: String?, cd: String?, mime: String?) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            toast("Ce type de téléchargement n'est pas pris en charge")
            return
        }
        if (Build.VERSION.SDK_INT < 29 &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDl = arrayOf(url, ua, cd, mime)
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), REQ_STORAGE)
            return
        }
        try {
            val name = URLUtil.guessFileName(url, cd, mime)
            val req = DownloadManager.Request(Uri.parse(url))
            if (mime != null) req.setMimeType(mime)
            val cookie = CookieManager.getInstance().getCookie(url)
            if (cookie != null) req.addRequestHeader("Cookie", cookie)
            if (ua != null) req.addRequestHeader("User-Agent", ua)
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = dm.enqueue(req)
            rememberDownload(id, name, url)
            toast("Téléchargement lancé : $name (voir Téléchargements)")
        } catch (e: Exception) {
            toast("Téléchargement impossible")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_STORAGE) {
            val p = pendingDl
            pendingDl = null
            if (p != null && grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                startDownload(p[0], p[1], p[2], p[3])
            } else {
                toast("Autorisation refusée")
            }
        }
    }

    private fun openDownloads() {
        show(5)
    }

    private fun startVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Parle maintenant")
        try {
            startActivityForResult(i, REQ_VOICE)
        } catch (e: Exception) {
            toast("Recherche vocale indisponible sur cet appareil")
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (t != null) openUrl(t)
        } else if (requestCode == 57 && resultCode == RESULT_OK) {
            val picked = data?.data
            if (picked != null) openPlayerUri(picked, null)
        } else if (requestCode == REQ_FILE) {
            fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            fileCb = null
        }
    }

    // ================= Bouton retour =================

    private fun handleBack() {
        if (sheetLayer.visibility == View.VISIBLE) {
            hideSheet()
            return
        }
        if (customView != null) {
            hideCustomView()
            return
        }
        if (pageFullscreen) {
            setPageFullscreen(false)
            return
        }
        if (findBar.visibility == View.VISIBLE) {
            closeFind()
            return
        }
        when (screen) {
            3 -> if (web.canGoBack()) web.goBack() else show(0)
            1, 2, 5 -> show(0)
            4 -> show(if (prevScreen == 3 && tabs[cur].url.isBlank()) 0 else prevScreen)
            else -> finish()
        }
    }

    private fun setupBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                OnBackInvokedCallback { handleBack() }
            )
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        handleBack()
    }

    // ================= Menus et boîtes de dialogue =================

    private fun dialogBuilder(): AlertDialog.Builder = AlertDialog.Builder(
        this,
        if (isDark()) android.R.style.Theme_Material_Dialog_Alert
        else android.R.style.Theme_Material_Light_Dialog_Alert
    )

    private fun confirm(msg: String, onYes: () -> Unit) {
        dialogBuilder().setMessage(msg)
            .setPositiveButton("Oui") { _, _ -> onYes() }
            .setNegativeButton("Non", null)
            .show()
    }

    private fun modeName(): String =
        arrayOf("Automatique", "Sombre", "Clair")[prefs.getInt("mode", 0).coerceIn(0, 2)]

    private fun showMenu() {
        val items = ArrayList<MenuItem>()
        val inBrowser = screen == 3
        items.add(MenuItem("+", "Nouvel onglet") { openNewTab(false) })
        items.add(MenuItem("◆", "Nouvel onglet privé") { openNewTab(true) })
        items.add(MenuItem("□", "Onglets (" + tabs.size + ")") { openTabManager() })
        if (inBrowser) {
            items.add(MenuItem("✕", "Fermer cet onglet") {
                closeTab(cur)
                show(if (tabs[cur].url.isBlank()) 0 else 3)
            })
        }
        items.add(MenuItem("", "") {})
        items.add(MenuItem("↺", "Historique") { show(1) })
        items.add(MenuItem("★", "Favoris") { show(2) })
        items.add(MenuItem("↓", "Téléchargements") { openDownloads() })
        items.add(MenuItem("►", "Ouvrir une vidéo locale") { pickLocalMedia() })
        items.add(MenuItem("?", "Diagnostic vidéo") { mediaDiagnostic() })
        if (inBrowser) {
            items.add(MenuItem("", "") {})
            if (tabs[cur].mediaUrl != null) items.add(MenuItem("►", "Lire dans le lecteur BrowserLC") { playCurrentMedia() })
            items.add(MenuItem("↗", "Partager la page") { share() })
            items.add(MenuItem("/", "Rechercher dans la page") { openFind() })
            items.add(MenuItem("A", "Traduire la page") { translatePage() })
            items.add(MenuItem("±", "Niveau de zoom") { zoomDialog() })
            items.add(MenuItem("▭", if (desktop) "Version mobile" else "Version ordinateur") {
                setDesktop(!desktop)
                web.reload()
            })
            items.add(MenuItem("▣", "Plein écran") { setPageFullscreen(true) })
            items.add(MenuItem("P", "Enregistrer en PDF") { savePdf() })
            items.add(MenuItem("◻", "Capturer l'écran") { screenshot() })
        }
        items.add(MenuItem("", "") {})
        items.add(MenuItem("⊘", "Bloqueur de pubs (" + adBlock.blockedTotal() + ")") { openAdDashboard() })
        items.add(MenuItem("◐", "Couleur du thème") { pickColor() })
        items.add(MenuItem("☾", "Mode : " + modeName()) { pickMode() })
        items.add(MenuItem("◎", "Moteur : " + engines[engineIndex()].name) { pickEngine() })
        items.add(MenuItem("✕", "Effacer l'historique") {
            confirm("Effacer tout l'historique ?") { clearHistory() }
        })
        items.add(MenuItem("✕", "Effacer cookies et cache") {
            confirm("Effacer les cookies et le cache ? Tu seras déconnecté des sites.") { clearBrowsingData() }
        })
        items.add(MenuItem("i", "À propos") { about() })

        var dlg: AlertDialog? = null
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(8), 0, dp(8))

        if (inBrowser) {
            val top = LinearLayout(this)
            top.orientation = LinearLayout.HORIZONTAL
            top.gravity = Gravity.CENTER
            top.setPadding(dp(12), dp(8), dp(12), dp(8))
            val icons = arrayOf("←", "→", if (isFav()) "★" else "☆", "↓", "↻")
            val enabled = booleanArrayOf(web.canGoBack(), web.canGoForward(), true, true, true)
            for (k in icons.indices) {
                val b = tv(icons[k], 20f, if (enabled[k]) WHITE else 0xFF77747C.toInt(), true)
                b.gravity = Gravity.CENTER
                b.background = rounded(0xFF3A3840.toInt(), 24, 0, 0)
                b.setOnClickListener {
                    dlg?.dismiss()
                    when (k) {
                        0 -> if (web.canGoBack()) web.goBack()
                        1 -> if (web.canGoForward()) web.goForward()
                        2 -> toggleFav()
                        3 -> openDownloads()
                        else -> web.reload()
                    }
                }
                val bl = lpw(0, dp(48), 1f)
                bl.setMargins(dp(4), 0, dp(4), 0)
                top.addView(b, bl)
            }
            col.addView(top, lp(MATCH, WRAP))
        }

        for (m in items) {
            if (m.label.isEmpty()) {
                val line = View(this)
                line.setBackgroundColor(0x33FFFFFF)
                val ll = lp(MATCH, dp(1))
                ll.setMargins(dp(16), dp(6), dp(16), dp(6))
                col.addView(line, ll)
            } else {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(dp(20), dp(13), dp(20), dp(13))
                val g = tv(m.glyph, 20f, 0xFFCFCBD8.toInt(), true)
                g.gravity = Gravity.CENTER
                row.addView(g, lp(dp(36), WRAP))
                val l = tv(m.label, 16f, WHITE, false)
                val lLp = lpw(0, WRAP, 1f)
                lLp.leftMargin = dp(14)
                row.addView(l, lLp)
                row.setOnClickListener {
                    dlg?.dismiss()
                    m.action()
                }
                col.addView(row, lp(MATCH, WRAP))
            }
        }

        val sv = ScrollView(this)
        sv.addView(col)
        val d = AlertDialog.Builder(this).setView(sv).create()
        d.window?.setBackgroundDrawable(rounded(0xFF2B2930.toInt(), 24, 0, 0))
        dlg = d
        d.show()
    }

    private fun pickColor() {
        val names = palettes.map { it.name }.toTypedArray()
        dialogBuilder().setTitle("Couleur du thème")
            .setSingleChoiceItems(names, prefs.getInt("palette", 0)) { d, i ->
                prefs.edit().putInt("palette", i).apply()
                applyTheme()
                d.dismiss()
            }.show()
    }

    private fun pickMode() {
        dialogBuilder().setTitle("Mode")
            .setSingleChoiceItems(arrayOf("Automatique", "Sombre", "Clair"), prefs.getInt("mode", 0)) { d, i ->
                prefs.edit().putInt("mode", i).apply()
                applyTheme()
                d.dismiss()
            }.show()
    }

    private fun engineIndex(): Int = prefs.getInt("engine", 3).coerceIn(0, engines.lastIndex)

    private fun searchBase(): String = engines[engineIndex()].url

    private fun pickEngine() {
        val names = engines.map { it.name }.toTypedArray()
        dialogBuilder().setTitle("Moteur de recherche")
            .setSingleChoiceItems(names, engineIndex()) { d, i ->
                prefs.edit().putInt("engine", i).apply()
                toast("Recherche : " + engines[i].name)
                d.dismiss()
            }.show()
    }

    private fun cycleMode() {
        val m = (prefs.getInt("mode", 0) + 1) % 3
        prefs.edit().putInt("mode", m).apply()
        applyTheme()
        toast("Mode : " + modeName())
    }

    private fun share() {
        val u = web.url ?: return
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, u)
        startActivity(Intent.createChooser(i, null))
    }

    private fun clearBrowsingData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        web.clearCache(true)
        WebStorage.getInstance().deleteAllData()
        toast("Cookies et cache effacés")
    }

    private fun about() {
        dialogBuilder().setTitle("BrowserLC")
            .setMessage(
                "Navigateur léger, gratuit et sans publicité intégrée.\n\n" +
                    "Tes données (historique, favoris, raccourcis) restent uniquement sur ton téléphone.\n\n" +
                    "Le mode privé et le bloqueur de publicités arriveront dans une prochaine version."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    // ================= Thème =================

    private fun isDark(): Boolean = when (prefs.getInt("mode", 0)) {
        1 -> true
        2 -> false
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun browserBar(): Int = if (isDark()) 0xFF12101C.toInt() else 0xFFF4F1FA.toInt()

    private fun applyTheme() {
        val acc = accent()
        val dark = isDark()
        val field = if (dark) 0xFF211D33.toInt() else 0xFFE4DEF3.toInt()
        val text = if (dark) 0xFFECE9F7.toInt() else 0xFF1B1730.toInt()
        val hint = if (dark) 0xFF8A85A3.toInt() else 0xFF6F6A85.toInt()

        browserLayer.setBackgroundColor(browserBar())
        val bg = GradientDrawable()
        bg.cornerRadius = dp(22).toFloat()
        bg.setColor(field)
        bg.setStroke(dp(1), (acc and 0x00FFFFFF) or 0x66000000)
        urlField.background = bg
        urlField.setTextColor(text)
        urlField.setHintTextColor(hint)
        barButtons.forEach { it.setTextColor(acc) }
        tabBtn.setTextColor(acc)
        tabBtn.background = rounded(0, 7, 2, acc)
        findBar.setBackgroundColor(browserBar())
        findField.setTextColor(text)
        findField.setHintTextColor(hint)
        findCount.setTextColor(text)
        findButtons.forEach { it.setTextColor(acc) }
        progress.progressTintList = ColorStateList.valueOf(acc)
        progress.progressBackgroundTintList = ColorStateList.valueOf(0x00000000)
        updateBrowserNav()

        if (acc != homeAccent) {
            homeAccent = acc
            buildHome()
            buildPrivHome()
        }
        updateNav()
        if (screen == 1 || screen == 2) listAction.setTextColor(acc)
        applyBars()
    }

    @Suppress("DEPRECATION")
    private fun applyBars() {
        val inBrowser = screen == 3
        val color = if (inBrowser) browserBar() else BG
        root.setBackgroundColor(color)
        if (Build.VERSION.SDK_INT < 30) {
            window.statusBarColor = color
            window.navigationBarColor = if (inBrowser) color else NAV_BG
        }
        lightIcons(inBrowser && !isDark())
    }

    @Suppress("DEPRECATION")
    private fun lightIcons(light: Boolean) {
        if (customView != null) return
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        } else {
            val flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            val cur = window.decorView.systemUiVisibility
            window.decorView.systemUiVisibility = if (light) cur or flags else cur and flags.inv()
        }
    }

    // ================= Cycle de vie =================

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyTheme()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        applyTheme()
        resumeAnims()
    }

    override fun onPause() {
        pauseAnims()
        adBlock.flush()
        for (t in tabs) t.web?.onPause()
        saveTabs()
        super.onPause()
    }

    override fun onDestroy() {
        for (a in homePulses) a.cancel()
        for (a in privPulses) a.cancel()
        stopDlPolling()
        webHolder.removeAllViews()
        for (t in tabs) {
            t.web?.destroy()
            t.web = null
        }
        cleanupPrivate()
        super.onDestroy()
    }
}
