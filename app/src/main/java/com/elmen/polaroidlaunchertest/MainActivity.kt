package com.elmen.polaroidlaunchertest

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    private var videoPlayer: MediaPlayer? = null
    private var videoSurface: SurfaceView? = null
    private var surfaceReady = false

    data class AppEntry(val label: String, val packageName: String, val icon: Drawable)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.setBackgroundColor(Color.BLACK)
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
        setBackgroundColor(Color.TRANSPARENT)
    }

    private fun showHome() {
        root = baseLayout()
        val headerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val header = TextView(this).apply {
            text = "★  TV IAN Y MATEO"
            textSize = 29f
            letterSpacing = 0.03f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            setShadowLayer(8f, 0f, 2f, Color.rgb(0, 120, 255))
        }
        headerRow.addView(header, LinearLayout.LayoutParams(0, dp(72), 1f))
        val clockBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(16), dp(4), dp(16), dp(4)); background = roundedBackground(Color.rgb(8, 20, 38), Color.rgb(0, 145, 255)) }
        clockBox.addView(TextClock(this).apply {
            format12Hour = "hh:mm"
            format24Hour = "HH:mm"
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            timeZone = java.util.TimeZone.getDefault().id
        })
        clockBox.addView(TextClock(this).apply {
            format12Hour = "EEE, dd MMM yyyy"
            format24Hour = "EEE, dd MMM yyyy"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            timeZone = java.util.TimeZone.getDefault().id
        })
        headerRow.addView(clockBox, LinearLayout.LayoutParams(dp(210), dp(64)))
        root.addView(headerRow, LinearLayout.LayoutParams(-1, dp(82)))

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
        installLauncherContent(root)
    }

    private fun roundedBackground(fill: Int, stroke: Int): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(22).toFloat()
        setColor(fill)
        setStroke(dp(3), stroke)
    }

    private fun installLauncherContent(content: View) {
        val frame = FrameLayout(this)
        val surface = SurfaceView(this).apply { setZOrderOnTop(false); setZOrderMediaOverlay(true) }
        videoSurface = surface
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) { surfaceReady = true; startBackgroundVideo(holder) }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
            override fun surfaceDestroyed(holder: SurfaceHolder) { surfaceReady = false; releaseBackgroundVideo() }
        })
        frame.addView(surface, FrameLayout.LayoutParams(-1, -1))
        frame.addView(View(this).apply { setBackgroundColor(Color.argb(92, 0, 0, 0)) }, FrameLayout.LayoutParams(-1, -1))
        frame.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
    }

    private fun startBackgroundVideo(holder: SurfaceHolder) {
        if (!surfaceReady || videoPlayer != null) return
        val videoId = resources.getIdentifier("polaroid_background_loop", "raw", packageName)
        if (videoId == 0) return
        try {
            videoPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, Uri.parse("android.resource://$packageName/$videoId"))
                setDisplay(holder)
                isLooping = true
                setVolume(0f, 0f)
                setOnPreparedListener { it.start() }
                setOnErrorListener { _, _, _ -> releaseBackgroundVideo(); true }
                prepareAsync()
            }
        } catch (_: Exception) { releaseBackgroundVideo() }
    }

    private fun releaseBackgroundVideo() {
        try { videoPlayer?.stop() } catch (_: Exception) {}
        try { videoPlayer?.release() } catch (_: Exception) {}
        videoPlayer = null
    }

    override fun onResume() {
        super.onResume()
        if (surfaceReady) videoSurface?.holder?.let { startBackgroundVideo(it) }
    }

    override fun onPause() {
        releaseBackgroundVideo()
        super.onPause()
    }

    override fun onDestroy() {
        releaseBackgroundVideo()
        super.onDestroy()
    }

    private fun weightParams() = LinearLayout.LayoutParams(0, dp(100), 1f).apply {
        setMargins(dp(5), dp(5), dp(5), dp(5))
    }

    private fun tile(symbol: String, label: String, action: () -> Unit): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundedBackground(Color.rgb(145, 15, 25), Color.rgb(255, 80, 80))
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
        box.background = roundedBackground(Color.rgb(95, 8, 18), Color.rgb(255, 65, 65))
        box.setOnFocusChangeListener { v, focused ->
            v.scaleX = if (focused) 1.04f else 1f
            v.scaleY = if (focused) 1.04f else 1f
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
        installLauncherContent(page)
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
        // Actividad del reproductor de TV que comprobamos en el firmware Polaroid.
        // No cambia el launcher predeterminado ni modifica Zeasn.
        try {
            val intent = Intent().setClassName("com.android.tv", "com.android.tv.MainActivity")
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "No se pudo abrir TV en vivo: ${e.javaClass.simpleName}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            showHome()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
