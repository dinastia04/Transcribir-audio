package com.example.presentation.screens.speak

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.PlaybackStatus
import com.example.presentation.components.CircularWaveformBadge
import com.example.presentation.components.HeroWaveformBadge
import com.example.presentation.theme.AppTheme
import kotlin.math.roundToInt

@Composable
fun SpeakScreen(
  uiState: SpeakUiState,
  onTextChanged: (String) -> Unit,
  onPasteText: (String?) -> Unit,
  onClearText: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onSeekBackward: () -> Unit,
  onSeekForward: () -> Unit,
  onTimelineScrubbing: (Float) -> Unit,
  onTimelineScrubCommitted: () -> Unit,
  onStepSpeed: (Float) -> Unit,
  onSliderSpeedChanging: (Float) -> Unit,
  onSliderSpeedCommitted: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenInfo: () -> Unit,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  val clipboardManager = LocalClipboardManager.current
  val isPlaying =
    uiState.playback.status == PlaybackStatus.PLAYING ||
      uiState.playback.status == PlaybackStatus.PREPARING

  BoxWithConstraints(
    contentAlignment = Alignment.TopCenter,
    modifier = modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()),
  ) {
    // Adaptive layout proportions so Galaxy A14 (~750dp viewport) and compact phones fit WITHOUT outer scroll
    val isCompactHeight = maxHeight < 640.dp
    val isUltraCompact = maxHeight < 560.dp

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier =
        Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .statusBarsPadding()
          .padding(horizontal = 18.dp, vertical = if (isCompactHeight) 6.dp else 10.dp),
    ) {
      // Top Action Bar (Settings left | Info right)
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        TopActionIconButton(
          onClick = onOpenSettings,
          shape = RoundedCornerShape(12.dp),
          testTag = "top_settings_button",
        ) {
          Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.cd_settings),
            tint = colors.textPrimary,
            modifier = Modifier.size(19.dp),
          )
        }

        TopActionIconButton(
          onClick = onOpenInfo,
          shape = CircleShape,
          testTag = "top_info_button",
        ) {
          Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = stringResource(R.string.cd_info),
            tint = colors.textPrimary,
            modifier = Modifier.size(19.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 8.dp))

      // Hero Section (compact horizontal layout on short viewports, stacked on Galaxy A14 / standard phones)
      if (isCompactHeight) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier.fillMaxWidth(),
        ) {
          HeroWaveformBadge(
            isAnimating = isPlaying,
            badgeSize = if (isUltraCompact) 42.dp else 48.dp,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = stringResource(R.string.hero_title),
              style = MaterialTheme.typography.headlineMedium,
              fontSize = 21.sp,
              color = colors.textPrimary,
            )
            Text(
              text = stringResource(R.string.hero_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
            )
          }
        }
      } else {
        HeroWaveformBadge(
          isAnimating = isPlaying,
          badgeSize = 58.dp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = stringResource(R.string.hero_title),
          style = MaterialTheme.typography.headlineLarge,
          fontSize = 26.sp,
          lineHeight = 30.sp,
          color = colors.textPrimary,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = stringResource(R.string.hero_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          fontSize = 13.sp,
          color = colors.textSecondary,
          textAlign = TextAlign.Center,
        )
      }

      Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

      // Flexible Text Input Card (absorbs remaining vertical space; internal text scrolls)
      TextInputCard(
        text = uiState.text,
        isPlayingOrPaused =
          uiState.playback.status == PlaybackStatus.PLAYING ||
            uiState.playback.status == PlaybackStatus.PAUSED,
        onTextChanged = onTextChanged,
        onClear = onClearText,
        onPaste = {
          val clipText = clipboardManager.getText()?.text
          onPasteText(clipText)
        },
        modifier = Modifier.weight(1f, fill = true).heightIn(min = 84.dp),
      )

      Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 10.dp))

      // Interactive Timeline Scrubber Card (Línea de tiempo)
      TimelineScrubberCard(
        progressFraction = uiState.effectiveProgressFraction,
        elapsedSeconds = uiState.estimatedElapsedSeconds,
        totalSeconds = uiState.estimatedTotalSeconds,
        hasText = uiState.text.isNotBlank(),
        onScrubbing = onTimelineScrubbing,
        onScrubCommitted = onTimelineScrubCommitted,
      )

      Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 10.dp))

      // Speed Control Card
      SpeedControlCard(
        speed = uiState.effectiveSpeed,
        isPlaying = isPlaying,
        compact = isCompactHeight,
        onStepSpeed = onStepSpeed,
        onSliderSpeedChanging = onSliderSpeedChanging,
        onSliderSpeedCommitted = onSliderSpeedCommitted,
      )

      Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

      // Playback Controls Row (-10s, Play/Pause, +10s) - always visible without scrolling!
      PlaybackControlsRow(
        isPlaying = isPlaying,
        hasText = uiState.text.isNotBlank(),
        compact = isCompactHeight,
        onRewind10 = onSeekBackward,
        onTogglePlayPause = onTogglePlayPause,
        onForward10 = onSeekForward,
      )

      Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 8.dp))
    }
  }
}

@Composable
private fun TopActionIconButton(
  onClick: () -> Unit,
  shape: androidx.compose.ui.graphics.Shape,
  testTag: String,
  content: @Composable () -> Unit,
) {
  val colors = AppTheme.colors
  Surface(
    onClick = onClick,
    shape = shape,
    color = colors.cardSurface.copy(alpha = if (colors.isDark) 0.90f else 0.95f),
    shadowElevation = if (colors.isDark) 0.dp else 4.dp,
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .size(40.dp)
        .border(1.dp, colors.cardBorder, shape)
        .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) { content() }
  }
}

@Composable
private fun TextInputCard(
  text: String,
  isPlayingOrPaused: Boolean,
  onTextChanged: (String) -> Unit,
  onClear: () -> Unit,
  onPaste: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  val cardShape = RoundedCornerShape(22.dp)
  val borderColor =
    if (isPlayingOrPaused) colors.accent.copy(alpha = 0.55f) else colors.cardBorder
  val textFieldScroll = rememberScrollState()

  Surface(
    shape = cardShape,
    color = colors.cardSurface.copy(alpha = if (colors.isDark) 0.92f else 0.98f),
    shadowElevation = if (colors.isDark) 0.dp else 10.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, borderColor, cardShape),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Box(
        modifier =
          Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 4.dp)
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .padding(end = 36.dp)
              .verticalScroll(textFieldScroll)
        ) {
          if (text.isEmpty()) {
            Text(
              text = stringResource(R.string.text_placeholder),
              style = MaterialTheme.typography.bodyLarge,
              fontSize = 15.sp,
              color = colors.textSecondary.copy(alpha = 0.72f),
            )
          }
          BasicTextField(
            value = text,
            onValueChange = onTextChanged,
            textStyle =
              MaterialTheme.typography.bodyLarge.copy(
                color = colors.textPrimary,
                fontSize = 15.sp,
                lineHeight = 22.sp,
              ),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.fillMaxWidth().testTag("speech_text_input"),
          )
        }

        androidx.compose.animation.AnimatedVisibility(
          visible = text.isNotEmpty(),
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier.align(Alignment.TopEnd),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.clearButtonBg)
                .clickable(onClick = onClear)
                .testTag("clear_text_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.action_clear_text),
              tint = colors.textSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, bottom = 8.dp),
      ) {
        val displayMax = if (text.length <= 1000) 1000 else 10000
        Text(
          text = "${text.length}/$displayMax",
          style = MaterialTheme.typography.bodySmall,
          color = colors.textSecondary,
          modifier = Modifier.testTag("char_counter_text"),
        )

        Surface(
          onClick = onPaste,
          shape = RoundedCornerShape(12.dp),
          color = colors.accentContainer,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("paste_text_button"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentPaste,
              contentDescription = stringResource(R.string.action_paste),
              tint = colors.accent,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.action_paste),
              style = MaterialTheme.typography.labelMedium,
              color = colors.accent,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimelineScrubberCard(
  progressFraction: Float,
  elapsedSeconds: Int,
  totalSeconds: Int,
  hasText: Boolean,
  onScrubbing: (Float) -> Unit,
  onScrubCommitted: () -> Unit,
) {
  val colors = AppTheme.colors
  val cardShape = RoundedCornerShape(18.dp)
  val percentage = (progressFraction * 100f).roundToInt().coerceIn(0, 100)

  Surface(
    shape = cardShape,
    color = colors.cardSurface.copy(alpha = if (colors.isDark) 0.92f else 0.98f),
    shadowElevation = if (colors.isDark) 0.dp else 6.dp,
    modifier = Modifier.fillMaxWidth().border(1.dp, colors.cardBorder, cardShape),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.timeline_label),
          style = MaterialTheme.typography.labelMedium,
          color = colors.textSecondary,
        )
        Text(
          text =
            "${SpeakViewModel.formatDuration(elapsedSeconds)} / ${SpeakViewModel.formatDuration(totalSeconds)} · $percentage%",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = if (hasText) colors.accent else colors.textSecondary,
          modifier = Modifier.testTag("timeline_readout"),
        )
      }

      Slider(
        value = progressFraction,
        onValueChange = onScrubbing,
        onValueChangeFinished = onScrubCommitted,
        enabled = hasText,
        valueRange = 0f..1f,
        colors =
          SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = colors.accent,
            inactiveTrackColor = colors.sliderInactiveTrack,
            disabledActiveTrackColor = colors.accent.copy(alpha = 0.3f),
            disabledInactiveTrackColor = colors.sliderInactiveTrack.copy(alpha = 0.5f),
          ),
        thumb = {
          Box(
            modifier =
              Modifier
                .size(16.dp)
                .shadow(4.dp, CircleShape)
                .background(if (hasText) Color.White else colors.textSecondary, CircleShape)
                .border(1.dp, colors.accent.copy(alpha = 0.6f), CircleShape)
          )
        },
        modifier = Modifier.fillMaxWidth().height(26.dp).testTag("timeline_slider"),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedControlCard(
  speed: Float,
  isPlaying: Boolean,
  compact: Boolean,
  onStepSpeed: (Float) -> Unit,
  onSliderSpeedChanging: (Float) -> Unit,
  onSliderSpeedCommitted: () -> Unit,
) {
  val colors = AppTheme.colors
  val cardShape = RoundedCornerShape(20.dp)
  val formattedSpeed = SpeakViewModel.formatSpeed(speed)

  Surface(
    shape = cardShape,
    color = colors.cardSurface.copy(alpha = if (colors.isDark) 0.92f else 0.98f),
    shadowElevation = if (colors.isDark) 0.dp else 8.dp,
    modifier = Modifier.fillMaxWidth().border(1.dp, colors.cardBorder, cardShape),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        CircularWaveformBadge(size = if (compact) 34.dp else 38.dp, isAnimating = isPlaying)

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.speed_label, formattedSpeed),
            style = MaterialTheme.typography.titleMedium,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            modifier = Modifier.testTag("speed_value_label"),
          )
          Text(
            text = stringResource(R.string.speed_range),
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            color = colors.textSecondary,
          )
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SpeedStepButton(
            onClick = { onStepSpeed(-0.25f) },
            enabled = speed > 0.5f,
            testTag = "speed_decrease_button",
          ) {
            Icon(
              imageVector = Icons.Rounded.Remove,
              contentDescription = stringResource(R.string.action_decrease_speed),
              tint = colors.accent,
              modifier = Modifier.size(18.dp),
            )
          }

          SpeedStepButton(
            onClick = { onStepSpeed(0.25f) },
            enabled = speed < 5.0f,
            testTag = "speed_increase_button",
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = stringResource(R.string.action_increase_speed),
              tint = colors.accent,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.speed_min),
          style = MaterialTheme.typography.bodySmall,
          fontSize = 11.sp,
          color = colors.textSecondary,
        )

        Slider(
          value = speed,
          onValueChange = onSliderSpeedChanging,
          onValueChangeFinished = onSliderSpeedCommitted,
          valueRange = 0.5f..5.0f,
          colors =
            SliderDefaults.colors(
              thumbColor = Color.White,
              activeTrackColor = colors.accent,
              inactiveTrackColor = colors.sliderInactiveTrack,
            ),
          thumb = {
            Box(
              modifier =
                Modifier
                  .size(20.dp)
                  .shadow(5.dp, CircleShape)
                  .background(Color.White, CircleShape)
                  .border(1.dp, colors.cardBorder.copy(alpha = 0.5f), CircleShape)
            )
          },
          modifier =
            Modifier
              .weight(1f)
              .height(28.dp)
              .padding(horizontal = 8.dp)
              .testTag("speed_slider"),
        )

        Text(
          text = stringResource(R.string.speed_max),
          style = MaterialTheme.typography.bodySmall,
          fontSize = 11.sp,
          color = colors.textSecondary,
        )
      }
    }
  }
}

@Composable
private fun SpeedStepButton(
  onClick: () -> Unit,
  enabled: Boolean,
  testTag: String,
  content: @Composable () -> Unit,
) {
  val colors = AppTheme.colors
  val interactionSource = remember { MutableInteractionSource() }
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .size(34.dp)
        .clip(CircleShape)
        .background(colors.accentContainer.copy(alpha = if (enabled) 1f else 0.45f))
        .clickable(
          enabled = enabled,
          interactionSource = interactionSource,
          indication = ripple(bounded = true, color = colors.accent),
          onClick = onClick,
        )
        .testTag(testTag),
  ) {
    content()
  }
}

@Composable
private fun PlaybackControlsRow(
  isPlaying: Boolean,
  hasText: Boolean,
  compact: Boolean,
  onRewind10: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onForward10: () -> Unit,
) {
  val colors = AppTheme.colors
  val playScale by
    animateFloatAsState(
      targetValue = if (isPlaying) 1.04f else 1.0f,
      animationSpec = spring(dampingRatio = 0.65f),
      label = "play_scale",
    )

  val outerAuraSize = if (compact) 86.dp else 98.dp
  val innerAuraSize = if (compact) 72.dp else 82.dp
  val playBtnSize = if (compact) 60.dp else 68.dp

  Row(
    horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    SeekCircleButton(
      onClick = onRewind10,
      enabled = hasText,
      compact = compact,
      testTag = "rewind_10_button",
    ) {
      Icon(
        imageVector = Icons.Rounded.Replay10,
        contentDescription = stringResource(R.string.action_rewind_10),
        tint = colors.textPrimary,
        modifier = Modifier.size(24.dp),
      )
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(outerAuraSize).scale(playScale),
    ) {
      Box(
        modifier =
          Modifier
            .size(outerAuraSize)
            .background(
              brush =
                Brush.radialGradient(
                  colors =
                    listOf(
                      colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.20f),
                      Color.Transparent,
                    )
                ),
              shape = CircleShape,
            )
      )
      Box(
        modifier =
          Modifier
            .size(innerAuraSize)
            .background(
              color = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.14f),
              shape = CircleShape,
            )
      )

      val interactionSource = remember { MutableInteractionSource() }
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(playBtnSize)
            .shadow(
              elevation = 14.dp,
              shape = CircleShape,
              ambientColor = colors.accent,
              spotColor = colors.accent,
            )
            .clip(CircleShape)
            .background(colors.accent)
            .clickable(
              interactionSource = interactionSource,
              indication = ripple(bounded = true, color = colors.onAccent),
              onClick = onTogglePlayPause,
            )
            .testTag("play_pause_button"),
      ) {
        Icon(
          imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription =
            stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
          tint = colors.onAccent,
          modifier = Modifier.size(if (compact) 30.dp else 34.dp),
        )
      }
    }

    SeekCircleButton(
      onClick = onForward10,
      enabled = hasText,
      compact = compact,
      testTag = "forward_10_button",
    ) {
      Icon(
        imageVector = Icons.Rounded.Forward10,
        contentDescription = stringResource(R.string.action_forward_10),
        tint = colors.textPrimary,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun SeekCircleButton(
  onClick: () -> Unit,
  enabled: Boolean,
  compact: Boolean,
  testTag: String,
  content: @Composable () -> Unit,
) {
  val colors = AppTheme.colors
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    color = colors.cardSurface.copy(alpha = if (enabled) 0.95f else 0.50f),
    shadowElevation = if (colors.isDark) 0.dp else 8.dp,
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .size(if (compact) 46.dp else 50.dp)
        .border(1.dp, colors.cardBorder, CircleShape)
        .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) { content() }
  }
}
