package com.muxmd.edgelight

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class MainActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences(EdgeWallpaperService.PREFS_NAME, Context.MODE_PRIVATE) }

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri ?: return@registerForActivityResult
            try {
                val input = contentResolver.openInputStream(uri)
                    ?: throw IOException("The selected image could not be opened")
                val outputFile = File(filesDir, "custom_wallpaper")
                input.use { source ->
                    FileOutputStream(outputFile).use { destination -> source.copyTo(destination) }
                }
                prefs.edit().putString(EdgeWallpaperService.KEY_WALLPAPER_PATH, outputFile.absolutePath).apply()
                Toast.makeText(this, "تم حفظ الصورة داخل التطبيق", Toast.LENGTH_SHORT).show()
            } catch (error: IOException) {
                Toast.makeText(this, "تعذر قراءة الصورة: ${error.localizedMessage ?: "خطأ غير معروف"}", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(32), dp(24), dp(32))
        }

        root.addView(TextView(this).apply {
            text = "EDGE GLOW STUDIO"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "خلفية حية بإطار نيون متحرك وتحكم كامل"
            textSize = 14f
            setTextColor(Color.parseColor("#9AA3B2"))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(24))
        })

        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card_dark)
            setPadding(dp(20), dp(16), dp(20), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }

        fun button(label: String, accent: String, action: () -> Unit): Button =
            Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 15f
                isAllCaps = false
                background = GradientDrawable().apply {
                    cornerRadius = dp(24).toFloat()
                    setColor(Color.parseColor("#161922"))
                    setStroke(dp(1), Color.parseColor(accent))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
                setOnClickListener { action() }
            }

        val mediaCard = card().apply {
            addView(button("اختيار صورة من الجهاز", "#00F0FF") {
                pickImageLauncher.launch(arrayOf("image/*"))
            })
            addView(button("تعيين كخلفية حية", "#FF007F") {
                val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                    putExtra(
                        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        ComponentName(this@MainActivity, EdgeWallpaperService::class.java)
                    )
                }
                startActivity(intent)
            })
        }

        val sliders = card()
        fun addSlider(title: String, key: String, default: Int, max: Int, offset: Int) {
            val label = TextView(this).apply {
                setTextColor(Color.WHITE)
                textSize = 14f
            }
            val seekBar = SeekBar(this).apply {
                this.max = max
                progress = prefs.getInt(key, default).coerceIn(0, max)
                progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#00F0FF"))
                thumbTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#00F0FF"))
            }
            fun updateLabel(value: Int) {
                label.text = "$title: ${value + offset}"
            }
            updateLabel(seekBar.progress)
            seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    prefs.edit().putInt(key, value).apply()
                    updateLabel(value)
                }

                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
            sliders.addView(label)
            sliders.addView(seekBar)
        }

        addSlider("سمك الإطار", EdgeWallpaperService.KEY_STROKE, 14, 34, 6)
        addSlider("سرعة الدوران", EdgeWallpaperService.KEY_SPEED, 22, 60, 5)
        addSlider("انحناء الزوايا", EdgeWallpaperService.KEY_RADIUS, 44, 96, 16)

        val palettes = card().apply {
            addView(TextView(this@MainActivity).apply {
                text = "باليتة الألوان"
                setTextColor(Color.WHITE)
                textSize = 14f
                setPadding(0, 0, 0, dp(8))
            })
            addView(button("Cyber Neon", "#00F0FF") { selectPalette(0, "Cyber Neon") })
            addView(button("Sunset Rose", "#FF007F") { selectPalette(1, "Sunset Rose") })
            addView(button("Emerald Matrix", "#00FF9D") { selectPalette(2, "Emerald Matrix") })
        }

        root.addView(mediaCard)
        root.addView(sliders)
        root.addView(palettes)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun selectPalette(palette: Int, label: String) {
        prefs.edit().putInt(EdgeWallpaperService.KEY_PALETTE, palette).apply()
        Toast.makeText(this, "تم اختيار $label", Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
