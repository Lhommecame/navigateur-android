package com.lhommecame.browserlc

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.webkit.WebResourceResponse
import org.json.JSONArray
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/**
 * Bloqueur de publicités et de pisteurs de BrowserLC.
 * - Lit des listes au format Adblock Plus (EasyList, EasyPrivacy) stockées en local.
 * - Bloque les requêtes réseau (domaines et motifs) et masque les bannières restantes (CSS).
 * - Aucun serveur personnel : les listes viennent de sources publiques, mises à jour au plus une fois par semaine.
 */
class AdBlocker(private val ctx: Context) {

    class Rule(
        val pat: String,
        val domainAnchor: Boolean,
        val startAnchor: Boolean,
        val endAnchor: Boolean,
        val thirdParty: Int,
        val types: Int,
        val domains: List<String>?,
        val notDomains: List<String>?
    )

    private class Engine {
        val blocked = HashMap<String, Int>()
        val allowed = HashMap<String, Int>()
        val index = HashMap<String, ArrayList<Rule>>()
        val misc = ArrayList<Rule>()
        val exIndex = HashMap<String, ArrayList<Rule>>()
        val exMisc = ArrayList<Rule>()
        val generic = ArrayList<String>()
        val site = HashMap<String, ArrayList<String>>()
        var count = 0
    }

    companion object {
        const val T_SCRIPT = 1
        const val T_IMAGE = 2
        const val T_CSS = 4
        const val T_XHR = 8
        const val T_SUBDOC = 16
        const val T_MEDIA = 32
        const val T_FONT = 64
        const val T_OTHER = 128

        private val LISTS = arrayOf(
            arrayOf("easylist", "https://easylist.to/easylist/easylist.txt"),
            arrayOf("easyprivacy", "https://easylist.to/easylist/easyprivacy.txt")
        )
        private const val WEEK = 7L * 24L * 3600L * 1000L

        fun emptyResponse(): WebResourceResponse =
            WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

        fun blockedPage(url: String): WebResourceResponse {
            val html = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>" +
                "<body style='background:#0B0B14;color:#ECE9F7;font-family:sans-serif;padding:32px'>" +
                "<h2>Bloqué par BrowserLC</h2>" +
                "<p>Cette adresse est connue pour diffuser des publicités ou du pistage.</p>" +
                "<p style='color:#A9A3C0;word-break:break-all'>" + TextUtils.htmlEncode(url) + "</p></body></html>"
            return WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(html.toByteArray()))
        }
    }

    private val prefs = ctx.getSharedPreferences("browserlc", Context.MODE_PRIVATE)
    private val ui = Handler(Looper.getMainLooper())
    private val total = AtomicLong(prefs.getLong("adb_total", 0L))

    @Volatile
    private var engine: Engine? = null

    @Volatile
    var ready = false

    @Volatile
    private var enabledCache = prefs.getBoolean("adb_on", true)

    @Volatile
    private var white: Set<String> = HashSet(prefs.getStringSet("adb_white", emptySet()) ?: emptySet())

    var enabled: Boolean
        get() = enabledCache
        set(v) {
            enabledCache = v
            prefs.edit().putBoolean("adb_on", v).apply()
        }

    // ---------- Statistiques ----------

    fun blockedTotal(): Long = total.get()

    fun countBlocked() {
        val v = total.incrementAndGet()
        if (v % 25L == 0L) prefs.edit().putLong("adb_total", v).apply()
    }

    fun flush() {
        prefs.edit().putLong("adb_total", total.get()).apply()
    }

    fun resetStats() {
        total.set(0L)
        prefs.edit().putLong("adb_total", 0L).apply()
    }

    fun ruleCount(): Int = engine?.count ?: 0

    fun lastUpdate(): Long = prefs.getLong("adb_last", 0L)

    // ---------- Sites exclus ----------

    fun isWhitelisted(host: String?): Boolean {
        if (host == null) return false
        var h = host.lowercase()
        while (true) {
            if (white.contains(h)) return true
            val i = h.indexOf('.')
            if (i < 0) return false
            h = h.substring(i + 1)
        }
    }

    fun setWhitelisted(host: String, on: Boolean) {
        val s = HashSet(white)
        if (on) s.add(host.lowercase()) else s.remove(host.lowercase())
        white = s
        prefs.edit().putStringSet("adb_white", s).apply()
    }

    // ---------- Chargement des listes ----------

    fun load() {
        Thread {
            try {
                engine = build()
                ready = true
            } catch (t: Throwable) {
                ready = false
            }
        }.start()
    }

    private fun build(): Engine {
        val e = Engine()
        try {
            ctx.assets.open("adblock_default.txt").use { parseStream(it, e) }
        } catch (ex: Exception) {
            // liste de départ absente
        }
        val files = File(ctx.filesDir, "adblock").listFiles()
        if (files != null) {
            for (f in files) {
                if (f.name.endsWith(".txt")) f.inputStream().use { parseStream(it, e) }
            }
        }
        return e
    }

    private fun parseStream(inp: InputStream, e: Engine) {
        val r = BufferedReader(InputStreamReader(inp, "UTF-8"), 65536)
        var line = r.readLine()
        while (line != null) {
            try {
                parseLine(line, e)
            } catch (ex: Exception) {
                // ligne ignorée
            }
            line = r.readLine()
        }
    }

    private fun parseLine(raw: String, e: Engine) {
        val line = raw.trim()
        if (line.isEmpty()) return
        val c0 = line[0]
        if (c0 == '!' || c0 == '[') return
        if (line.contains("#@#") || line.contains("#?#") || line.contains("#\$#") ||
            line.contains("#%#") || line.contains("##+js")
        ) return
        val ci = line.indexOf("##")
        if (ci >= 0) {
            val sel = line.substring(ci + 2).trim()
            if (sel.isEmpty() || sel.length > 200) return
            if (sel.contains(":-abp") || sel.contains(":has(") || sel.contains(":xpath") ||
                sel.contains(":contains") || sel.contains(":matches") || sel.contains("{") || sel.contains("}")
            ) return
            val doms = line.substring(0, ci)
            if (doms.isEmpty()) {
                if (e.generic.size < 2500) e.generic.add(sel)
            } else {
                for (d in doms.split(',')) {
                    val dd = d.trim().lowercase()
                    if (dd.isEmpty() || dd[0] == '~') continue
                    val l = e.site.getOrPut(dd) { ArrayList() }
                    if (l.size < 200) l.add(sel)
                }
            }
            return
        }
        networkRule(line, e)
    }

    private fun networkRule(raw: String, e: Engine) {
        var line = raw
        var exception = false
        if (line.startsWith("@@")) {
            exception = true
            line = line.substring(2)
        }
        var thirdParty = 0
        var types = 0
        var domains: ArrayList<String>? = null
        var notDomains: ArrayList<String>? = null
        val di = line.lastIndexOf('$')
        if (di >= 0) {
            val opts = line.substring(di + 1)
            line = line.substring(0, di)
            for (o0 in opts.split(',')) {
                val o = o0.trim().lowercase()
                when {
                    o == "third-party" || o == "3p" -> thirdParty = 1
                    o == "~third-party" || o == "1p" || o == "first-party" -> thirdParty = 2
                    o == "important" || o == "match-case" -> {}
                    o == "script" -> types = types or T_SCRIPT
                    o == "image" -> types = types or T_IMAGE
                    o == "stylesheet" -> types = types or T_CSS
                    o == "xmlhttprequest" -> types = types or T_XHR
                    o == "subdocument" -> types = types or T_SUBDOC
                    o == "media" -> types = types or T_MEDIA
                    o == "font" -> types = types or T_FONT
                    o == "other" || o == "ping" || o == "object" -> types = types or T_OTHER
                    o.startsWith("domain=") -> {
                        for (d in o.substring(7).split('|')) {
                            if (d.isEmpty()) continue
                            if (d.startsWith("~")) {
                                if (notDomains == null) notDomains = ArrayList()
                                notDomains.add(d.substring(1))
                            } else {
                                if (domains == null) domains = ArrayList()
                                domains.add(d)
                            }
                        }
                    }
                    else -> return
                }
            }
        }
        if (line.length > 2 && line.startsWith("/") && line.endsWith("/")) return
        var p = line.lowercase()
        var domainAnchor = false
        var startAnchor = false
        var endAnchor = false
        if (p.startsWith("||")) {
            domainAnchor = true
            p = p.substring(2)
        } else if (p.startsWith("|")) {
            startAnchor = true
            p = p.substring(1)
        }
        if (p.endsWith("|")) {
            endAnchor = true
            p = p.substring(0, p.length - 1)
        }
        if (p.isEmpty()) return
        var stars = 0
        for (ch in p) if (ch == '*') stars++
        if (stars > 4) return

        // Règle simple "||domaine^" : stockée dans une table rapide
        if (domainAnchor && types == 0 && domains == null && notDomains == null && !endAnchor) {
            var hostPart = p
            if (hostPart.endsWith("^")) hostPart = hostPart.substring(0, hostPart.length - 1)
            if (hostPart.isNotEmpty() && hostPart.all { it.isLetterOrDigit() || it == '.' || it == '-' }) {
                if (thirdParty == 2) return
                val flag = if (thirdParty == 1) 1 else 0
                if (exception) {
                    e.allowed[hostPart] = 0
                } else {
                    val old = e.blocked[hostPart]
                    if (old == null || flag < old) e.blocked[hostPart] = flag
                }
                e.count++
                return
            }
        }

        val rule = Rule(p, domainAnchor, startAnchor, endAnchor, thirdParty, types, domains, notDomains)
        val token = bestToken(p, domainAnchor, startAnchor, endAnchor)
        val idx = if (exception) e.exIndex else e.index
        val misc = if (exception) e.exMisc else e.misc
        if (token != null) {
            idx.getOrPut(token) { ArrayList() }.add(rule)
        } else if (misc.size < 4000) {
            misc.add(rule)
        }
        e.count++
    }

    private fun isAlnum(c: Char): Boolean = (c in 'a'..'z') || (c in '0'..'9')

    private fun bestToken(p: String, dAnchor: Boolean, sAnchor: Boolean, eAnchor: Boolean): String? {
        var best: String? = null
        val n = p.length
        var i = 0
        while (i < n) {
            if (isAlnum(p[i])) {
                var j = i
                while (j < n && isAlnum(p[j])) j++
                val leftOk = if (i == 0) (dAnchor || sAnchor) else (p[i - 1] != '*')
                val rightOk = if (j == n) eAnchor else (p[j] != '*')
                if (j - i >= 3 && leftOk && rightOk) {
                    if (best == null || j - i > best.length) best = p.substring(i, j)
                }
                i = j
            } else {
                i++
            }
        }
        return best
    }

    // ---------- Décision de blocage ----------

    fun shouldBlock(urlStr: String, pageHost: String?, isMain: Boolean, accept: String?): Boolean {
        if (!enabledCache || !ready) return false
        val e = engine ?: return false
        val url = urlStr.lowercase()
        val se = url.indexOf("://")
        if (se < 0 || se > 6) return false
        val hs = se + 3
        var he = url.length
        for (k in hs until url.length) {
            val ch = url[k]
            if (ch == '/' || ch == '?' || ch == '#' || ch == ':') {
                he = k
                break
            }
        }
        val host = url.substring(hs, he)
        if (host.isEmpty()) return false
        if (pageHost != null && isWhitelisted(pageHost)) return false
        val ph = pageHost?.lowercase()
        val third = ph != null && base(host) != base(ph)
        if (domainHit(e.allowed, host) >= 0) return false
        val flag = domainHit(e.blocked, host)
        if (flag == 0 || (flag == 1 && third)) return true
        if (isMain) return false
        val type = guessType(url, he, accept)
        if (hit(e.index, e.misc, url, hs, he, third, type, ph)) {
            if (!hit(e.exIndex, e.exMisc, url, hs, he, third, type, ph)) return true
        }
        return false
    }

    private fun domainHit(m: HashMap<String, Int>, host: String): Int {
        var h = host
        while (true) {
            val v = m[h]
            if (v != null) return v
            val i = h.indexOf('.')
            if (i < 0) return -1
            h = h.substring(i + 1)
        }
    }

    private fun base(h: String): String {
        val parts = h.split('.')
        if (parts.size <= 2) return h
        val last = parts[parts.size - 1]
        val sec = parts[parts.size - 2]
        val n = if (last.length == 2 &&
            (sec == "co" || sec == "com" || sec == "org" || sec == "net" || sec == "gov" || sec == "edu" || sec == "ac")
        ) 3 else 2
        return parts.subList(parts.size - n, parts.size).joinToString(".")
    }

    private fun guessType(url: String, hostEnd: Int, accept: String?): Int {
        var pathEnd = url.length
        val q = url.indexOf('?')
        if (q >= 0) pathEnd = q
        val h = url.indexOf('#')
        if (h in 0 until pathEnd) pathEnd = h
        val dot = url.lastIndexOf('.', pathEnd - 1)
        val ext = if (dot > hostEnd) url.substring(dot + 1, pathEnd) else ""
        return when (ext) {
            "js" -> T_SCRIPT
            "css" -> T_CSS
            "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp" -> T_IMAGE
            "woff", "woff2", "ttf", "otf" -> T_FONT
            "mp4", "webm", "m3u8", "mp3", "ogg" -> T_MEDIA
            else -> {
                val a = accept?.lowercase() ?: ""
                if (a.contains("image/")) T_IMAGE else if (a.contains("text/css")) T_CSS else 0
            }
        }
    }

    private fun hit(
        index: HashMap<String, ArrayList<Rule>>, misc: ArrayList<Rule>, url: String,
        hs: Int, he: Int, third: Boolean, type: Int, ph: String?
    ): Boolean {
        val n = url.length
        var i = 0
        while (i < n) {
            if (isAlnum(url[i])) {
                var j = i
                while (j < n && isAlnum(url[j])) j++
                if (j - i >= 3) {
                    val l = index[url.substring(i, j)]
                    if (l != null) {
                        for (r in l) {
                            if (ruleApplies(r, third, type, ph) && matches(r, url, hs, he)) return true
                        }
                    }
                }
                i = j
            } else {
                i++
            }
        }
        for (r in misc) {
            if (ruleApplies(r, third, type, ph) && matches(r, url, hs, he)) return true
        }
        return false
    }

    private fun ruleApplies(r: Rule, third: Boolean, type: Int, ph: String?): Boolean {
        if (r.thirdParty == 1 && !third) return false
        if (r.thirdParty == 2 && third) return false
        if (r.types != 0 && (type == 0 || (r.types and type) == 0)) return false
        val d = r.domains
        if (d != null) {
            if (ph == null || !domainIn(d, ph)) return false
        }
        val nd = r.notDomains
        if (nd != null && ph != null && domainIn(nd, ph)) return false
        return true
    }

    private fun domainIn(list: List<String>, host: String): Boolean {
        for (d in list) {
            if (host == d || host.endsWith(".$d")) return true
        }
        return false
    }

    private fun isSep(c: Char): Boolean =
        !((c in 'a'..'z') || (c in '0'..'9') || c == '_' || c == '-' || c == '.' || c == '%')

    private fun matches(r: Rule, url: String, hs: Int, he: Int): Boolean {
        val p = r.pat
        if (r.domainAnchor) {
            var i = hs
            while (i < he) {
                if (matchFrom(p, 0, url, i, r.endAnchor)) return true
                val dot = url.indexOf('.', i)
                if (dot < 0 || dot >= he) break
                i = dot + 1
            }
            return false
        }
        if (r.startAnchor) return matchFrom(p, 0, url, 0, r.endAnchor)
        var i = 0
        while (i <= url.length) {
            if (matchFrom(p, 0, url, i, r.endAnchor)) return true
            i++
        }
        return false
    }

    private fun matchFrom(p: String, pi0: Int, u: String, ui0: Int, endAnchor: Boolean): Boolean {
        var pi = pi0
        var ui = ui0
        while (pi < p.length) {
            val c = p[pi]
            if (c == '*') {
                while (pi < p.length && p[pi] == '*') pi++
                if (pi == p.length) return true
                var k = ui
                while (k <= u.length) {
                    if (matchFrom(p, pi, u, k, endAnchor)) return true
                    k++
                }
                return false
            }
            if (c == '^') {
                if (ui == u.length) {
                    pi++
                    continue
                }
                if (isSep(u[ui])) {
                    ui++
                    pi++
                    continue
                }
                return false
            }
            if (ui >= u.length || u[ui] != c) return false
            ui++
            pi++
        }
        return if (endAnchor) ui == u.length else true
    }

    // ---------- Masquage des bannières (CSS) ----------

    fun cosmeticScript(host: String?): String? {
        if (!enabledCache || !ready || host == null) return null
        if (isWhitelisted(host)) return null
        val e = engine ?: return null
        val sels = ArrayList<String>(e.generic)
        var h = host.lowercase()
        while (true) {
            val l = e.site[h]
            if (l != null) sels.addAll(l)
            val i = h.indexOf('.')
            if (i < 0) break
            h = h.substring(i + 1)
        }
        if (sels.isEmpty()) return null
        val arr = JSONArray()
        for (s in sels) arr.put(s)
        return "(function(){if(window.__blc)return;window.__blc=1;try{var a=" + arr.toString() +
            ";var st=document.createElement('style');(document.head||document.documentElement).appendChild(st);" +
            "for(var i=0;i<a.length;i++){try{st.sheet.insertRule(a[i]+'{display:none!important}',st.sheet.cssRules.length)}catch(x){}}}catch(x){}})();"
    }

    // ---------- Mise à jour des listes ----------

    fun update(force: Boolean, done: (String) -> Unit) {
        Thread {
            var msg = ""
            var changed = false
            val dir = File(ctx.filesDir, "adblock")
            dir.mkdirs()
            for (l in LISTS) {
                try {
                    val conn = URL(l[1]).openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 40000
                    conn.setRequestProperty("User-Agent", "BrowserLC")
                    val et = prefs.getString("adb_etag_" + l[0], null)
                    if (!force && et != null && et.isNotEmpty() && File(dir, l[0] + ".txt").exists()) {
                        conn.setRequestProperty("If-None-Match", et)
                    }
                    val code = conn.responseCode
                    if (code == 200) {
                        val tmp = File(dir, l[0] + ".tmp")
                        conn.inputStream.use { inp -> tmp.outputStream().use { out -> inp.copyTo(out) } }
                        val target = File(dir, l[0] + ".txt")
                        if (target.exists()) target.delete()
                        tmp.renameTo(target)
                        prefs.edit().putString("adb_etag_" + l[0], conn.getHeaderField("ETag") ?: "").apply()
                        changed = true
                        msg += l[0] + " : mis à jour\n"
                    } else if (code == 304) {
                        msg += l[0] + " : déjà à jour\n"
                    } else {
                        msg += l[0] + " : erreur " + code + "\n"
                    }
                    conn.disconnect()
                } catch (ex: Exception) {
                    msg += l[0] + " : échec réseau\n"
                }
            }
            if (changed || engine == null) {
                try {
                    engine = build()
                    ready = true
                } catch (t: Throwable) {
                    // mémoire insuffisante : on garde l'ancien moteur
                }
            }
            prefs.edit().putLong("adb_last", System.currentTimeMillis()).apply()
            val summary = msg.trim() + "\n" + ruleCount() + " règles chargées"
            ui.post { done(summary) }
        }.start()
    }

    fun autoUpdateIfNeeded() {
        if (!enabledCache) return
        val last = prefs.getLong("adb_last", 0L)
        if (System.currentTimeMillis() - last < WEEK) return
        if (!onWifi()) return
        update(false) { }
    }

    private fun onWifi(): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val nc = cm.getNetworkCapabilities(cm.activeNetwork)
            nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (e: Exception) {
            false
        }
    }
}
