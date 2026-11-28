package com.example.fenetres

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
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

class MainActivity : Activity() {

    private enum class Mode { HAUT, BAS, FLOTTANTE }

    private var mode = Mode.HAUT
    private var cascade = 0
    private val modeButtons = mutableMapOf<Mode, Button>()
    private var apps: List<ResolveInfo> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
            text = "Fenêtres"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            setPadding(dp(16), dp(16), dp(16), dp(4))
        })

        root.addView(TextView(this).apply {
            text = "Choisis la position, puis touche une application."
            setPadding(dp(16), 0, dp(16), dp(8))
        })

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

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun refreshButtons() {
        for ((m, button) in modeButtons) {
            button.alpha = if (m == mode) 1f else 0.45f
            button.setTypeface(null, if (m == mode) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    // Calcule la position et la taille de la fenêtre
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

    // Ouvre l'application choisie dans une fenêtre
    private fun open(info: ResolveInfo) {
        val intent = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
        if (intent == null) {
            toast("Impossible d'ouvrir cette application")
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val options = ActivityOptions.makeBasic()
        options.setLaunchBounds(boundsFor(mode))

        // 5 = mode "fenêtre libre" (freeform). Méthode cachée : on tente, sans planter si elle est refusée.
        try {
            ActivityOptions::class.java
                .getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                .invoke(options, 5)
        } catch (e: Throwable) {
            // ignoré : la position seule peut suffire selon le téléphone
        }

        try {
            startActivity(intent, options.toBundle())
        } catch (e: Exception) {
            toast("Erreur : " + e.message)
        }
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
