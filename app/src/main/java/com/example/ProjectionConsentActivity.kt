package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.service.OverlayCaptureService

/**
 * Zero-UI translucent trampoline Activity launched by QuickSolveTileService to either
 * request one-time MediaProjection consent or trigger an instant capture right after the
 * Quick Settings shade collapses.
 */
class ProjectionConsentActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val serviceIntent = OverlayCaptureService.createStartIntent(
                context = this,
                resultCode = result.resultCode,
                data = data,
            )
            ContextCompat.startForegroundService(this, serviceIntent)
        } else {
            Toast.makeText(this, getString(R.string.toast_projection_denied), Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        when (intent?.getStringExtra(EXTRA_MODE)) {
            MODE_INSTANT_SNAP -> {
                // Allow notification shade collapse animation to clear before grabbing screen frame.
                handler.postDelayed(
                    {
                        startService(
                            Intent(this, OverlayCaptureService::class.java)
                                .setAction(OverlayCaptureService.ACTION_INSTANT_SNAP),
                        )
                        finish()
                    },
                    SHADE_COLLAPSE_DELAY_MS,
                )
            }

            else -> {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projectionLauncher.launch(manager.createScreenCaptureIntent())
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_MODE = "extra_mode"
        private const val MODE_REQUEST_PROJECTION = "mode_request_projection"
        private const val MODE_INSTANT_SNAP = "mode_instant_snap"
        private const val SHADE_COLLAPSE_DELAY_MS = 260L

        fun createConsentIntent(context: Context): Intent {
            return Intent(context, ProjectionConsentActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
                putExtra(EXTRA_MODE, MODE_REQUEST_PROJECTION)
            }
        }

        fun createInstantSnapIntent(context: Context): Intent {
            return Intent(context, ProjectionConsentActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
                putExtra(EXTRA_MODE, MODE_INSTANT_SNAP)
            }
        }
    }
}
