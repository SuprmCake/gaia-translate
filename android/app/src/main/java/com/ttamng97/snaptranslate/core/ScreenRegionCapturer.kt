package com.ttamng97.snaptranslate.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

/**
 * Captures a single region purely into RAM via Android's official MediaProjection API.
 * Respects FLAG_SECURE / DRM protections and never writes screenshots to device storage.
 */
class ScreenRegionCapturer(
    context: Context,
    private val projection: MediaProjection,
    private val onProjectionStopped: () -> Unit
) {
    private val appContext = context.applicationContext
    private val handlerThread = HandlerThread("SnapCaptureThread").apply { start() }
    private val handler = Handler(handlerThread.looper)

    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var width = 0
    private var height = 0
    private var densityDpi = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            releaseInternal()
            onProjectionStopped()
        }
    }

    init {
        projection.registerCallback(projectionCallback, handler)
        setupVirtualDisplay()
    }

    private fun readDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        return Triple(dm.widthPixels, dm.heightPixels, dm.densityDpi)
    }

    private fun setupVirtualDisplay() {
        val (w, h, dpi) = readDisplayMetrics()
        width = w
        height = h
        densityDpi = dpi

        imageReader?.close()
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)

        virtualDisplay?.release()
        virtualDisplay = projection.createVirtualDisplay(
            "SnapTranslateRAM",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            handler
        )
    }

    suspend fun captureRegion(region: Rect): Bitmap? {
        val (curW, curH, _) = readDisplayMetrics()
        if (curW != width || curH != height) {
            setupVirtualDisplay()
            delay(120)
        }

        val reader = imageReader ?: return null
        // Wait briefly for latest composited frame after overlay hides
        var image = reader.acquireLatestImage()
        var attempts = 0
        while (image == null && attempts < 10) {
            delay(35)
            image = reader.acquireLatestImage()
            attempts++
        }
        val img = image ?: return null

        return try {
            val plane = img.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * width

            // MediaProjection frames can carry non-opaque alpha. Force the
            // alpha byte of every RGBA_8888 pixel to 255 before copying:
            // setHasAlpha(false) alone was not enough on the S24 Ultra and
            // the page underneath ghosted through the magnifier at 100%.
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            // 0.2.8: do NOT unpremultiply. A composited screen frame is
            // opaque content; if its alpha byte is < 255 the RGB are
            // straight (not premultiplied) on this path, and dividing by
            // alpha (0.2.7) only clipped/washed colours. Keep RGB as
            // captured, force the alpha byte opaque. The lens group
            // backing (white, alpha 255) covers any residual hole.
            var rowStart = 0
            while (rowStart < bytes.size) {
                var i = rowStart
                val rowEnd = minOf(bytes.size, rowStart + pixelStride * width)
                while (i + 3 < rowEnd) {
                    bytes[i + 3] = 0xFF.toByte()
                    i += pixelStride
                }
                rowStart += rowStride
            }
            val full = Bitmap.createBitmap(
                width + rowPadding / pixelStride,
                height,
                Bitmap.Config.ARGB_8888
            )
            full.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(bytes))
            full.setHasAlpha(false)

            val left = max(0, min(region.left, width - 1))
            val top = max(0, min(region.top, height - 1))
            val right = max(left + 1, min(region.right, width))
            val bottom = max(top + 1, min(region.bottom, height))

            val cropW = right - left
            val cropH = bottom - top
            val cropped = if (cropW >= 8 && cropH >= 8) {
                Bitmap.createBitmap(full, left, top, cropW, cropH)
            } else {
                null
            }
            full.recycle()
            cropped?.setHasAlpha(false)
            cropped
        } finally {
            img.close()
        }
    }

    private fun releaseInternal() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
    }

    fun release() {
        runCatching { projection.unregisterCallback(projectionCallback) }
        releaseInternal()
        runCatching { projection.stop() }
        handlerThread.quitSafely()
    }
}
