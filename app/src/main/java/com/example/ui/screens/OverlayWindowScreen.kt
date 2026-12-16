package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.OverlayAnchor
import com.example.ui.TurboUiState
import com.example.ui.components.OverlayPermissionBanner
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayWindowScreen(
  state: TurboUiState,
  onGrantOverlayPermission: () -> Unit,
  onToggleOverlay: () -> Unit,
  onSelectAnchor: (OverlayAnchor) -> Unit,
  onChangeCornerRadius: (Int) -> Unit,
  onChangeOpacity: (Float) -> Unit,
  onTogglePill: (fps: Boolean?, ping: Boolean?, temp: Boolean?, ram: Boolean?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val config = state.config
  val telemetry = state.telemetry

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      SectionHeader(
        title = "Rounded Floating HUD",
        subtitle = "Customize screen anchor location, corner roundness, opacity, and live pills",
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

    // Live Preview Box
    item {
      Surface(
        modifier = Modifier.fillMaxWidth().height(176.dp),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
      ) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.linearGradient(
                  listOf(Color(0xFF0C1324), Color(0xFF161E31), Color(0xFF120E1D))
                )
              )
              .padding(14.dp)
        ) {
          Text(
            text = "LIVE FLOATING WINDOW PREVIEW",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.align(Alignment.Center),
          )

          val previewAlignment =
            when (config.anchor) {
              OverlayAnchor.TOP_LEFT -> Alignment.TopStart
              OverlayAnchor.TOP_RIGHT -> Alignment.TopEnd
              OverlayAnchor.BOTTOM_LEFT -> Alignment.BottomStart
              OverlayAnchor.BOTTOM_RIGHT -> Alignment.BottomEnd
            }

          val pillParts = buildList {
            if (config.showFps) add("${telemetry.liveFps} FPS")
            if (config.showPing) add("${telemetry.pingMs?.let { "$it ms" } ?: "-- ms"}")
            if (config.showTemp) add("${String.format("%.1f", telemetry.batteryTempC)}°C")
            if (config.showRam) add("${telemetry.availRamMb}MB")
          }

          Surface(
            modifier = Modifier.align(previewAlignment),
            shape = RoundedCornerShape(config.cornerRadiusDp.dp),
            color = ObsidianBg.copy(alpha = config.opacity),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.8f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier.size(8.dp).clip(CircleShape).background(ElectricCyan)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  if (pillParts.isEmpty()) "TurboSpace HUD"
                  else pillParts.joinToString(" • "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }

    // Location Anchor Selector
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurfaceElevated,
        border = BorderStroke(1.dp, ObsidianOutline),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = "Initial Screen Location",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Sets the corner anchor where the floating window opens (you can also drag it anywhere).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            OverlayAnchor.entries.forEach { anchor ->
              FilterChip(
                selected = config.anchor == anchor,
                onClick = { onSelectAnchor(anchor) },
                label = { Text(anchor.label, style = MaterialTheme.typography.labelLarge) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = DeepCyanContainer,
                    selectedLabelColor = ElectricCyan,
                  ),
              )
            }
          }
        }
      }
    }

    // Geometry & Transparency
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurfaceElevated,
        border = BorderStroke(1.dp, ObsidianOutline),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Window Corner Radius",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${config.cornerRadiusDp} dp",
              style = MaterialTheme.typography.labelMedium,
              color = ElectricCyan,
            )
          }
          Slider(
            value = config.cornerRadiusDp.toFloat(),
            onValueChange = { onChangeCornerRadius(it.roundToInt()) },
            valueRange = 8f..32f,
            colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan),
          )

          Spacer(modifier = Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Window Opacity",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${(config.opacity * 100).roundToInt()}%",
              style = MaterialTheme.typography.labelMedium,
              color = ElectricCyan,
            )
          }
          Slider(
            value = config.opacity,
            onValueChange = onChangeOpacity,
            valueRange = 0.55f..1.0f,
            colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan),
          )
        }
      }
    }

    // Visible Metrics
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurfaceElevated,
        border = BorderStroke(1.dp, ObsidianOutline),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Floating HUD Telemetry Pills",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          MetricToggleRow("Live FPS Counter", config.showFps) { onTogglePill(it, null, null, null) }
          MetricToggleRow("Network Ping (ms)", config.showPing) { onTogglePill(null, it, null, null) }
          MetricToggleRow("Battery Thermal (°C)", config.showTemp) { onTogglePill(null, null, it, null) }
          MetricToggleRow("Available RAM (MB)", config.showRam) { onTogglePill(null, null, null, it) }
        }
      }
    }

    item {
      Button(
        onClick = onToggleOverlay,
        modifier = Modifier.fillMaxWidth().testTag("overlay_launch_button"),
        shape = RoundedCornerShape(18.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (state.isOverlayRunning) BlazeOrange else ElectricCyan,
            contentColor = Color(0xFF071018),
          ),
      ) {
        Icon(
          imageVector = Icons.Rounded.Layers,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (!state.hasOverlayPermission) "Grant Display Over Other Apps Permission"
            else if (state.isOverlayRunning) "Stop Floating HUD Window"
            else "Launch Rounded Floating HUD",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }

    item { Spacer(modifier = Modifier.height(8.dp)) }
  }
}

@Composable
private fun MetricToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = Color(0xFF071018),
          checkedTrackColor = ElectricCyan,
        ),
    )
  }
}
