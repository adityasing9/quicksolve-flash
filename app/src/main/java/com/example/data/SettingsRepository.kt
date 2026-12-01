package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.quickSolveDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "quicksolve_settings",
)

data class QuickSolveSettings(
    val apiKey: String = "",
    val modelId: String = DEFAULT_MODEL_ID,
    val textFirstFastPath: Boolean = true,
) {
    companion object {
        const val DEFAULT_MODEL_ID = "gemini-2.5-flash"
        val AVAILABLE_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.5-pro",
        )
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val API_KEY = stringPreferencesKey("gemini_api_key")
        val MODEL_ID = stringPreferencesKey("gemini_model_id")
        val TEXT_FIRST_FAST_PATH = booleanPreferencesKey("text_first_mlkit_fast_path")
    }

    val settingsFlow: Flow<QuickSolveSettings> = context.quickSolveDataStore.data.map { prefs ->
        QuickSolveSettings(
            apiKey = prefs[Keys.API_KEY] ?: "",
            modelId = prefs[Keys.MODEL_ID] ?: QuickSolveSettings.DEFAULT_MODEL_ID,
            textFirstFastPath = prefs[Keys.TEXT_FIRST_FAST_PATH] ?: true,
        )
    }

    suspend fun getCurrentSettings(): QuickSolveSettings = settingsFlow.first()

    suspend fun saveApiKey(apiKey: String) {
        context.quickSolveDataStore.edit { prefs ->
            prefs[Keys.API_KEY] = apiKey.trim()
        }
    }

    suspend fun saveModelId(modelId: String) {
        context.quickSolveDataStore.edit { prefs ->
            prefs[Keys.MODEL_ID] = modelId
        }
    }

    suspend fun setTextFirstFastPath(enabled: Boolean) {
        context.quickSolveDataStore.edit { prefs ->
            prefs[Keys.TEXT_FIRST_FAST_PATH] = enabled
        }
    }
}
