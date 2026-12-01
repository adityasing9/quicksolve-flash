package com.example.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Maintains a pre-warmed MediaProjection + VirtualDisplay + ImageReader pipeline for sub-10ms
 * frame grabs with zero system consent re-prompts during the session.
 */
class ScreenCaptureManager(
    private val context: Context,
    private val mediaProjection: MediaProjection,
    private val onProjectionStopped: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val frameLock = Any()
    private val readerLock = Any()

    private val captureThread = HandlerThread("QuickSolveCaptureThread", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply {
        start()
    }
    private val captureHandler = Handler(captureThread.looper)

    @Volatile
    private var virtualDisplay: VirtualDisplay? = null

    @Volatile
    private var imageReader: ImageReader? = null

    @Volatile
    private var screenWidth: Int = 0

    @Volatile
    private var screenHeight: Int = 0

    @Volatile
    private var screenDensityDpi: Int = 0

    private var latestFrame: Bitmap? = null
    private val isPausedForScreenOff = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)

    private val imageAvailableListener = ImageReader.OnImageAvailableListener { reader ->
        if (isPausedForScreenOff.get() || isReleased.get()) return@OnImageAvailableListener
        val image = synchronized(readerLock) {
            if (isReleased.get() || reader !== imageReader) return@synchronized null
            try {
                reader.acquireLatestImage()
            } catch (_: IllegalStateException) {
                null
            }
        } ?: return@OnImageAvailableListener

        try {
            val bitmap = imageToBitmapRowPaddingSafe(image)
            if (bitmap != null) {
                synchronized(frameLock) {
                    val previous = latestFrame
                    latestFrame = bitmap
                    if (previous != null && !previous.isRecycled) {
                        previous.recycle()
                    }
                }
            }
        } finally {
            image.close()
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (isReleased.compareAndSet(false, true)) {
                cleanupResourcesInternal()
                onProjectionStopped()
            }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0 && (width != screenWidth || height != screenHeight)) {
                recreateImageReader(width, height)
            }
        }
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> pauseCaptureListener()
                Intent.ACTION_SCREEN_ON -> resumeCaptureListener()
            }
        }
    }

    init {
        resolveDisplayMetrics()
        // Android 14+ (UPSIDE_DOWN_CAKE) requires registering MediaProjection.Callback BEFORE createVirtualDisplay.
        mediaProjection.registerCallback(projectionCallback, captureHandler)
        setupVirtualDisplay(screenWidth, screenHeight, screenDensityDpi)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(
            context,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun resolveDisplayMetrics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            screenWidth = max(1, bounds.width())
            screenHeight = max(1, bounds.height())
            screenDensityDpi = context.resources.displayMetrics.densityDpi
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            screenWidth = max(1, metrics.widthPixels)
            screenHeight = max(1, metrics.heightPixels)
            screenDensityDpi = metrics.densityDpi
        }
    }

    private fun setupVirtualDisplay(width: Int, height: Int, dpi: Int) {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener(imageAvailableListener, captureHandler)
        imageReader = reader

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "QuickSolveVirtualDisplay",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            captureHandler,
        )
    }

    private fun recreateImageReader(newWidth: Int, newHeight: Int) {
        if (isReleased.get()) return
        screenWidth = newWidth
        screenHeight = newHeight
        val oldReader: ImageReader?
        synchronized(readerLock) {
            oldReader = imageReader
            val newReader = ImageReader.newInstance(newWidth, newHeight, PixelFormat.RGBA_8888, 2)
            if (!isPausedForScreenOff.get()) {
                newReader.setOnImageAvailableListener(imageAvailableListener, captureHandler)
            }
            imageReader = newReader
            virtualDisplay?.resize(newWidth, newHeight, screenDensityDpi)
            virtualDisplay?.surface = newReader.surface
            oldReader?.setOnImageAvailableListener(null, null)
        }
        oldReader?.close()
    }

    private fun pauseCaptureListener() {
        isPausedForScreenOff.set(true)
        imageReader?.setOnImageAvailableListener(null, null)
    }

    private fun resumeCaptureListener() {
        if (isReleased.get()) return
        isPausedForScreenOff.set(false)
        imageReader?.setOnImageAvailableListener(imageAvailableListener, captureHandler)
    }

    /**
     * Captures the center 60% of the screen (20%..80% horizontally and vertically) in a single pass.
     */
    fun captureCenterCrop(): Bitmap? {
        val full = grabFreshFullFrame() ?: return null
        return try {
            val left = (full.width * 0.20f).roundToInt()
            val top = (full.height * 0.20f).roundToInt()
            val cropWidth = max(1, (full.width * 0.60f).roundToInt().coerceAtMost(full.width - left))
            val cropHeight = max(1, (full.height * 0.60f).roundToInt().coerceAtMost(full.height - top))
            Bitmap.createBitmap(full, left, top, cropWidth, cropHeight)
        } finally {
            full.recycle()
        }
    }

    /**
     * Crops an exact screen-space rectangle from the latest frame.
     */
    fun captureRectCrop(screenRect: Rect): Bitmap? {
        val full = grabFreshFullFrame() ?: return null
        return try {
            val left = screenRect.left.coerceIn(0, max(0, full.width - 1))
            val top = screenRect.top.coerceIn(0, max(0, full.height - 1))
            val right = screenRect.right.coerceIn(left + 1, full.width)
            val bottom = screenRect.bottom.coerceIn(top + 1, full.height)
            Bitmap.createBitmap(full, left, top, max(1, right - left), max(1, bottom - top))
        } finally {
            full.recycle()
        }
    }

    /**
     * Pulls the freshest queued Image if present; otherwise copies the cached latest frame so
     * static screens still capture with near-zero latency.
     */
    private fun grabFreshFullFrame(): Bitmap? {
        if (isReleased.get()) return null

        val freshImage = synchronized(readerLock) {
            if (isReleased.get()) return@synchronized null
            try {
                imageReader?.acquireLatestImage()
            } catch (_: IllegalStateException) {
                null
            }
        }

        if (freshImage != null) {
            try {
                val freshBitmap = imageToBitmapRowPaddingSafe(freshImage)
                if (freshBitmap != null) {
                    synchronized(frameLock) {
                        val copyForCache = freshBitmap.copy(Bitmap.Config.ARGB_8888, false)
                        val prev = latestFrame
                        latestFrame = copyForCache
                        if (prev != null && !prev.isRecycled) prev.recycle()
                    }
                    return freshBitmap
                }
            } finally {
                freshImage.close()
            }
        }

        synchronized(frameLock) {
            val cached = latestFrame
            if (cached != null && !cached.isRecycled) {
                return cached.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
        return null
    }

    /**
     * Row-padding safe conversion from RGBA_8888 Image plane buffer to tightly cropped Bitmap.
     */
    private fun imageToBitmapRowPaddingSafe(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer ?: return null
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride <= 0 || image.width <= 0 || image.height <= 0) return null

        val rowPadding = rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride
        if (paddedWidth < image.width) return null

        val paddedBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        paddedBitmap.copyPixelsFromBuffer(buffer)

        return if (paddedWidth == image.width) {
            paddedBitmap
        } else {
            val exact = Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height)
            paddedBitmap.recycle()
            exact
        }
    }

    /**
     * Computes a fast 32x32 grayscale luma fingerprint for change detection (~1-2ms).
     */
    fun computeLumaGrid32x32(bitmap: Bitmap): IntArray {
        val grid = IntArray(1024)
        val w = max(1, bitmap.width)
        val h = max(1, bitmap.height)
        for (gy in 0 until 32) {
            val py = ((gy + 0.5f) * h / 32f).toInt().coerceIn(0, h - 1)
            for (gx in 0 until 32) {
                val px = ((gx + 0.5f) * w / 32f).toInt().coerceIn(0, w - 1)
                val c = bitmap.getPixel(px, py)
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                grid[gy * 32 + gx] = (r * 77 + g * 150 + b * 29) shr 8
            }
        }
        return grid
    }

    /**
     * Detects even subtle text-only quiz question changes while ignoring minor rendering noise.
     */
    fun hasSignificantChange(a: IntArray, b: IntArray): Boolean {
        if (a.size != b.size || a.isEmpty()) return true
        var sum = 0
        var changedCount = 0
        for (i in a.indices) {
            val d = a[i] - b[i]
            val absD = if (d < 0) -d else d
            sum += absD
            if (absD > 18) changedCount++
        }
        val meanDiff = sum.toFloat() / a.size.toFloat()
        val changedFraction = changedCount.toFloat() / a.size.toFloat()
        return meanDiff >= 2.2f || changedFraction >= 0.018f
    }

    fun isScreenOffPaused(): Boolean = isPausedForScreenOff.get()

    /**
     * Resizes to maxWidth (preserving aspect ratio) and compresses to WEBP_LOSSY at quality 75.
     */
    fun compressToWebp(bitmap: Bitmap, maxWidth: Int = 768, quality: Int = 75): ByteArray {
        val targetBitmap = if (bitmap.width > maxWidth && bitmap.width > 0) {
            val scale = maxWidth.toFloat() / bitmap.width.toFloat()
            val targetHeight = max(1, (bitmap.height * scale).roundToInt())
            Bitmap.createScaledBitmap(bitmap, maxWidth, targetHeight, true)
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream(32 * 1024)
        try {
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            targetBitmap.compress(format, min(100, max(1, quality)), outputStream)
            return outputStream.toByteArray()
        } finally {
            if (targetBitmap !== bitmap && !targetBitmap.isRecycled) {
                targetBitmap.recycle()
            }
        }
    }

    fun release() {
        if (isReleased.compareAndSet(false, true)) {
            cleanupResourcesInternal()
        }
    }

    private fun cleanupResourcesInternal() {
        try {
            context.unregisterReceiver(screenStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver already unregistered.
        }

        try {
            mediaProjection.unregisterCallback(projectionCallback)
        } catch (_: Exception) {
            // Projection already stopped.
        }

        synchronized(readerLock) {
            imageReader?.setOnImageAvailableListener(null, null)
            virtualDisplay?.release()
            virtualDisplay = null

            imageReader?.close()
            imageReader = null
        }

        try {
            mediaProjection.stop()
        } catch (_: Exception) {
            // Projection already stopped.
        }

        synchronized(frameLock) {
            latestFrame?.let { if (!it.isRecycled) it.recycle() }
            latestFrame = null
        }

        captureThread.quitSafely()
    }
}
