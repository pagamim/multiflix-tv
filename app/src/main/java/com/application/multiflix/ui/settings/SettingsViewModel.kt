package com.application.multiflix.ui.settings

import com.application.multiflix.i18n.l
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.auth.ApiResult
import com.application.multiflix.core.support.SupportKind
import com.application.multiflix.core.userMessage
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.DEFAULT_HOME_ROWS
import com.application.multiflix.domain.model.HomeRowConfig
import com.application.multiflix.domain.model.RemoteConfigState
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.model.SourceHealth
import com.application.multiflix.domain.model.defaultSourceBundle
import com.application.multiflix.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SettingsUiState(
    val bundle: SourceBundle = defaultSourceBundle(),
    val activeProfile: SourceConfig? = null,
    val health: Map<String, SourceHealth> = emptyMap(),
    val remote: RemoteConfigState = RemoteConfigState(),
    val hasPrevious: Boolean = false,
    val homeRows: List<HomeRowConfig> = DEFAULT_HOME_ROWS
)

data class SettingsActionState(
    val isTesting: Boolean = false,
    val message: String? = null,
    val exportedJson: String? = null,
    val exportedFilePath: String? = null
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val sources = container.sourceRepository
    private val prefs = container.preferences

    val uiState: StateFlow<SettingsUiState> = combine(
        sources.bundle,
        sources.healthByUrl,
        sources.remoteState,
        sources.hasPrevious,
        prefs.homeRows
    ) { bundle, health, remote, hasPrevious, homeRows ->
        SettingsUiState(
            bundle = bundle,
            activeProfile = bundle.sources.firstOrNull { it.id == bundle.activeSource },
            health = health,
            remote = remote,
            hasPrevious = hasPrevious,
            homeRows = homeRows
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    private val _actionState = MutableStateFlow(SettingsActionState())
    val actionState: StateFlow<SettingsActionState> = _actionState.asStateFlow()

    private fun setMessage(message: String?) {
        _actionState.update { it.copy(message = message) }
    }

    fun clearMessage() {
        _actionState.update { it.copy(message = null) }
    }

    fun setLanguage(language: AppLanguage) {
        // Drop any transient action message so it does not stay in the previous language.
        _actionState.update { it.copy(message = null) }
        viewModelScope.launch {
            try {
                prefs.saveAppLanguage(language)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setMessage(e.userMessage())
            }
        }
    }

    private fun runAction(successMessage: String? = null, block: suspend () -> String?) {
        viewModelScope.launch {
            try {
                val result = block() ?: successMessage
                if (result != null) setMessage(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setMessage(e.userMessage())
            }
        }
    }

    fun submitSupport(
        kind: SupportKind,
        message: String,
        contactEmail: String?,
        onResult: (success: Boolean, error: String?) -> Unit
    ) {
        viewModelScope.launch {
            val res = container.supportRepository.submit(kind, message, contactEmail)
            if (res is ApiResult.Ok) {
                setMessage(
                    if (kind == SupportKind.SUPPORT) {
                        l("Pedido de suporte enviado. Obrigado!", "Support request sent. Thank you!")
                    } else {
                        l("Feedback enviado. Obrigado!", "Feedback sent. Thank you!")
                    }
                )
                onResult(true, null)
            } else {
                val error = (res as? ApiResult.Err)?.message
                    ?: l("Não foi possível enviar. Tente novamente.", "Could not send. Please try again.")
                onResult(false, error)
            }
        }
    }

    private fun activeProfileId(): String? = sources.activeProfile()?.id

    fun testActiveSource() {
        val profile = sources.activeProfile()
        if (profile == null) {
            setMessage(l("Nenhum perfil ativo.", "No active profile."))
            return
        }
        viewModelScope.launch {
            _actionState.update { it.copy(isTesting = true, message = null) }
            try {
                val results = sources.testProfile(profile.id)
                val primaryOk = results[profile.baseUrl]?.ok == true
                _actionState.update {
                    it.copy(
                        isTesting = false,
                        message = if (primaryOk) l("Fonte principal disponível.", "Main source available.") else l("A fonte principal não respondeu. Veja o estado de cada URL.", "The main source did not respond. Check the status of each URL.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionState.update { it.copy(isTesting = false, message = e.userMessage()) }
            }
        }
    }

    fun addProfile(name: String, baseUrl: String) {
        runAction(l("Perfil adicionado. Use Trocar perfil para ativá-lo.", "Profile added. Use Switch profile to activate it.")) {
            sources.addProfile(name, baseUrl)
            null
        }
    }

    fun deleteProfile(profileId: String) {
        runAction(l("Perfil removido.", "Profile removed.")) {
            sources.deleteProfile(profileId)
            null
        }
    }

    fun activateProfile(profileId: String) {
        runAction(l("Perfil ativado.", "Profile activated.")) {
            sources.activateProfile(profileId)
            null
        }
    }

    fun setPrimaryUrl(url: String) {
        val id = activeProfileId() ?: return setMessage(l("Nenhum perfil ativo.", "No active profile."))
        runAction(l("URL principal atualizada.", "Main URL updated.")) {
            sources.setPrimaryUrl(id, url)
            null
        }
    }

    fun addAlternate(url: String) {
        val id = activeProfileId() ?: return setMessage(l("Nenhum perfil ativo.", "No active profile."))
        runAction(l("URL alternativa adicionada.", "Alternate URL added.")) {
            sources.addAlternate(id, url)
            null
        }
    }

    fun removeAlternate(url: String) {
        val id = activeProfileId() ?: return setMessage(l("Nenhum perfil ativo.", "No active profile."))
        runAction(l("URL alternativa removida.", "Alternate URL removed.")) {
            sources.removeAlternate(id, url)
            null
        }
    }

    fun moveAlternate(url: String, delta: Int) {
        val id = activeProfileId() ?: return setMessage(l("Nenhum perfil ativo.", "No active profile."))
        runAction {
            sources.moveAlternate(id, url, delta)
            null
        }
    }

    fun promoteAlternate(url: String) {
        val id = activeProfileId() ?: return setMessage(l("Nenhum perfil ativo.", "No active profile."))
        runAction(l("URL promovida a principal.", "URL promoted to main.")) {
            sources.promoteAlternate(id, url)
            null
        }
    }

    fun importJson(jsonText: String) {
        runAction {
            val bundle = sources.importJson(jsonText)
            val name = bundle.sources.firstOrNull { it.id == bundle.activeSource }?.name ?: bundle.activeSource
            l("Configuração importada. Fonte ativa: $name.", "Configuration imported. Active source: $name.")
        }
    }

    fun revertToPrevious() {
        runAction(l("Configuração anterior restaurada.", "Previous configuration restored.")) {
            sources.revertToPrevious()
            null
        }
    }

    fun setRemoteUrl(url: String) {
        runAction(if (url.isBlank()) l("Configuração remota removida.", "Remote configuration removed.") else l("URL da configuração remota salva.", "Remote configuration URL saved.")) {
            sources.setRemoteConfigUrl(url.ifBlank { null })
            null
        }
    }

    fun refreshRemote() {
        runAction {
            val bundle = sources.refreshRemoteConfig()
            val name = bundle.sources.firstOrNull { it.id == bundle.activeSource }?.name ?: bundle.activeSource
            l("Configuração remota aplicada. Fonte ativa: $name.", "Remote configuration applied. Active source: $name.")
        }
    }

    fun exportJson() {
        try {
            val json = sources.exportJson()
            _actionState.update { it.copy(exportedJson = json, exportedFilePath = null) }
        } catch (e: Exception) {
            setMessage(e.userMessage())
        }
    }

    fun clearExport() {
        _actionState.update { it.copy(exportedJson = null, exportedFilePath = null) }
    }

    fun saveExportToFile() {
        viewModelScope.launch {
            try {
                val json = sources.exportJson()
                val directory = container.exportDirectory
                    ?: throw IllegalStateException(l("Armazenamento externo indisponível.", "External storage unavailable."))
                val file = withContext(Dispatchers.IO) {
                    directory.mkdirs()
                    File(directory, "multiflix-tv-config.json").apply { writeText(json, Charsets.UTF_8) }
                }
                _actionState.update {
                    it.copy(
                        exportedJson = json,
                        exportedFilePath = file.absolutePath,
                        message = l("Arquivo salvo em ${file.absolutePath}", "File saved to ${file.absolutePath}")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actionState.update { it.copy(message = e.userMessage()) }
            }
        }
    }

    private fun mutateHomeRows(transform: (List<HomeRowConfig>) -> List<HomeRowConfig>) {
        viewModelScope.launch {
            try {
                prefs.saveHomeRows(transform(uiState.value.homeRows))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setMessage(e.userMessage())
            }
        }
    }

    fun toggleHomeRow(id: String) {
        mutateHomeRows { rows -> rows.map { if (it.id == id) it.copy(enabled = !it.enabled) else it } }
    }

    fun moveHomeRow(id: String, delta: Int) {
        mutateHomeRows { rows ->
            val index = rows.indexOfFirst { it.id == id }
            if (index < 0) return@mutateHomeRows rows
            val target = (index + delta).coerceIn(0, rows.lastIndex)
            if (target == index) return@mutateHomeRows rows
            rows.toMutableList().apply {
                val value = removeAt(index)
                add(target, value)
            }
        }
    }

    fun resetHomeRows() {
        viewModelScope.launch {
            try {
                prefs.saveHomeRows(DEFAULT_HOME_ROWS)
                setMessage(l("Linhas da tela inicial restauradas.", "Home screen rows restored."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setMessage(e.userMessage())
            }
        }
    }
}
