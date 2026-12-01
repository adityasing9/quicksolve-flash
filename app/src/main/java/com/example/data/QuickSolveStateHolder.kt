package com.example.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SolvePipelineMode(val badgeLabel: String) {
    IDLE("STANDBY"),
    OCR_TEXT("ML KIT TEXT"),
    VISION_WEBP("VISION WEBP"),
}

data class LatencyMetrics(
    val captureMs: Long? = null,
    val ocrMs: Long? = null,
    val ttftMs: Long? = null,
    val totalMs: Long? = null,
    val pipelineMode: SolvePipelineMode = SolvePipelineMode.IDLE,
    val payloadBytes: Int? = null,
)

data class OverlayAnswerState(
    val visible: Boolean = false,
    val isStreaming: Boolean = false,
    val answerText: String = "",
    val errorMessage: String? = null,
    val metrics: LatencyMetrics = LatencyMetrics(),
    val canRetryWithVision: Boolean = false,
)

data class EngineRuntimeState(
    val isServiceRunning: Boolean = false,
    val isProjectionActive: Boolean = false,
    val isCropModeActive: Boolean = false,
    val isWatching: Boolean = false,
    val answerState: OverlayAnswerState = OverlayAnswerState(),
    val lastCompletedAnswer: String = "",
    val lastMetrics: LatencyMetrics = LatencyMetrics(),
)

/**
 * Process-wide reactive bridge between OverlayCaptureService, QuickSolveTileService, and MainActivity.
 */
object QuickSolveStateHolder {

    private val _state = MutableStateFlow(EngineRuntimeState())
    val state: StateFlow<EngineRuntimeState> = _state.asStateFlow()

    fun setServiceRunning(running: Boolean, projectionActive: Boolean = running) {
        _state.update { current ->
            current.copy(
                isServiceRunning = running,
                isProjectionActive = projectionActive,
                isCropModeActive = if (!running) false else current.isCropModeActive,
                isWatching = if (!running) false else current.isWatching,
                answerState = if (!running) OverlayAnswerState() else current.answerState,
            )
        }
    }

    fun setCropModeActive(active: Boolean) {
        _state.update { it.copy(isCropModeActive = active) }
    }

    fun setWatching(watching: Boolean) {
        _state.update { it.copy(isWatching = watching) }
    }

    fun startNewSolve(captureMs: Long, pipelineMode: SolvePipelineMode, ocrMs: Long? = null, payloadBytes: Int? = null) {
        val initialMetrics = LatencyMetrics(
            captureMs = captureMs,
            ocrMs = ocrMs,
            ttftMs = null,
            totalMs = null,
            pipelineMode = pipelineMode,
            payloadBytes = payloadBytes,
        )
        _state.update { current ->
            current.copy(
                answerState = OverlayAnswerState(
                    visible = true,
                    isStreaming = true,
                    answerText = "",
                    errorMessage = null,
                    metrics = initialMetrics,
                    canRetryWithVision = pipelineMode == SolvePipelineMode.OCR_TEXT,
                ),
                lastMetrics = initialMetrics,
            )
        }
    }

    fun appendToken(token: String, elapsedSinceTriggerMs: Long) {
        _state.update { current ->
            val currentAnswer = current.answerState
            val updatedMetrics = currentAnswer.metrics.copy(
                ttftMs = currentAnswer.metrics.ttftMs ?: elapsedSinceTriggerMs,
                totalMs = elapsedSinceTriggerMs,
            )
            val newText = currentAnswer.answerText + token
            current.copy(
                answerState = currentAnswer.copy(
                    visible = true,
                    isStreaming = true,
                    answerText = newText,
                    metrics = updatedMetrics,
                ),
                lastMetrics = updatedMetrics,
            )
        }
    }

    fun completeSolve(totalMs: Long) {
        _state.update { current ->
            val currentAnswer = current.answerState
            val finalMetrics = currentAnswer.metrics.copy(
                ttftMs = currentAnswer.metrics.ttftMs ?: totalMs,
                totalMs = totalMs,
            )
            current.copy(
                answerState = currentAnswer.copy(
                    isStreaming = false,
                    metrics = finalMetrics,
                ),
                lastCompletedAnswer = currentAnswer.answerText,
                lastMetrics = finalMetrics,
            )
        }
    }

    fun showError(message: String, canRetryWithVision: Boolean = false) {
        _state.update { current ->
            current.copy(
                answerState = current.answerState.copy(
                    visible = true,
                    isStreaming = false,
                    errorMessage = message,
                    canRetryWithVision = canRetryWithVision,
                ),
            )
        }
    }

    fun dismissAnswerCard() {
        _state.update { current ->
            current.copy(
                answerState = current.answerState.copy(
                    visible = false,
                    isStreaming = false,
                ),
            )
        }
    }
}
