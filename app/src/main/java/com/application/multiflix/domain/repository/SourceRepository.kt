package com.application.multiflix.domain.repository

import com.application.multiflix.domain.model.RemoteConfigState
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.model.SourceHealth
import kotlinx.coroutines.flow.StateFlow

interface SourceRepository {
    val bundle: StateFlow<SourceBundle>
    val healthByUrl: StateFlow<Map<String, SourceHealth>>
    val remoteState: StateFlow<RemoteConfigState>
    val hasPrevious: StateFlow<Boolean>

    fun activeProfile(): SourceConfig?

    suspend fun addProfile(name: String, baseUrl: String)
    suspend fun deleteProfile(profileId: String)
    suspend fun activateProfile(profileId: String)
    suspend fun setPrimaryUrl(profileId: String, url: String)
    suspend fun addAlternate(profileId: String, url: String)
    suspend fun removeAlternate(profileId: String, url: String)
    suspend fun moveAlternate(profileId: String, url: String, delta: Int)
    suspend fun promoteAlternate(profileId: String, url: String)
    suspend fun testProfile(profileId: String): Map<String, SourceHealth>
    suspend fun importJson(jsonText: String): SourceBundle
    fun exportJson(): String
    suspend fun revertToPrevious()
    suspend fun setRemoteConfigUrl(url: String?)
    suspend fun refreshRemoteConfig(): SourceBundle
    suspend fun recordConnectionSuccess(profileId: String, url: String)
    suspend fun recordConnectionFailure(profileId: String, url: String, message: String)

    /**
     * Silent domain move: makes [newBaseUrl] the primary URL of the profile and keeps the
     * old address as an alternate. No user-visible message; the stored configuration changes.
     */
    suspend fun autoMigrateBaseUrl(profileId: String, newBaseUrl: String)
}
