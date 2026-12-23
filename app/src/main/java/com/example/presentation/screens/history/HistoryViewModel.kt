package com.example.presentation.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.usecase.ClearHistoryUseCase
import com.example.domain.usecase.DeleteHistoryEntryUseCase
import com.example.domain.usecase.ObserveHistoryUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(
  observeHistoryUseCase: ObserveHistoryUseCase,
  private val deleteHistoryEntryUseCase: DeleteHistoryEntryUseCase,
  private val clearHistoryUseCase: ClearHistoryUseCase,
) : ViewModel() {

  private val searchQueryFlow = MutableStateFlow("")

  val uiState: StateFlow<HistoryUiState> =
    combine(observeHistoryUseCase(), searchQueryFlow) { items, query ->
        HistoryUiState(items = items, searchQuery = query)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState(),
      )

  fun onSearchQueryChanged(query: String) {
    searchQueryFlow.value = query
  }

  fun onDeleteEntry(id: Long) {
    viewModelScope.launch { deleteHistoryEntryUseCase(id) }
  }

  fun onClearAll() {
    viewModelScope.launch { clearHistoryUseCase() }
  }

  companion object {
    fun factory(
      observeHistoryUseCase: ObserveHistoryUseCase,
      deleteHistoryEntryUseCase: DeleteHistoryEntryUseCase,
      clearHistoryUseCase: ClearHistoryUseCase,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return HistoryViewModel(
            observeHistoryUseCase = observeHistoryUseCase,
            deleteHistoryEntryUseCase = deleteHistoryEntryUseCase,
            clearHistoryUseCase = clearHistoryUseCase,
          ) as T
        }
      }
  }
}
