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
        val stale: Boolean,
        val refreshing: Boolean = false
    ) : LiveDirectoryUiState
}

class LiveDirectoryViewModel(
    private val repository: LiveDirectoryRepository,
    private val section: LiveSection
) : ViewModel() {
    private val _state = MutableStateFlow<LiveDirectoryUiState>(LiveDirectoryUiState.Loading)
    val state: StateFlow<LiveDirectoryUiState> = _state.asStateFlow()

    private var started = false
    private var requestId = 0

    fun load(
        force: Boolean = false,
        rankSports: Boolean = true,
        skipIfReady: Boolean = true
    ) {
        if (skipIfReady && !force && started && _state.value.isReady()) return
        started = true
        val request = ++requestId
        viewModelScope.launch {
            // Keep the previous list on screen while a refresh is running; only show the
            // full-screen loader on the first load or after an error.
            val previous = _state.value
            when {
                previous is LiveDirectoryUiState.SportsReady -> {
                    if (rankSports && !previous.refreshing) {
                        _state.value = previous.copy(refreshing = true)
                    }
                }
                !previous.isReady() -> _state.value = LiveDirectoryUiState.Loading
            }
            try {
                when (section) {
                    LiveSection.BRAZIL -> {
                        val result = repository.channels(force)
                        if (request == requestId) {
                            _state.value = LiveDirectoryUiState.BrazilReady(result.data, result.stale)
                        }
                    }
                    LiveSection.SPORTS -> {
                        val (matches, channels) = coroutineScope {
                            val matchesTask = async { repository.matches(force) }
                            val channelsTask = async { repository.channels(force) }
                            matchesTask.await() to channelsTask.await()
                        }
                        if (request != requestId) return@launch
                        val stale = matches.stale || channels.stale
                        // Show the fresh list right away; probing and ordering run next.
                        _state.value = LiveDirectoryUiState.SportsReady(
                            matches = matches.data,
                            channels = channels.data,
                            stale = stale,
                            refreshing = rankSports
                        )
                        if (rankSports) {
                            val (rankedMatches, rankedChannels) = try {
                                repository.optimizeSportsDirectory(matches.data, channels.data)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                matches.data to channels.data
                            }
                            if (request == requestId) {
                                _state.value = LiveDirectoryUiState.SportsReady(
                                    matches = rankedMatches,
                                    channels = rankedChannels,
                                    stale = stale,
                                    refreshing = false
                                )
                            }
                        }
                    }
                    else -> error("Unsupported live section: $section")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val current = _state.value
                if (request == requestId) {
                    if (!current.isReady()) {
                        _state.value = LiveDirectoryUiState.Error(
                            e.message ?: l("Não foi possível carregar os dados.", "Could not load the data.")
                        )
                    } else if (current is LiveDirectoryUiState.SportsReady && current.refreshing) {
                        // Keep the existing ranked list if a quiet refresh fails.
                        _state.value = current.copy(refreshing = false)
                    }
                }
            }
        }
    }

    fun refresh() = load(force = true, rankSports = true)

    /** Quiet periodic refresh while Desporto is open: uses the repository TTL cache and re-ranks links. */
    fun refreshQuietly() {
        if (section != LiveSection.SPORTS) return
        load(force = false, rankSports = true, skipIfReady = false)
    }

    private fun LiveDirectoryUiState.isReady(): Boolean =
        this is LiveDirectoryUiState.BrazilReady || this is LiveDirectoryUiState.SportsReady
}
