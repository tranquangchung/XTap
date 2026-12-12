package com.xtap.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer

val Context.historyDataStore: DataStore<Preferences> by preferencesDataStore(name = "xtap_history")

@Serializable
data class HistoryEntry(
    val id: Long,
    val sourceText: String,
    val translatedText: String,
    val from: String,
    val to: String,
    val engine: String,
    val timestamp: Long
)

/** Recent translations, stored as a JSON list (max 100 entries). */
class HistoryRepository(private val dataStore: DataStore<Preferences>) {

    companion object {
        val HISTORY_JSON = stringPreferencesKey("history_json")
        const val MAX_ENTRIES = 100
    }

    private val json = Json { ignoreUnknownKeys = true }

    val entries: Flow<List<HistoryEntry>> = dataStore.data.map { p ->
        val raw = p[HISTORY_JSON] ?: return@map emptyList()
        runCatching { json.decodeFromString<List<HistoryEntry>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun add(entry: HistoryEntry) {
        dataStore.edit { p ->
            val list = decode(p[HISTORY_JSON]).toMutableList()
            list.add(0, entry)
            while (list.size > MAX_ENTRIES) list.removeAt(list.size - 1)
            p[HISTORY_JSON] = json.encodeToString(ListSerializer(HistoryEntry.serializer()), list)
        }
    }

    suspend fun remove(id: Long) {
        dataStore.edit { p ->
            val list = decode(p[HISTORY_JSON]).filterNot { it.id == id }
            p[HISTORY_JSON] = json.encodeToString(ListSerializer(HistoryEntry.serializer()), list)
        }
    }

    suspend fun clear() {
        dataStore.edit { it[HISTORY_JSON] = "[]" }
    }

    private fun decode(raw: String?): List<HistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<HistoryEntry>>(raw) }.getOrDefault(emptyList())
    }
}