package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.VoicePreset
import com.example.audio.VoiceStudioController
import com.example.data.OverlayAnchor
import com.example.data.OverlayConfig
import com.example.data.OverlayPreferencesRepository
import com.example.data.PingEndpoint
import com.example.monitor.CleanBoosterResult
import com.example.monitor.DeviceTelemetryMonitor
import com.example.monitor.FpsTracker
import com.example.monitor.GameEntry
import com.example.monitor.PingScanResult
import com.example.monitor.TelemetrySnapshot
import com.example.service.FloatingHudService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TurboUiState(
  val hasOverlayPermission: Boolean = false,
  val hasNotificationPermission: Boolean = true,
  val isOverlayRunning: Boolean = false,
  val config: OverlayConfig = OverlayConfig(),
  val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
  val fpsHistory: List<Int> = List(20) { 60 },
  val games: List<GameEntry> = emptyList(),
  val isCleaningRam: Boolean = false,
  val lastCleanResult: CleanBoosterResult? = null,
  val isRunningPingScan: Boolean = false,
  val lastPingScan: PingScanResult? = null,
  val isCoolingRunning: Boolean = false,
  val coolingAdvice: String = "Monitor battery heat and thermal throttling status before matches.",
  val hasMicPermission: Boolean = false,
  val selectedVoicePreset: VoicePreset = VoicePreset.BOY_TO_GIRL,
  val voicePitch: Float = VoicePreset.BOY_TO_GIRL.pitch,
  val isRecordingVoice: Boolean = false,
  val isPlayingVoice: Boolean = false,
  val isLiveVoiceActive: Boolean = false,
  val hasVoiceRecording: Boolean = false,
  val recordingDurationMs: Long = 0L,
  val voiceAmplitudes: List<Float> = List(24) { 0.08f },
  val snackbarMessage: String? = null,
)

class TurboSpaceViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val repository = OverlayPreferencesRepository(appContext)

  private val _uiState = MutableStateFlow(TurboUiState())
  val uiState: StateFlow<TurboUiState> = _uiState.asStateFlow()

  private var liveFps = 60
  private var liveFrameTimeMs = 16.6f
  private var lastPingMs: Int? = null
  private var lastJitterMs = 0

  private val fpsTracker = FpsTracker { fps, frameTime ->
    liveFps = fps
    liveFrameTimeMs = frameTime
    _uiState.update { state ->
      val updatedHistory = (state.fpsHistory + fps).takeLast(24)
      state.copy(fpsHistory = updatedHistory)
    }
  }

  init {
    VoiceStudioController.syncSavedState(appContext)
    refreshPermissionsAndGames()
    observeConfig()
    observeOverlayServiceState()
    observeVoiceState()
    startTelemetryLoop()
    fpsTracker.start()
  }

  fun refreshPermissionsAndGames() {
    val canOverlay = Settings.canDrawOverlays(appContext)
    val canNotify =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    val canRecordAudio =
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val currentConfig = _uiState.value.config
    val games =
      DeviceTelemetryMonitor.queryGameEntries(
        appContext,
        currentConfig.freeFireInSpace,
        currentConfig.freeFireMaxInSpace,
      )
    _uiState.update {
      it.copy(
        hasOverlayPermission = canOverlay,
        hasNotificationPermission = canNotify,
        hasMicPermission = canRecordAudio,
        games = games,
      )
    }
  }

  private fun observeVoiceState() {
    viewModelScope.launch {
      VoiceStudioController.state.collect { vs ->
        _uiState.update {
          it.copy(
            selectedVoicePreset = vs.selectedPreset,
            voicePitch = vs.pitch,
            isLiveVoiceActive = vs.isLiveActive,
            isRecordingVoice = vs.isRecording,
            isPlayingVoice = vs.isPlaying,
            hasVoiceRecording = vs.hasRecording,
            recordingDurationMs = vs.recordingDurationMs,
            voiceAmplitudes = vs.amplitudes,
          )
        }
      }
    }
  }

  private fun observeConfig() {
    viewModelScope.launch {
      repository.configFlow.collect { config ->
        val games =
          DeviceTelemetryMonitor.queryGameEntries(
            appContext,
            config.freeFireInSpace,
            config.freeFireMaxInSpace,
          )
        _uiState.update { it.copy(config = config, games = games) }
      }
    }
  }

  private fun observeOverlayServiceState() {
    viewModelScope.launch {
      FloatingHudService.isRunning.collect { running ->
        _uiState.update { it.copy(isOverlayRunning = running) }
      }
    }
  }

  private fun startTelemetryLoop() {
    viewModelScope.launch {
      var tick = 0
      while (isActive) {
        if (tick % 3 == 0) {
          val ping = DeviceTelemetryMonitor.measureSinglePing(_uiState.value.config.selectedEndpoint)
          lastPingMs = ping
        }
        val snapshot =
          DeviceTelemetryMonitor.readSnapshot(
            appContext,
            liveFps,
            liveFrameTimeMs,
            lastPingMs,
            lastJitterMs,
          )
        _uiState.update { it.copy(telemetry = snapshot) }
        tick++
        delay(1500L)
      }
    }
  }

  fun toggleFloatingOverlay() {
    refreshPermissionsAndGames()
    if (!_uiState.value.hasOverlayPermission) {
      DeviceTelemetryMonitor.openOverlayPermissionSettings(appContext)
      emitMessage("Enable 'Display over other apps' for TurboSpace, then return.")
      return
    }
    if (_uiState.value.isOverlayRunning) {
      FloatingHudService.stop(appContext)
      emitMessage("Floating HUD window closed.")
    } else {
      FloatingHudService.start(appContext)
      emitMessage("Rounded floating HUD launched. Drag or tap the pill anytime.")
    }
  }

  fun requestOverlayPermission() {
    DeviceTelemetryMonitor.openOverlayPermissionSettings(appContext)
  }

  fun toggleGameInSpace(packageName: String, enabled: Boolean) {
    viewModelScope.launch {
      repository.setGameInSpace(packageName, enabled)
      val label = if (packageName == "com.dts.freefiremax") "Free Fire MAX" else "Free Fire"
      emitMessage(
        if (enabled) "$label added to Game Space & HUD launcher."
        else "$label removed from Game Space dock."
      )
    }
  }

  fun boostAndLaunchGame(packageName: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isCleaningRam = true) }
      val cleanRes = DeviceTelemetryMonitor.runCleanBooster(appContext)
      val ping = DeviceTelemetryMonitor.measureSinglePing(_uiState.value.config.selectedEndpoint)
      lastPingMs = ping
      repository.recordBoost(
        "Cleared ${cleanRes.clearedCacheKb} KB • ${cleanRes.availAfterMb} MB RAM free"
      )
      _uiState.update { it.copy(isCleaningRam = false, lastCleanResult = cleanRes) }

      if (_uiState.value.hasOverlayPermission && !_uiState.value.isOverlayRunning) {
        FloatingHudService.start(appContext)
      }

      val launched = DeviceTelemetryMonitor.launchGameOrStore(appContext, packageName)
      if (!launched) {
        emitMessage("Game not installed on device — opening Play Store listing.")
      }
    }
  }

  fun openGameAppSettings(packageName: String) {
    DeviceTelemetryMonitor.openAppDetailsSettings(appContext, packageName)
  }

  fun runCleanBooster() {
    viewModelScope.launch {
      _uiState.update { it.copy(isCleaningRam = true) }
      val result = DeviceTelemetryMonitor.runCleanBooster(appContext)
      val summary = "Cleared ${result.clearedCacheKb} KB cache • ${result.availAfterMb} MB RAM free"
      repository.recordBoost(summary)
      val snap =
        DeviceTelemetryMonitor.readSnapshot(
          appContext,
          liveFps,
          liveFrameTimeMs,
          lastPingMs,
          lastJitterMs,
        )
      _uiState.update {
        it.copy(
          isCleaningRam = false,
          lastCleanResult = result,
          telemetry = snap,
          snackbarMessage = summary,
        )
      }
    }
  }

  fun runCoolingCheck(toggleDim: Boolean? = null) {
    viewModelScope.launch {
      _uiState.update { it.copy(isCoolingRunning = true) }
      toggleDim?.let { repository.setCoolingDimScreen(it) }
      delay(400L)
      val snap =
        DeviceTelemetryMonitor.readSnapshot(
          appContext,
          liveFps,
          liveFrameTimeMs,
          lastPingMs,
          lastJitterMs,
        )
      val advice =
        buildString {
          append("Battery ${String.format("%.1f", snap.batteryTempC)}°C (${snap.thermalLevel.label}). ")
          if (snap.isCharging) {
            append("Unplug charger during ranked matches to lower heat. ")
          }
          if (snap.batteryTempC >= 37.5f) {
            append("Lower screen brightness & pause background downloads.")
          } else {
            append("Thermals are healthy for sustained frame pacing.")
          }
        }
      _uiState.update {
        it.copy(
          isCoolingRunning = false,
          telemetry = snap,
          coolingAdvice = advice,
          snackbarMessage = "Thermal scan complete: ${String.format("%.1f", snap.batteryTempC)}°C",
        )
      }
    }
  }

  fun runPingDiagnostics() {
    viewModelScope.launch {
      val endpoint = _uiState.value.config.selectedEndpoint
      _uiState.update { it.copy(isRunningPingScan = true) }
      val result = DeviceTelemetryMonitor.runPingScan(endpoint, count = 5)
      lastPingMs = result.avgMs
      lastJitterMs = result.jitterMs
      val snap =
        DeviceTelemetryMonitor.readSnapshot(
          appContext,
          liveFps,
          liveFrameTimeMs,
          lastPingMs,
          lastJitterMs,
        )
      _uiState.update {
        it.copy(
          isRunningPingScan = false,
          lastPingScan = result,
          telemetry = snap,
          snackbarMessage =
            if (result.avgMs != null) {
              "${endpoint.label}: ${result.avgMs} ms avg (${result.jitterMs} ms jitter)"
            } else {
              "Could not reach ${endpoint.label}. Check connection."
            },
        )
      }
    }
  }

  fun selectPingEndpoint(endpoint: PingEndpoint) {
    viewModelScope.launch {
      repository.setPingEndpoint(endpoint)
      runPingDiagnostics()
    }
  }

  fun updateCornerRadius(radiusDp: Int) {
    viewModelScope.launch { repository.updateCornerRadius(radiusDp) }
  }

  fun updateOpacity(opacity: Float) {
    viewModelScope.launch { repository.updateOpacity(opacity) }
  }

  fun updateAnchor(anchor: OverlayAnchor) {
    viewModelScope.launch { repository.updateAnchor(anchor) }
  }

  fun updatePillVisibility(
    showFps: Boolean? = null,
    showPing: Boolean? = null,
    showTemp: Boolean? = null,
    showRam: Boolean? = null,
  ) {
    viewModelScope.launch {
      repository.updatePillVisibility(showFps, showPing, showTemp, showRam)
    }
  }

  fun selectVoicePreset(preset: VoicePreset) {
    VoiceStudioController.selectPreset(preset)
  }

  fun updateVoicePitch(pitch: Float) {
    VoiceStudioController.updatePitch(pitch)
  }

  fun toggleLiveVoice() {
    VoiceStudioController.toggleLiveVoice(appContext) { msg -> emitMessage(msg) }
  }

  fun toggleVoiceRecording() {
    VoiceStudioController.toggleRecording(appContext) { msg -> emitMessage(msg) }
  }

  fun toggleVoicePlayback() {
    VoiceStudioController.togglePlayback(appContext) { msg -> emitMessage(msg) }
  }

  fun deleteVoiceRecording() {
    VoiceStudioController.deleteRecording(appContext) { msg -> emitMessage(msg) }
  }

  fun openSystemSettings(action: String) {
    DeviceTelemetryMonitor.openSystemSettings(appContext, action)
  }

  fun emitMessage(msg: String) {
    _uiState.update { it.copy(snackbarMessage = msg) }
  }

  fun clearSnackbar() {
    _uiState.update { it.copy(snackbarMessage = null) }
  }

  override fun onCleared() {
    fpsTracker.stop()
    if (!FloatingHudService.isRunning.value) {
      VoiceStudioController.stopAll()
    }
    super.onCleared()
  }
}
