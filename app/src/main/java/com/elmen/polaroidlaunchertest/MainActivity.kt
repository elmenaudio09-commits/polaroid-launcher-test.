package com.elmen.polaroidlaunchertest

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.Surface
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
    private var videoSurface: TextureView? = null
    private var backgroundSurface: Surface? = null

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
        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.BLACK)

        // Video como capa inferior. TextureView permite componer encima el arte y los controles.
        val movingBackground = TextureView(this)
        videoSurface = movingBackground
        frame.addView(movingBackground, FrameLayout.LayoutParams(-1, -1))
        movingBackground.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                startBackgroundVideo(surface)
            }
            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                releaseBackgroundVideo()
                return true
            }
            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
        }

        // Arte transparente encima del video: deja visible la animación en las zonas negras.
        val artworkId = resources.getIdentifier("polaroid_home", "drawable", packageName)
        if (artworkId != 0) {
            frame.addView(ImageView(this).apply {
                setImageBitmap(makeArtworkTransparent(artworkId))
                scaleType = ImageView.ScaleType.FIT_XY
                contentDescription = "Pantalla TV IAN Y MATEO"
            }, FrameLayout.LayoutParams(-1, -1))
        } else {
            frame.addView(TextView(this).apply {
                text = "Falta el recurso polaroid_home.webp"
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(-1, -1))
        }

        // Iconos y nombres reales de las aplicaciones seleccionadas.
        for (slot in 0..2) {
            val selectedPackage = prefs.getString("slot_$slot", null)
            val selectedApp = apps.firstOrNull { it.packageName == selectedPackage }
            if (selectedApp != null) {
                val left = floatArrayOf(0.205f, 0.465f, 0.725f)[slot]
                val iconView = ImageView(this).apply {
                    setImageDrawable(selectedApp.icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                    contentDescription = selectedApp.label
                }
                frame.addView(iconView, FrameLayout.LayoutParams(1, 1))
                iconView.tag = floatArrayOf(left, 0.365f, 0.105f, 0.155f)

                val appName = TextView(this).apply {
                    text = selectedApp.label
                    textSize = 19f
                    typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setShadowLayer(3f, 1f, 2f, Color.BLACK)
                    background = GradientDrawable().apply {
                        cornerRadius = dp(8).toFloat()
                        setColor(Color.argb(225, 20, 20, 28))
                        setStroke(dp(1), Color.argb(180, 255, 255, 255))
                    }
                }
                frame.addView(appName, FrameLayout.LayoutParams(1, 1))
                appName.tag = floatArrayOf(left - 0.025f, 0.565f, 0.155f, 0.065f)
            }
        }

        // Reloj dinámico: cubre el reloj estático incluido en el diseño.
        val clock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.BLACK)
                setStroke(dp(3), Color.rgb(0, 174, 255))
            }
        }
        clock.addView(TextClock(this).apply {
            format12Hour = "hh:mm"
            format24Hour = "HH:mm"
            textSize = 56f
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        clock.addView(TextClock(this).apply {
            format12Hour = "EEE, dd MMM yyyy"
            format24Hour = "EEE, dd MMM yyyy"
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        frame.addView(clock, FrameLayout.LayoutParams(0, 0).apply {
            leftMargin = 0
        })

        fun addHotspot(left: Float, top: Float, width: Float, height: Float,
                       click: () -> Unit, longClick: (() -> Unit)? = null) {
            val target = View(this).apply {
                isFocusable = true
                isClickable = true
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { click() }
                if (longClick != null) setOnLongClickListener { longClick(); true }
                setOnFocusChangeListener { v, focused ->
                    v.background = if (focused) GradientDrawable().apply {
                        setColor(Color.argb(24, 255, 255, 255))
                        setStroke(dp(3), Color.WHITE)
                        cornerRadius = dp(28).toFloat()
                    } else null
                }
            }
            frame.addView(target, FrameLayout.LayoutParams(1, 1))
            target.tag = floatArrayOf(left, top, width, height)
        }

        for (i in 0..2) {
            addHotspot(0.12f + i * 0.255f, 0.29f, 0.235f, 0.39f,
                click = {
                    val pkg = prefs.getString("slot_$i", null)
                    if (pkg == null) chooseApp(i) else launchPackage(pkg)
                },
                longClick = { chooseApp(i) })
        }
        addHotspot(0.075f, 0.68f, 0.215f, 0.22f, click = { showDrawer() })
        addHotspot(0.295f, 0.68f, 0.215f, 0.22f, click = { openInputs() })
        addHotspot(0.515f, 0.68f, 0.215f, 0.22f, click = { openLiveTv() })
        addHotspot(0.735f, 0.68f, 0.215f, 0.22f, click = { openSettings() })

        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val w = frame.width
            val h = frame.height
            for (index in 0 until frame.childCount) {
                val child = frame.getChildAt(index)
                val spec = child.tag as? FloatArray ?: continue
                val lp = child.layoutParams as FrameLayout.LayoutParams
                lp.width = (w * spec[2]).toInt()
                lp.height = (h * spec[3]).toInt()
                lp.leftMargin = (w * spec[0]).toInt()
                lp.topMargin = (h * spec[1]).toInt()
                child.layoutParams = lp
            }
            val clockLp = clock.layoutParams as FrameLayout.LayoutParams
            clockLp.width = (w * 0.245f).toInt()
            clockLp.height = (h * 0.235f).toInt()
            clockLp.leftMargin = (w * 0.755f).toInt()
            clockLp.topMargin = (h * 0.025f).toInt()
            clock.layoutParams = clockLp
        }
        setContentView(frame)
        root = LinearLayout(this)
    }

    // Convierte el fondo negro del arte en transparencia para que el video se vea detrás.
    private fun makeArtworkTransparent(resourceId: Int): Bitmap {
        val source = BitmapFactory.decodeResource(resources, resourceId)
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) {
            val color = pixels[i]
            val red = Color.red(color)
            val green = Color.green(color)
            val blue = Color.blue(color)
            val brightness = maxOf(red, green, blue)
            val alpha = when {
                brightness <= 12 -> 0
                brightness >= 48 -> 255
                else -> ((brightness - 12) * 255) / 36
            }
            pixels[i] = Color.argb(alpha, red, green, blue)
        }
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, width, 0, 0, width, height)
        source.recycle()
        return result
    }

    private fun installLauncherContent(content: View) {
        // Las pantallas secundarias conservan el fondo negro y las funciones existentes.
        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.BLACK)
        frame.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
    }

    private fun roundedBackground(fill: Int, stroke: Int): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(22).toFloat()
        setColor(fill)
        setStroke(dp(3), stroke)
    }

    private fun startBackgroundVideo(texture: SurfaceTexture) {
        if (videoPlayer != null) return
        val videoId = resources.getIdentifier("polaroid_background_loop", "raw", packageName)
        if (videoId == 0) return
        try {
            backgroundSurface = Surface(texture)
            videoPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, Uri.parse("android.resource://$packageName/$videoId"))
                setSurface(backgroundSurface)
                isLooping = true
                setVolume(0f, 0f)
                setOnPreparedListener { player ->
                    player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                    player.start()
                }
                setOnErrorListener { _, _, _ -> releaseBackgroundVideo(); true }
                prepareAsync()
            }
        } catch (_: Exception) { releaseBackgroundVideo() }
    }

    private fun releaseBackgroundVideo() {
        try { videoPlayer?.stop() } catch (_: Exception) {}
        try { videoPlayer?.release() } catch (_: Exception) {}
        videoPlayer = null
        try { backgroundSurface?.release() } catch (_: Exception) {}
        backgroundSurface = null
    }

    override fun onResume() {
        super.onResume()
        videoSurface?.let { if (it.isAvailable) it.surfaceTexture?.let { texture -> startBackgroundVideo(texture) } }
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
