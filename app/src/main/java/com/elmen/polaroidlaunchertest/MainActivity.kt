package com.elmen.polaroidlaunchertest

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("polaroid_minimal", MODE_PRIVATE) }
    private lateinit var root: LinearLayout
    private val white = Color.WHITE
    private val muted = Color.rgb(175, 181, 190)
    private val panel = Color.rgb(30, 34, 40)
    private val apps by lazy { loadApps() }

    data class AppEntry(val label: String, val packageName: String, val icon: Drawable)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.setBackgroundColor(Color.rgb(12, 15, 19))
        showHome()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun loadApps(): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull {
                val ai = it.activityInfo
                if (ai.packageName == packageName) null
                else AppEntry(it.loadLabel(packageManager).toString(), ai.packageName, it.loadIcon(packageManager))
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun baseLayout(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(34), dp(22), dp(34), dp(22))
        setBackgroundColor(Color.rgb(12, 15, 19))
    }

    private fun showHome() {
        root = baseLayout()
        val header = TextView(this).apply {
            text = "POLAROID  MINIMAL"
            textSize = 25f
            letterSpacing = 0.16f
            setTextColor(white)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        root.addView(header, LinearLayout.LayoutParams(-1, dp(58)))
        val subtitle = TextView(this).apply {
            text = "TU TELEVISIÓN. SIN COMPLICACIONES."
            textSize = 10f
            letterSpacing = 0.18f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle, LinearLayout.LayoutParams(-1, dp(28)))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        for (i in 0..2) row.addView(appSlot(i), LinearLayout.LayoutParams(0, dp(150), 1f).apply {
            setMargins(dp(7), dp(8), dp(7), dp(8))
        })
        root.addView(row, LinearLayout.LayoutParams(-1, dp(172)))

        val fixed = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fixed.addView(tile("▦", "APLICACIONES") { showDrawer() }, weightParams())
        fixed.addView(tile("⇄", "ENTRADA") { openInputs() }, weightParams())
        fixed.addView(tile("▣", "TV") { openLiveTv() }, weightParams())
        fixed.addView(tile("⚙", "AJUSTES") { openSettings() }, weightParams())
        root.addView(fixed, LinearLayout.LayoutParams(-1, dp(112)))
        val hint = TextView(this).apply {
            text = "MANTÉN PRESIONADO UNO DE LOS TRES ESPACIOS SUPERIORES PARA ELEGIR UNA APP"
            textSize = 10f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        root.addView(hint, LinearLayout.LayoutParams(-1, dp(38)))
        setContentView(root)
    }

    private fun weightParams() = LinearLayout.LayoutParams(0, dp(100), 1f).apply {
        setMargins(dp(5), dp(5), dp(5), dp(5))
    }

    private fun tile(symbol: String, label: String, action: () -> Unit): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(panel)
            isFocusable = true
            isClickable = true
        }
        val glyph = TextView(this).apply {
            text = symbol
            textSize = 30f
            setTextColor(white)
            gravity = Gravity.CENTER
        }
        val name = TextView(this).apply {
            text = label
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        box.addView(glyph, LinearLayout.LayoutParams(-1, dp(52)))
        box.addView(name, LinearLayout.LayoutParams(-1, dp(25)))
        box.setOnClickListener { action() }
        box.setOnFocusChangeListener { v, focused ->
            v.setBackgroundColor(if (focused) Color.rgb(65, 76, 91) else panel)
        }
        return box
    }

    private fun appSlot(index: Int): LinearLayout {
        val pkg = prefs.getString("slot_$index", null)
        val app = apps.firstOrNull { it.packageName == pkg }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(panel)
            isFocusable = true
            isClickable = true
        }
        val icon = ImageView(this).apply {
            if (app != null) setImageDrawable(app.icon)
            else setImageResource(android.R.drawable.ic_input_add)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val label = TextView(this).apply {
            text = app?.label ?: "ELEGIR APP"
            textSize = 13f
            setTextColor(white)
            gravity = Gravity.CENTER
            maxLines = 1
        }
        box.addView(icon, LinearLayout.LayoutParams(dp(58), dp(66)))
        box.addView(label, LinearLayout.LayoutParams(-1, dp(34)))
        box.setOnClickListener {
            if (app == null) chooseApp(index) else launchPackage(app.packageName)
        }
        box.setOnLongClickListener {
            chooseApp(index)
            true
        }
        box.setOnFocusChangeListener { v, focused ->
            v.setBackgroundColor(if (focused) Color.rgb(65, 76, 91) else panel)
        }
        return box
    }

    private fun chooseApp(index: Int) {
        val names = apps.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Elegir aplicación para el espacio ${index + 1}")
            .setItems(names) { _, which ->
                prefs.edit().putString("slot_$index", apps[which].packageName).apply()
                showHome()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showDrawer() {
        val page = baseLayout()
        val title = TextView(this).apply {
            text = "APLICACIONES"
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
        }
        page.addView(title, LinearLayout.LayoutParams(-1, dp(55)))

        val scroll = ScrollView(this).apply {
            isFocusable = false
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }

        val columns = 5
        apps.chunked(columns).forEachIndexed { rowIndex, rowApps ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            rowApps.forEach { app ->
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    isFocusable = true
                    isFocusableInTouchMode = true
                    isClickable = true
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                    setBackgroundColor(panel)
                    setOnClickListener { launchPackage(app.packageName) }
                    setOnFocusChangeListener { v, focused ->
                        v.setBackgroundColor(if (focused) Color.rgb(65, 76, 91) else panel)
                    }
                }
                item.addView(ImageView(this).apply {
                    setImageDrawable(app.icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, LinearLayout.LayoutParams(dp(48), dp(48)))
                item.addView(TextView(this).apply {
                    text = app.label
                    textSize = 12f
                    setTextColor(white)
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(-1, dp(38)))
                row.addView(item, LinearLayout.LayoutParams(0, dp(104), 1f).apply {
                    setMargins(dp(5), dp(5), dp(5), dp(5))
                })
                if (rowIndex == 0 && rowApps.firstOrNull() == app) {
                    item.tag = "first_app"
                }
            }
            repeat(columns - rowApps.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(104), 1f).apply {
                    setMargins(dp(5), dp(5), dp(5), dp(5))
                })
            }
            content.addView(row, LinearLayout.LayoutParams(-1, dp(114)))
        }

        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(tile("⌂", "VOLVER AL INICIO") { showHome() }, LinearLayout.LayoutParams(-1, dp(72)))
        setContentView(page)
        content.post {
            val first = content.getChildAt(0) as? LinearLayout
            val firstItem = first?.getChildAt(0)
            firstItem?.requestFocus()
        }
    }

    private fun launchPackage(pkg: String) {
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) startActivity(launch)
        else Toast.makeText(this, "No se pudo abrir esa aplicación", Toast.LENGTH_SHORT).show()
    }

    private fun openSettings() {
        try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        catch (_: Exception) { Toast.makeText(this, "Ajustes no está disponible en este firmware", Toast.LENGTH_LONG).show() }
    }

    private fun openInputs() {
        val actions = listOf(
            "android.settings.TV_INPUT_SETTINGS",
            "android.settings.DISPLAY_SETTINGS"
        )
        for (action in actions) {
            try {
                startActivity(Intent(action))
                return
            } catch (_: Exception) { }
        }
        Toast.makeText(this, "El firmware no expone el menú de entradas HDMI desde aplicaciones", Toast.LENGTH_LONG).show()
    }

    private fun openLiveTv() {
        val candidates = apps.filter {
            val s = (it.label + " " + it.packageName).lowercase()
            listOf("live tv", "livetv", "dtv", "atv", "television", "tv player", "tv").any { key -> s.contains(key) }
        }
        val preferred = candidates.firstOrNull { it.packageName != packageName }
        if (preferred != null) launchPackage(preferred.packageName)
        else Toast.makeText(this, "No encontré una aplicación de TV en vivo accesible. El fabricante puede tenerla integrada en Zeasn.", Toast.LENGTH_LONG).show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            showHome()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
