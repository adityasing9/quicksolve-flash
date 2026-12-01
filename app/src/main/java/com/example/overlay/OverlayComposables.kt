package com.example.overlay

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LatencyMetrics
import com.example.data.OverlayAnswerState
import com.example.data.SolvePipelineMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.QuickSolveTheme
import kotlinx.coroutines.delay

/**
 * Compact, high-contrast floating edge pill rendered inside a WindowManager ComposeView.
 * Touch gestures (1-tap solve, drag-out crop, vertical reposition) are dispatched at native
 * frame rate by the WindowManager host touch listener.
 */
@Composable
fun FloatingEdgePill(
    isStreaming: Boolean,
    isWatching: Boolean,
    isDockedRight: Boolean,
    hasApiKey: Boolean,
) {
    QuickSolveTheme {
        val pulseTransition = rememberInfiniteTransition(label = "pill_pulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pill_pulse_alpha",
        )

        val pillShape = if (isDockedRight) {
            RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 8.dp, bottomEnd = 8.dp)
        } else {
            RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 24.dp, bottomEnd = 24.dp)
        }

        val borderColor = when {
            isStreaming -> MaterialTheme.colorScheme.primary
            isWatching -> MaterialTheme.colorScheme.secondary
            !hasApiKey -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        }

        val statusDotColor = when {
            isStreaming -> MaterialTheme.colorScheme.primary
            isWatching -> MaterialTheme.colorScheme.secondary
            !hasApiKey -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.secondary
        }

        Surface(
            modifier = Modifier
                .size(width = 48.dp, height = 64.dp)
                .testTag("floating_edge_pill"),
            shape = pillShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.5.dp, borderColor),
            shadowElevation = 10.dp,
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.95f),
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(if (isStreaming || isWatching) pulseAlpha else 1f)
                            .clip(CircleShape)
                            .background(statusDotColor),
                    )
                    Icon(
                        imageVector = if (isWatching) Icons.Rounded.RemoveRedEye else Icons.Rounded.Bolt,
                        contentDescription = stringResource(R.string.overlay_pill_cd),
                        tint = when {
                            !hasApiKey -> MaterialTheme.colorScheme.tertiary
                            isWatching -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/**
 * Compact, movable, always-on-top floating answer HUD displaying live streaming Gemini tokens,
 * latency telemetry, one-tap copy, Re-try with Vision, and tap-to-dismiss.
 */
@Composable
fun AnswerCardOverlay(
    state: OverlayAnswerState,
    isWatching: Boolean,
    onCopy: (String) -> Unit,
    onRetryWithVision: () -> Unit,
    onOpenCrop: () -> Unit,
    onStartWatch: () -> Unit,
    onStopWatch: () -> Unit,
    onDismiss: () -> Unit,
    onDragDelta: (dx: Float, dy: Float) -> Unit,
) {
    QuickSolveTheme {
        var copied by remember(state.answerText) { mutableStateOf(false) }

        LaunchedEffect(copied) {
            if (copied) {
                delay(1400)
                copied = false
            }
        }

        val cursorTransition = rememberInfiniteTransition(label = "stream_cursor")
        val cursorAlpha by cursorTransition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "cursor_alpha",
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("overlay_answer_card"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(
                width = 1.25.dp,
                color = if (state.errorMessage != null) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                },
            ),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Movable HUD Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.x, dragAmount.y)
                            }
                        }
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))

                    PipelineModeChip(
                        mode = state.metrics.pipelineMode,
                        isStreaming = state.isStreaming,
                        isWatching = isWatching,
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    LatencyInlineTicker(
                        metrics = state.metrics,
                        modifier = Modifier.weight(1f),
                    )

                    if (!isWatching) {
                        IconButton(
                            onClick = onStartWatch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("overlay_watch_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveRedEye,
                                contentDescription = stringResource(R.string.action_watch_region),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenCrop,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("overlay_crop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Crop,
                            contentDescription = stringResource(R.string.overlay_crop_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("overlay_dismiss_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.overlay_dismiss_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Answer Body (tap to dismiss once finished)
                val scrollState = rememberScrollState()
                LaunchedEffect(state.answerText.length) {
                    scrollState.animateScrollTo(scrollState.maxValue)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.isStreaming) { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .heightIn(min = 44.dp, max = 230.dp)
                        .verticalScroll(scrollState),
                ) {
                    when {
                        state.errorMessage != null -> {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        state.answerText.isBlank() && state.isStreaming -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .alpha(cursorAlpha),
                                )
                                Text(
                                    text = stringResource(R.string.overlay_thinking),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        else -> {
                            val displayText = if (state.isStreaming) {
                                "${state.answerText} ▍"
                            } else {
                                state.answerText
                            }
                            Text(
                                text = displayText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.5.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Action Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.answerText.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onCopy(state.answerText)
                                copied = true
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("overlay_copy_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            border = BorderStroke(
                                1.dp,
                                if (copied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (copied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(if (copied) R.string.overlay_copied else R.string.overlay_copy),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                            )
                        }
                    }

                    if (state.canRetryWithVision) {
                        OutlinedButton(
                            onClick = onRetryWithVision,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("overlay_retry_vision_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ImageSearch,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.overlay_retry_vision),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (isWatching) {
                        OutlinedButton(
                            onClick = onStopWatch,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("overlay_stop_watch_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.8f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.overlay_stop_watch),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineModeChip(
    mode: SolvePipelineMode,
    isStreaming: Boolean,
    isWatching: Boolean,
) {
    val bgColor = when {
        isWatching -> MaterialTheme.colorScheme.secondaryContainer
        mode == SolvePipelineMode.OCR_TEXT -> MaterialTheme.colorScheme.secondaryContainer
        mode == SolvePipelineMode.VISION_WEBP -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fgColor = when {
        isWatching -> MaterialTheme.colorScheme.secondary
        mode == SolvePipelineMode.OCR_TEXT -> MaterialTheme.colorScheme.secondary
        mode == SolvePipelineMode.VISION_WEBP -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = if (isWatching) {
        if (isStreaming) "LIVE ●" else stringResource(R.string.badge_watching)
    } else {
        if (isStreaming) "${mode.badgeLabel} ●" else mode.badgeLabel
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(0.75.dp, fgColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = fgColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun LatencyInlineTicker(
    metrics: LatencyMetrics,
    modifier: Modifier = Modifier,
) {
    val parts = buildList {
        metrics.captureMs?.let { add("CAP ${it}ms") }
        metrics.ttftMs?.let { add("TTFT ${it}ms") }
        metrics.totalMs?.let { add("TOT ${it}ms") }
    }
    val summary = if (parts.isEmpty()) "READY" else parts.joinToString(" · ")

    Text(
        text = summary,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
