package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.PlaybackStatus
import com.example.domain.model.ThemePreference
import com.example.presentation.components.AmbientWaveBackground
import com.example.presentation.components.AppBottomNavBar
import com.example.presentation.components.AppRoutes
import com.example.presentation.components.EngineInfoBottomSheet
import com.example.presentation.components.WaveformBars
import com.example.presentation.screens.history.HistoryScreen
import com.example.presentation.screens.history.HistoryViewModel
import com.example.presentation.screens.settings.SettingsScreen
import com.example.presentation.screens.settings.SettingsViewModel
import com.example.presentation.screens.speak.SpeakScreen
import com.example.presentation.screens.speak.SpeakViewModel
import com.example.presentation.theme.AppTheme
import com.example.presentation.theme.TextToSpeechTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

  private val sharedTextFlow = MutableStateFlow<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    handleIncomingIntent(intent)

    val container = (application as TtsApplication).container

    setContent {
      val settingsViewModel: SettingsViewModel =
        viewModel(
          factory =
            SettingsViewModel.factory(
              observeSettingsUseCase = container.observeSettingsUseCase,
              updateSettingsUseCase = container.updateSettingsUseCase,
              ttsPort = container.ttsPort,
            )
        )
      val speakViewModel: SpeakViewModel =
        viewModel(
          factory =
            SpeakViewModel.factory(
              ttsPort = container.ttsPort,
              observeSettingsUseCase = container.observeSettingsUseCase,
              speakTextUseCase = container.speakTextUseCase,
              togglePlayPauseUseCase = container.togglePlayPauseUseCase,
              seekSpeechUseCase = container.seekSpeechUseCase,
              stopSpeechUseCase = container.stopSpeechUseCase,
              updateSpeechRateUseCase = container.updateSpeechRateUseCase,
              updateSettingsUseCase = container.updateSettingsUseCase,
            )
        )
      val historyViewModel: HistoryViewModel =
        viewModel(
          factory =
            HistoryViewModel.factory(
              observeHistoryUseCase = container.observeHistoryUseCase,
              deleteHistoryEntryUseCase = container.deleteHistoryEntryUseCase,
              clearHistoryUseCase = container.clearHistoryUseCase,
            )
        )

      val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
      val speakUiState by speakViewModel.uiState.collectAsStateWithLifecycle()
      val historyUiState by historyViewModel.uiState.collectAsStateWithLifecycle()
      val pendingSharedText by sharedTextFlow.collectAsStateWithLifecycle()

      val themePreference = settingsUiState.settings.themePreference
      val isDarkSystemBars =
        themePreference == ThemePreference.DARK || themePreference == ThemePreference.GRAY

      DisposableEffect(isDarkSystemBars) {
        enableEdgeToEdge(
          statusBarStyle =
            if (isDarkSystemBars) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
          navigationBarStyle =
            if (isDarkSystemBars) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        onDispose {}
      }

      LaunchedEffect(pendingSharedText) {
        val text = pendingSharedText
        if (!text.isNullOrBlank()) {
          speakViewModel.onSharedTextReceived(text, autoPlay = true)
          sharedTextFlow.value = null
        }
      }

      TextToSpeechTheme(themePreference = themePreference) {
        TtsAppScaffold(
          speakViewModel = speakViewModel,
          historyViewModel = historyViewModel,
          settingsViewModel = settingsViewModel,
          speakState = speakUiState,
          historyState = historyUiState,
          settingsState = settingsUiState,
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
      val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
      if (!shared.isNullOrBlank()) {
        sharedTextFlow.value = shared
      }
    }
  }
}

@Composable
private fun TtsAppScaffold(
  speakViewModel: SpeakViewModel,
  historyViewModel: HistoryViewModel,
  settingsViewModel: SettingsViewModel,
  speakState: com.example.presentation.screens.speak.SpeakUiState,
  historyState: com.example.presentation.screens.history.HistoryUiState,
  settingsState: com.example.presentation.screens.settings.SettingsUiState,
) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.HABLAR
  val snackbarHostState = remember { SnackbarHostState() }
  var showInfoSheet by remember { mutableStateOf(false) }

  val isPlaying =
    speakState.playback.status == PlaybackStatus.PLAYING ||
      speakState.playback.status == PlaybackStatus.PREPARING

  val errorMessage = speakState.snackbarMessage ?: speakState.playback.errorMessage
  LaunchedEffect(errorMessage) {
    if (!errorMessage.isNullOrBlank()) {
      snackbarHostState.showSnackbar(errorMessage)
      speakViewModel.onSnackbarConsumed()
    }
  }

  val navigateToRoute: (String) -> Unit = { route ->
    if (route != currentRoute) {
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 840.dp

    AmbientWaveBackground {
      Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
          if (!useNavRail) {
            AppBottomNavBar(
              currentRoute = currentRoute,
              isPlaying = isPlaying,
              onNavigate = navigateToRoute,
            )
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize()) {
          if (useNavRail) {
            AdaptiveSideNavRail(
              currentRoute = currentRoute,
              isPlaying = isPlaying,
              onNavigate = navigateToRoute,
            )
          }

          NavHost(
            navController = navController,
            startDestination = AppRoutes.HABLAR,
            modifier = Modifier.weight(1f).fillMaxHeight(),
          ) {
            composable(AppRoutes.HABLAR) {
              SpeakScreen(
                uiState = speakState,
                onTextChanged = speakViewModel::onTextChanged,
                onPasteText = speakViewModel::onPasteText,
                onClearText = speakViewModel::onClearText,
                onTogglePlayPause = speakViewModel::onTogglePlayPause,
                onSeekBackward = speakViewModel::onSeekBackward,
                onSeekForward = speakViewModel::onSeekForward,
                onTimelineScrubbing = speakViewModel::onTimelineScrubbing,
                onTimelineScrubCommitted = speakViewModel::onTimelineScrubCommitted,
                onStepSpeed = speakViewModel::onStepSpeed,
                onSliderSpeedChanging = speakViewModel::onSliderSpeedChanging,
                onSliderSpeedCommitted = speakViewModel::onSliderSpeedCommitted,
                onOpenSettings = { navigateToRoute(AppRoutes.CONFIGURACION) },
                onOpenInfo = { showInfoSheet = true },
                contentPadding = if (useNavRail) PaddingValues(0.dp) else innerPadding,
              )
            }

            composable(AppRoutes.HISTORIAL) {
              HistoryScreen(
                uiState = historyState,
                onSearchQueryChanged = historyViewModel::onSearchQueryChanged,
                onReplayItem = { item ->
                  speakViewModel.loadFromHistory(item.text, autoPlay = true)
                  navigateToRoute(AppRoutes.HABLAR)
                },
                onDeleteItem = historyViewModel::onDeleteEntry,
                onClearAll = historyViewModel::onClearAll,
                contentPadding = if (useNavRail) PaddingValues(0.dp) else innerPadding,
              )
            }

            composable(AppRoutes.CONFIGURACION) {
              SettingsScreen(
                uiState = settingsState,
                onThemeSelected = settingsViewModel::onThemeSelected,
                onVoiceGenderSelected = settingsViewModel::onVoiceGenderSelected,
                onAutoPlayOnPasteChanged = settingsViewModel::onAutoPlayOnPasteChanged,
                onCleanMarkdownChanged = settingsViewModel::onCleanMarkdownChanged,
                onPitchChanged = settingsViewModel::onPitchChanged,
                onLanguageAndVoiceSelected = settingsViewModel::onLanguageAndVoiceSelected,
                onPreviewCurrentVoice = settingsViewModel::onPreviewCurrentVoice,
                contentPadding = if (useNavRail) PaddingValues(0.dp) else innerPadding,
              )
            }
          }
        }
      }
    }

    if (showInfoSheet) {
      EngineInfoBottomSheet(onDismiss = { showInfoSheet = false })
    }
  }
}

@Composable
private fun AdaptiveSideNavRail(
  currentRoute: String,
  isPlaying: Boolean,
  onNavigate: (String) -> Unit,
) {
  val colors = AppTheme.colors
  NavigationRail(
    containerColor = colors.navSurface.copy(alpha = 0.95f),
    modifier = Modifier.fillMaxHeight().padding(top = 16.dp),
  ) {
    Spacer(modifier = Modifier.height(16.dp))
    val itemColors =
      NavigationRailItemDefaults.colors(
        selectedIconColor = colors.accent,
        selectedTextColor = colors.accent,
        indicatorColor = colors.accentContainer,
        unselectedIconColor = colors.textSecondary,
        unselectedTextColor = colors.textSecondary,
      )

    NavigationRailItem(
      selected = currentRoute == AppRoutes.HABLAR,
      onClick = { onNavigate(AppRoutes.HABLAR) },
      icon = {
        WaveformBars(
          color = if (currentRoute == AppRoutes.HABLAR) colors.accent else colors.textSecondary,
          isAnimating = currentRoute == AppRoutes.HABLAR && isPlaying,
          modifier = Modifier.size(width = 22.dp, height = 20.dp),
        )
      },
      label = { Text(stringResource(R.string.nav_speak)) },
      colors = itemColors,
    )

    NavigationRailItem(
      selected = currentRoute == AppRoutes.HISTORIAL,
      onClick = { onNavigate(AppRoutes.HISTORIAL) },
      icon = {
        Icon(
          imageVector =
            if (currentRoute == AppRoutes.HISTORIAL) Icons.Rounded.History
            else Icons.Outlined.History,
          contentDescription = stringResource(R.string.nav_history),
        )
      },
      label = { Text(stringResource(R.string.nav_history)) },
      colors = itemColors,
    )

    NavigationRailItem(
      selected = currentRoute == AppRoutes.CONFIGURACION,
      onClick = { onNavigate(AppRoutes.CONFIGURACION) },
      icon = {
        Icon(
          imageVector =
            if (currentRoute == AppRoutes.CONFIGURACION) Icons.Rounded.Settings
            else Icons.Outlined.Settings,
          contentDescription = stringResource(R.string.nav_settings),
        )
      },
      label = { Text(stringResource(R.string.nav_settings)) },
      colors = itemColors,
    )
  }
}
