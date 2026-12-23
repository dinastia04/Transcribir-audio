package com.example.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.example.presentation.theme.AppTheme

@Composable
fun AmbientWaveBackground(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val colors = AppTheme.colors

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(colors.backgroundBase)
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      // Top radial ambient aura behind the hero waveform badge
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                colors.waveGlowPrimary.copy(alpha = if (colors.isDark) 0.55f else 0.70f),
                colors.waveGlowSecondary.copy(alpha = if (colors.isDark) 0.25f else 0.35f),
                Color.Transparent,
              ),
            center = Offset(w * 0.5f, h * 0.17f),
            radius = w * 0.85f,
          ),
        radius = w * 0.85f,
        center = Offset(w * 0.5f, h * 0.17f),
      )

      // Flowing wave band across the upper third
      val upperWave =
        Path().apply {
          moveTo(0f, h * 0.24f)
          cubicTo(
            w * 0.28f,
            h * 0.10f,
            w * 0.70f,
            h * 0.32f,
            w,
            h * 0.16f,
          )
          lineTo(w, h * 0.36f)
          cubicTo(
            w * 0.68f,
            h * 0.48f,
            w * 0.30f,
            h * 0.26f,
            0f,
            h * 0.38f,
          )
          close()
        }
      drawPath(
        path = upperWave,
        brush =
          Brush.linearGradient(
            colors =
              listOf(
                colors.waveGlowSecondary.copy(alpha = if (colors.isDark) 0.30f else 0.45f),
                colors.waveGlowPrimary.copy(alpha = if (colors.isDark) 0.24f else 0.40f),
                Color.Transparent,
              ),
            start = Offset(0f, h * 0.15f),
            end = Offset(w, h * 0.40f),
          ),
      )

      // Bottom subtle glow behind the Play button
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                colors.waveGlowPrimary.copy(alpha = if (colors.isDark) 0.42f else 0.45f),
                Color.Transparent,
              ),
            center = Offset(w * 0.5f, h * 0.80f),
            radius = w * 0.65f,
          ),
        radius = w * 0.65f,
        center = Offset(w * 0.5f, h * 0.80f),
      )
    }
    content()
  }
}
