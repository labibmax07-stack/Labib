package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.audio.VoicePreset
import com.example.ui.TurboUiState
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.AmberContainer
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
fun VoiceLabScreen(
  state: TurboUiState,
  onRequestMicPermission: () -> Unit,
  onSelectPreset: (VoicePreset) -> Unit,
  onChangePitch: (Float) -> Unit,
  onToggleLiveVoice: () -> Unit,
  onToggleRecording: () -> Unit,
  onTogglePlayback: () -> Unit,
  onDeleteRecording: () -> Unit,
  onToggleFloatingHud: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      SectionHeader(
        title = "Real-Time Voice Changer",
        subtitle = "Live Boy <-> Girl pitch DSP & clip deck — synced with your Floating HUD",
      )
    }

    // Platform Limitation Transparency Card
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text =
              "Voice Changer runs real-time pitch DSP to your headset or speaker (also accessible from the Floating HUD). Standard non-rooted Android does not allow apps to inject audio directly into another game's private squad mic channel.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (!state.hasMicPermission) {
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          color = AmberContainer.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, AmberCaution.copy(alpha = 0.6f)),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.size(42.dp)
                  .clip(CircleShape)
                  .background(AmberCaution.copy(alpha = 0.18f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = AmberCaution,
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Microphone Access Needed",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Grant microphone permission for Live Voice DSP & Clip recording.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
              onClick = onRequestMicPermission,
              modifier = Modifier.testTag("grant_mic_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = AmberCaution,
                  contentColor = Color(0xFF071018),
                ),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text("Allow", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
    }

    // Live Voice DSP Card
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurfaceElevated,
        border =
          BorderStroke(
            1.dp,
            if (state.isLiveVoiceActive) ElectricCyan else ObsidianOutline,
          ),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.HeadsetMic,
                contentDescription = null,
                tint = if (state.isLiveVoiceActive) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "Live Real-Time Voice Mode",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    if (state.isLiveVoiceActive) "Active: ${state.selectedVoicePreset.label} (${String.format("%.2f", state.voicePitch)}x)"
                    else "Plug in earphones to hear live pitch shift without echo",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (state.isLiveVoiceActive) ElectricCyan else TextMuted,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          VoiceAmplitudeBars(
            amplitudes = state.voiceAmplitudes,
            active = state.isLiveVoiceActive || state.isRecordingVoice || state.isPlayingVoice,
            accentColor =
              when {
                state.isRecordingVoice -> BlazeOrange
                state.isLiveVoiceActive -> ElectricCyan
                else -> EmeraldBoost
              },
            modifier = Modifier.fillMaxWidth().height(68.dp),
          )

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = {
                if (state.hasMicPermission) onToggleLiveVoice() else onRequestMicPermission()
              },
              modifier = Modifier.weight(1f).testTag("voice_live_button"),
              shape = RoundedCornerShape(16.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (state.isLiveVoiceActive) BlazeOrange else ElectricCyan,
                  contentColor = Color(0xFF071018),
                ),
            ) {
              Icon(
                imageVector =
                  if (state.isLiveVoiceActive) Icons.Rounded.Stop else Icons.Rounded.HeadsetMic,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (state.isLiveVoiceActive) "Stop Live" else "Start Live Voice",
                style = MaterialTheme.typography.labelLarge,
              )
            }

            OutlinedButton(
              onClick = onToggleFloatingHud,
              modifier = Modifier.weight(1f).testTag("voice_floating_hud_button"),
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
            ) {
              Icon(
                imageVector = Icons.Rounded.Layers,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (state.isOverlayRunning) "HUD Active" else "Open in HUD",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }
    }

    // Voice Preset Selector + Pitch Slider
    item {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = ObsidianSurfaceElevated,
        border = BorderStroke(1.dp, ObsidianOutline),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.GraphicEq,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Voice Pitch Presets",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            VoicePreset.entries.forEach { preset ->
              val selected =
                kotlin.math.abs(state.voicePitch - preset.pitch) < 0.03f &&
                  state.selectedVoicePreset == preset
              FilterChip(
                selected = selected,
                onClick = { onSelectPreset(preset) },
                label = { Text(preset.label, style = MaterialTheme.typography.labelLarge) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = DeepCyanContainer,
                    selectedLabelColor = ElectricCyan,
                  ),
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Fine Pitch Control",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${String.format("%.2f", state.voicePitch)}x",
              style = MaterialTheme.typography.labelMedium,
              color = ElectricCyan,
            )
          }
          Slider(
            value = state.voicePitch,
            onValueChange = onChangePitch,
            valueRange = 0.60f..1.80f,
            colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "0.60x Deeper (Boy)",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
            Text(
              text = "1.80x Higher (Girl)",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
        }
      }
    }

    // Clip Recorder & Playback Deck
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
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text =
                  when {
                    state.isRecordingVoice -> "Recording Voice Clip..."
                    state.isPlayingVoice ->
                      "Playing Clip at ${String.format("%.2f", state.voicePitch)}x"
                    state.hasVoiceRecording -> "Voice Clip Ready"
                    else -> "Voice Clip Recorder"
                  },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  if (state.recordingDurationMs > 0L) {
                    "Duration: ${String.format("%.1f", state.recordingDurationMs / 1000f)}s / 20.0s"
                  } else {
                    "Record & replay funny pitch-shifted clips anytime"
                  },
                style = MaterialTheme.typography.labelSmall,
                color = if (state.isRecordingVoice) BlazeOrange else TextMuted,
              )
            }

            if (state.hasVoiceRecording && !state.isRecordingVoice) {
              IconButton(onClick = onDeleteRecording) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Delete recorded voice sample",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = {
                if (state.hasMicPermission) onToggleRecording() else onRequestMicPermission()
              },
              modifier = Modifier.weight(1f).testTag("voice_record_button"),
              shape = RoundedCornerShape(16.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (state.isRecordingVoice) BlazeOrange else ObsidianSurface,
                  contentColor = if (state.isRecordingVoice) Color(0xFF071018) else ElectricCyan,
                ),
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
            ) {
              Icon(
                imageVector = if (state.isRecordingVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (state.isRecordingVoice) "Stop Rec" else "Record Clip",
                style = MaterialTheme.typography.labelLarge,
              )
            }

            OutlinedButton(
              onClick = onTogglePlayback,
              enabled = state.hasVoiceRecording && !state.isRecordingVoice,
              modifier = Modifier.weight(1f).testTag("voice_play_button"),
              shape = RoundedCornerShape(16.dp),
              border =
                BorderStroke(
                  1.dp,
                  if (state.hasVoiceRecording) EmeraldBoost else ObsidianOutline,
                ),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  contentColor = if (state.isPlayingVoice) BlazeOrange else EmeraldBoost
                ),
            ) {
              Icon(
                imageVector =
                  if (state.isPlayingVoice) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (state.isPlayingVoice) "Stop Play" else "Play Clip",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(8.dp)) }
  }
}

@Composable
private fun VoiceAmplitudeBars(
  amplitudes: List<Float>,
  active: Boolean,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = ObsidianSurface,
    border = BorderStroke(1.dp, ObsidianOutline),
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
      if (amplitudes.isEmpty()) return@Canvas
      val count = amplitudes.size
      val slotWidth = size.width / count
      val barWidth = (slotWidth * 0.55f).coerceAtLeast(3.dp.toPx())
      amplitudes.forEachIndexed { idx, amp ->
        val norm = amp.coerceIn(0.08f, 1f)
        val barHeight = size.height * norm
        val x = idx * slotWidth + (slotWidth - barWidth) / 2f
        val y = (size.height - barHeight) / 2f
        drawRoundRect(
          color = if (active) accentColor else accentColor.copy(alpha = 0.45f),
          topLeft = Offset(x, y),
          size = Size(barWidth, barHeight),
          cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
      }
    }
  }
}
