package com.example.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.presentation.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineInfoBottomSheet(
  onDismiss: () -> Unit,
) {
  val colors = AppTheme.colors

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = colors.cardSurface,
    contentColor = colors.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp)
          .padding(bottom = 24.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        CircularWaveformBadge(size = 44.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
          text = stringResource(R.string.info_title),
          style = MaterialTheme.typography.titleLarge,
          color = colors.textPrimary,
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.info_body),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
      )
      Spacer(modifier = Modifier.height(22.dp))
      Button(
        onClick = onDismiss,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = if (colors.isDark) Color(0xFF042619) else Color.White,
          ),
        shape = RoundedCornerShape(16.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("info_close_button"),
      ) {
        Text(
          text = stringResource(R.string.info_close),
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
  }
}
