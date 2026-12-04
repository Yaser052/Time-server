package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "stratum_pulse_prefs")

class PreferencesRepository(private val context: Context) {
    companion object {
        private val KEY_SERVER_LIST = stringPreferencesKey("server_list_input")
        private val KEY_WORKER_CREDENTIAL = stringPreferencesKey("worker_credential")
        const val DEFAULT_WORKER = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa.bitaxe_gamma"
    }

    val serverListFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_SERVER_LIST] ?: ""
    }

    val workerCredentialFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_WORKER_CREDENTIAL] ?: DEFAULT_WORKER
    }

    suspend fun saveServerList(serverList: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SERVER_LIST] = serverList
        }
    }

    suspend fun saveWorkerCredential(worker: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_WORKER_CREDENTIAL] = worker
        }
    }
}
