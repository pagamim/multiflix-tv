package com.application.multiflix.ui.details

import com.application.multiflix.i18n.l
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.userMessage
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.Episode
import com.application.multiflix.domain.model.MediaDetails
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.domain.model.MediaType
import com.application.multiflix.domain.model.PlaybackAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailsUiState(
    val preview: MediaItem,
    val details: MediaDetails? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    val isSaved: Boolean = false,
    val selectedSeason: Int? = null,
    val focusedEpisode: Episode? = null,
    val message: String? = null
) {
    val item: MediaItem
        get() = details?.item?.let { full ->
            full.copy(
                rating = full.rating ?: preview.rating,
                backdropUrl = full.backdropUrl ?: preview.backdropUrl,
                posterUrl = full.posterUrl ?: preview.posterUrl,
                year = full.year ?: preview.year,
                synopsis = full.synopsis ?: preview.synopsis,
                genres = full.genres.ifEmpty { preview.genres }
            )
        } ?: preview

    val currentSeasonEpisodes: List<Episode>
        get() {
            val seasons = details?.seasons.orEmpty()
            return seasons.firstOrNull { it.number == selectedSeason }?.episodes
                ?: seasons.firstOrNull()?.episodes
                ?: emptyList()
        }
}

class DetailsViewModel(
    private val container: AppContainer,
    private val preview: MediaItem
) : ViewModel() {
    private val content = container.contentRepository
    private val library = container.libraryRepository
    private val playback = container.playbackResolver

    private val _state = MutableStateFlow(DetailsUiState(preview = preview))
    val uiState: StateFlow<DetailsUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            library.observeWatchlistIds()
                .map { preview.id in it }
                .distinctUntilChanged()
                .collect { saved -> _state.update { it.copy(isSaved = saved) } }
        }
        recordOpened(preview)
        load()
    }

    fun load() {
        loadJob?.cancel()
        _state.update { it.copy(isLoading = true, error = null) }
        loadJob = viewModelScope.launch {
            try {
                val details = content.getDetails(preview.id)
                val seasons = details.seasons
                val current = _state.value
                val selectedNumber = current.selectedSeason?.takeIf { n -> seasons.any { it.number == n } }
                    ?: seasons.firstOrNull()?.number
                val episodes = seasons.firstOrNull { it.number == selectedNumber }?.episodes.orEmpty()
                val episode = current.focusedEpisode?.takeIf { e -> episodes.any { it.id == e.id } }
                    ?: episodes.firstOrNull()
                val mergedItem = details.item.copy(
                    rating = details.item.rating ?: preview.rating,
                    backdropUrl = details.item.backdropUrl ?: preview.backdropUrl,
                    posterUrl = details.item.posterUrl ?: preview.posterUrl,
                    year = details.item.year ?: preview.year,
                    synopsis = details.item.synopsis ?: preview.synopsis,
                    genres = details.item.genres.ifEmpty { preview.genres }
                )
                _state.update {
                    it.copy(
                        details = details,
                        isLoading = false,
                        error = null,
                        selectedSeason = selectedNumber,
                        focusedEpisode = episode
                    )
                }
                recordOpened(mergedItem)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = e.userMessage()) }
            }
        }
    }

    fun retry() = load()

    fun onSeasonSelected(seasonNumber: Int) {
        val season = _state.value.details?.seasons?.firstOrNull { it.number == seasonNumber } ?: return
        _state.update { it.copy(selectedSeason = seasonNumber, focusedEpisode = season.episodes.firstOrNull()) }
    }

    fun onEpisodeFocused(episode: Episode) {
        if (_state.value.focusedEpisode?.id != episode.id) {
            _state.update { it.copy(focusedEpisode = episode) }
        }
    }

    fun mainPlayAction(): PlaybackAction? {
        val current = _state.value
        val item = current.item
        val episode = current.focusedEpisode
            ?: current.currentSeasonEpisodes.firstOrNull()
            ?: current.details?.seasons?.firstOrNull()?.episodes?.firstOrNull()
        if (item.type == MediaType.SERIES && episode != null) {
            return episodePlayAction(episode)
        }
        recordOpened(item)
        return playback.websiteAction(
            canonicalId = item.id,
            title = item.title,
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl,
            itemId = item.id,
            mediaType = item.type
        )
    }

    fun episodePlayAction(episode: Episode): PlaybackAction? {
        val item = _state.value.item
        _state.update { it.copy(focusedEpisode = episode) }
        recordOpened(item, episode.seasonNumber, episode.episodeNumber)
        return playback.websiteAction(
            canonicalId = episode.id,
            title = "${item.title} · T${episode.seasonNumber} E${episode.episodeNumber}",
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl ?: episode.thumbnailUrl,
            itemId = item.id,
            mediaType = MediaType.SERIES,
            seasonNumber = episode.seasonNumber,
            episodeNumber = episode.episodeNumber
        )
    }

    fun toggleWatchlist() {
        val item = _state.value.item
        viewModelScope.launch {
            try {
                val saved = library.toggleWatchlist(item)
                _state.update {
                    it.copy(message = if (saved) l("Adicionado à Minha Lista", "Added to My List") else l("Removido da Minha Lista", "Removed from My List"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = e.userMessage()) }
            }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun recordOpened(item: MediaItem, season: Int? = null, episode: Int? = null) {
        viewModelScope.launch {
            try {
                library.recordOpened(item, season, episode)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Recent history is best-effort and must never block details.
            }
        }
    }
}
