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

    val isGroqKey: Boolean
        get() = apiKey.trim().startsWith("gsk_", ignoreCase = true)

    companion object {
        const val DEFAULT_MODEL_ID = "gemini-2.5-flash"
        const val DEFAULT_OPENROUTER_MODEL_ID = "openrouter/free"
        const val DEFAULT_GROQ_MODEL_ID = "llama-3.1-8b-instant"
        const val GROQ_VISION_MODEL_ID = "meta-llama/llama-4-scout-17b-16e-instruct"

        val GEMINI_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.5-pro",
        )

        val GROQ_MODELS = listOf(
            "llama-3.1-8b-instant",
            "llama-3.3-70b-versatile",
            "meta-llama/llama-4-scout-17b-16e-instruct",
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
            when {
                trimmed.startsWith("gsk_", ignoreCase = true) &&
                    currentModel !in QuickSolveSettings.GROQ_MODELS -> {
                    prefs[Keys.MODEL_ID] = QuickSolveSettings.DEFAULT_GROQ_MODEL_ID
                }
                trimmed.startsWith("sk-or-", ignoreCase = true) &&
                    currentModel !in QuickSolveSettings.OPENROUTER_FREE_MODELS -> {
                    prefs[Keys.MODEL_ID] = QuickSolveSettings.DEFAULT_OPENROUTER_MODEL_ID
                }
                trimmed.startsWith("AIza", ignoreCase = true) &&
                    currentModel !in QuickSolveSettings.GEMINI_MODELS -> {
                    prefs[Keys.MODEL_ID] = QuickSolveSettings.DEFAULT_MODEL_ID
                }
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
