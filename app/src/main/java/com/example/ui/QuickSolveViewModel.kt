package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EngineRuntimeState
import com.example.data.QuickSolveSettings
import com.example.data.QuickSolveStateHolder
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuickSolveUiState(
    val settings: QuickSolveSettings = QuickSolveSettings(),
    val apiKeyDraft: String = "",
    val isApiKeyDirty: Boolean = false,
    val engineState: EngineRuntimeState = EngineRuntimeState(),
    val canDrawOverlays: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val showSavedBanner: Boolean = false,
)

class QuickSolveViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application.applicationContext)

    private val apiKeyDraftFlow = MutableStateFlow("")
    private val hasEditedDraftFlow = MutableStateFlow(false)
    private val canDrawOverlaysFlow = MutableStateFlow(checkOverlayPermission(application))
    private val hasNotifPermFlow = MutableStateFlow(checkNotificationPermission(application))
    private val showSavedBannerFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            val initial = settingsRepository.settingsFlow.first()
            if (!hasEditedDraftFlow.value) {
                apiKeyDraftFlow.value = initial.apiKey
            }
        }
    }

    val uiState: StateFlow<QuickSolveUiState> = combine(
        settingsRepository.settingsFlow,
        QuickSolveStateHolder.state,
        apiKeyDraftFlow,
        canDrawOverlaysFlow,
        combine(hasNotifPermFlow, showSavedBannerFlow) { notif, saved -> notif to saved },
    ) { settings, engine, draft, overlayGranted, (notifGranted, savedBanner) ->
        QuickSolveUiState(
            settings = settings,
            apiKeyDraft = draft,
            isApiKeyDirty = draft.trim() != settings.apiKey,
            engineState = engine,
            canDrawOverlays = overlayGranted,
            hasNotificationPermission = notifGranted,
            showSavedBanner = savedBanner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = QuickSolveUiState(
            canDrawOverlays = checkOverlayPermission(application),
            hasNotificationPermission = checkNotificationPermission(application),
        ),
    )

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        canDrawOverlaysFlow.value = checkOverlayPermission(ctx)
        hasNotifPermFlow.value = checkNotificationPermission(ctx)
    }

    fun onApiKeyDraftChanged(newValue: String) {
        hasEditedDraftFlow.value = true
        showSavedBannerFlow.value = false
        apiKeyDraftFlow.value = newValue
    }

    fun saveApiKey() {
        val trimmed = apiKeyDraftFlow.value.trim()
        viewModelScope.launch {
            settingsRepository.saveApiKey(trimmed)
            apiKeyDraftFlow.value = trimmed
            showSavedBannerFlow.value = true
        }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch {
            settingsRepository.saveModelId(modelId)
        }
    }

    fun setTextFirstFastPath(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setTextFirstFastPath(enabled)
        }
    }

    companion object {
        fun checkOverlayPermission(context: Context): Boolean = Settings.canDrawOverlays(context)

        fun checkNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }
    }
}
