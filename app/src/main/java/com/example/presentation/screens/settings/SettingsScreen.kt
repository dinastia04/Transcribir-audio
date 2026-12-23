package com.example.presentation.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Man
import androidx.compose.material.icons.outlined.Woman
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.tts.VoiceSelector
import com.example.domain.model.ThemePreference
import com.example.domain.model.VoiceGender
import com.example.domain.model.VoiceGenderPreference
import com.example.domain.model.VoiceInfo
import com.example.presentation.screens.speak.SpeakViewModel
import com.example.presentation.theme.AppTheme
import com.example.presentation.theme.DarkAccent
import com.example.presentation.theme.DarkBackground
import com.example.presentation.theme.GrayAccent
import com.example.presentation.theme.GrayBackground
import com.example.presentation.theme.LightAccent
import com.example.presentation.theme.LightBackground
import com.example.presentation.theme.PastelRedAccent
import com.example.presentation.theme.PastelRedBackground

private data class QuickLanguagePreset(
  val tag: String,
  val label: String,
)

private val languagePresets =
  listOf(
    QuickLanguagePreset("es-ES", "Español (ES)"),
    QuickLanguagePreset("es-MX", "Español (MX)"),
    QuickLanguagePreset("es-US", "Español (US)"),
    QuickLanguagePreset("en-US", "English (US)"),
    QuickLanguagePreset("pt-BR", "Português"),
  )

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  uiState: SettingsUiState,
  onThemeSelected: (ThemePreference) -> Unit,
  onVoiceGenderSelected: (VoiceGenderPreference) -> Unit,
  onAutoPlayOnPasteChanged: (Boolean) -> Unit,
  onCleanMarkdownChanged: (Boolean) -> Unit,
  onPitchChanged: (Float) -> Unit,
  onLanguageAndVoiceSelected: (String, String?, VoiceGenderPreference) -> Unit,
  onPreviewCurrentVoice: () -> Unit,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  val scrollState = rememberScrollState()
  val settings = uiState.settings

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
          .verticalScroll(scrollState)
          .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
      Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.headlineMedium,
        color = colors.textPrimary,
      )
      Text(
        text = stringResource(R.string.settings_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
      )

      Spacer(modifier = Modifier.height(18.dp))

      // Section 1: Voice Gender Selection (Male default / Female) — strictly inside Settings
      SectionLabel(stringResource(R.string.settings_voice_gender_section))
      Spacer(modifier = Modifier.height(8.dp))
      val activeSelection =
        remember(
          uiState.availableVoices,
          settings.languageTag,
          settings.voiceName,
          settings.voiceGender,
        ) {
          VoiceSelector.selectBestVoice(
            voices = uiState.availableVoices,
            languageTag = settings.languageTag,
            voiceName = settings.voiceName,
            voiceGender = settings.voiceGender,
          )
        }
      SettingsCard {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().padding(12.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            VoiceGenderPill(
              label = stringResource(R.string.voice_male),
              icon = Icons.Outlined.Man,
              selected = settings.voiceGender == VoiceGenderPreference.MALE,
              testTag = "voice_gender_male_option",
              onClick = { onVoiceGenderSelected(VoiceGenderPreference.MALE) },
              modifier = Modifier.weight(1f),
            )
            VoiceGenderPill(
              label = stringResource(R.string.voice_female),
              icon = Icons.Outlined.Woman,
              selected = settings.voiceGender == VoiceGenderPreference.FEMALE,
              testTag = "voice_gender_female_option",
              onClick = { onVoiceGenderSelected(VoiceGenderPreference.FEMALE) },
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          ) {
            val genderLabel =
              if (settings.voiceGender == VoiceGenderPreference.MALE) "Voz masculina"
              else "Voz femenina"
            val statusText =
              when {
                settings.voiceGender == VoiceGenderPreference.CUSTOM && activeSelection.voice != null ->
                  "Activa: ${activeSelection.voice.displayLanguage}"
                activeSelection.voice != null && activeSelection.matchedRequestedGenderNatively ->
                  "Activa: $genderLabel · ${activeSelection.voice.displayLanguage}"
                else ->
                  "Activa: $genderLabel (adaptada por tono)"
              }
            Text(
              text = statusText,
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
              modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Surface(
              onClick = onPreviewCurrentVoice,
              shape = RoundedCornerShape(12.dp),
              color = colors.accentContainer,
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("preview_voice_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                  contentDescription = "Probar voz",
                  tint = colors.accent,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Probar",
                  style = MaterialTheme.typography.labelMedium,
                  color = colors.accent,
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Section 2: 4 Theme Palettes (Dark Mint [default], Light Blue, Slate Gray, Pastel Red)
      SectionLabel(stringResource(R.string.settings_theme_section))
      Spacer(modifier = Modifier.height(8.dp))
      SettingsCard {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().padding(12.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            ThemePalettePill(
              label = stringResource(R.string.theme_dark_name),
              surfaceSwatch = DarkBackground,
              accentSwatch = DarkAccent,
              selected = settings.themePreference == ThemePreference.DARK,
              testTag = "theme_dark_option",
              onClick = { onThemeSelected(ThemePreference.DARK) },
              modifier = Modifier.weight(1f),
            )
            ThemePalettePill(
              label = stringResource(R.string.theme_light_name),
              surfaceSwatch = LightBackground,
              accentSwatch = LightAccent,
              selected = settings.themePreference == ThemePreference.LIGHT,
              testTag = "theme_light_option",
              onClick = { onThemeSelected(ThemePreference.LIGHT) },
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            ThemePalettePill(
              label = stringResource(R.string.theme_gray_name),
              surfaceSwatch = GrayBackground,
              accentSwatch = GrayAccent,
              selected = settings.themePreference == ThemePreference.GRAY,
              testTag = "theme_gray_option",
              onClick = { onThemeSelected(ThemePreference.GRAY) },
              modifier = Modifier.weight(1f),
            )
            ThemePalettePill(
              label = stringResource(R.string.theme_pastel_red_name),
              surfaceSwatch = PastelRedBackground,
              accentSwatch = PastelRedAccent,
              selected = settings.themePreference == ThemePreference.PASTEL_RED,
              testTag = "theme_pastel_red_option",
              onClick = { onThemeSelected(ThemePreference.PASTEL_RED) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Section 3: Playback & AI Chat Parsing
      SectionLabel(stringResource(R.string.settings_playback_section))
      Spacer(modifier = Modifier.height(8.dp))
      SettingsCard {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
          SettingsToggleRow(
            title = stringResource(R.string.settings_auto_play_paste),
            subtitle = stringResource(R.string.settings_auto_play_paste_desc),
            checked = settings.autoPlayOnPaste,
            testTag = "switch_auto_play_paste",
            onCheckedChange = onAutoPlayOnPasteChanged,
          )

          HorizontalDivider(
            color = colors.cardBorder,
            modifier = Modifier.padding(vertical = 12.dp),
          )

          SettingsToggleRow(
            title = "Limpiar Markdown de chats IA",
            subtitle = "Omite asteriscos, almohadillas y comillas invertidas al leer respuestas de IA.",
            checked = settings.cleanMarkdownForSpeech,
            testTag = "switch_clean_markdown",
            onCheckedChange = onCleanMarkdownChanged,
          )

          HorizontalDivider(
            color = colors.cardBorder,
            modifier = Modifier.padding(vertical = 12.dp),
          )

          Text(
            text = stringResource(R.string.settings_pitch_label, SpeakViewModel.formatSpeed(settings.pitch)),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Slider(
            value = settings.pitch,
            onValueChange = onPitchChanged,
            valueRange = 0.6f..1.6f,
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
                    .shadow(4.dp, CircleShape)
                    .background(Color.White, CircleShape)
              )
            },
            modifier = Modifier.fillMaxWidth().testTag("pitch_slider"),
          )
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Section 4: Language & Offline Voice Selection
      SectionLabel(stringResource(R.string.settings_voice_section))
      Spacer(modifier = Modifier.height(8.dp))
      SettingsCard {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            languagePresets.forEach { preset ->
              val isSelected = settings.languageTag.equals(preset.tag, ignoreCase = true)
              FilterChip(
                selected = isSelected,
                onClick = {
                  val targetGender =
                    if (settings.voiceGender == VoiceGenderPreference.CUSTOM) VoiceGenderPreference.MALE
                    else settings.voiceGender
                  onLanguageAndVoiceSelected(preset.tag, null, targetGender)
                },
                label = {
                  Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelMedium,
                  )
                },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.accentContainer,
                    selectedLabelColor = colors.accent,
                    containerColor = colors.cardSurfaceElevated,
                    labelColor = colors.textSecondary,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = colors.cardBorder,
                    selectedBorderColor = colors.accent.copy(alpha = 0.6f),
                  ),
                modifier = Modifier.testTag("lang_chip_${preset.tag}"),
              )
            }
          }

          val matchingVoices =
            remember(uiState.availableVoices, settings.languageTag) {
              val langPrefix = settings.languageTag.substringBefore('-').lowercase()
              uiState.availableVoices
                .filter { it.localeTag.lowercase().startsWith(langPrefix) }
                .take(20)
            }

          if (matchingVoices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "Voces instaladas (${settings.languageTag})",
              style = MaterialTheme.typography.labelMedium,
              color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            matchingVoices.forEachIndexed { index, voice ->
              VoiceRowItem(
                voice = voice,
                selected =
                  settings.voiceGender == VoiceGenderPreference.CUSTOM &&
                    settings.voiceName == voice.name,
                onClick = {
                  onLanguageAndVoiceSelected(
                    voice.localeTag,
                    voice.name,
                    VoiceGenderPreference.CUSTOM,
                  )
                },
              )
              if (index < matchingVoices.lastIndex) {
                HorizontalDivider(
                  color = colors.cardBorder.copy(alpha = 0.6f),
                  modifier = Modifier.padding(vertical = 6.dp),
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(24.dp))
    }
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = AppTheme.colors.textSecondary,
    modifier = Modifier.padding(start = 4.dp),
  )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
  val colors = AppTheme.colors
  val shape = RoundedCornerShape(22.dp)
  Surface(
    shape = shape,
    color = colors.cardSurface.copy(alpha = if (colors.isDark) 0.92f else 0.98f),
    shadowElevation = if (colors.isDark) 0.dp else 8.dp,
    modifier = Modifier.fillMaxWidth().border(1.dp, colors.cardBorder, shape),
  ) {
    content()
  }
}

@Composable
private fun ThemePalettePill(
  label: String,
  surfaceSwatch: Color,
  accentSwatch: Color,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  val shape = RoundedCornerShape(16.dp)
  Surface(
    onClick = onClick,
    shape = shape,
    color = if (selected) colors.accentContainer else colors.cardSurfaceElevated,
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .height(54.dp)
        .border(
          width = if (selected) 1.5.dp else 1.dp,
          color = if (selected) colors.accent else colors.cardBorder,
          shape = shape,
        )
        .testTag(testTag),
  ) {
    Row(
      horizontalArrangement = Arrangement.Start,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(surfaceSwatch)
            .border(1.dp, colors.cardBorder, CircleShape),
      ) {
        Box(
          modifier =
            Modifier
              .size(12.dp)
              .clip(CircleShape)
              .background(accentSwatch)
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) colors.accent else colors.textPrimary,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun VoiceGenderPill(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = AppTheme.colors
  val shape = RoundedCornerShape(16.dp)
  Surface(
    onClick = onClick,
    shape = shape,
    color = if (selected) colors.accentContainer else colors.cardSurfaceElevated,
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .height(52.dp)
        .border(
          width = if (selected) 1.5.dp else 1.dp,
          color = if (selected) colors.accent else colors.cardBorder,
          shape = shape,
        )
        .testTag(testTag),
  ) {
    Row(
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (selected) colors.accent else colors.textSecondary,
        modifier = Modifier.size(19.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) colors.accent else colors.textPrimary,
      )
    }
  }
}

@Composable
private fun SettingsToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  val colors = AppTheme.colors
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = Color.White,
          checkedTrackColor = colors.accent,
          uncheckedThumbColor = colors.textSecondary,
          uncheckedTrackColor = colors.sliderInactiveTrack,
        ),
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun VoiceRowItem(
  voice: VoiceInfo,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val colors = AppTheme.colors
  val genderLabel =
    when (voice.gender) {
      VoiceGender.MALE -> "Masculina"
      VoiceGender.FEMALE -> "Femenina"
      VoiceGender.NEUTRAL -> "Sistema"
    }
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 8.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "${voice.displayLanguage} · $genderLabel",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = colors.textPrimary,
      )
      Text(
        text =
          if (!voice.isNetworkConnectionRequired) {
            "${stringResource(R.string.settings_offline_badge)} · ${voice.name.takeLast(14)}"
          } else {
            "Requiere red · ${voice.name.takeLast(14)}"
          },
        style = MaterialTheme.typography.labelSmall,
        color = if (!voice.isNetworkConnectionRequired) colors.accent else colors.textSecondary,
      )
    }
    if (selected) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = "Seleccionada",
        tint = colors.accent,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}
