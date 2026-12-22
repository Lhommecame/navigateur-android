package com.lhommecame.browserlc

import android.Manifest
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
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.speech.RecognizerIntent
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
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

class MainActivity : Activity() {

    private class Palette(val name: String, val accent: Int)
    private class Site(val label: String, val url: String, val icon: Int)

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
    private lateinit var web: WebView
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
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        buildUi()
        setupWebView()
        setupBack()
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

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(8), dp(6), dp(8), dp(6))
        top.addView(urlField, lp(MATCH, dp(44)))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        progress.visibility = View.INVISIBLE

        web = WebView(this)

        bottomBar = LinearLayout(this)
        bottomBar.orientation = LinearLayout.HORIZONTAL
        backBtn = makeButton("‹") { if (web.canGoBack()) web.goBack() }
        fwdBtn = makeButton("›") { if (web.canGoForward()) web.goForward() }
        reloadBtn = makeButton("↻") { if (loading) web.stopLoading() else web.reload() }
        makeButton("⌂") { show(0) }
        makeButton("⋮") { showMenu() }

        browserLayer.addView(top, lp(MATCH, WRAP))
        browserLayer.addView(progress, lp(MATCH, dp(3)))
        browserLayer.addView(web, lpw(MATCH, 0, 1f))
        browserLayer.addView(bottomBar, lp(MATCH, WRAP))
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

        mainLayer.addView(content, lpw(MATCH, 0, 1f))
        buildNav()
        mainLayer.addView(nav, lp(MATCH, WRAP))
    }

    // ---------- Écran d'accueil ----------

    private fun buildHome() {
        val acc = accent()
        homeCol.removeAllViews()

        // En-tête
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(16), dp(14), dp(10), 0)
        header.addView(img(R.drawable.img_logo), lp(dp(56), dp(34)))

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

        // Image principale
        val hero = img(R.drawable.img_hero)
        hero.adjustViewBounds = true
        val heroLp = lp(MATCH, WRAP)
        heroLp.topMargin = -dp(24)
        homeCol.addView(hero, heroLp)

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
        nav = LinearLayout(this)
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
        screen = s
        browserLayer.visibility = if (s == 3) View.VISIBLE else View.GONE
        mainLayer.visibility = if (s == 3) View.GONE else View.VISIBLE
        homeScroll.visibility = if (s == 0) View.VISIBLE else View.GONE
        listPanel.visibility = if (s == 1 || s == 2) View.VISIBLE else View.GONE
        if (s == 1 || s == 2) refreshList()
        updateNav()
        applyBars()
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
        web.loadUrl(url)
        hideKeyboard()
        show(3)
    }

    // ================= Navigation web =================

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val s = web.settings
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
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        mobileUa = s.userAgentString.replace("; wv", "").replace("Version/4.0 ", "")
        s.userAgentString = mobileUa
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            startDownload(url, userAgent, contentDisposition, mimeType)
        }

        web.webViewClient = object : WebViewClient() {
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
                setLoading(true)
                showUrl(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                setLoading(false)
                showUrl(url)
                updateBrowserNav()
                addHistory(url, view?.title)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                showUrl(url)
                updateBrowserNav()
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

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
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
        web.settings.userAgentString = if (on) desktopUa() else mobileUa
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
            dm.enqueue(req)
            toast("Téléchargement : $name")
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
        try {
            startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (e: Exception) {
            toast("Impossible d'ouvrir les téléchargements")
        }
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
        } else if (requestCode == REQ_FILE) {
            fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            fileCb = null
        }
    }

    // ================= Bouton retour =================

    private fun handleBack() {
        if (customView != null) {
            hideCustomView()
            return
        }
        when (screen) {
            3 -> if (web.canGoBack()) web.goBack() else show(0)
            1, 2 -> show(0)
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
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        labels.add("Couleur du thème")
        actions.add { pickColor() }
        labels.add("Mode : " + modeName())
        actions.add { pickMode() }
        labels.add("Moteur de recherche : " + engines[engineIndex()].name)
        actions.add { pickEngine() }
        if (screen == 3) {
            labels.add(if (desktop) "Version mobile" else "Version ordinateur")
            actions.add {
                setDesktop(!desktop)
                web.reload()
            }
            labels.add(if (isFav()) "Retirer des favoris" else "Ajouter aux favoris")
            actions.add { toggleFav() }
            labels.add("Partager la page")
            actions.add { share() }
        }
        labels.add("Effacer l'historique")
        actions.add { confirm("Effacer tout l'historique ?") { clearHistory() } }
        labels.add("Effacer cookies et cache")
        actions.add {
            confirm("Effacer les cookies et le cache ? Tu seras déconnecté des sites.") { clearBrowsingData() }
        }
        labels.add("À propos")
        actions.add { about() }
        dialogBuilder().setItems(labels.toTypedArray()) { _, which -> actions[which]() }.show()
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
        progress.progressTintList = ColorStateList.valueOf(acc)
        progress.progressBackgroundTintList = ColorStateList.valueOf(0x00000000)
        updateBrowserNav()

        if (acc != homeAccent) {
            homeAccent = acc
            buildHome()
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
    }

    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        browserLayer.removeView(web)
        web.destroy()
        super.onDestroy()
    }
}
