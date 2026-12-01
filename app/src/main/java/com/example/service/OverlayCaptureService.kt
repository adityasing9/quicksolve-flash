package com.example.service

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.capture.ScreenCaptureManager
import com.example.data.QuickSolveStateHolder
import com.example.data.SettingsRepository
import com.example.data.SolvePipelineMode
import com.example.network.GeminiStreamClient
import com.example.ocr.MlKitOcrFastPath
import com.example.overlay.AnswerCardOverlay
import com.example.overlay.CropOverlayView
import com.example.overlay.FloatingEdgePill
import com.example.overlay.OverlayLifecycleOwner
import com.example.overlay.WatchReticleOverlayView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Android 14+ compliant MediaProjection Foreground Service hosting the floating edge trigger pill,
 * zero-animation Drag-to-Crop reticle overlay, and live streaming AnswerCardOverlay HUD.
 */
class OverlayCaptureService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var ocrFastPath: MlKitOcrFastPath

    private var screenCaptureManager: ScreenCaptureManager? = null
    private var activeSolveJob: Job? = null
    private var watchJob: Job? = null

    // Floating Edge Pill Window
    private var pillView: ComposeView? = null
    private var pillLifecycleOwner: OverlayLifecycleOwner? = null
    private var pillLayoutParams: WindowManager.LayoutParams? = null
    private val isPillDockedRight = MutableStateFlow(true)
    private val hasSavedApiKey = MutableStateFlow(false)

    // Floating Answer Card Window
    private var answerCardView: ComposeView? = null
    private var answerCardLifecycleOwner: OverlayLifecycleOwner? = null
    private var answerCardLayoutParams: WindowManager.LayoutParams? = null

    // Full-screen Drag-to-Crop Overlay Window
    private var cropOverlayView: CropOverlayView? = null

    // Non-touchable Watch Region Reticle Window
    private var watchReticleView: WatchReticleOverlayView? = null

    // Last cropped frame retained for 1-tap "Re-try with Vision"
    private val lastBitmapLock = Any()
    private var lastCroppedBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        settingsRepository = SettingsRepository(applicationContext)
        ocrFastPath = MlKitOcrFastPath()
        ensureNotificationChannel()

        serviceScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                hasSavedApiKey.value = settings.apiKey.isNotBlank()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val projectionData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }

                if (resultCode != Activity.RESULT_OK || projectionData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                startEngineForeground(resultCode, projectionData)
            }

            ACTION_INSTANT_SNAP -> {
                if (screenCaptureManager != null) {
                    triggerSolve(cropRect = null)
                } else {
                    stopSelf()
                }
            }

            ACTION_START_CROP -> {
                if (screenCaptureManager != null) {
                    showCropOverlay(isWatchMode = false)
                } else {
                    stopSelf()
                }
            }

            ACTION_START_WATCH -> {
                if (screenCaptureManager != null) {
                    showCropOverlay(isWatchMode = true)
                } else {
                    stopSelf()
                }
            }

            ACTION_STOP_WATCH -> {
                stopContinuousWatch()
            }

            ACTION_STOP -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startEngineForeground(resultCode: Int, projectionData: Intent) {
        // Android 14+ requires startForeground with FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        // strictly BEFORE calling MediaProjectionManager.getMediaProjection().
        val notification = buildForegroundNotification()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            projectionManager.getMediaProjection(resultCode, projectionData)
        } catch (_: Exception) {
            null
        }

        if (projection == null) {
            QuickSolveStateHolder.setServiceRunning(false)
            QuickSolveTileService.requestRefresh(this)
            stopSelf()
            return
        }

        screenCaptureManager?.release()
        screenCaptureManager = ScreenCaptureManager(
            context = applicationContext,
            mediaProjection = projection,
            onProjectionStopped = {
                mainHandler.post {
                    QuickSolveStateHolder.setServiceRunning(false)
                    QuickSolveTileService.requestRefresh(this@OverlayCaptureService)
                    stopSelf()
                }
            },
        )

        serviceScope.launch {
            val key = settingsRepository.getCurrentSettings().apiKey
            GeminiStreamClient.prewarmConnection(key)
        }

        if (Settings.canDrawOverlays(this)) {
            attachFloatingEdgePill()
            attachAnswerCardWindow()
        } else {
            Toast.makeText(this, getString(R.string.toast_overlay_needed), Toast.LENGTH_SHORT).show()
        }

        QuickSolveStateHolder.setServiceRunning(running = true, projectionActive = true)
        QuickSolveTileService.requestRefresh(this)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachFloatingEdgePill() {
        if (pillView != null) return

        val screenBounds = getScreenBounds()
        val density = resources.displayMetrics.density
        val pillWidthPx = (48 * density).roundToInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenBounds.width() - pillWidthPx
            y = (screenBounds.height() * 0.40f).roundToInt()
        }
        pillLayoutParams = params

        val lifecycleOwner = OverlayLifecycleOwner()
        pillLifecycleOwner = lifecycleOwner

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            lifecycleOwner.attachToView(this)
            setContent {
                val engineState by QuickSolveStateHolder.state.collectAsState()
                val dockedRight by isPillDockedRight.collectAsState()
                val keyReady by hasSavedApiKey.collectAsState()
                FloatingEdgePill(
                    isStreaming = engineState.answerState.isStreaming,
                    isWatching = engineState.isWatching,
                    isDockedRight = dockedRight,
                    hasApiKey = keyReady,
                )
            }
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val dragOutThresholdPx = 56f * density
        val longPressTimeoutMs = 340L

        var downRawX = 0f
        var downRawY = 0f
        var initialWinX = 0
        var initialWinY = 0
        var moved = false
        var longPressFired = false
        var dragOutFired = false

        val longPressRunnable = Runnable {
            longPressFired = true
            showCropOverlay()
        }

        composeView.setOnTouchListener { _, event ->
            val currentParams = pillLayoutParams ?: return@setOnTouchListener false
            val bounds = getScreenBounds()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    initialWinX = currentParams.x
                    initialWinY = currentParams.y
                    moved = false
                    longPressFired = false
                    dragOutFired = false
                    mainHandler.postDelayed(longPressRunnable, longPressTimeoutMs)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (longPressFired || dragOutFired) return@setOnTouchListener true
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (moved) {
                        val draggedInward = if (isPillDockedRight.value) -dx else dx
                        if (draggedInward > dragOutThresholdPx && abs(dx) > abs(dy) * 1.15f) {
                            dragOutFired = true
                            snapPillToNearestEdge(bounds, composeView.width.coerceAtLeast(pillWidthPx))
                            showCropOverlay()
                            return@setOnTouchListener true
                        }

                        val maxY = (bounds.height() - composeView.height.coerceAtLeast(1)).coerceAtLeast(0)
                        val maxX = (bounds.width() - composeView.width.coerceAtLeast(1)).coerceAtLeast(0)
                        currentParams.x = (initialWinX + dx).roundToInt().coerceIn(0, maxX)
                        currentParams.y = (initialWinY + dy).roundToInt().coerceIn(0, maxY)
                        try {
                            windowManager.updateViewLayout(composeView, currentParams)
                        } catch (_: IllegalArgumentException) {
                            // View detached concurrently.
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressFired && !dragOutFired) {
                        // Single tap -> Instant Auto-Crop (middle 60%)
                        triggerSolve(cropRect = null)
                    } else if (!dragOutFired) {
                        snapPillToNearestEdge(bounds, composeView.width.coerceAtLeast(pillWidthPx))
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    snapPillToNearestEdge(bounds, composeView.width.coerceAtLeast(pillWidthPx))
                    true
                }

                else -> false
            }
        }

        pillView = composeView
        windowManager.addView(composeView, params)
        lifecycleOwner.onResume()
    }

    private fun snapPillToNearestEdge(bounds: Rect, pillWidth: Int) {
        val view = pillView ?: return
        val params = pillLayoutParams ?: return
        val center = params.x + pillWidth / 2
        val dockRight = center >= bounds.width() / 2
        isPillDockedRight.value = dockRight
        params.x = if (dockRight) (bounds.width() - pillWidth).coerceAtLeast(0) else 0
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: IllegalArgumentException) {
            // Ignored if removed.
        }
    }

    private fun attachAnswerCardWindow() {
        if (answerCardView != null) return

        val density = resources.displayMetrics.density
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = (36 * density).roundToInt()
        }
        answerCardLayoutParams = params

        val lifecycleOwner = OverlayLifecycleOwner()
        answerCardLifecycleOwner = lifecycleOwner

        val composeView = ComposeView(this).apply {
            visibility = View.GONE
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            lifecycleOwner.attachToView(this)
            setContent {
                val engineState by QuickSolveStateHolder.state.collectAsState()
                val answerState = engineState.answerState
                if (answerState.visible) {
                    AnswerCardOverlay(
                        state = answerState,
                        isWatching = engineState.isWatching,
                        onCopy = { text -> copyToClipboard(text) },
                        onRetryWithVision = { retryLastCaptureWithVision() },
                        onOpenCrop = { showCropOverlay(isWatchMode = false) },
                        onStartWatch = { showCropOverlay(isWatchMode = true) },
                        onStopWatch = { stopContinuousWatch() },
                        onDismiss = { dismissAnswerOverlay() },
                        onDragDelta = { dx, dy -> moveAnswerCardBy(dx, dy) },
                    )
                }
            }
        }

        answerCardView = composeView
        windowManager.addView(composeView, params)
        lifecycleOwner.onResume()
    }

    private fun moveAnswerCardBy(dx: Float, dy: Float) {
        val view = answerCardView ?: return
        val params = answerCardLayoutParams ?: return
        val bounds = getScreenBounds()
        val maxY = (bounds.height() - view.height.coerceAtLeast(120)).coerceAtLeast(0)
        params.x = (params.x + dx).roundToInt().coerceIn(-bounds.width() / 3, bounds.width() / 3)
        params.y = (params.y + dy).roundToInt().coerceIn(0, maxY)
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: IllegalArgumentException) {
            // Detached concurrently.
        }
    }

    private fun setAnswerCardVisible(visible: Boolean) {
        answerCardView?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun dismissAnswerOverlay() {
        activeSolveJob?.cancel()
        QuickSolveStateHolder.dismissAnswerCard()
        setAnswerCardVisible(false)
    }

    private fun showCropOverlay(isWatchMode: Boolean = false) {
        if (!Settings.canDrawOverlays(this)) return
        if (cropOverlayView != null) return

        // Cancel any active stream and hide existing card so user has an unobstructed view.
        activeSolveJob?.cancel()
        if (!isWatchMode) {
            stopContinuousWatch()
        }
        QuickSolveStateHolder.dismissAnswerCard()
        setAnswerCardVisible(false)
        pillView?.visibility = View.INVISIBLE
        QuickSolveStateHolder.setCropModeActive(true)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val overlay = CropOverlayView(
            context = this,
            isWatchMode = isWatchMode,
            onRegionSelected = { selectedRect ->
                removeCropOverlay()
                if (isWatchMode) {
                    startContinuousWatch(selectedRect)
                } else {
                    // Fire immediately on ACTION_UP after a single vsync (18ms) so SurfaceFlinger clears the scrim.
                    triggerSolve(cropRect = selectedRect, waitForSurfaceClearMs = 18L)
                }
            },
            onCancel = {
                removeCropOverlay()
                pillView?.visibility = View.VISIBLE
            },
        )

        cropOverlayView = overlay
        windowManager.addView(overlay, params)
        overlay.requestFocus()
    }

    private fun removeCropOverlay() {
        val view = cropOverlayView ?: return
        cropOverlayView = null
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: IllegalArgumentException) {
            // Already removed.
        }
        QuickSolveStateHolder.setCropModeActive(false)
    }

    private fun startContinuousWatch(watchRect: Rect) {
        stopContinuousWatch()
        val captureMgr = screenCaptureManager ?: return

        pillView?.visibility = View.VISIBLE
        attachWatchReticle(watchRect)
        QuickSolveStateHolder.setWatching(true)

        watchJob = serviceScope.launch {
            // Wait a brief moment for the crop scrim to clear SurfaceFlinger.
            delay(36L)

            var lastSolvedGrid: IntArray? = null
            var lastSolvedOcrNormalized: String? = null

            // Solve the initial frame right away.
            val initialFrame = withContext(Dispatchers.Default) {
                captureMgr.captureRectCrop(watchRect)
            }
            if (initialFrame != null) {
                lastSolvedGrid = withContext(Dispatchers.Default) {
                    captureMgr.computeLumaGrid32x32(initialFrame)
                }
                lastSolvedOcrNormalized = solvePreCapturedBitmap(
                    bitmap = initialFrame,
                    captureMgr = captureMgr,
                    previousNormalizedOcr = null,
                )
            }

            while (true) {
                delay(WATCH_POLL_INTERVAL_MS)
                if (captureMgr.isScreenOffPaused()) continue
                if (activeSolveJob?.isActive == true) continue

                val probeFrame = withContext(Dispatchers.Default) {
                    captureMgr.captureRectCrop(watchRect)
                } ?: continue

                val probeGrid = withContext(Dispatchers.Default) {
                    try {
                        captureMgr.computeLumaGrid32x32(probeFrame)
                    } finally {
                        probeFrame.recycle()
                    }
                }

                val prevGrid = lastSolvedGrid
                if (prevGrid != null && !captureMgr.hasSignificantChange(probeGrid, prevGrid)) {
                    continue
                }

                // Wait briefly for live website transitions/animations to settle before solving.
                delay(WATCH_SETTLE_DELAY_MS)
                val settledFrame = withContext(Dispatchers.Default) {
                    captureMgr.captureRectCrop(watchRect)
                } ?: continue

                val settledGrid = withContext(Dispatchers.Default) {
                    captureMgr.computeLumaGrid32x32(settledFrame)
                }
                lastSolvedGrid = settledGrid

                val newOcr = solvePreCapturedBitmap(
                    bitmap = settledFrame,
                    captureMgr = captureMgr,
                    previousNormalizedOcr = lastSolvedOcrNormalized,
                )
                if (newOcr != null) {
                    lastSolvedOcrNormalized = newOcr
                }
            }
        }
    }

    private fun stopContinuousWatch() {
        watchJob?.cancel()
        watchJob = null
        removeWatchReticle()
        QuickSolveStateHolder.setWatching(false)
    }

    private fun attachWatchReticle(watchRect: Rect) {
        removeWatchReticle()
        if (!Settings.canDrawOverlays(this)) return

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val reticle = WatchReticleOverlayView(this, watchRect)
        watchReticleView = reticle
        windowManager.addView(reticle, params)
    }

    private fun removeWatchReticle() {
        val view = watchReticleView ?: return
        watchReticleView = null
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: IllegalArgumentException) {
            // Already detached.
        }
    }

    /**
     * Solves a pre-captured bitmap for Continuous Watch Mode. Returns the normalized OCR text
     * if ML Kit fast-path succeeded (for deduplication), or null if vision path was used.
     */
    private suspend fun solvePreCapturedBitmap(
        bitmap: Bitmap,
        captureMgr: ScreenCaptureManager,
        previousNormalizedOcr: String?,
    ): String? {
        val triggerStartMs = SystemClock.elapsedRealtime()
        val settings = settingsRepository.getCurrentSettings()

        if (settings.apiKey.isBlank()) {
            bitmap.recycle()
            setAnswerCardVisible(true)
            QuickSolveStateHolder.showError(getString(R.string.error_no_api_key))
            return null
        }

        if (settings.textFirstFastPath) {
            val ocrOutcome = withContext(Dispatchers.Default) {
                ocrFastPath.analyze(bitmap)
            }
            if (ocrOutcome.isQuizInterstitial) {
                bitmap.recycle()
                return ocrOutcome.extractedText.replace(Regex("\\s+"), " ").trim()
            }
            if (ocrOutcome.isCleanForTextFastPath) {
                val normalized = ocrOutcome.extractedText.replace(Regex("\\s+"), " ").trim()
                if (normalized == previousNormalizedOcr) {
                    bitmap.recycle()
                    return normalized
                }
                saveLastCroppedBitmap(bitmap)
                bitmap.recycle()
                setAnswerCardVisible(true)
                QuickSolveStateHolder.startNewSolve(
                    captureMs = 0L,
                    pipelineMode = SolvePipelineMode.OCR_TEXT,
                    ocrMs = ocrOutcome.elapsedMs,
                    payloadBytes = ocrOutcome.extractedText.toByteArray().size,
                )
                activeSolveJob?.cancel()
                activeSolveJob = serviceScope.launch {
                    streamAnswerFlow(
                        flow = GeminiStreamClient.streamFromText(
                            apiKey = settings.apiKey,
                            modelId = settings.modelId,
                            text = ocrOutcome.extractedText,
                        ),
                        triggerStartMs = triggerStartMs,
                        canRetryVisionOnError = true,
                    )
                }
                return normalized
            }
        }

        saveLastCroppedBitmap(bitmap)
        val webpBytes = withContext(Dispatchers.Default) {
            try {
                captureMgr.compressToWebp(bitmap, maxWidth = 768, quality = 75)
            } finally {
                bitmap.recycle()
            }
        }
        setAnswerCardVisible(true)
        QuickSolveStateHolder.startNewSolve(
            captureMs = 0L,
            pipelineMode = SolvePipelineMode.VISION_WEBP,
            payloadBytes = webpBytes.size,
        )
        activeSolveJob?.cancel()
        activeSolveJob = serviceScope.launch {
            streamAnswerFlow(
                flow = GeminiStreamClient.streamFromImage(
                    apiKey = settings.apiKey,
                    modelId = settings.modelId,
                    webpBytes = webpBytes,
                ),
                triggerStartMs = triggerStartMs,
                canRetryVisionOnError = false,
            )
        }
        return null
    }

    private fun triggerSolve(cropRect: Rect?, waitForSurfaceClearMs: Long = 0L) {
        // Cancel any ongoing SSE stream immediately so the new capture takes priority.
        activeSolveJob?.cancel()

        activeSolveJob = serviceScope.launch {
            val triggerStartMs = SystemClock.elapsedRealtime()
            val settings = settingsRepository.getCurrentSettings()

            if (settings.apiKey.isBlank()) {
                pillView?.visibility = View.VISIBLE
                setAnswerCardVisible(true)
                QuickSolveStateHolder.showError(getString(R.string.error_no_api_key))
                return@launch
            }

            val captureMgr = screenCaptureManager
            if (captureMgr == null) {
                pillView?.visibility = View.VISIBLE
                setAnswerCardVisible(true)
                QuickSolveStateHolder.showError(getString(R.string.error_capture_failed))
                return@launch
            }

            // Hide answer card if currently shown so we never capture our own previous answer.
            val wasCardVisible = answerCardView?.visibility == View.VISIBLE
            if (wasCardVisible) {
                setAnswerCardVisible(false)
            }
            if (waitForSurfaceClearMs > 0L || wasCardVisible) {
                delay(maxOf(waitForSurfaceClearMs, if (wasCardVisible) 24L else 0L))
            }

            val captureStartMs = SystemClock.elapsedRealtime()
            val croppedBitmap = withContext(Dispatchers.Default) {
                if (cropRect == null) {
                    captureMgr.captureCenterCrop()
                } else {
                    captureMgr.captureRectCrop(cropRect)
                }
            }
            val captureMs = SystemClock.elapsedRealtime() - captureStartMs

            pillView?.visibility = View.VISIBLE

            if (croppedBitmap == null) {
                setAnswerCardVisible(true)
                QuickSolveStateHolder.showError(getString(R.string.error_capture_failed))
                return@launch
            }

            saveLastCroppedBitmap(croppedBitmap)

            // Dual-path pipeline: try ML Kit OCR fast-path first (~40ms) when enabled.
            if (settings.textFirstFastPath) {
                val ocrOutcome = withContext(Dispatchers.Default) {
                    ocrFastPath.analyze(croppedBitmap)
                }
                if (ocrOutcome.isCleanForTextFastPath) {
                    setAnswerCardVisible(true)
                    QuickSolveStateHolder.startNewSolve(
                        captureMs = captureMs,
                        pipelineMode = SolvePipelineMode.OCR_TEXT,
                        ocrMs = ocrOutcome.elapsedMs,
                        payloadBytes = ocrOutcome.extractedText.toByteArray().size,
                    )
                    streamAnswerFlow(
                        flow = GeminiStreamClient.streamFromText(
                            apiKey = settings.apiKey,
                            modelId = settings.modelId,
                            text = ocrOutcome.extractedText,
                        ),
                        triggerStartMs = triggerStartMs,
                        canRetryVisionOnError = true,
                    )
                    return@launch
                }
            }

            // Vision path: compress bitmap to WEBP_LOSSY (max width 768px, quality 75) and stream.
            val webpBytes = withContext(Dispatchers.Default) {
                captureMgr.compressToWebp(croppedBitmap, maxWidth = 768, quality = 75)
            }
            setAnswerCardVisible(true)
            QuickSolveStateHolder.startNewSolve(
                captureMs = captureMs,
                pipelineMode = SolvePipelineMode.VISION_WEBP,
                payloadBytes = webpBytes.size,
            )
            streamAnswerFlow(
                flow = GeminiStreamClient.streamFromImage(
                    apiKey = settings.apiKey,
                    modelId = settings.modelId,
                    webpBytes = webpBytes,
                ),
                triggerStartMs = triggerStartMs,
                canRetryVisionOnError = false,
            )
        }
    }

    private fun retryLastCaptureWithVision() {
        activeSolveJob?.cancel()
        activeSolveJob = serviceScope.launch {
            val triggerStartMs = SystemClock.elapsedRealtime()
            val settings = settingsRepository.getCurrentSettings()
            val captureMgr = screenCaptureManager
            val snapshotCopy = getLastCroppedBitmapCopy()

            if (settings.apiKey.isBlank() || captureMgr == null || snapshotCopy == null) {
                QuickSolveStateHolder.showError(getString(R.string.error_capture_failed))
                return@launch
            }

            val encodeStart = SystemClock.elapsedRealtime()
            val webpBytes = withContext(Dispatchers.Default) {
                try {
                    captureMgr.compressToWebp(snapshotCopy, maxWidth = 768, quality = 75)
                } finally {
                    snapshotCopy.recycle()
                }
            }
            val encodeMs = SystemClock.elapsedRealtime() - encodeStart

            setAnswerCardVisible(true)
            QuickSolveStateHolder.startNewSolve(
                captureMs = encodeMs,
                pipelineMode = SolvePipelineMode.VISION_WEBP,
                payloadBytes = webpBytes.size,
            )
            streamAnswerFlow(
                flow = GeminiStreamClient.streamFromImage(
                    apiKey = settings.apiKey,
                    modelId = settings.modelId,
                    webpBytes = webpBytes,
                ),
                triggerStartMs = triggerStartMs,
                canRetryVisionOnError = false,
            )
        }
    }

    private suspend fun streamAnswerFlow(
        flow: kotlinx.coroutines.flow.Flow<String>,
        triggerStartMs: Long,
        canRetryVisionOnError: Boolean,
    ) {
        try {
            flow.collect { token ->
                val elapsed = SystemClock.elapsedRealtime() - triggerStartMs
                QuickSolveStateHolder.appendToken(token, elapsed)
            }
            val totalElapsed = SystemClock.elapsedRealtime() - triggerStartMs
            QuickSolveStateHolder.completeSolve(totalElapsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            QuickSolveStateHolder.showError(
                message = e.message ?: "Streaming request failed.",
                canRetryWithVision = canRetryVisionOnError,
            )
        }
    }

    private fun saveLastCroppedBitmap(bitmap: Bitmap) {
        val safeCopy = if (!bitmap.isRecycled) bitmap.copy(Bitmap.Config.ARGB_8888, false) else null
        synchronized(lastBitmapLock) {
            val previous = lastCroppedBitmap
            lastCroppedBitmap = safeCopy
            if (previous != null && !previous.isRecycled) {
                previous.recycle()
            }
        }
    }

    private fun getLastCroppedBitmapCopy(): Bitmap? {
        synchronized(lastBitmapLock) {
            val existing = lastCroppedBitmap
            return if (existing != null && !existing.isRecycled) {
                existing.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                null
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("QuickSolve Answer", text))
    }

    private fun getScreenBounds(): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.maximumWindowMetrics.bounds
        } else {
            val metrics = resources.displayMetrics
            Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snapIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, OverlayCaptureService::class.java).setAction(ACTION_INSTANT_SNAP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val watchIntent = PendingIntent.getService(
            this,
            104,
            Intent(this, OverlayCaptureService::class.java).setAction(ACTION_START_WATCH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getService(
            this,
            103,
            Intent(this, OverlayCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_quicksolve)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.action_instant_snap), snapIntent)
            .addAction(0, getString(R.string.action_watch_region), watchIntent)
            .addAction(0, getString(R.string.action_stop_engine), stopIntent)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        watchJob?.cancel()
        watchJob = null
        activeSolveJob?.cancel()
        mainHandler.removeCallbacksAndMessages(null)

        removeWatchReticle()
        removeCropOverlay()

        pillView?.let { view ->
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: IllegalArgumentException) {
                // Already detached.
            }
        }
        pillView = null
        pillLifecycleOwner?.onDestroy()
        pillLifecycleOwner = null

        answerCardView?.let { view ->
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: IllegalArgumentException) {
                // Already detached.
            }
        }
        answerCardView = null
        answerCardLifecycleOwner?.onDestroy()
        answerCardLifecycleOwner = null

        screenCaptureManager?.release()
        screenCaptureManager = null

        synchronized(lastBitmapLock) {
            lastCroppedBitmap?.let { if (!it.isRecycled) it.recycle() }
            lastCroppedBitmap = null
        }

        ocrFastPath.close()
        serviceScope.cancel()

        QuickSolveStateHolder.setServiceRunning(running = false, projectionActive = false)
        QuickSolveTileService.requestRefresh(this)

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "quicksolve_overlay_engine"
        private const val NOTIFICATION_ID = 4201
        private const val WATCH_POLL_INTERVAL_MS = 300L
        private const val WATCH_SETTLE_DELAY_MS = 150L

        const val ACTION_START = "com.example.action.START_OVERLAY_ENGINE"
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY_ENGINE"
        const val ACTION_INSTANT_SNAP = "com.example.action.INSTANT_SNAP"
        const val ACTION_START_CROP = "com.example.action.START_CROP"
        const val ACTION_START_WATCH = "com.example.action.START_WATCH"
        const val ACTION_STOP_WATCH = "com.example.action.STOP_WATCH"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, OverlayCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
        }
    }
}
