package com.lhommecame.browserlc

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {

    private class Palette(val name: String, val accent: Int)

    private val palettes = listOf(
        Palette("Violet LC", 0xFF8B5CF6.toInt()),
        Palette("Cyan néon", 0xFF22D3EE.toInt()),
        Palette("Bleu", 0xFF3B82F6.toInt()),
        Palette("Vert", 0xFF22C55E.toInt()),
        Palette("Rouge", 0xFFEF4444.toInt()),
        Palette("Orange", 0xFFF59E0B.toInt()),
        Palette("Rose", 0xFFEC4899.toInt())
    )

    companion object {
        private const val HOME = "https://duckduckgo.com/"
        private const val SEARCH = "https://duckduckgo.com/?q="
    }

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

    private lateinit var prefs: SharedPreferences
    private lateinit var root: LinearLayout
    private lateinit var urlField: EditText
    private lateinit var progress: ProgressBar
    private lateinit var web: WebView
    private lateinit var bottomBar: LinearLayout
    private lateinit var backBtn: TextView
    private lateinit var fwdBtn: TextView
    private lateinit var reloadBtn: TextView
    private val buttons = mutableListOf<TextView>()

    private var loading = false
    private var desktop = false
    private lateinit var mobileUa: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("browserlc", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        buildUi()
        setupWebView()
        setupBack()
        applyTheme()
        web.loadUrl(intent?.data?.toString() ?: HOME)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---------- Interface ----------

    private fun buildUi() {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.isFocusableInTouchMode = true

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
                go()
                true
            } else false
        }

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(8), dp(6), dp(8), dp(6))
        top.addView(urlField, LinearLayout.LayoutParams(MATCH, dp(44)))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        progress.visibility = View.INVISIBLE

        web = WebView(this)

        bottomBar = LinearLayout(this)
        bottomBar.orientation = LinearLayout.HORIZONTAL
        backBtn = makeButton("‹") { if (web.canGoBack()) web.goBack() }
        fwdBtn = makeButton("›") { if (web.canGoForward()) web.goForward() }
        reloadBtn = makeButton("↻") { if (loading) web.stopLoading() else web.reload() }
        makeButton("⌂") { web.loadUrl(HOME) }
        makeButton("⋮") { showMenu() }

        root.addView(top, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(progress, LinearLayout.LayoutParams(MATCH, dp(3)))
        root.addView(web, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(bottomBar, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))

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

    private fun makeButton(label: String, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = label
        b.textSize = 26f
        b.gravity = Gravity.CENTER
        b.setOnClickListener { onClick() }
        buttons.add(b)
        bottomBar.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f))
        return b
    }

    // ---------- Navigation ----------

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
        s.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        mobileUa = s.userAgentString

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
                updateNav()
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                showUrl(url)
                updateNav()
            }

            override fun onReceivedError(
                view: WebView?, request: WebResourceRequest?, error: WebResourceError?
            ) {
                if (request != null && request.isForMainFrame) {
                    view?.loadDataWithBaseURL(
                        null,
                        errorPage(error?.description?.toString() ?: "Erreur inconnue"),
                        "text/html", "utf-8", request.url.toString()
                    )
                }
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.INVISIBLE
            }
        }
    }

    private fun errorPage(msg: String): String =
        "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>" +
            "<body style='background:#0B0B14;color:#ECE9F7;font-family:sans-serif;padding:32px'>" +
            "<h2>Page inaccessible</h2><p>${TextUtils.htmlEncode(msg)}</p>" +
            "<p>Vérifie ta connexion puis recharge la page.</p></body></html>"

    private fun toUrl(input: String): String {
        val s = input.trim()
        if (s.isEmpty()) return HOME
        if (s.startsWith("http://") || s.startsWith("https://")) return s
        val looksLikeHost = !s.contains(" ") && s.contains(".")
        return if (looksLikeHost) "https://$s" else SEARCH + Uri.encode(s)
    }

    private fun go() {
        web.loadUrl(toUrl(urlField.text.toString()))
        urlField.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(urlField.windowToken, 0)
        web.requestFocus()
    }

    private fun showUrl(url: String?) {
        if (url != null && !url.startsWith("data:") && !urlField.hasFocus()) urlField.setText(url)
    }

    private fun setLoading(on: Boolean) {
        loading = on
        reloadBtn.text = if (on) "✕" else "↻"
    }

    private fun updateNav() {
        backBtn.alpha = if (web.canGoBack()) 1f else 0.35f
        fwdBtn.alpha = if (web.canGoForward()) 1f else 0.35f
    }

    // ---------- Bouton retour ----------

    private fun handleBack() {
        if (web.canGoBack()) web.goBack() else finish()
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

    // ---------- Menu ----------

    private fun dialogBuilder(): AlertDialog.Builder = AlertDialog.Builder(
        this,
        if (isDark()) android.R.style.Theme_Material_Dialog_Alert
        else android.R.style.Theme_Material_Light_Dialog_Alert
    )

    private fun modeName(): String =
        arrayOf("Automatique", "Sombre", "Clair")[prefs.getInt("mode", 0).coerceIn(0, 2)]

    private fun showMenu() {
        val items = arrayOf(
            "Couleur du thème",
            "Mode : " + modeName(),
            if (desktop) "Version mobile" else "Version ordinateur",
            "Partager la page"
        )
        dialogBuilder().setItems(items) { _, which ->
            when (which) {
                0 -> pickColor()
                1 -> pickMode()
                2 -> toggleDesktop()
                3 -> share()
            }
        }.show()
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

    private fun toggleDesktop() {
        desktop = !desktop
        web.settings.userAgentString = if (desktop) {
            mobileUa.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)")
                .replace(" Mobile", "")
        } else mobileUa
        web.reload()
    }

    private fun share() {
        val u = web.url ?: return
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, u)
        startActivity(Intent.createChooser(i, null))
    }

    // ---------- Thème ----------

    private fun isDark(): Boolean = when (prefs.getInt("mode", 0)) {
        1 -> true
        2 -> false
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    @Suppress("DEPRECATION")
    private fun applyTheme() {
        val p = palettes[prefs.getInt("palette", 0).coerceIn(0, palettes.lastIndex)]
        val dark = isDark()
        val bar = if (dark) 0xFF12101C.toInt() else 0xFFF4F1FA.toInt()
        val field = if (dark) 0xFF211D33.toInt() else 0xFFE4DEF3.toInt()
        val text = if (dark) 0xFFECE9F7.toInt() else 0xFF1B1730.toInt()
        val hint = if (dark) 0xFF8A85A3.toInt() else 0xFF6F6A85.toInt()

        root.setBackgroundColor(bar)
        val bg = GradientDrawable()
        bg.cornerRadius = dp(22).toFloat()
        bg.setColor(field)
        bg.setStroke(dp(1), (p.accent and 0x00FFFFFF) or 0x66000000)
        urlField.background = bg
        urlField.setTextColor(text)
        urlField.setHintTextColor(hint)
        buttons.forEach { it.setTextColor(p.accent) }
        progress.progressTintList = ColorStateList.valueOf(p.accent)
        progress.progressBackgroundTintList = ColorStateList.valueOf(0x00000000)

        if (Build.VERSION.SDK_INT < 30) {
            window.statusBarColor = bar
            window.navigationBarColor = bar
        }
        lightIcons(!dark)
        updateNav()
    }

    @Suppress("DEPRECATION")
    private fun lightIcons(light: Boolean) {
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

    // ---------- Cycle de vie ----------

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
        root.removeView(web)
        web.destroy()
        super.onDestroy()
    }
}
