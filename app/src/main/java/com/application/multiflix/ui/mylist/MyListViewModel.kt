package com.application.multiflix.ui.mylist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.application.multiflix.core.userMessage
import com.application.multiflix.di.AppContainer
import com.application.multiflix.domain.model.MediaItem
import com.application.multiflix.i18n.l
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MyListViewModel(private val container: AppContainer) : ViewModel() {
    private val library = container.libraryRepository
    private val loaded = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val items: StateFlow<List<MediaItem>> = library.observeWatchlist()
        .onEach { loaded.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isLoading: StateFlow<Boolean> = loaded
        .map { !it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val messageState: StateFlow<String?> = message.asStateFlow()

    fun remove(item: MediaItem) {
        viewModelScope.launch {
            try {
                library.removeFromWatchlist(item.id)
                message.value = l("Removido da Minha Lista", "Removed from My List")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = e.userMessage()
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }
}
