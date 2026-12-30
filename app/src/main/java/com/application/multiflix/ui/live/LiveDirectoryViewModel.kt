package com.application.multiflix.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.data.live.LiveDirectoryChannel
import com.application.multiflix.data.live.LiveDirectoryMatch
import com.application.multiflix.data.live.LiveDirectoryRepository
import com.application.multiflix.data.live.LiveSection
import com.application.multiflix.i18n.l
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LiveDirectoryUiState {
    data object Loading : LiveDirectoryUiState
    data class Error(val message: String) : LiveDirectoryUiState
    data class BrazilReady(
        val channels: List<LiveDirectoryChannel>,
        val stale: Boolean
    ) : LiveDirectoryUiState

    data class SportsReady(
        val matches: List<LiveDirectoryMatch>,
        val channels: List<LiveDirectoryChannel>,
        val stale: Boolean
    ) : LiveDirectoryUiState
}

class LiveDirectoryViewModel(
    private val repository: LiveDirectoryRepository,
    private val section: LiveSection
) : ViewModel() {
    private val _state = MutableStateFlow<LiveDirectoryUiState>(LiveDirectoryUiState.Loading)
    val state: StateFlow<LiveDirectoryUiState> = _state.asStateFlow()

    private var started = false

    fun load(force: Boolean = false) {
        if (!force && started && _state.value.isReady()) return
        started = true
        viewModelScope.launch {
            _state.value = LiveDirectoryUiState.Loading
            try {
                when (section) {
                    LiveSection.BRAZIL -> {
                        val result = repository.channels(force)
                        _state.value = LiveDirectoryUiState.BrazilReady(result.data, result.stale)
                    }
                    LiveSection.SPORTS -> {
                        val (matches, channels) = coroutineScope {
                            val matchesTask = async { repository.matches(force) }
                            val channelsTask = async { repository.channels(force) }
                            matchesTask.await() to channelsTask.await()
                        }
                        _state.value = LiveDirectoryUiState.SportsReady(
                            matches = matches.data,
                            channels = channels.data,
                            stale = matches.stale || channels.stale
                        )
                    }
                    else -> error("Unsupported live section: $section")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = LiveDirectoryUiState.Error(
                    e.message ?: l("Não foi possível carregar os dados.", "Could not load the data.")
                )
            }
        }
    }

    fun refresh() = load(force = true)

    private fun LiveDirectoryUiState.isReady(): Boolean =
        this is LiveDirectoryUiState.BrazilReady || this is LiveDirectoryUiState.SportsReady
}
