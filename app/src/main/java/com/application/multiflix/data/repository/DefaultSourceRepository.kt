package com.application.multiflix.data.repository

import com.application.multiflix.i18n.l
import com.application.multiflix.core.datastore.SourcePreferences
import com.application.multiflix.data.source.ConfigValidationException
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.data.source.RemoteConfigFetcher
import com.application.multiflix.data.source.SourceConfigValidator
import com.application.multiflix.data.source.SourceHealthChecker
import com.application.multiflix.domain.model.HealthStatus
import com.application.multiflix.domain.model.RemoteConfigState
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.model.SourceHealth
import com.application.multiflix.domain.model.defaultSourceBundle
import com.application.multiflix.domain.repository.SourceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.time.Instant

class DefaultSourceRepository(
    private val prefs: SourcePreferences,
    private val healthChecker: SourceHealthChecker,
    private val remoteConfigFetcher: RemoteConfigFetcher,
    scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis
) : SourceRepository {
    private val json = JsonCodec.json
    private val pretty = JsonCodec.pretty
    private val mutex = Mutex()

    init {
        // Existing installs may still store an old default domain. Move silently to the
        // current default address at startup, before the first content request.
        scope.launch {
            runCatching {
                val current = currentBundle()
                val active = current.sources.firstOrNull { it.id == current.activeSource } ?: return@runCatching
                if (active.baseUrl in SourceConfig.LEGACY_BASE_URLS && active.baseUrl != SourceConfig.DEFAULT_BASE_URL) {
                    autoMigrateBaseUrl(active.id, SourceConfig.DEFAULT_BASE_URL)
                }
            }
        }
    }

    override val bundle: StateFlow<SourceBundle> = prefs.sourceBundle
        .stateIn(scope, SharingStarted.Eagerly, defaultSourceBundle())

    override val healthByUrl: StateFlow<Map<String, SourceHealth>> = prefs.healthResults
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    override val remoteState: StateFlow<RemoteConfigState> = prefs.remoteState
        .stateIn(scope, SharingStarted.Eagerly, RemoteConfigState())

    override val hasPrevious: StateFlow<Boolean> = prefs.previousBundle
        .map { it != null }
        .stateIn(scope, SharingStarted.Eagerly, false)

    override fun activeProfile(): SourceConfig? {
        val current = bundle.value
        return current.sources.firstOrNull { it.id == current.activeSource && it.enabled }
    }

    private suspend fun currentBundle(): SourceBundle = prefs.sourceBundle.first()

    private suspend fun persistLocked(updated: SourceBundle, savePrevious: Boolean): SourceBundle {
        val errors = SourceConfigValidator.validate(updated)
        if (errors.isNotEmpty()) throw ConfigValidationException(errors)
        val normalized = SourceConfigValidator.normalize(updated)
        if (savePrevious) {
            val currentRaw = prefs.currentSourceBundleJson() ?: json.encodeToString(currentBundle())
            prefs.savePreviousBundleJson(currentRaw)
        }
        prefs.saveSourceBundleJson(json.encodeToString(normalized))
        return normalized
    }

    private suspend fun updateProfile(profileId: String, transform: (SourceConfig) -> SourceConfig) {
        mutex.withLock {
            val current = currentBundle()
            if (current.sources.none { it.id == profileId }) {
                throw ConfigValidationException(l("Perfil não encontrado.", "Profile not found."))
            }
            val updated = current.copy(sources = current.sources.map { if (it.id == profileId) transform(it) else it })
            persistLocked(updated, savePrevious = true)
        }
    }

    override suspend fun addProfile(name: String, baseUrl: String) {
        mutex.withLock {
            val current = currentBundle()
            if (current.sources.size >= SourceConfigValidator.MAX_SOURCES) {
                throw ConfigValidationException(l("Limite de ${SourceConfigValidator.MAX_SOURCES} perfis atingido.", "Limit of ${SourceConfigValidator.MAX_SOURCES} profiles reached."))
            }
            val normalizedUrl = SourceConfigValidator.normalizeBaseUrl(baseUrl)
            val displayName = name.trim().take(80).ifBlank { l("Fonte ${current.sources.size + 1}", "Source ${current.sources.size + 1}") }
            val slug = displayName.lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .ifBlank { "fonte" }
                .let { if (it.length < 2) "fonte-$it" else it }
                .take(26)
            var id = slug
            var suffix = 2
            while (current.sources.any { it.id == id }) {
                id = "${slug.take(26)}-$suffix"
                suffix += 1
            }
            val newSource = SourceConfig(
                id = id,
                name = displayName,
                baseUrl = normalizedUrl,
                priority = current.sources.size
            )
            val updated = current.copy(sources = current.sources + newSource)
            persistLocked(updated, savePrevious = true)
        }
    }

    override suspend fun deleteProfile(profileId: String) {
        mutex.withLock {
            val current = currentBundle()
            if (current.sources.size <= 1) {
                throw ConfigValidationException(l("Mantenha pelo menos um perfil.", "Keep at least one profile."))
            }
            if (current.sources.none { it.id == profileId }) return@withLock
            val remaining = current.sources.filterNot { it.id == profileId }
            val active = if (current.activeSource == profileId) remaining.first().id else current.activeSource
            persistLocked(current.copy(activeSource = active, sources = remaining), savePrevious = true)
        }
    }

    override suspend fun activateProfile(profileId: String) {
        mutex.withLock {
            val current = currentBundle()
            if (current.activeSource == profileId) return@withLock
            val target = current.sources.firstOrNull { it.id == profileId }
                ?: throw ConfigValidationException(l("Perfil não encontrado.", "Profile not found."))
            if (!target.enabled) throw ConfigValidationException(l("Ative o perfil antes de usá-lo.", "Enable the profile before using it."))
            persistLocked(current.copy(activeSource = profileId), savePrevious = true)
        }
    }

    override suspend fun setPrimaryUrl(profileId: String, url: String) {
        val normalized = SourceConfigValidator.normalizeBaseUrl(url)
        updateProfile(profileId) { profile ->
            if (profile.baseUrl == normalized) return@updateProfile profile
            val alternates = buildList {
                add(profile.baseUrl)
                addAll(profile.alternateBaseUrls.filterNot { it == normalized || it == profile.baseUrl })
            }.take(SourceConfigValidator.MAX_ALTERNATES)
            profile.copy(baseUrl = normalized, alternateBaseUrls = alternates)
        }
    }

    override suspend fun addAlternate(profileId: String, url: String) {
        val normalized = SourceConfigValidator.normalizeBaseUrl(url)
        updateProfile(profileId) { profile ->
            if (profile.baseUrl == normalized) throw ConfigValidationException(l("Essa já é a URL principal.", "This is already the main URL."))
            if (profile.alternateBaseUrls.contains(normalized)) throw ConfigValidationException(l("Essa URL alternativa já existe.", "This alternate URL already exists."))
            if (profile.alternateBaseUrls.size >= SourceConfigValidator.MAX_ALTERNATES) {
                throw ConfigValidationException(l("Limite de ${SourceConfigValidator.MAX_ALTERNATES} URLs alternativas atingido.", "Limit of ${SourceConfigValidator.MAX_ALTERNATES} alternate URLs reached."))
            }
            profile.copy(alternateBaseUrls = profile.alternateBaseUrls + normalized)
        }
    }

    override suspend fun removeAlternate(profileId: String, url: String) {
        updateProfile(profileId) { profile ->
            profile.copy(alternateBaseUrls = profile.alternateBaseUrls.filterNot { it == url })
        }
    }

    override suspend fun moveAlternate(profileId: String, url: String, delta: Int) {
        updateProfile(profileId) { profile ->
            val list = profile.alternateBaseUrls.toMutableList()
            val index = list.indexOf(url)
            if (index < 0) return@updateProfile profile
            val target = (index + delta).coerceIn(0, list.lastIndex)
            if (target == index) return@updateProfile profile
            val value = list.removeAt(index)
            list.add(target, value)
            profile.copy(alternateBaseUrls = list)
        }
    }

    override suspend fun promoteAlternate(profileId: String, url: String) {
        setPrimaryUrl(profileId, url)
    }

    override suspend fun testProfile(profileId: String): Map<String, SourceHealth> {
        val current = currentBundle()
        val profile = current.sources.firstOrNull { it.id == profileId }
            ?: throw ConfigValidationException(l("Perfil não encontrado.", "Profile not found."))
        val urls = listOf(profile.baseUrl) + profile.alternateBaseUrls
        val results = linkedMapOf<String, SourceHealth>()
        // Sequential checks keep the request rate conservative.
        for (url in urls) {
            val health = runCatching {
                healthChecker.check(
                    baseUrl = url,
                    timeoutSeconds = profile.requestTimeoutSeconds,
                    identityMarkers = profile.identityMarkers
                )
            }.getOrElse { error ->
                SourceHealth(
                    url = url,
                    ok = false,
                    status = HealthStatus.UNREACHABLE,
                    message = error.message ?: l("Falha na verificação.", "Check failed."),
                    checkedAt = clock()
                )
            }
            results[url] = health
        }
        val primary = results[profile.baseUrl]
        mutex.withLock {
            val existingHealth = prefs.healthResults.first()
            prefs.saveHealthResults(existingHealth + results)
            val latest = currentBundle()
            val updated = latest.copy(
                sources = latest.sources.map { source ->
                    if (source.id != profileId) source else source.copy(
                        lastSuccessfulCheck = if (primary?.ok == true) {
                            Instant.ofEpochMilli(clock()).toString()
                        } else source.lastSuccessfulCheck,
                        lastKnownStatus = if (primary?.ok == true) {
                            "OK"
                        } else {
                            "${primary?.status ?: HealthStatus.UNREACHABLE}: ${primary?.message ?: l("Sem resposta", "No response")}"
                        }
                    )
                }
            )
            persistLocked(updated, savePrevious = false)
        }
        return results
    }

    override suspend fun importJson(jsonText: String): SourceBundle {
        val imported = SourceConfigValidator.decodeAndValidateJson(jsonText)
        return mutex.withLock { persistLocked(imported, savePrevious = true) }
    }

    override fun exportJson(): String {
        val current = bundle.value.copy(updatedAt = Instant.ofEpochMilli(clock()).toString())
        return pretty.encodeToString(current)
    }

    override suspend fun revertToPrevious() {
        mutex.withLock {
            val previousRaw = prefs.previousSourceBundleJson()
                ?: throw ConfigValidationException(l("Não há configuração anterior para restaurar.", "There is no previous configuration to restore."))
            val previous = SourceConfigValidator.decodeAndValidateJson(previousRaw)
            val currentRaw = prefs.currentSourceBundleJson() ?: json.encodeToString(currentBundle())
            prefs.savePreviousBundleJson(currentRaw)
            prefs.saveSourceBundleJson(json.encodeToString(previous))
        }
    }

    override suspend fun setRemoteConfigUrl(url: String?) {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) {
            prefs.saveRemoteUrl(null)
            prefs.saveRemoteFetchState(lastFetch = null, lastError = null)
            return
        }
        val normalized = SourceConfigValidator.validateRemoteUrl(clean)
        prefs.saveRemoteUrl(normalized)
        prefs.saveRemoteFetchState(lastFetch = remoteState.value.lastFetch, lastError = null)
    }

    override suspend fun refreshRemoteConfig(): SourceBundle {
        val url = remoteState.value.url.ifBlank { prefs.remoteState.first().url }
        if (url.isBlank()) throw ConfigValidationException(l("Informe a URL da configuração remota.", "Enter the remote configuration URL."))
        val fetched = try {
            remoteConfigFetcher.fetch(url)
        } catch (e: Exception) {
            prefs.saveRemoteFetchState(lastFetch = remoteState.value.lastFetch, lastError = e.message ?: l("Falha ao buscar configuração remota.", "Failed to fetch remote configuration."))
            throw e
        }
        val imported = try {
            SourceConfigValidator.decodeAndValidateJson(fetched)
        } catch (e: ConfigValidationException) {
            prefs.saveRemoteFetchState(lastFetch = remoteState.value.lastFetch, lastError = e.message ?: l("Configuração remota inválida.", "Invalid remote configuration."))
            throw e
        }
        return mutex.withLock {
            val saved = persistLocked(imported, savePrevious = true)
            prefs.saveRemoteFetchState(lastFetch = Instant.ofEpochMilli(clock()).toString(), lastError = null)
            saved
        }
    }

    override suspend fun recordConnectionSuccess(profileId: String, url: String) {
        mutex.withLock {
            val current = currentBundle()
            val profile = current.sources.firstOrNull { it.id == profileId } ?: return@withLock
            if (profile.baseUrl != url) return@withLock
            val now = clock()
            val nowIso = Instant.ofEpochMilli(now).toString()
            val lastMs = profile.lastSuccessfulCheck?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            val stale = lastMs == null || now - lastMs > 300_000L
            if (profile.lastKnownStatus != "OK" || stale) {
                val updated = current.copy(
                    sources = current.sources.map {
                        if (it.id == profileId) it.copy(lastSuccessfulCheck = nowIso, lastKnownStatus = "OK") else it
                    }
                )
                prefs.saveSourceBundleJson(json.encodeToString(updated))
            }
            val existing = prefs.healthResults.first()
            val old = existing[url]
            if (old == null || !old.ok || now - old.checkedAt > 300_000L) {
                prefs.saveHealthResults(
                    existing + (url to SourceHealth(url, true, HealthStatus.AVAILABLE, l("Fonte disponível.", "Source available."), finalUrl = url, checkedAt = now))
                )
            }
        }
    }

    override suspend fun autoMigrateBaseUrl(profileId: String, newBaseUrl: String) {
        val normalized = try {
            SourceConfigValidator.normalizeBaseUrl(newBaseUrl)
        } catch (_: ConfigValidationException) {
            return
        }
        mutex.withLock {
            val current = currentBundle()
            val profile = current.sources.firstOrNull { it.id == profileId } ?: return@withLock
            if (profile.baseUrl == normalized) return@withLock
            val alternates = (listOf(profile.baseUrl) + profile.alternateBaseUrls)
                .filterNot { it == normalized }
                .distinct()
                .take(SourceConfigValidator.MAX_ALTERNATES)
            val updated = current.copy(
                sources = current.sources.map {
                    if (it.id == profileId) it.copy(
                        baseUrl = normalized,
                        alternateBaseUrls = alternates,
                        lastKnownStatus = "OK"
                    ) else it
                }
            )
            runCatching { persistLocked(updated, savePrevious = false) }
        }
    }

    override suspend fun recordConnectionFailure(profileId: String, url: String, message: String) {
        mutex.withLock {
            val current = currentBundle()
            val profile = current.sources.firstOrNull { it.id == profileId } ?: return@withLock
            if (profile.baseUrl != url) return@withLock
            val now = clock()
            val status = l("ERRO: ${message.take(160)}", "ERROR: ${message.take(160)}")
            val existing = prefs.healthResults.first()
            val old = existing[url]
            if (profile.lastKnownStatus == status && old != null && now - old.checkedAt < 60_000L) return@withLock
            val updated = current.copy(
                sources = current.sources.map {
                    if (it.id == profileId) it.copy(lastKnownStatus = status) else it
                }
            )
            prefs.saveSourceBundleJson(json.encodeToString(updated))
            prefs.saveHealthResults(
                existing + (url to SourceHealth(url, false, HealthStatus.UNREACHABLE, message.take(200), finalUrl = url, checkedAt = now))
            )
        }
    }

}
