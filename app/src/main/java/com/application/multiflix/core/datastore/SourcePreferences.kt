package com.application.multiflix.core.datastore

import com.application.multiflix.domain.model.RemoteConfigState
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceHealth
import kotlinx.coroutines.flow.Flow

/**
 * Storage contract used by the source repository. DataStore backs it in the app;
 * unit tests provide a small in-memory implementation.
 */
interface SourcePreferences {
    val sourceBundle: Flow<SourceBundle>
    val previousBundle: Flow<SourceBundle?>
    val healthResults: Flow<Map<String, SourceHealth>>
    val remoteState: Flow<RemoteConfigState>

    suspend fun currentSourceBundleJson(): String?
    suspend fun previousSourceBundleJson(): String?
    suspend fun saveSourceBundleJson(json: String)
    suspend fun savePreviousBundleJson(json: String?)
    suspend fun saveHealthResults(results: Map<String, SourceHealth>)
    suspend fun saveRemoteUrl(url: String?)
    suspend fun saveRemoteFetchState(lastFetch: String?, lastError: String?)
}
