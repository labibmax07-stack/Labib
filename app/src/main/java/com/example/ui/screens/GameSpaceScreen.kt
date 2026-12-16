package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GamePackages
import com.example.monitor.GameEntry
import com.example.monitor.ThermalLevel
import com.example.ui.TurboUiState
import com.example.ui.components.OverlayPermissionBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryTile
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepOrangeContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldBoost
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted

@Composable
fun GameSpaceScreen(
  state: TurboUiState,
  onGrantOverlayPermission: () -> Unit,
  onToggleOverlay: () -> Unit,
  onToggleGameInSpace: (String, Boolean) -> Unit,
  onBoostAndLaunch: (String) -> Unit,
  onOpenGameSettings: (String) -> Unit,
  onQuickClean: () -> Unit,
  onOpenOverlayTab: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val telemetry = state.telemetry

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      HeroGameSpaceCard(
        state = state,
        onToggleOverlay = onToggleOverlay,
        onQuickClean = onQuickClean,
        onOpenOverlayTab = onOpenOverlayTab,
      )
    }

    item {
      OverlayPermissionBanner(
        hasPermission = state.hasOverlayPermission,
        isOverlayRunning = state.isOverlayRunning,
        onGrantPermission = onGrantOverlayPermission,
        onToggleOverlay = onToggleOverlay,
      )
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
          title = "Live Telemetry",
          subtitle = "Real-time hardware, thermal, frame pacing, and network ping",
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryTile(
            label = "LIVE FPS",
            value = "${telemetry.liveFps} / ${telemetry.displayRefreshHz}Hz",
            accentColor = EmeraldBoost,
            icon = Icons.Rounded.Speed,
            modifier = Modifier.weight(1f),
          )
          TelemetryTile(
            label = "PING",
            value = telemetry.pingMs?.let { "$it ms" } ?: "-- ms",
            accentColor = ElectricCyan,
            icon = Icons.Rounded.NetworkPing,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val tempColor =
            when (telemetry.thermalLevel) {
              ThermalLevel.HOT -> BlazeOrange
              ThermalLevel.WARM -> AmberCaution
              else -> EmeraldBoost
            }
          TelemetryTile(
            label = "THERMAL",
            value = "${String.format("%.1f", telemetry.batteryTempC)}°C",
            accentColor = tempColor,
            icon = Icons.Rounded.Thermostat,
            modifier = Modifier.weight(1f),
          )
          TelemetryTile(
            label = "FREE RAM",
            value = "${telemetry.availRamMb} MB",
            accentColor = MaterialTheme.colorScheme.onSurface,
            icon = Icons.Rounded.Memory,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    item {
      SectionHeader(
        title = "Game Space Launcher",
        subtitle = "Copy titles to your Game Space dock for one-tap boost & floating HUD launch",
      )
    }

    items(state.games, key = { it.packageName }) { game ->
      GameSpaceCard(
        game = game,
        isBoosting = state.isCleaningRam,
        onToggleInSpace = { enabled -> onToggleGameInSpace(game.packageName, enabled) },
        onBoostAndLaunch = { onBoostAndLaunch(game.packageName) },
        onOpenAppSettings = { onOpenGameSettings(game.packageName) },
      )
    }

    if (state.config.lastBoostSummary.isNotBlank()) {
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = ObsidianSurface,
          border = BorderStroke(1.dp, ObsidianOutline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Last Boost: ${state.config.lastBoostSummary}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(8.dp)) }
  }
}

@Composable
private fun HeroGameSpaceCard(
  state: TurboUiState,
  onToggleOverlay: () -> Unit,
  onQuickClean: () -> Unit,
  onOpenOverlayTab: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
    color = ObsidianSurface,
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Image(
        painter = painterResource(id = R.drawable.img_gamespace_hero),
        contentDescription = "TurboSpace tactical backdrop",
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    ObsidianBg.copy(alpha = 0.58f),
                    ObsidianBg.copy(alpha = 0.92f),
                  )
              )
            )
      )
      Column(modifier = Modifier.padding(20.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "TURBOSPACE",
              style = MaterialTheme.typography.headlineLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Mobile Game Launcher & Floating HUD",
              style = MaterialTheme.typography.bodyMedium,
              color = ElectricCyan,
            )
          }
          Surface(
            shape = RoundedCornerShape(50),
            color =
              if (state.isOverlayRunning) DeepCyanContainer
              else ObsidianSurfaceElevated.copy(alpha = 0.9f),
            border =
              BorderStroke(
                1.dp,
                if (state.isOverlayRunning) ElectricCyan else ObsidianOutline,
              ),
          ) {
            Text(
              text = if (state.isOverlayRunning) "HUD ACTIVE" else "STANDBY",
              style = MaterialTheme.typography.labelSmall,
              color = if (state.isOverlayRunning) ElectricCyan else TextMuted,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onToggleOverlay,
            modifier = Modifier.weight(1f).testTag("hero_hud_button"),
            shape = RoundedCornerShape(16.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (state.isOverlayRunning) BlazeOrange else ElectricCyan,
                contentColor = Color(0xFF071018),
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.Layers,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (state.isOverlayRunning) "Close HUD" else "Float HUD",
              style = MaterialTheme.typography.labelLarge,
            )
          }

          OutlinedButton(
            onClick = onQuickClean,
            modifier = Modifier.weight(1f).testTag("hero_quick_clean_button"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (state.isCleaningRam) "Cleaning..." else "Quick Boost",
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = onOpenOverlayTab,
          modifier = Modifier.fillMaxWidth().testTag("customize_window_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, ObsidianOutline),
          colors =
            ButtonDefaults.outlinedButtonColors(
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
        ) {
          Text(
            text =
              "Rounded Window: ${state.config.cornerRadiusDp}dp • ${state.config.anchor.label}",
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}

@Composable
private fun GameSpaceCard(
  game: GameEntry,
  isBoosting: Boolean,
  onToggleInSpace: (Boolean) -> Unit,
  onBoostAndLaunch: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  val isMax = game.packageName == GamePackages.FREE_FIRE_MAX
  val accent = if (isMax) ElectricCyan else BlazeOrange
  val accentContainer = if (isMax) DeepCyanContainer else DeepOrangeContainer
  val launchTestTag =
    if (isMax) "launch_freefiremax_button" else "launch_freefire_button"

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    color = ObsidianSurfaceElevated,
    border =
      BorderStroke(
        1.dp,
        if (game.inGameSpace) accent.copy(alpha = 0.55f) else ObsidianOutline,
      ),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(accentContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.SportsEsports,
            contentDescription = game.displayName,
            tint = accent,
            modifier = Modifier.size(26.dp),
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = game.displayName,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
              shape = RoundedCornerShape(50),
              color =
                if (game.isInstalled) EmeraldBoost.copy(alpha = 0.16f)
                else ObsidianSurface,
            ) {
              Text(
                text =
                  if (game.isInstalled) "v${game.versionName ?: "Installed"}"
                  else "Not Installed",
                style = MaterialTheme.typography.labelSmall,
                color = if (game.isInstalled) EmeraldBoost else TextMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = game.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Switch(
            checked = game.inGameSpace,
            onCheckedChange = onToggleInSpace,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF071018),
                checkedTrackColor = accent,
              ),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = if (game.inGameSpace) "Copied to Game Space" else "Add to Game Space",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        if (game.isInstalled) {
          IconButton(onClick = onOpenAppSettings) {
            Icon(
              imageVector = Icons.Rounded.SettingsApplications,
              contentDescription = "Open ${game.displayName} app info",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Button(
        onClick = onBoostAndLaunch,
        enabled = !isBoosting,
        modifier = Modifier.fillMaxWidth().testTag(launchTestTag),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = accent,
            contentColor = Color(0xFF071018),
          ),
      ) {
        Icon(
          imageVector =
            if (game.isInstalled) Icons.Rounded.PlayArrow else Icons.Rounded.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (game.isInstalled) "Boost & Launch ${game.displayName}"
            else "Get ${game.displayName} on Play Store",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}
