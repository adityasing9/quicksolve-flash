package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.OverlayCaptureService
import com.example.ui.QuickSolveDashboardScreen
import com.example.ui.QuickSolveViewModel
import com.example.ui.theme.QuickSolveTheme

class MainActivity : ComponentActivity() {

    private val viewModel: QuickSolveViewModel by viewModels()

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissions()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val startIntent = OverlayCaptureService.createStartIntent(
                context = this,
                resultCode = result.resultCode,
                data = data,
            )
            ContextCompat.startForegroundService(this, startIntent)
        } else {
            Toast.makeText(
                this,
                getString(R.string.toast_projection_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            QuickSolveTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                QuickSolveDashboardScreen(
                    uiState = uiState,
                    onApiKeyChanged = viewModel::onApiKeyDraftChanged,
                    onSaveApiKey = {
                        viewModel.saveApiKey()
                        Toast.makeText(
                            this,
                            getString(R.string.toast_api_key_saved),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onSelectModel = viewModel::selectModel,
                    onToggleOcrFastPath = viewModel::setTextFirstFastPath,
                    onRequestOverlayPermission = ::launchOverlayPermissionSettings,
                    onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                    onToggleEngine = { handleToggleEngine(uiState.engineState.isServiceRunning) },
                    onQuickCenterSnap = {
                        startService(
                            Intent(this, OverlayCaptureService::class.java)
                                .setAction(OverlayCaptureService.ACTION_INSTANT_SNAP),
                        )
                    },
                    onOpenRegionCrop = {
                        startService(
                            Intent(this, OverlayCaptureService::class.java)
                                .setAction(OverlayCaptureService.ACTION_START_CROP),
                        )
                    },
                    onToggleWatchRegion = {
                        val action = if (uiState.engineState.isWatching) {
                            OverlayCaptureService.ACTION_STOP_WATCH
                        } else {
                            OverlayCaptureService.ACTION_START_WATCH
                        }
                        startService(
                            Intent(this, OverlayCaptureService::class.java).setAction(action),
                        )
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun handleToggleEngine(isCurrentlyRunning: Boolean) {
        if (isCurrentlyRunning) {
            startService(
                Intent(this, OverlayCaptureService::class.java)
                    .setAction(OverlayCaptureService.ACTION_STOP),
            )
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                getString(R.string.toast_overlay_needed),
                Toast.LENGTH_SHORT,
            ).show()
            launchOverlayPermissionSettings()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !QuickSolveViewModel.checkNotificationPermission(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun launchOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        overlayPermissionLauncher.launch(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
