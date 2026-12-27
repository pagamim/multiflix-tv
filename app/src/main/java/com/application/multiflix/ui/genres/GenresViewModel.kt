package com.application.multiflix.ui.genres

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.userMessage
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.Genre
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GenresUiState(
    val genres: List<Genre> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

class GenresViewModel(private val container: AppContainer) : ViewModel() {
    private val content = container.contentRepository
    private val _state = MutableStateFlow(GenresUiState())
    val uiState: StateFlow<GenresUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val genres = content.getGenres()
                _state.update { it.copy(genres = genres, isLoading = false, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = e.userMessage()) }
            }
        }
    }

    fun retry() = load()
}
