package com.example.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.presentation.theme.AppTheme

@Composable
fun WaveformBars(
  color: Color,
  isAnimating: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val transition = rememberInfiniteTransition(label = "waveform")
  val pulse1 by
    transition.animateFloat(
      initialValue = 0.36f,
      targetValue = 0.56f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(420, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse1",
    )
  val pulse2 by
    transition.animateFloat(
      initialValue = 0.65f,
      targetValue = 0.88f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(360, delayMillis = 90, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse2",
    )
  val pulse3 by
    transition.animateFloat(
      initialValue = 0.96f,
      targetValue = 0.68f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(480, delayMillis = 40, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse3",
    )

  Canvas(modifier = modifier) {
    val fractions =
      if (isAnimating) {
        listOf(pulse1, pulse2, pulse3, pulse2, pulse1)
      } else {
        listOf(0.38f, 0.70f, 1.0f, 0.70f, 0.38f)
      }
    val barCount = fractions.size
    val barWidth = size.width / (barCount * 2f - 1f)
    val gap = barWidth

    fractions.forEachIndexed { index, fraction ->
      val barHeight = size.height * fraction
      val left = index * (barWidth + gap)
      val top = (size.height - barHeight) / 2f
      drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(barWidth, barHeight),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
      )
    }
  }
}

@Composable
fun HeroWaveformBadge(
  isAnimating: Boolean,
  badgeSize: Dp = 62.dp,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  val cornerRadius = badgeSize * 0.28f
  val shape = RoundedCornerShape(cornerRadius)

  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .size(badgeSize)
        .shadow(
          elevation = if (colors.isDark) 14.dp else 10.dp,
          shape = shape,
          ambientColor = colors.accent.copy(alpha = 0.35f),
          spotColor = colors.accent.copy(alpha = 0.35f),
        )
        .clip(shape)
        .background(
          brush =
            Brush.verticalGradient(
              colors =
                if (colors.isDark) {
                  listOf(colors.cardSurfaceElevated, colors.heroBadgeSurface)
                } else {
                  listOf(Color.White, colors.cardSurfaceElevated)
                }
            )
        )
        .border(
          width = 1.dp,
          brush =
            Brush.verticalGradient(
              colors =
                listOf(
                  colors.accent.copy(alpha = if (colors.isDark) 0.28f else 0.20f),
                  colors.cardBorder,
                )
            ),
          shape = shape,
        ),
  ) {
    Box(
      modifier =
        Modifier
          .size(badgeSize * 0.62f)
          .background(
            brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.12f),
                    Color.Transparent,
                  )
              ),
            shape = CircleShape,
          )
    )
    WaveformBars(
      color = colors.accent,
      isAnimating = isAnimating,
      modifier = Modifier.size(width = badgeSize * 0.46f, height = badgeSize * 0.44f),
    )
  }
}

@Composable
fun CircularWaveformBadge(
  size: Dp = 40.dp,
  isAnimating: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .size(size)
        .clip(CircleShape)
        .background(colors.accentContainer),
  ) {
    WaveformBars(
      color = colors.accent,
      isAnimating = isAnimating,
      modifier = Modifier.size(width = size * 0.48f, height = size * 0.44f),
    )
  }
}
