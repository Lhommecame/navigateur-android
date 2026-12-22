package com.lhommecame.browserlc

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tableau de bord de protection : compteurs, sites exclus, mise à jour des filtres. */
object AdBlockDashboard {

    fun show(
        activity: Activity,
        ad: AdBlocker,
        host: String?,
        pageBlocked: Int,
        accent: Int,
        onChange: () -> Unit
    ) {
        val d = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        val white = 0xFFF2EEFF.toInt()
        val gray = 0xFFA9A3C0.toInt()

        fun text(t: String, size: Float, color: Int, bold: Boolean): TextView {
            val v = TextView(activity)
            v.text = t
            v.textSize = size
            v.setTextColor(color)
            if (bold) v.typeface = Typeface.DEFAULT_BOLD
            return v
        }

        fun button(label: String): TextView {
            val b = text(label, 15f, 0xFFFFFFFF.toInt(), true)
            b.gravity = Gravity.CENTER
            val g = GradientDrawable()
            g.setColor(accent)
            g.cornerRadius = dp(22).toFloat()
            b.background = g
            b.setPadding(dp(16), dp(12), dp(16), dp(12))
            return b
        }

        fun lp(topDp: Int): LinearLayout.LayoutParams {
            val l = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            l.topMargin = dp(topDp)
            return l
        }

        val col = LinearLayout(activity)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(22), dp(18), dp(22), dp(8))

        // Titre + interrupteur général
        val head = LinearLayout(activity)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(text("Protection", 22f, white, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val mainSwitch = Switch(activity)
        mainSwitch.isChecked = ad.enabled
        mainSwitch.setOnCheckedChangeListener { _, checked ->
            ad.enabled = checked
            onChange()
        }
        head.addView(mainSwitch)
        col.addView(head, lp(0))

        val pageTv = text("", 16f, white, false)
        val totalTv = text("", 16f, white, false)
        fun refreshCounters() {
            pageTv.text = "Sur cette page : " + pageBlocked + " éléments bloqués"
            totalTv.text = "Au total : " + ad.blockedTotal() + " éléments bloqués"
        }
        refreshCounters()
        col.addView(pageTv, lp(16))
        col.addView(totalTv, lp(6))

        // Exclure le site courant
        if (host != null) {
            val row = LinearLayout(activity)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(
                text("Désactiver sur " + host, 15f, white, false),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            val siteSwitch = Switch(activity)
            siteSwitch.isChecked = ad.isWhitelisted(host)
            siteSwitch.setOnCheckedChangeListener { _, checked ->
                ad.setWhitelisted(host, checked)
                Toast.makeText(activity, "Recharge la page pour appliquer", Toast.LENGTH_SHORT).show()
                onChange()
            }
            row.addView(siteSwitch)
            col.addView(row, lp(18))
        }

        // État des filtres
        val infoTv = text("", 13f, gray, false)
        fun refreshInfo() {
            val last = ad.lastUpdate()
            val date = if (last == 0L) "jamais" else SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(last))
            infoTv.text = "Filtres : " + ad.ruleCount() + " règles · dernière mise à jour : " + date
        }
        refreshInfo()
        col.addView(infoTv, lp(20))

        val updateBtn = button("Mettre à jour les filtres")
        updateBtn.setOnClickListener {
            infoTv.text = "Mise à jour en cours…"
            ad.update(true) { summary ->
                infoTv.text = summary
                onChange()
            }
        }
        col.addView(updateBtn, lp(14))

        val resetBtn = text("Réinitialiser les statistiques", 14f, gray, true)
        resetBtn.gravity = Gravity.CENTER
        resetBtn.setPadding(dp(8), dp(14), dp(8), dp(8))
        resetBtn.setOnClickListener {
            ad.resetStats()
            refreshCounters()
            onChange()
        }
        col.addView(resetBtn, lp(4))

        col.addView(
            text(
                "Listes : EasyList et EasyPrivacy (easylist.to), sous licence GPLv3+ / CC BY-SA 3.0. " +
                    "Le bloqueur ne peut pas arrêter les publicités diffusées depuis le même domaine que le site. " +
                    "Mise à jour automatique une fois par semaine, en Wi-Fi uniquement.",
                12f, gray, false
            ),
            lp(12)
        )

        val sv = ScrollView(activity)
        sv.addView(col)
        AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
            .setView(sv)
            .setPositiveButton("Fermer", null)
            .show()
    }
}
