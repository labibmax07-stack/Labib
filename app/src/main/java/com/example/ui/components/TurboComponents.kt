package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldBoost
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted

@Composable
fun SectionHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(18.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(ElectricCyan)
      )
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }
    if (!subtitle.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun TelemetryTile(
  label: String,
  value: String,
  accentColor: Color,
  icon: ImageVector,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = ObsidianSurfaceElevated,
    border = BorderStroke(1.dp, ObsidianOutline),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = accentColor,
          modifier = Modifier.size(16.dp),
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = accentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun OverlayPermissionBanner(
  hasPermission: Boolean,
  isOverlayRunning: Boolean,
  onGrantPermission: () -> Unit,
  onToggleOverlay: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val containerColor = if (hasPermission) EmeraldContainer.copy(alpha = 0.55f) else AmberContainer.copy(alpha = 0.65f)
  val borderColor = if (hasPermission) EmeraldBoost.copy(alpha = 0.5f) else AmberCaution.copy(alpha = 0.6f)
  val iconTint = if (hasPermission) EmeraldBoost else AmberCaution

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(CircleShape)
            .background(iconTint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector =
            if (hasPermission) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
          contentDescription = null,
          tint = iconTint,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text =
            if (hasPermission) "Display Over Other Apps Ready"
            else "Overlay Permission Required",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text =
            if (hasPermission) {
              if (isOverlayRunning) "Rounded floating HUD is active over your screen."
              else "Permission granted. Launch the rounded HUD anytime."
            } else {
              "Allow Display over other apps to float the rounded HUD over Free Fire."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(10.dp))
      Button(
        onClick = if (hasPermission) onToggleOverlay else onGrantPermission,
        modifier =
          Modifier.testTag(
            if (hasPermission) "toggle_hud_button" else "grant_overlay_button"
          ),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (hasPermission) ElectricCyan else AmberCaution,
            contentColor = Color(0xFF071018),
          ),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Layers,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text =
            if (!hasPermission) "Allow"
            else if (isOverlayRunning) "Stop"
            else "Launch",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}
