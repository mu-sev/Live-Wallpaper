package com.muxmd.edgelight

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Matrix
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.os.Handler
import android.os.Looper
import android.content.SharedPreferences
import kotlin.math.max

class EdgeWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = EdgeEngine()

    inner class EdgeEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        private val handler = Handler(Looper.getMainLooper())
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val imageRect = Rect()
        private val borderRect = RectF()
        private val gradientMatrix = Matrix()
        private var colors = paletteColors(0)
        private var bitmap: Bitmap? = null
        private var imagePath: String? = null
        private var screenWidth = 0
        private var screenHeight = 0
        private var strokeWidth = 20f
        private var cornerRadius = 60f
        private var speed = 27f
        private var rotation = 0f
        private var visible = false

        private val drawFrame = object : Runnable {
            override fun run() {
                drawWallpaper()
                if (visible) handler.postDelayed(this, FRAME_DELAY_MS)
            }
        }

        init {
            setTouchEventsEnabled(false)
            prefs.registerOnSharedPreferenceChangeListener(this)
            reloadSettings()
            reloadImageIfNeeded()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            screenWidth = width
            screenHeight = height
            reloadSettings()
            reloadImageIfNeeded()
            drawWallpaper()
            if (visible) {
                handler.removeCallbacks(drawFrame)
                handler.post(drawFrame)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            handler.removeCallbacks(drawFrame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (isVisible) {
                reloadSettings()
                reloadImageIfNeeded()
                handler.removeCallbacks(drawFrame)
                handler.post(drawFrame)
            } else {
                handler.removeCallbacks(drawFrame)
            }
        }

        override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
            reloadSettings()
            if (key == KEY_WALLPAPER_PATH) reloadImageIfNeeded()
            drawWallpaper()
        }

        override fun onDestroy() {
            visible = false
            handler.removeCallbacks(drawFrame)
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            bitmap?.recycle()
            bitmap = null
            super.onDestroy()
        }

        private fun reloadSettings() {
            strokeWidth = (6 + prefs.getInt(KEY_STROKE, 14)).dp().toFloat()
            speed = (5 + prefs.getInt(KEY_SPEED, 22)).toFloat()
            cornerRadius = (16 + prefs.getInt(KEY_RADIUS, 44)).dp().toFloat()
            colors = paletteColors(prefs.getInt(KEY_PALETTE, 0))
        }

        private fun reloadImageIfNeeded() {
            val path = prefs.getString(KEY_WALLPAPER_PATH, null)
            if (path == imagePath) return
            if (screenWidth <= 0 || screenHeight <= 0) return
            bitmap?.recycle()
            bitmap = null
            imagePath = path
            if (path.isNullOrBlank()) return

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return

            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, screenWidth, screenHeight)
            bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            })
        }

        private fun calculateSampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
            if (targetWidth <= 0 || targetHeight <= 0) return 1
            var sample = 1
            while (width / (sample * 2) >= targetWidth && height / (sample * 2) >= targetHeight) {
                sample *= 2
            }
            return sample
        }

        private fun drawWallpaper() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    render(canvas)
                    rotation = (rotation + speed * 0.04f) % 360f
                }
            } finally {
                if (canvas != null) holder.unlockCanvasAndPost(canvas)
            }
        }

        private fun render(canvas: Canvas) {
            canvas.drawColor(Color.BLACK)
            val image = bitmap
            if (image != null) drawImageCover(canvas, image)

            val margin = max(strokeWidth * 1.6f, 18.dp().toFloat())
            borderRect.set(
                margin,
                margin,
                screenWidth - margin,
                screenHeight - margin
            )
            if (borderRect.width() <= 0f || borderRect.height() <= 0f) return

            val shader = LinearGradient(
                borderRect.left,
                borderRect.top,
                borderRect.right,
                borderRect.bottom,
                colors,
                null,
                Shader.TileMode.MIRROR
            )
            gradientMatrix.setRotate(rotation, borderRect.centerX(), borderRect.centerY())
            shader.setLocalMatrix(gradientMatrix)

            glowPaint.shader = shader
            glowPaint.style = Paint.Style.STROKE
            glowPaint.strokeWidth = strokeWidth * 2.8f
            glowPaint.alpha = 70
            canvas.drawRoundRect(borderRect, cornerRadius, cornerRadius, glowPaint)

            glowPaint.strokeWidth = strokeWidth * 1.7f
            glowPaint.alpha = 130
            canvas.drawRoundRect(borderRect, cornerRadius, cornerRadius, glowPaint)

            corePaint.shader = shader
            corePaint.style = Paint.Style.STROKE
            corePaint.strokeWidth = strokeWidth
            corePaint.alpha = 255
            canvas.drawRoundRect(borderRect, cornerRadius, cornerRadius, corePaint)
        }

        private fun drawImageCover(canvas: Canvas, image: Bitmap) {
            val scale = max(screenWidth.toFloat() / image.width, screenHeight.toFloat() / image.height)
            val cropWidth = (screenWidth / scale).toInt().coerceAtLeast(1)
            val cropHeight = (screenHeight / scale).toInt().coerceAtLeast(1)
            val left = (image.width - cropWidth) / 2
            val top = (image.height - cropHeight) / 2
            imageRect.set(left, top, left + cropWidth, top + cropHeight)
            canvas.drawBitmap(image, imageRect, RectF(0f, 0f, screenWidth.toFloat(), screenHeight.toFloat()), imagePaint)
        }

        private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()
    }

    companion object {
        const val PREFS_NAME = "edge_prefs"
        const val KEY_WALLPAPER_PATH = "wallpaper_path"
        const val KEY_STROKE = "stroke_dp"
        const val KEY_SPEED = "speed_val"
        const val KEY_RADIUS = "radius_dp"
        const val KEY_PALETTE = "palette"
        private const val FRAME_DELAY_MS = 32L

        private fun paletteColors(palette: Int): IntArray = when (palette) {
            1 -> intArrayOf(Color.parseColor("#FF007F"), Color.parseColor("#FF8A00"), Color.parseColor("#7000FF"))
            2 -> intArrayOf(Color.parseColor("#00FF9D"), Color.parseColor("#00F0FF"), Color.parseColor("#0066FF"))
            else -> intArrayOf(Color.parseColor("#00F0FF"), Color.parseColor("#7000FF"), Color.parseColor("#FF007F"))
        }
    }
}
