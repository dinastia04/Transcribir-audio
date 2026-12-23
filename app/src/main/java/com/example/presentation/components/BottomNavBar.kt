package com.example.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.presentation.theme.AppTheme

object AppRoutes {
  const val HABLAR = "hablar"
  const val HISTORIAL = "historial"
  const val CONFIGURACION = "configuracion"
}

@Composable
fun AppBottomNavBar(
  currentRoute: String,
  isPlaying: Boolean,
  onNavigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors

  Surface(
    color = colors.navSurface.copy(alpha = if (colors.isDark) 0.96f else 0.98f),
    tonalElevation = 0.dp,
    shadowElevation = if (colors.isDark) 0.dp else 10.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
      HorizontalDivider(
        thickness = 0.8.dp,
        color = colors.cardBorder.copy(alpha = 0.7f),
      )
      Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        // Tab 1: Hablar
        val speakSelected = currentRoute == AppRoutes.HABLAR
        NavTabItem(
          label = stringResource(R.string.nav_speak),
          selected = speakSelected,
          testTag = "nav_tab_speak",
          onClick = { onNavigate(AppRoutes.HABLAR) },
          iconContent = {
            WaveformBars(
              color = if (speakSelected) colors.accent else colors.textSecondary,
              isAnimating = speakSelected && isPlaying,
              modifier = Modifier.size(width = 22.dp, height = 20.dp),
            )
          },
          modifier = Modifier.weight(1f),
        )

        // Tab 2: Historial
        val historySelected = currentRoute == AppRoutes.HISTORIAL
        NavTabItem(
          label = stringResource(R.string.nav_history),
          selected = historySelected,
          testTag = "nav_tab_history",
          onClick = { onNavigate(AppRoutes.HISTORIAL) },
          iconContent = {
            Icon(
              imageVector = if (historySelected) Icons.Rounded.History else Icons.Outlined.History,
              contentDescription = stringResource(R.string.nav_history),
              tint = if (historySelected) colors.accent else colors.textSecondary,
              modifier = Modifier.size(22.dp),
            )
          },
          modifier = Modifier.weight(1f),
        )

        // Tab 3: Configuración
        val settingsSelected = currentRoute == AppRoutes.CONFIGURACION
        NavTabItem(
          label = stringResource(R.string.nav_settings),
          selected = settingsSelected,
          testTag = "nav_tab_settings",
          onClick = { onNavigate(AppRoutes.CONFIGURACION) },
          iconContent = {
            Icon(
              imageVector =
                if (settingsSelected) Icons.Rounded.Settings else Icons.Outlined.Settings,
              contentDescription = stringResource(R.string.nav_settings),
              tint = if (settingsSelected) colors.accent else colors.textSecondary,
              modifier = Modifier.size(22.dp),
            )
          },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun NavTabItem(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  iconContent: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  val interactionSource = remember { MutableInteractionSource() }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier =
      modifier
        .height(54.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(bounded = true, color = colors.accent),
          onClick = onClick,
        )
        .testTag(testTag)
        .padding(vertical = 4.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        if (selected) {
          Modifier
            .background(
              color = colors.accent.copy(alpha = if (colors.isDark) 0.12f else 0.10f),
              shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 14.dp, vertical = 3.dp)
        } else {
          Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
        },
    ) {
      iconContent()
    }
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      color = if (selected) colors.accent else colors.textSecondary,
      maxLines = 1,
    )
  }
}
