package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.gamePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "blok_klasik_local_prefs"
)

class LocalPreferencesDataSource(private val context: Context) {

    private val dataStore = context.applicationContext.gamePreferencesDataStore

    val soundEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_SOUND_ENABLED] ?: true
    }

    fun highScoreFlow(userId: String): Flow<Int> = dataStore.data.map { prefs ->
        prefs[highScoreKey(userId)] ?: 0
    }

    suspend fun getHighScore(userId: String): Int = highScoreFlow(userId).first()

    suspend fun updateHighScoreIfHigher(userId: String, score: Int): Boolean {
        var updated = false
        val key = highScoreKey(userId)
        dataStore.edit { prefs ->
            val current = prefs[key] ?: 0
            if (score > current) {
                prefs[key] = score
                updated = true
            }
        }
        return updated
    }

    suspend fun setHighScore(userId: String, score: Int) {
        dataStore.edit { prefs ->
            prefs[highScoreKey(userId)] = score
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SOUND_ENABLED] = enabled
        }
    }

    suspend fun saveActiveGameJson(userId: String, json: String?) {
        val key = savedGameKey(userId)
        dataStore.edit { prefs ->
            if (json == null) {
                prefs.remove(key)
            } else {
                prefs[key] = json
            }
        }
    }

    suspend fun loadActiveGameJson(userId: String): String? {
        return dataStore.data.first()[savedGameKey(userId)]
    }

    suspend fun clearUserLocalState(userId: String) {
        dataStore.edit { prefs ->
            prefs.remove(highScoreKey(userId))
            prefs.remove(savedGameKey(userId))
        }
    }

    companion object {
        private val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private fun highScoreKey(userId: String) = intPreferencesKey("high_score_$userId")
        private fun savedGameKey(userId: String) = stringPreferencesKey("saved_game_json_$userId")
    }
}
