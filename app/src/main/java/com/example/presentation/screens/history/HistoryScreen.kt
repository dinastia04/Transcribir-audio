package com.example.presentation.screens.history

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.SpeechHistoryItem
import com.example.presentation.components.CircularWaveformBadge
import com.example.presentation.screens.speak.SpeakViewModel
import com.example.presentation.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
  uiState: HistoryUiState,
  onSearchQueryChanged: (String) -> Unit,
  onReplayItem: (SpeechHistoryItem) -> Unit,
  onDeleteItem: (Long) -> Unit,
  onClearAll: () -> Unit,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors

  Box(
    contentAlignment = Alignment.TopCenter,
    modifier = modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .statusBarsPadding()
          .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          Text(
            text = stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
          )
          Text(
            text = stringResource(R.string.history_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
          )
        }

        if (uiState.items.isNotEmpty()) {
          TextButton(
            onClick = onClearAll,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_history_button"),
          ) {
            Text(
              text = stringResource(R.string.history_clear_all),
              style = MaterialTheme.typography.labelMedium,
              color = colors.accent,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (uiState.items.isNotEmpty()) {
        OutlinedTextField(
          value = uiState.searchQuery,
          onValueChange = onSearchQueryChanged,
          placeholder = {
            Text(
              text = stringResource(R.string.history_search_hint),
              color = colors.textSecondary,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = colors.textSecondary,
            )
          },
          trailingIcon = {
            if (uiState.searchQuery.isNotEmpty()) {
              IconButton(onClick = { onSearchQueryChanged("") }) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = stringResource(R.string.action_clear_text),
                  tint = colors.textSecondary,
                )
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(18.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = colors.cardSurface,
              unfocusedContainerColor = colors.cardSurface,
              focusedBorderColor = colors.accent,
              unfocusedBorderColor = colors.cardBorder,
              focusedTextColor = colors.textPrimary,
              unfocusedTextColor = colors.textPrimary,
            ),
          modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
        )

        Spacer(modifier = Modifier.height(14.dp))
      }

      val visibleItems = uiState.filteredItems
      if (visibleItems.isEmpty()) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.fillMaxSize().padding(24.dp),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularWaveformBadge(size = 64.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text = stringResource(R.string.history_empty_title),
              style = MaterialTheme.typography.titleLarge,
              color = colors.textPrimary,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.history_empty_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = colors.textSecondary,
              textAlign = TextAlign.Center,
            )
          }
        }
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(items = visibleItems, key = { it.id }) { item ->
            HistoryEntryCard(
              item = item,
              onReplay = { onReplayItem(item) },
              onDelete = { onDeleteItem(item.id) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HistoryEntryCard(
  item: SpeechHistoryItem,
  onReplay: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = AppTheme.colors
  val cardShape = RoundedCornerShape(20.dp)
  val formattedDate =
    remember(item.createdAtMillis) {
      SimpleDateFormat("dd MMM · HH:mm", Locale("es")).format(Date(item.createdAtMillis))
    }
  val formattedSpeed = SpeakViewModel.formatSpeed(item.speechRate)

  Surface(
    onClick = onReplay,
    shape = cardShape,
    color = colors.cardSurface.copy(alpha = if (colors.isDark) 0.92f else 0.98f),
    shadowElevation = if (colors.isDark) 0.dp else 6.dp,
    modifier =
      Modifier
        .fillMaxWidth()
        .border(1.dp, colors.cardBorder, cardShape)
        .testTag("history_item_card_${item.id}"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(14.dp),
    ) {
      Surface(
        onClick = onReplay,
        shape = CircleShape,
        color = colors.accent,
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .testTag("history_replay_${item.id}"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.action_play),
            tint = colors.onAccent,
            modifier = Modifier.size(24.dp),
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.text,
          style = MaterialTheme.typography.bodyLarge,
          color = colors.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.accentContainer,
          ) {
            Text(
              text = "${formattedSpeed}x",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = colors.accent,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
          Text(
            text = "${item.text.length} car.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
          )
          Text(
            text = "• $formattedDate",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
          )
        }
      }

      IconButton(
        onClick = onDelete,
        modifier = Modifier.testTag("history_delete_${item.id}"),
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = "Eliminar",
          tint = colors.textSecondary,
        )
      }
    }
  }
}
