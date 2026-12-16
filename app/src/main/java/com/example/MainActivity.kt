package com.example

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.TurboSpaceViewModel
import com.example.ui.screens.BoostersScreen
import com.example.ui.screens.GameSpaceScreen
import com.example.ui.screens.OverlayWindowScreen
import com.example.ui.screens.VoiceLabScreen
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TurboSpaceTheme

const val ROUTE_SPACE = "game_space"
const val ROUTE_BOOSTERS = "boosters"
const val ROUTE_OVERLAY = "overlay_window"
const val ROUTE_VOICE = "voice_lab"

private data class NavDestination(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val Destinations =
  listOf(
    NavDestination(
      route = ROUTE_SPACE,
      labelRes = R.string.nav_space,
      selectedIcon = Icons.Rounded.SportsEsports,
      unselectedIcon = Icons.Outlined.SportsEsports,
      testTag = "nav_space",
    ),
    NavDestination(
      route = ROUTE_BOOSTERS,
      labelRes = R.string.nav_boosters,
      selectedIcon = Icons.Rounded.Bolt,
      unselectedIcon = Icons.Outlined.Bolt,
      testTag = "nav_boosters",
    ),
    NavDestination(
      route = ROUTE_OVERLAY,
      labelRes = R.string.nav_overlay,
      selectedIcon = Icons.Rounded.Layers,
      unselectedIcon = Icons.Outlined.Layers,
      testTag = "nav_overlay",
    ),
    NavDestination(
      route = ROUTE_VOICE,
      labelRes = R.string.nav_voice,
      selectedIcon = Icons.Rounded.GraphicEq,
      unselectedIcon = Icons.Outlined.GraphicEq,
      testTag = "nav_voice",
    ),
  )

class MainActivity : ComponentActivity() {
  private val openVoiceLabSignal = androidx.compose.runtime.mutableIntStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (intent?.getBooleanExtra(com.example.service.FloatingHudService.EXTRA_OPEN_VOICE_LAB, false) == true) {
      openVoiceLabSignal.intValue++
    }
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
    )
    setContent {
      TurboSpaceTheme {
        TurboSpaceApp(
          openVoiceLabCount = openVoiceLabSignal.intValue,
          onApplyWindowDim = { dim ->
            val attrs = window.attributes
            attrs.screenBrightness = if (dim) 0.35f else -1f
            window.attributes = attrs
          },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    if (intent.getBooleanExtra(com.example.service.FloatingHudService.EXTRA_OPEN_VOICE_LAB, false)) {
      openVoiceLabSignal.intValue++
    }
  }
}

@Composable
fun TurboSpaceApp(
  openVoiceLabCount: Int,
  onApplyWindowDim: (Boolean) -> Unit,
  viewModel: TurboSpaceViewModel = viewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_SPACE
  val snackbarHostState = remember { SnackbarHostState() }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshPermissionsAndGames()
      viewModel.toggleFloatingOverlay()
    }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshPermissionsAndGames()
      if (granted && state.isOverlayRunning) {
        com.example.service.FloatingHudService.start(navController.context)
      } else if (!granted) {
        viewModel.emitMessage("Microphone permission is required for the voice changer.")
      }
    }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionsAndGames()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(state.config.coolingDimScreen) {
    onApplyWindowDim(state.config.coolingDimScreen)
  }

  LaunchedEffect(openVoiceLabCount) {
    if (openVoiceLabCount > 0) {
      navController.navigate(ROUTE_VOICE) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }
  }

  LaunchedEffect(state.snackbarMessage) {
    val msg = state.snackbarMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearSnackbar()
    }
  }

  val handleToggleOverlay: () -> Unit = {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !state.hasNotificationPermission &&
        state.hasOverlayPermission &&
        !state.isOverlayRunning
    ) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      viewModel.toggleFloatingOverlay()
    }
  }

  val navigateToTab: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 700.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = ObsidianBg,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(containerColor = ObsidianSurface, tonalElevation = 4.dp) {
            Destinations.forEach { dest ->
              val selected = currentRoute == dest.route
              val label = stringResource(dest.labelRes)
              NavigationBarItem(
                selected = selected,
                onClick = { navigateToTab(dest.route) },
                modifier = Modifier.testTag(dest.testTag),
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = ElectricCyan,
                    selectedTextColor = ElectricCyan,
                    indicatorColor = DeepCyanContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(containerColor = ObsidianSurface) {
            Destinations.forEach { dest ->
              val selected = currentRoute == dest.route
              val label = stringResource(dest.labelRes)
              NavigationRailItem(
                selected = selected,
                onClick = { navigateToTab(dest.route) },
                modifier = Modifier.testTag(dest.testTag),
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = ElectricCyan,
                    selectedTextColor = ElectricCyan,
                    indicatorColor = DeepCyanContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
              )
            }
          }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
          NavHost(
            navController = navController,
            startDestination = ROUTE_SPACE,
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
          ) {
            composable(ROUTE_SPACE) {
              GameSpaceScreen(
                state = state,
                onGrantOverlayPermission = viewModel::requestOverlayPermission,
                onToggleOverlay = handleToggleOverlay,
                onToggleGameInSpace = viewModel::toggleGameInSpace,
                onBoostAndLaunch = viewModel::boostAndLaunchGame,
                onOpenGameSettings = viewModel::openGameAppSettings,
                onQuickClean = viewModel::runCleanBooster,
                onOpenOverlayTab = { navigateToTab(ROUTE_OVERLAY) },
              )
            }
            composable(ROUTE_BOOSTERS) {
              BoostersScreen(
                state = state,
                onRunCoolingCheck = viewModel::runCoolingCheck,
                onRunCleanBooster = viewModel::runCleanBooster,
                onRunPingScan = viewModel::runPingDiagnostics,
                onSelectPingEndpoint = viewModel::selectPingEndpoint,
                onOpenSystemSettings = viewModel::openSystemSettings,
              )
            }
            composable(ROUTE_OVERLAY) {
              OverlayWindowScreen(
                state = state,
                onGrantOverlayPermission = viewModel::requestOverlayPermission,
                onToggleOverlay = handleToggleOverlay,
                onSelectAnchor = viewModel::updateAnchor,
                onChangeCornerRadius = viewModel::updateCornerRadius,
                onChangeOpacity = viewModel::updateOpacity,
                onTogglePill = viewModel::updatePillVisibility,
              )
            }
            composable(ROUTE_VOICE) {
              VoiceLabScreen(
                state = state,
                onRequestMicPermission = {
                  micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onSelectPreset = viewModel::selectVoicePreset,
                onChangePitch = viewModel::updateVoicePitch,
                onToggleLiveVoice = viewModel::toggleLiveVoice,
                onToggleRecording = viewModel::toggleVoiceRecording,
                onTogglePlayback = viewModel::toggleVoicePlayback,
                onDeleteRecording = viewModel::deleteVoiceRecording,
                onToggleFloatingHud = handleToggleOverlay,
              )
            }
          }
        }
      }
    }
  }
}
