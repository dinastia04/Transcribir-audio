package com.example.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.domain.model.ThemePreference

@Immutable
data class AppExtendedColors(
  val isDark: Boolean,
  val backgroundBase: Color,
  val cardSurface: Color,
  val cardSurfaceElevated: Color,
  val cardBorder: Color,
  val navSurface: Color,
  val waveGlowPrimary: Color,
  val waveGlowSecondary: Color,
  val accent: Color,
  val accentContainer: Color,
  val onAccent: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val sliderInactiveTrack: Color,
  val heroBadgeSurface: Color,
  val clearButtonBg: Color,
)

private val DarkExtendedColors =
  AppExtendedColors(
    isDark = true,
    backgroundBase = DarkBackground,
    cardSurface = DarkSurface,
    cardSurfaceElevated = DarkSurfaceElevated,
    cardBorder = DarkSurfaceBorder,
    navSurface = DarkNavSurface,
    waveGlowPrimary = DarkWaveGlowPrimary,
    waveGlowSecondary = DarkWaveGlowSecondary,
    accent = DarkAccent,
    accentContainer = DarkAccentContainer,
    onAccent = Color.White,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    sliderInactiveTrack = DarkSliderInactive,
    heroBadgeSurface = DarkHeroSurface,
    clearButtonBg = DarkClearButtonBg,
  )

private val LightExtendedColors =
  AppExtendedColors(
    isDark = false,
    backgroundBase = LightBackground,
    cardSurface = LightSurface,
    cardSurfaceElevated = LightSurfaceElevated,
    cardBorder = LightSurfaceBorder,
    navSurface = LightNavSurface,
    waveGlowPrimary = LightWaveGlowPrimary,
    waveGlowSecondary = LightWaveGlowSecondary,
    accent = LightAccent,
    accentContainer = LightAccentContainer,
    onAccent = Color.White,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    sliderInactiveTrack = LightSliderInactive,
    heroBadgeSurface = LightHeroSurface,
    clearButtonBg = LightClearButtonBg,
  )

private val GrayExtendedColors =
  AppExtendedColors(
    isDark = true,
    backgroundBase = GrayBackground,
    cardSurface = GraySurface,
    cardSurfaceElevated = GraySurfaceElevated,
    cardBorder = GraySurfaceBorder,
    navSurface = GrayNavSurface,
    waveGlowPrimary = GrayWaveGlowPrimary,
    waveGlowSecondary = GrayWaveGlowSecondary,
    accent = GrayAccent,
    accentContainer = GrayAccentContainer,
    onAccent = Color(0xFF141619),
    textPrimary = GrayTextPrimary,
    textSecondary = GrayTextSecondary,
    sliderInactiveTrack = GraySliderInactive,
    heroBadgeSurface = GrayHeroSurface,
    clearButtonBg = GrayClearButtonBg,
  )

private val PastelRedExtendedColors =
  AppExtendedColors(
    isDark = false,
    backgroundBase = PastelRedBackground,
    cardSurface = PastelRedSurface,
    cardSurfaceElevated = PastelRedSurfaceElevated,
    cardBorder = PastelRedSurfaceBorder,
    navSurface = PastelRedNavSurface,
    waveGlowPrimary = PastelRedWaveGlowPrimary,
    waveGlowSecondary = PastelRedWaveGlowSecondary,
    accent = PastelRedAccent,
    accentContainer = PastelRedAccentContainer,
    onAccent = Color.White,
    textPrimary = PastelRedTextPrimary,
    textSecondary = PastelRedTextSecondary,
    sliderInactiveTrack = PastelRedSliderInactive,
    heroBadgeSurface = PastelRedHeroSurface,
    clearButtonBg = PastelRedClearButtonBg,
  )

val LocalAppColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkAccent,
    onPrimary = Color.White,
    primaryContainer = DarkAccentContainer,
    onPrimaryContainer = DarkAccent,
    secondary = DarkAccent,
    onSecondary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkSurfaceBorder,
    error = ErrorCoral,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = LightAccentContainer,
    onPrimaryContainer = LightAccent,
    secondary = LightAccent,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightSurfaceBorder,
    error = ErrorCoral,
  )

private val GrayColorScheme =
  darkColorScheme(
    primary = GrayAccent,
    onPrimary = Color(0xFF141619),
    primaryContainer = GrayAccentContainer,
    onPrimaryContainer = GrayTextPrimary,
    secondary = GrayAccent,
    onSecondary = GrayBackground,
    background = GrayBackground,
    onBackground = GrayTextPrimary,
    surface = GraySurface,
    onSurface = GrayTextPrimary,
    surfaceVariant = GraySurfaceElevated,
    onSurfaceVariant = GrayTextSecondary,
    outline = GraySurfaceBorder,
    error = ErrorCoral,
  )

private val PastelRedColorScheme =
  lightColorScheme(
    primary = PastelRedAccent,
    onPrimary = Color.White,
    primaryContainer = PastelRedAccentContainer,
    onPrimaryContainer = PastelRedAccent,
    secondary = PastelRedAccent,
    onSecondary = Color.White,
    background = PastelRedBackground,
    onBackground = PastelRedTextPrimary,
    surface = PastelRedSurface,
    onSurface = PastelRedTextPrimary,
    surfaceVariant = PastelRedSurfaceElevated,
    onSurfaceVariant = PastelRedTextSecondary,
    outline = PastelRedSurfaceBorder,
    error = ErrorCoral,
  )

@Composable
fun TextToSpeechTheme(
  themePreference: ThemePreference = ThemePreference.DARK,
  content: @Composable () -> Unit,
) {
  val extendedColors =
    when (themePreference) {
      ThemePreference.DARK -> DarkExtendedColors
      ThemePreference.LIGHT -> LightExtendedColors
      ThemePreference.GRAY -> GrayExtendedColors
      ThemePreference.PASTEL_RED -> PastelRedExtendedColors
    }
  val colorScheme =
    when (themePreference) {
      ThemePreference.DARK -> DarkColorScheme
      ThemePreference.LIGHT -> LightColorScheme
      ThemePreference.GRAY -> GrayColorScheme
      ThemePreference.PASTEL_RED -> PastelRedColorScheme
    }

  CompositionLocalProvider(LocalAppColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
      content = content,
    )
  }
}

object AppTheme {
  val colors: AppExtendedColors
    @Composable get() = LocalAppColors.current
}
