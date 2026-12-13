package com.gmi.grokbot.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "flexibot_prefs")

class LocalStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private val settingsKey = stringPreferencesKey("app_settings_json")
    private val conversationsKey = stringPreferencesKey("conversations_json")

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[settingsKey]
        if (raw.isNullOrBlank()) AppSettings()
        else runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    val conversationsFlow: Flow<List<Conversation>> = context.dataStore.data.map { prefs ->
        val raw = prefs[conversationsKey]
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<Conversation>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[settingsKey] = json.encodeToString(settings)
        }
    }

    suspend fun saveConversations(conversations: List<Conversation>) {
        context.dataStore.edit { prefs ->
            prefs[conversationsKey] = json.encodeToString(conversations.take(50))
        }
    }
}
