package com.example.presentation.screens.history

import com.example.domain.model.SpeechHistoryItem

data class HistoryUiState(
  val items: List<SpeechHistoryItem> = emptyList(),
  val searchQuery: String = "",
) {
  val filteredItems: List<SpeechHistoryItem>
    get() =
      if (searchQuery.isBlank()) items
      else items.filter { it.text.contains(searchQuery.trim(), ignoreCase = true) }
}
