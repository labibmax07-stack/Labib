package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.PingEndpoint
import com.example.monitor.ThermalLevel
import com.example.ui.TurboUiState
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldBoost
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoostersScreen(
  state: TurboUiState,
  onRunCoolingCheck: (Boolean?) -> Unit,
  onRunCleanBooster: () -> Unit,
  onRunPingScan: () -> Unit,
  onSelectPingEndpoint: (PingEndpoint) -> Unit,
  onOpenSystemSettings: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val telemetry = state.telemetry

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      SectionHeader(
        title = "Performance Boosters",
        subtitle = "Genuine thermal, memory, frame-rate, and network latency tools",
      )
    }

    // 1. Cooling Booster
    item {
      val thermalColor =
        when (telemetry.thermalLevel) {
          ThermalLevel.HOT -> BlazeOrange
          ThermalLevel.WARM -> AmberCaution
          else -> ElectricCyan
        }
      BoosterCard(
        title = "Cooling Booster",
        badge = "${String.format("%.1f", telemetry.batteryTempC)}°C • ${telemetry.thermalLevel.label}",
        accentColor = thermalColor,
        icon = Icons.Rounded.AcUnit,
        onSettingsClick = { onOpenSystemSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS) },
      ) {
        Text(
          text = state.coolingAdvice,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Dim App Brightness",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Battery: ${telemetry.batteryPercent}% ${if (telemetry.isCharging) "(Charging)" else "(Discharging)"}",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
          Switch(
            checked = state.config.coolingDimScreen,
            onCheckedChange = { checked -> onRunCoolingCheck(checked) },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF071018),
                checkedTrackColor = ElectricCyan,
              ),
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = { onRunCoolingCheck(null) },
          enabled = !state.isCoolingRunning,
          modifier = Modifier.fillMaxWidth().testTag("cooling_boost_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = thermalColor,
              contentColor = Color(0xFF071018),
            ),
        ) {
          Text(
            text = if (state.isCoolingRunning) "Scanning Thermals..." else "Run Thermal Check",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }

    // 2. Clean Booster
    item {
      BoosterCard(
        title = "Clean Booster",
        badge = "${telemetry.availRamMb} MB Free",
        accentColor = EmeraldBoost,
        icon = Icons.Rounded.CleaningServices,
        onSettingsClick = { onOpenSystemSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
      ) {
        val ramFraction = (telemetry.ramUsedPercent / 100f).coerceIn(0f, 1f)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "RAM Usage (${telemetry.ramUsedPercent}%)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${telemetry.availRamMb} / ${telemetry.totalRamMb} MB free",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = { ramFraction },
          modifier = Modifier.fillMaxWidth().height(8.dp),
          color = EmeraldBoost,
          trackColor = ObsidianSurface,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text =
            "Storage Available: ${String.format("%.1f", telemetry.freeStorageGb)} GB / ${String.format("%.1f", telemetry.totalStorageGb)} GB",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.lastCleanResult?.let { res ->
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "Last Clean: ${res.clearedCacheKb} KB cache freed • RAM ${res.availBeforeMb} -> ${res.availAfterMb} MB",
            style = MaterialTheme.typography.labelMedium,
            color = EmeraldBoost,
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onRunCleanBooster,
          enabled = !state.isCleaningRam,
          modifier = Modifier.fillMaxWidth().testTag("clean_boost_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = EmeraldBoost,
              contentColor = Color(0xFF071018),
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Memory,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (state.isCleaningRam) "Cleaning Cache & RAM..." else "Clean Cache & RAM",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }

    // 3. FPS Monitor
    item {
      BoosterCard(
        title = "FPS & Frame Pacing",
        badge = "${telemetry.liveFps} FPS • ${telemetry.displayRefreshHz}Hz",
        accentColor = ElectricCyan,
        icon = Icons.Rounded.Speed,
        onSettingsClick = { onOpenSystemSettings(Settings.ACTION_DISPLAY_SETTINGS) },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Frame Time: ${String.format("%.1f", telemetry.frameTimeMs)} ms",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Panel Cap: ${telemetry.displayRefreshHz} Hz",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        FpsSparkline(
          samples = state.fpsHistory,
          maxHz = telemetry.displayRefreshHz.coerceAtLeast(60),
          modifier = Modifier.fillMaxWidth().height(76.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            "Tracks live Choreographer frame delivery. Enable your highest refresh rate in Display Settings for smoother Free Fire camera sweeps.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // 4. Ping Booster & Latency Diagnostics
    item {
      BoosterCard(
        title = "Ping & Route Booster",
        badge =
          telemetry.pingMs?.let { "$it ms (${telemetry.networkLabel})" }
            ?: telemetry.networkLabel,
        accentColor = ElectricCyan,
        icon = Icons.Rounded.NetworkPing,
        onSettingsClick = { onOpenSystemSettings(Settings.ACTION_WIRELESS_SETTINGS) },
      ) {
        Text(
          text = "Select edge probe for live TCP round-trip latency & jitter check:",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          PingEndpoint.entries.forEach { endpoint ->
            val selected = state.config.selectedEndpoint == endpoint
            FilterChip(
              selected = selected,
              onClick = { onSelectPingEndpoint(endpoint) },
              label = { Text(endpoint.label, style = MaterialTheme.typography.labelSmall) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = DeepCyanContainer,
                  selectedLabelColor = ElectricCyan,
                ),
            )
          }
        }

        state.lastPingScan?.let { scan ->
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianOutline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(
                text =
                  if (scan.avgMs != null) {
                    "Avg: ${scan.avgMs} ms  •  Min: ${scan.minMs} ms  •  Max: ${scan.maxMs} ms  •  Jitter: ${scan.jitterMs} ms"
                  } else {
                    "Probe timed out. Verify Wi-Fi or mobile data connection."
                  },
                style = MaterialTheme.typography.labelMedium,
                color = if (scan.avgMs != null) ElectricCyan else BlazeOrange,
              )
              if (scan.samplesMs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "Samples: ${scan.samplesMs.joinToString(" / ") { "${it}ms" }}",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextMuted,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onRunPingScan,
          enabled = !state.isRunningPingScan,
          modifier = Modifier.fillMaxWidth().testTag("ping_scan_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = ElectricCyan,
              contentColor = Color(0xFF071018),
            ),
        ) {
          Text(
            text = if (state.isRunningPingScan) "Testing 5 Ping Probes..." else "Run Latency & Jitter Scan",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }

    item { Spacer(modifier = Modifier.height(8.dp)) }
  }
}

@Composable
private fun BoosterCard(
  title: String,
  badge: String,
  accentColor: Color,
  icon: ImageVector,
  onSettingsClick: () -> Unit,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    color = ObsidianSurfaceElevated,
    border = BorderStroke(1.dp, ObsidianOutline),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = accentColor,
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
          )
        }
        IconButton(onClick = onSettingsClick) {
          Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "Open system settings for $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      content()
    }
  }
}

@Composable
private fun FpsSparkline(
  samples: List<Int>,
  maxHz: Int,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianOutline),
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
      if (samples.size < 2) return@Canvas
      val stepX = size.width / (samples.size - 1).coerceAtLeast(1)
      val maxVal = maxHz.toFloat().coerceAtLeast(60f)

      // Subtle reference grid line
      drawLine(
        color = ObsidianOutline,
        start = Offset(0f, size.height * 0.5f),
        end = Offset(size.width, size.height * 0.5f),
        strokeWidth = 1.dp.toPx(),
      )

      val linePath = Path()
      val fillPath = Path()
      samples.forEachIndexed { idx, fps ->
        val x = idx * stepX
        val norm = (fps / maxVal).coerceIn(0f, 1f)
        val y = size.height - (norm * size.height)
        if (idx == 0) {
          linePath.moveTo(x, y)
          fillPath.moveTo(x, size.height)
          fillPath.lineTo(x, y)
        } else {
          linePath.lineTo(x, y)
          fillPath.lineTo(x, y)
        }
      }
      fillPath.lineTo((samples.size - 1) * stepX, size.height)
      fillPath.close()

      drawPath(
        path = fillPath,
        brush =
          Brush.verticalGradient(
            listOf(ElectricCyan.copy(alpha = 0.28f), Color.Transparent)
          ),
      )
      drawPath(
        path = linePath,
        color = ElectricCyan,
        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
      )
    }
  }
}
