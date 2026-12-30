package com.example.remote

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures the Android screen via MediaProjection and emits throttled,
 * memory-bounded JPEG frames for E2EE streaming to the Windows companion window.
 */
class ScreenShareStreamer(
    private val context: Context,
    private val onFrame: (jpegBytes: ByteArray, width: Int, height: Int) -> Unit,
    private val onStopped: () -> Unit
) {
    private val active = AtomicBoolean(false)
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var lastEmitMs = 0L

    fun start(resultCode: Int, data: Intent): Boolean {
        if (active.get()) return true
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return false
        val proj = runCatching { mgr.getMediaProjection(resultCode, data) }.getOrNull() ?: return false

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val rawWidth: Int
        val rawHeight: Int
        val density: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            rawWidth = bounds.width()
            rawHeight = bounds.height()
            density = context.resources.displayMetrics.densityDpi.coerceAtLeast(120)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            rawWidth = metrics.widthPixels
            rawHeight = metrics.heightPixels
            density = metrics.densityDpi.coerceAtLeast(120)
        }

        val srcW = rawWidth.coerceAtLeast(360)
        val srcH = rawHeight.coerceAtLeast(640)
        val scale = if (srcW > 540) 540f / srcW.toFloat() else 1f
        val capW = (srcW * scale).toInt().coerceAtLeast(240) and 0xFFFE
        val capH = (srcH * scale).toInt().coerceAtLeast(320) and 0xFFFE

        val thread = HandlerThread("PulseBeam-ScreenCap").apply { start() }
        val handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
        val baos = ByteArrayOutputStream(32 * 1024)

        proj.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stop()
                onStopped()
            }
        }, handler)

        reader.setOnImageAvailableListener({ ir ->
            val img = runCatching { ir.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastEmitMs < 95L) return@setOnImageAvailableListener
                lastEmitMs = now

                val plane = img.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val rowStride = plane.rowStride
                val pixelStride = plane.pixelStride
                val rowPadding = rowStride - pixelStride * capW
                val bmpWidth = capW + rowPadding / pixelStride

                val rawBmp = Bitmap.createBitmap(bmpWidth, capH, Bitmap.Config.ARGB_8888)
                rawBmp.copyPixelsFromBuffer(plane.buffer)
                val finalBmp = if (bmpWidth == capW) {
                    rawBmp
                } else {
                    Bitmap.createBitmap(rawBmp, 0, 0, capW, capH).also { rawBmp.recycle() }
                }

                baos.reset()
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 55, baos)
                finalBmp.recycle()
                onFrame(baos.toByteArray(), capW, capH)
            } catch (_: Throwable) {
            } finally {
                runCatching { img.close() }
            }
        }, handler)

        val vd = proj.createVirtualDisplay(
            "PulseBeamScreenShare",
            capW,
            capH,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )

        projection = proj
        imageReader = reader
        virtualDisplay = vd
        handlerThread = thread
        active.set(true)
        return true
    }

    fun stop() {
        if (!active.getAndSet(false)) return
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { projection?.stop() }
        projection = null
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
    }
}
