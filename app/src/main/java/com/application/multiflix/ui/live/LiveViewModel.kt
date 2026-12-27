package com.application.multiflix.ui.live

import com.application.multiflix.i18n.l
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.data.live.EpgProgramme
import com.application.multiflix.data.live.LiveChannel
import com.application.multiflix.data.live.LiveRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LiveUiState {
    data object Loading : LiveUiState
    data class Error(val message: String) : LiveUiState
    data class Ready(
        val channels: List<LiveChannel>,
        val epg: Map<String, List<EpgProgramme>>,
        val epgLoading: Boolean
    ) : LiveUiState
}

class LiveViewModel(private val repository: LiveRepository) : ViewModel() {
    private val _state = MutableStateFlow<LiveUiState>(LiveUiState.Loading)
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    private var started = false

    fun load(force: Boolean = false) {
        if (!force && started && _state.value is LiveUiState.Ready) return
        started = true
        viewModelScope.launch {
            _state.value = LiveUiState.Loading
            try {
                val channels = repository.channels(force)
                _state.value = LiveUiState.Ready(channels, emptyMap(), epgLoading = true)
                val epg = try {
                    repository.epg(channels, force)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emptyMap()
                }
                _state.value = LiveUiState.Ready(channels, epg, epgLoading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = LiveUiState.Error(
                    l("Não foi possível carregar a lista de canais: ${e.message ?: "erro de rede"}", "Could not load the channel list: ${e.message ?: "network error"}")
                )
            }
        }
    }

    fun refresh() = load(force = true)
}
