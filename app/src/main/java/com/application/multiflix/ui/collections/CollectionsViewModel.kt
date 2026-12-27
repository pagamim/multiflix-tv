package com.application.multiflix.ui.collections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.userMessage
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.Collection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectionsUiState(
    val collections: List<Collection> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

class CollectionsViewModel(private val container: AppContainer) : ViewModel() {
    private val content = container.contentRepository
    private val _state = MutableStateFlow(CollectionsUiState())
    val uiState: StateFlow<CollectionsUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val collections = content.getCollections()
                _state.update { it.copy(collections = collections, isLoading = false, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = e.userMessage()) }
            }
        }
    }

    fun retry() = load()
}
