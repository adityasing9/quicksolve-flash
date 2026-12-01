package com.example.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LatencyMetrics
import com.example.data.QuickSolveSettings
import com.example.data.SolvePipelineMode
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun QuickSolveDashboardScreen(
    uiState: QuickSolveUiState,
    onApiKeyChanged: (String) -> Unit,
    onSaveApiKey: () -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleOcrFastPath: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleEngine: () -> Unit,
    onQuickCenterSnap: () -> Unit,
    onOpenRegionCrop: () -> Unit,
    onToggleWatchRegion: () -> Unit,
) {
    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.15f, size.height * 0.06f),
                            radius = size.width * 0.75f,
                        ),
                        radius = size.width * 0.75f,
                        center = Offset(size.width * 0.15f, size.height * 0.06f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondaryGlow.copy(alpha = 0.07f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.92f, size.height * 0.25f),
                            radius = size.width * 0.55f,
                        ),
                        radius = size.width * 0.55f,
                        center = Offset(size.width * 0.92f, size.height * 0.25f),
                    )
                }
                .padding(innerPadding),
        ) {
            val isExpanded = maxWidth >= 720.dp
            val scrollState = rememberScrollState()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DashboardHeader(
                    isArmed = uiState.engineState.isServiceRunning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = if (isExpanded) 1040.dp else 600.dp),
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 1040.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            EngineControlCard(
                                uiState = uiState,
                                onToggleEngine = onToggleEngine,
                                onQuickCenterSnap = onQuickCenterSnap,
                                onOpenRegionCrop = onOpenRegionCrop,
                                onToggleWatchRegion = onToggleWatchRegion,
                            )
                            TelemetryCard(
                                metrics = uiState.engineState.lastMetrics,
                                lastAnswer = uiState.engineState.lastCompletedAnswer,
                            )
                            GestureGuideSection()
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            PermissionsChecklistCard(
                                canDrawOverlays = uiState.canDrawOverlays,
                                isProjectionActive = uiState.engineState.isProjectionActive,
                                hasNotificationPermission = uiState.hasNotificationPermission,
                                onRequestOverlayPermission = onRequestOverlayPermission,
                                onRequestNotificationPermission = onRequestNotificationPermission,
                            )
                            PipelineConfigCard(
                                uiState = uiState,
                                onApiKeyChanged = onApiKeyChanged,
                                onSaveApiKey = onSaveApiKey,
                                onSelectModel = onSelectModel,
                                onToggleOcrFastPath = onToggleOcrFastPath,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        EngineControlCard(
                            uiState = uiState,
                            onToggleEngine = onToggleEngine,
                            onQuickCenterSnap = onQuickCenterSnap,
                            onOpenRegionCrop = onOpenRegionCrop,
                            onToggleWatchRegion = onToggleWatchRegion,
                        )
                        TelemetryCard(
                            metrics = uiState.engineState.lastMetrics,
                            lastAnswer = uiState.engineState.lastCompletedAnswer,
                        )
                        PermissionsChecklistCard(
                            canDrawOverlays = uiState.canDrawOverlays,
                            isProjectionActive = uiState.engineState.isProjectionActive,
                            hasNotificationPermission = uiState.hasNotificationPermission,
                            onRequestOverlayPermission = onRequestOverlayPermission,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                        )
                        PipelineConfigCard(
                            uiState = uiState,
                            onApiKeyChanged = onApiKeyChanged,
                            onSaveApiKey = onSaveApiKey,
                            onSelectModel = onSelectModel,
                            onToggleOcrFastPath = onToggleOcrFastPath,
                        )
                        GestureGuideSection()
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    isArmed: Boolean,
    modifier: Modifier = Modifier,
) {
    val pulseTransition = rememberInfiniteTransition(label = "status_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "status_dot_alpha",
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_quicksolve_mark),
                contentDescription = stringResource(R.string.cd_app_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                    ),
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "SUB-600MS OVERLAY ENGINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        val badgeBg = if (isArmed) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
        val badgeFg = if (isArmed) {
            MaterialTheme.colorScheme.secondary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(badgeBg)
                .border(1.dp, badgeFg.copy(alpha = 0.45f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("engine_status_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(if (isArmed) pulseAlpha else 0.7f)
                    .clip(CircleShape)
                    .background(badgeFg),
            )
            Text(
                text = stringResource(if (isArmed) R.string.status_armed else R.string.status_standby),
                style = MaterialTheme.typography.labelSmall,
                color = badgeFg,
            )
        }
    }
}

@Composable
private fun EngineControlCard(
    uiState: QuickSolveUiState,
    onToggleEngine: () -> Unit,
    onQuickCenterSnap: () -> Unit,
    onOpenRegionCrop: () -> Unit,
    onToggleWatchRegion: () -> Unit,
) {
    val isRunning = uiState.engineState.isServiceRunning
    val isWatching = uiState.engineState.isWatching
    val borderColor = if (isRunning) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    }

    HudSectionCard(borderColor = borderColor) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.hero_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = onToggleEngine,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("toggle_engine_button"),
                shape = RoundedCornerShape(14.dp),
                colors = if (isRunning) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.error,
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                },
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (isRunning) R.string.btn_stop_engine else R.string.btn_start_engine,
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }

            AnimatedVisibility(visible = isRunning) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onQuickCenterSnap,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_center_snap_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_quick_center_snap),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenRegionCrop,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_region_crop_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.secondary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Crop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_open_region_crop),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onToggleWatchRegion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("toggle_watch_region_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isWatching) MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isWatching) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        ),
                    ) {
                        Icon(
                            imageVector = if (isWatching) Icons.Rounded.Stop else Icons.Rounded.RemoveRedEye,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isWatching) R.string.btn_stop_watch else R.string.btn_watch_region,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryCard(
    metrics: LatencyMetrics,
    lastAnswer: String,
) {
    HudSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionLabel(
                    icon = Icons.Rounded.Speed,
                    title = stringResource(R.string.section_telemetry),
                )
                StatusPill(
                    text = metrics.pipelineMode.badgeLabel,
                    containerColor = when (metrics.pipelineMode) {
                        SolvePipelineMode.OCR_TEXT -> MaterialTheme.colorScheme.secondaryContainer
                        SolvePipelineMode.VISION_WEBP -> MaterialTheme.colorScheme.primaryContainer
                        SolvePipelineMode.IDLE -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = when (metrics.pipelineMode) {
                        SolvePipelineMode.OCR_TEXT -> MaterialTheme.colorScheme.secondary
                        SolvePipelineMode.VISION_WEBP -> MaterialTheme.colorScheme.primary
                        SolvePipelineMode.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.metric_capture),
                    value = metrics.captureMs?.let { "${it}ms" } ?: "--",
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.metric_ttft),
                    value = metrics.ttftMs?.let { "${it}ms" } ?: "--",
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.metric_total),
                    value = metrics.totalMs?.let { "${it}ms" } ?: "--",
                    accentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }

            if (lastAnswer.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = lastAnswer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.empty_telemetry_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = accentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun PermissionsChecklistCard(
    canDrawOverlays: Boolean,
    isProjectionActive: Boolean,
    hasNotificationPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
) {
    HudSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(
                icon = Icons.Rounded.Layers,
                title = stringResource(R.string.section_permissions),
            )

            PermissionItemRow(
                icon = Icons.Rounded.Layers,
                title = stringResource(R.string.perm_overlay_title),
                description = stringResource(R.string.perm_overlay_desc),
                granted = canDrawOverlays,
                badgeText = stringResource(if (canDrawOverlays) R.string.badge_granted else R.string.badge_required),
                actionTestTag = "grant_overlay_permission_button",
                onGrantClick = if (canDrawOverlays) null else onRequestOverlayPermission,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            PermissionItemRow(
                icon = Icons.Rounded.ScreenshotMonitor,
                title = stringResource(R.string.perm_projection_title),
                description = stringResource(R.string.perm_projection_desc),
                granted = isProjectionActive,
                badgeText = stringResource(if (isProjectionActive) R.string.badge_active else R.string.badge_ready),
                actionTestTag = "projection_status_badge",
                onGrantClick = null,
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PermissionItemRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = stringResource(R.string.perm_notif_title),
                    description = stringResource(R.string.perm_notif_desc),
                    granted = hasNotificationPermission,
                    badgeText = stringResource(
                        if (hasNotificationPermission) R.string.badge_granted else R.string.badge_required,
                    ),
                    actionTestTag = "grant_notification_permission_button",
                    onGrantClick = if (hasNotificationPermission) null else onRequestNotificationPermission,
                )
            }
        }
    }
}

@Composable
private fun PermissionItemRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    badgeText: String,
    actionTestTag: String,
    onGrantClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (granted) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (onGrantClick != null) {
            OutlinedButton(
                onClick = onGrantClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(actionTestTag),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.tertiary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.btn_grant),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                )
            }
        } else {
            StatusPill(
                text = badgeText,
                containerColor = if (granted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (granted) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PipelineConfigCard(
    uiState: QuickSolveUiState,
    onApiKeyChanged: (String) -> Unit,
    onSaveApiKey: () -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleOcrFastPath: (Boolean) -> Unit,
) {
    var keyVisible by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val hasSavedKey = uiState.settings.apiKey.isNotBlank()

    HudSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionLabel(
                    icon = Icons.Rounded.Key,
                    title = stringResource(R.string.section_pipeline),
                )
                StatusPill(
                    text = stringResource(if (hasSavedKey) R.string.key_saved_badge else R.string.key_missing_badge),
                    containerColor = if (hasSavedKey) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    contentColor = if (hasSavedKey) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    },
                )
            }

            OutlinedTextField(
                value = uiState.apiKeyDraft,
                onValueChange = onApiKeyChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_api_key_input"),
                label = { Text(stringResource(R.string.label_api_key)) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.placeholder_api_key),
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                ),
                visualTransformation = if (keyVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        onSaveApiKey()
                    },
                ),
                trailingIcon = {
                    IconButton(
                        onClick = { keyVisible = !keyVisible },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_key_visibility),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (uiState.showSavedBanner) {
                        stringResource(R.string.toast_api_key_saved)
                    } else {
                        "Stored privately on-device via DataStore"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.showSavedBanner) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onSaveApiKey()
                    },
                    enabled = uiState.isApiKeyDirty || uiState.apiKeyDraft.isNotBlank(),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("save_api_key_button"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.btn_save_key),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val draftTrimmed = uiState.apiKeyDraft.trim()
                val isGroq = uiState.settings.isGroqKey || draftTrimmed.startsWith("gsk_", ignoreCase = true)
                val isOpenRouter = !isGroq && (uiState.settings.isOpenRouterKey || draftTrimmed.startsWith("sk-or-", ignoreCase = true))
                val modelOptions = when {
                    isGroq -> QuickSolveSettings.GROQ_MODELS
                    isOpenRouter -> QuickSolveSettings.OPENROUTER_FREE_MODELS
                    else -> QuickSolveSettings.GEMINI_MODELS
                }
                val providerLabel = when {
                    isGroq -> "GROQ LPU • 14.4K/DAY"
                    isOpenRouter -> "OPENROUTER FREE"
                    else -> "GOOGLE GEMINI"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.label_model_choice),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = providerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isGroq || isOpenRouter) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    modelOptions.forEach { modelId ->
                        val selected = uiState.settings.modelId == modelId
                        val chipLabel = when {
                            modelId == "llama-3.1-8b-instant" -> "llama-3.1-8b • 14.4K/d"
                            modelId == "llama-3.3-70b-versatile" -> "llama-3.3-70b • 1K/d"
                            modelId.contains("llama-4-scout") -> "llama-4-scout • vision"
                            modelId.endsWith(":free") -> modelId.substringAfter("/").removeSuffix(":free") + " • free"
                            modelId == "openrouter/free" -> "openrouter/free • auto"
                            modelId.contains("flash") -> "$modelId • 0-think"
                            else -> modelId
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectModel(modelId) },
                            label = {
                                Text(
                                    text = chipLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            modifier = Modifier.testTag("model_chip_$modelId"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline,
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.toggle_ocr_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.toggle_ocr_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = uiState.settings.textFirstFastPath,
                    onCheckedChange = onToggleOcrFastPath,
                    modifier = Modifier.testTag("ocr_fast_path_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )
            }
        }
    }
}

@Composable
private fun GestureGuideSection() {
    HudSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel(
                icon = Icons.Rounded.Bolt,
                title = stringResource(R.string.section_gestures),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GestureTile(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.gesture_tap_title),
                    subtitle = stringResource(R.string.gesture_tap_desc),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                GestureTile(
                    icon = Icons.Rounded.Crop,
                    title = stringResource(R.string.gesture_drag_title),
                    subtitle = stringResource(R.string.gesture_drag_desc),
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun GestureTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HudSectionCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
    ) {
        Box(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun SectionLabel(
    icon: ImageVector,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .border(0.75.dp, contentColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
        )
    }
}
