package com.qcamera.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "qcamera_settings")

class SettingsStore(private val context: Context) {
    private val keyTreeUri = stringPreferencesKey("save_tree_uri")
    private val keyCurrentGroup = stringPreferencesKey("current_group_id")

    val saveTreeUri: Flow<String?> = context.dataStore.data.map { it[keyTreeUri] }
    val currentGroupId: Flow<String?> = context.dataStore.data.map { it[keyCurrentGroup] }

    suspend fun setSaveTreeUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(keyTreeUri) else prefs[keyTreeUri] = uri
        }
    }

    suspend fun setCurrentGroupId(id: String) {
        context.dataStore.edit { it[keyCurrentGroup] = id }
    }
}
