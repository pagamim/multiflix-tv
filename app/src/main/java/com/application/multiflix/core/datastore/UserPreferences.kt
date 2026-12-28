package com.application.multiflix.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.i18n.AppLanguage
import com.application.multiflix.domain.model.DEFAULT_HOME_ROWS
import com.application.multiflix.domain.model.HomeRowConfig
import com.application.multiflix.domain.model.RemoteConfigState
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceHealth
import com.application.multiflix.domain.model.defaultSourceBundle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

private val Context.multiflixDataStore by preferencesDataStore(name = "multiflix_prefs")

class UserPreferences(private val context: Context) : SourcePreferences {
    private val dataStore = context.multiflixDataStore

    private object Keys {
        val SOURCE_BUNDLE = stringPreferencesKey("source_bundle_json")
        val PREVIOUS_SOURCE_BUNDLE = stringPreferencesKey("previous_source_bundle_json")
        val HEALTH_RESULTS = stringPreferencesKey("health_results_json")
        val REMOTE_URL = stringPreferencesKey("remote_config_url")
        val REMOTE_LAST_FETCH = stringPreferencesKey("remote_last_fetch")
        val REMOTE_LAST_ERROR = stringPreferencesKey("remote_last_error")
        val HOME_ROWS = stringPreferencesKey("home_rows_json")
        val SEARCH_HISTORY = stringPreferencesKey("search_history_json")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
        val LOGIN_TRIAL_POPUP_SHOWN = stringSetPreferencesKey("login_trial_popup_shown_emails")
    }

    /** Emails that already saw the one-time free-trial popup after signing in on this device. */
    suspend fun hasShownLoginTrialPopup(email: String): Boolean {
        val key = email.trim().lowercase()
        return dataStore.data.first()[Keys.LOGIN_TRIAL_POPUP_SHOWN]?.contains(key) == true
    }

    suspend fun markLoginTrialPopupShown(email: String) {
        val key = email.trim().lowercase()
        dataStore.edit { prefs ->
            val current = prefs[Keys.LOGIN_TRIAL_POPUP_SHOWN] ?: emptySet()
            prefs[Keys.LOGIN_TRIAL_POPUP_SHOWN] = current + key
        }
    }

    /** Version code the user last ran; used to show the release notes once after an update. */
    suspend fun lastSeenVersionCode(): Int = dataStore.data.first()[Keys.LAST_SEEN_VERSION_CODE] ?: 0

    suspend fun saveLastSeenVersionCode(code: Int) {
        dataStore.edit { it[Keys.LAST_SEEN_VERSION_CODE] = code }
    }

    /** Selected app language (default: Portuguese). */
    val appLanguage: Flow<AppLanguage> = dataStore.data
        .map { prefs -> AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE]) }
        .distinctUntilChanged()

    override val sourceBundle: Flow<SourceBundle> = dataStore.data
        .map { prefs ->
            prefs[Keys.SOURCE_BUNDLE]?.let { raw ->
                runCatching { JsonCodec.json.decodeFromString<SourceBundle>(raw) }.getOrNull()
            } ?: defaultSourceBundle()
        }
        .distinctUntilChanged()

    override val previousBundle: Flow<SourceBundle?> = dataStore.data
        .map { prefs ->
            prefs[Keys.PREVIOUS_SOURCE_BUNDLE]?.let { raw ->
                runCatching { JsonCodec.json.decodeFromString<SourceBundle>(raw) }.getOrNull()
            }
        }
        .distinctUntilChanged()

    override val healthResults: Flow<Map<String, SourceHealth>> = dataStore.data
        .map { prefs ->
            prefs[Keys.HEALTH_RESULTS]?.let { raw ->
                runCatching { JsonCodec.json.decodeFromString<Map<String, SourceHealth>>(raw) }.getOrNull()
            } ?: emptyMap()
        }
        .distinctUntilChanged()

    override val remoteState: Flow<RemoteConfigState> = combine(
        dataStore.data.map { it[Keys.REMOTE_URL].orEmpty() },
        dataStore.data.map { it[Keys.REMOTE_LAST_FETCH] },
        dataStore.data.map { it[Keys.REMOTE_LAST_ERROR] }
    ) { url, lastFetch, lastError ->
        RemoteConfigState(url = url, lastFetch = lastFetch, lastError = lastError)
    }.distinctUntilChanged()

    val homeRows: Flow<List<HomeRowConfig>> = dataStore.data
        .map { prefs ->
            prefs[Keys.HOME_ROWS]?.let { raw ->
                runCatching { JsonCodec.json.decodeFromString<List<HomeRowConfig>>(raw) }.getOrNull()
            } ?: DEFAULT_HOME_ROWS
        }
        .distinctUntilChanged()

    val searchHistory: Flow<List<String>> = dataStore.data
        .map { prefs ->
            prefs[Keys.SEARCH_HISTORY]?.let { raw ->
                runCatching { JsonCodec.json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: emptyList()
        }
        .distinctUntilChanged()

    override suspend fun currentSourceBundleJson(): String? = dataStore.data.first()[Keys.SOURCE_BUNDLE]

    override suspend fun previousSourceBundleJson(): String? = dataStore.data.first()[Keys.PREVIOUS_SOURCE_BUNDLE]

    override suspend fun saveSourceBundleJson(json: String) {
        dataStore.edit { it[Keys.SOURCE_BUNDLE] = json }
    }

    override suspend fun savePreviousBundleJson(json: String?) {
        dataStore.edit { prefs ->
            if (json == null) prefs.remove(Keys.PREVIOUS_SOURCE_BUNDLE) else prefs[Keys.PREVIOUS_SOURCE_BUNDLE] = json
        }
    }

    override suspend fun saveHealthResults(results: Map<String, SourceHealth>) {
        dataStore.edit { it[Keys.HEALTH_RESULTS] = JsonCodec.json.encodeToString(results) }
    }

    override suspend fun saveRemoteUrl(url: String?) {
        dataStore.edit { prefs ->
            if (url.isNullOrBlank()) prefs.remove(Keys.REMOTE_URL) else prefs[Keys.REMOTE_URL] = url
        }
    }

    override suspend fun saveRemoteFetchState(lastFetch: String?, lastError: String?) {
        dataStore.edit { prefs ->
            if (lastFetch == null) prefs.remove(Keys.REMOTE_LAST_FETCH) else prefs[Keys.REMOTE_LAST_FETCH] = lastFetch
            if (lastError == null) prefs.remove(Keys.REMOTE_LAST_ERROR) else prefs[Keys.REMOTE_LAST_ERROR] = lastError
        }
    }

    suspend fun saveHomeRows(rows: List<HomeRowConfig>) {
        dataStore.edit { it[Keys.HOME_ROWS] = JsonCodec.json.encodeToString(rows) }
    }

    suspend fun addSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.SEARCH_HISTORY]?.let { raw ->
                runCatching { JsonCodec.json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(12)
            prefs[Keys.SEARCH_HISTORY] = JsonCodec.json.encodeToString(updated)
        }
    }

    suspend fun clearSearchHistory() {
        dataStore.edit { it.remove(Keys.SEARCH_HISTORY) }
    }

    suspend fun saveAppLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
    }
}
