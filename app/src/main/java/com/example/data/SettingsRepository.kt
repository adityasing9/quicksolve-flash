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
    val isOpenRouterKey: Boolean
        get() = apiKey.trim().startsWith("sk-or-", ignoreCase = true)

    companion object {
        const val DEFAULT_MODEL_ID = "gemini-2.5-flash"
        const val DEFAULT_OPENROUTER_MODEL_ID = "openrouter/free"

        val GEMINI_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.5-pro",
        )

        val OPENROUTER_FREE_MODELS = listOf(
            "openrouter/free",
            "google/gemini-2.0-flash-exp:free",
            "qwen/qwen2.5-vl-72b-instruct:free",
            "meta-llama/llama-3.2-11b-vision-instruct:free",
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
        val trimmed = apiKey.trim()
        context.quickSolveDataStore.edit { prefs ->
            prefs[Keys.API_KEY] = trimmed
            val currentModel = prefs[Keys.MODEL_ID] ?: QuickSolveSettings.DEFAULT_MODEL_ID
            if (trimmed.startsWith("sk-or-", ignoreCase = true) && !currentModel.contains("/")) {
                prefs[Keys.MODEL_ID] = QuickSolveSettings.DEFAULT_OPENROUTER_MODEL_ID
            } else if (trimmed.startsWith("AIza", ignoreCase = true) && currentModel.contains("/")) {
                prefs[Keys.MODEL_ID] = QuickSolveSettings.DEFAULT_MODEL_ID
            }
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
