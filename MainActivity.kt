package com.example.fenetres

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

class MainActivity : Activity() {

    private enum class Mode { HAUT, BAS, FLOTTANTE }

    private val requestCode = 100

    private var mode = Mode.HAUT
    private var cascade = 0
    private var lastResult = ""
    private val modeButtons = mutableMapOf<Mode, Button>()
    private var apps: List<ResolveInfo> = emptyList()
    private lateinit var statusView: TextView

    // Réponse de Shizuku quand on lui demande l'autorisation
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        runOnUiThread {
            lastResult = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                "Shizuku autorisé : touche de nouveau l'application."
            } else {
                "Autorisation Shizuku refusée."
            }
            refreshStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            Shizuku.addRequestPermissionResultListener(permissionListener)
        } catch (e: Throwable) {
            // ignoré : l'état sera visible dans la zone de diagnostic
        }

        // Liste des applications du téléphone (sauf celle-ci)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(launcherIntent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            // Android 15 dessine sous la barre d'état : on ajoute des marges
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }

        root.addView(TextView(this).apply {
            text = "Fenêtres v0.3"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            setPadding(dp(16), dp(16), dp(16), dp(4))
        })

        root.addView(TextView(this).apply {
            text = "Touche une application pour l'ouvrir en fenêtre libre. " +
                "Avec Shizuku, la taille est celle par défaut : les boutons de position " +
                "ne servent pas encore."
            setPadding(dp(16), 0, dp(16), dp(8))
        })

        // Zone de diagnostic : indique ce que le téléphone accepte
        statusView = TextView(this).apply {
            text = diagnostic()
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(dp(16), 0, dp(16), dp(8))
        }
        root.addView(statusView)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), 0, dp(8), dp(8))
        }
        val choices = listOf(
            Mode.HAUT to "Haut",
            Mode.BAS to "Bas",
            Mode.FLOTTANTE to "Flottante"
        )
        for ((m, label) in choices) {
            val button = Button(this).apply {
                text = label
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                )
                setOnClickListener {
                    mode = m
                    refreshButtons()
                }
            }
            modeButtons[m] = button
            row.addView(button)
        }
        root.addView(row)

        val list = ListView(this).apply {
            adapter = AppAdapter()
            setOnItemClickListener { _, _, position, _ -> open(apps[position]) }
        }
        root.addView(
            list,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        setContentView(root)
        refreshButtons()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        } catch (e: Throwable) {
            // ignoré
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun yesNo(value: Boolean): String = if (value) "oui" else "non"

    private fun readSetting(name: String): Boolean =
        try {
            Settings.Global.getInt(contentResolver, name, 0) == 1
        } catch (e: Throwable) {
            false
        }

    private fun shizukuRunning(): Boolean =
        try {
            Shizuku.pingBinder()
        } catch (e: Throwable) {
            false
        }

    private fun shizukuGranted(): Boolean =
        try {
            shizukuRunning() && !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Throwable) {
            false
        }

    // Résumé de ce que le système du téléphone accepte
    private fun diagnostic(): String {
        val feature = packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
        val freeform = readSetting("enable_freeform_support")
        val resizable = readSetting("force_resizable_activities")
        var text = "Système compatible fenêtres libres : " + yesNo(feature) + "\n" +
            "Réglage « fenêtres de forme libre » : " + yesNo(freeform) + "\n" +
            "Réglage « applis non redimensionnables » : " + yesNo(resizable) + "\n" +
            "Shizuku démarré : " + yesNo(shizukuRunning()) + "\n" +
            "Shizuku autorisé pour cette app : " + yesNo(shizukuGranted())
        if (lastResult.isNotEmpty()) {
            text += "\n\n" + lastResult
        }
        return text
    }

    private fun refreshStatus() {
        statusView.text = diagnostic()
    }

    private fun refreshButtons() {
        for ((m, button) in modeButtons) {
            button.alpha = if (m == mode) 1f else 0.45f
            button.setTypeface(null, if (m == mode) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    // Calcule la position et la taille de la fenêtre (utilisé seulement sans Shizuku)
    private fun boundsFor(m: Mode): Rect {
        val screen = windowManager.currentWindowMetrics.bounds
        val w = screen.width()
        val h = screen.height()
        return when (m) {
            Mode.HAUT -> Rect(0, 0, w, h / 2)
            Mode.BAS -> Rect(0, h / 2, w, h)
            Mode.FLOTTANTE -> {
                val offset = (cascade % 4) * dp(16)
                cascade++
                val left = w / 20 + offset
                val top = h / 8 + offset
                Rect(left, top, left + w * 7 / 10, top + h / 2)
            }
        }
    }

    // Ouvre l'application choisie
    private fun open(info: ResolveInfo) {
        val label = info.loadLabel(packageManager).toString()
        val intent = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
        if (intent == null) {
            toast("Impossible d'ouvrir cette application")
            return
        }
        val component = intent.component

        if (component != null && shizukuRunning()) {
            if (!shizukuGranted()) {
                try {
                    Shizuku.requestPermission(requestCode)
                    lastResult = "Autorisation Shizuku demandée : accepte, puis touche de nouveau l'application."
                } catch (e: Throwable) {
                    lastResult = "Impossible de demander l'autorisation Shizuku : " + e.javaClass.simpleName
                }
                refreshStatus()
                return
            }
            launchWithShizuku(label, component.flattenToShortString())
        } else {
            launchNormally(label, intent)
        }
    }

    // Méthode principale : commande système lancée avec les droits de Shizuku
    private fun launchWithShizuku(label: String, component: String) {
        lastResult = "Lancement de $label via Shizuku..."
        refreshStatus()
        Thread {
            val result = try {
                // 5 = mode "fenêtre libre" (freeform)
                val output = runShell("am", "start", "--windowingMode", "5", "-n", component)
                "Commande envoyée pour $label.\n$output"
            } catch (e: Throwable) {
                val reason = e.cause ?: e
                "Erreur Shizuku : " + reason.javaClass.simpleName + " " + (reason.message ?: "")
            }
            runOnUiThread {
                lastResult = result
                refreshStatus()
            }
        }.start()
    }

    // Lance une commande avec les droits de Shizuku et renvoie ce qu'elle affiche
    private fun runShell(vararg command: String): String {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        val process = method.invoke(null, arrayOf(*command), null, null) as Process
        val out = process.inputStream.bufferedReader().readText()
        val err = process.errorStream.bufferedReader().readText()
        process.waitFor()
        return (out + err).trim()
    }

    // Méthode de secours quand Shizuku n'est pas démarré : probablement plein écran
    private fun launchNormally(label: String, intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic()
        options.setLaunchBounds(boundsFor(mode))
        lastResult = try {
            startActivity(intent, options.toBundle())
            "Shizuku non démarré : $label lancé normalement (sans fenêtre)."
        } catch (e: Exception) {
            "Erreur de lancement : " + e.message
        }
        refreshStatus()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount(): Int = apps.size

        override fun getItem(position: Int): Any = apps[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val iconSize = dp(40)
            val item = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(8), dp(16), dp(8))
                addView(ImageView(this@MainActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
                })
                addView(TextView(this@MainActivity).apply {
                    textSize = 18f
                    setTextColor(Color.BLACK)
                    setPadding(dp(16), 0, 0, 0)
                })
            }
            val info = apps[position]
            (item.getChildAt(0) as ImageView).setImageDrawable(info.loadIcon(packageManager))
            (item.getChildAt(1) as TextView).text = info.loadLabel(packageManager)
            return item
        }
    }
}
