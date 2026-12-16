package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.VoicePreset
import com.example.audio.VoiceStudioController
import com.example.audio.VoiceStudioState
import com.example.data.GamePackages
import com.example.data.OverlayAnchor
import com.example.data.OverlayConfig
import com.example.data.OverlayPreferencesRepository
import com.example.monitor.DeviceTelemetryMonitor
import com.example.monitor.FpsTracker
import com.example.monitor.ThermalLevel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FloatingHudService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var windowManager: WindowManager
  private lateinit var preferencesRepository: OverlayPreferencesRepository

  private var rootContainer: LinearLayout? = null
  private var layoutParams: WindowManager.LayoutParams? = null
  private var currentConfig = OverlayConfig()
  private var isExpanded = false

  private var liveFps = 60
  private var liveFrameTimeMs = 16.6f
  private var livePingMs: Int? = null
  private var liveJitterMs = 0
  private var statusMessage = "HUD Ready"

  private val fpsTracker = FpsTracker { fps, frameTime ->
    liveFps = fps
    liveFrameTimeMs = frameTime
  }

  // Dynamic UI references
  private var compactPillLayout: LinearLayout? = null
  private var expandedPanelLayout: LinearLayout? = null
  private var pillMetricsText: TextView? = null
  private var hudFpsValue: TextView? = null
  private var hudPingValue: TextView? = null
  private var hudTempValue: TextView? = null
  private var hudRamValue: TextView? = null
  private var hudFpsTile: LinearLayout? = null
  private var hudPingTile: LinearLayout? = null
  private var hudTempTile: LinearLayout? = null
  private var hudRamTile: LinearLayout? = null
  private var hudStatusText: TextView? = null
  private var launchFfButton: TextView? = null
  private var launchFfMaxButton: TextView? = null
  private var voicePresetButtons: Map<VoicePreset, TextView> = emptyMap()
  private var voiceLiveButton: TextView? = null
  private var voiceRecButton: TextView? = null
  private var voicePlayButton: TextView? = null
  private var currentVoiceState = VoiceStudioState()

  override fun onCreate() {
    super.onCreate()
    windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    preferencesRepository = OverlayPreferencesRepository(applicationContext)
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopOverlayAndSelf()
      return START_NOT_STICKY
    }

    if (!Settings.canDrawOverlays(this)) {
      stopSelf()
      return START_NOT_STICKY
    }

    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val hasMic =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
          PackageManager.PERMISSION_GRANTED
      val fgsTypes =
        if (hasMic) {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }
      val started = runCatching { startForeground(NOTIFICATION_ID, notification, fgsTypes) }
      if (started.isFailure) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
      }
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }

    if (rootContainer == null) {
      VoiceStudioController.syncSavedState(applicationContext)
      setupOverlayWindow()
      fpsTracker.start()
      observeConfigAndTelemetry()
      _isRunning.value = true
    }

    return START_STICKY
  }

  private fun setupOverlayWindow() {
    val overlayType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
      }

    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      )

    applyAnchorToParams(params, currentConfig.anchor)
    layoutParams = params

    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    val compactPill = buildCompactPill()
    val expandedPanel = buildExpandedPanel()
    expandedPanel.visibility = View.GONE

    root.addView(compactPill)
    root.addView(expandedPanel)

    compactPillLayout = compactPill
    expandedPanelLayout = expandedPanel
    rootContainer = root

    attachDragBehavior(root)
    windowManager.addView(root, params)
    applyVisualStyle()
  }

  private fun buildCompactPill(): LinearLayout {
    val pill =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        minimumHeight = dp(48)
      }

    val dot =
      View(this).apply {
        val dotDrawable =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#00E5FF"))
          }
        background = dotDrawable
        layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(8) }
      }

    val metricsLabel =
      TextView(this).apply {
        text = "60 FPS • -- ms • 32°C"
        setTextColor(Color.parseColor("#F3F6FC"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.MONOSPACE
      }
    pillMetricsText = metricsLabel

    pill.addView(dot)
    pill.addView(metricsLabel)
    return pill
  }

  private fun buildExpandedPanel(): LinearLayout {
    val panel =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(dp(268), LinearLayout.LayoutParams.WRAP_CONTENT)
      }

    // Header row
    val header =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams =
          LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          )
      }

    val title =
      TextView(this).apply {
        text = "TURBOSPACE HUD"
        setTextColor(Color.parseColor("#00E5FF"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }

    val collapseBtn =
      makeActionIconButton("—", "#A2B0CA") {
        isExpanded = false
        updateExpandedVisibility()
      }
    val closeBtn =
      makeActionIconButton("✕", "#FF5A36") {
        stopOverlayAndSelf()
      }

    header.addView(title)
    header.addView(collapseBtn)
    header.addView(closeBtn)
    panel.addView(header)

    // Telemetry 2x2 Grid
    val row1 =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(8) }
      }
    val (fpsTile, fpsVal) = makeTelemetryTile("FPS", "60", "#00E676")
    val (pingTile, pingVal) = makeTelemetryTile("PING", "-- ms", "#00E5FF")
    hudFpsTile = fpsTile
    hudFpsValue = fpsVal
    hudPingTile = pingTile
    hudPingValue = pingVal
    row1.addView(fpsTile)
    row1.addView(pingTile)
    panel.addView(row1)

    val row2 =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(6) }
      }
    val (tempTile, tempVal) = makeTelemetryTile("TEMP", "32.0°C", "#FFB300")
    val (ramTile, ramVal) = makeTelemetryTile("FREE RAM", "-- MB", "#A2B0CA")
    hudTempTile = tempTile
    hudTempValue = tempVal
    hudRamTile = ramTile
    hudRamValue = ramVal
    row2.addView(tempTile)
    row2.addView(ramTile)
    panel.addView(row2)

    // Quick Booster Row
    val boosterRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(10) }
      }

    val cleanBtn =
      makeChipButton("Clean RAM", "#003640", "#00E5FF") {
        serviceScope.launch {
          statusMessage = "Cleaning cache..."
          refreshTelemetryViews()
          val res = DeviceTelemetryMonitor.runCleanBooster(applicationContext)
          statusMessage = "Freed ${res.clearedCacheKb} KB • ${res.availAfterMb} MB free"
          refreshTelemetryViews()
        }
      }
    val pingBtn =
      makeChipButton("Ping Test", "#093622", "#00E676") {
        serviceScope.launch {
          statusMessage = "Measuring RTT..."
          refreshTelemetryViews()
          val ping = DeviceTelemetryMonitor.measureSinglePing(currentConfig.selectedEndpoint)
          livePingMs = ping
          statusMessage =
            if (ping != null) "Latency: $ping ms (${currentConfig.selectedEndpoint.label})"
            else "Network offline"
          refreshTelemetryViews()
        }
      }
    val coolBtn =
      makeChipButton("Cool Check", "#47160B", "#FF5A36") {
        val snap =
          DeviceTelemetryMonitor.readSnapshot(
            applicationContext,
            liveFps,
            liveFrameTimeMs,
            livePingMs,
            liveJitterMs,
          )
        statusMessage =
          when (snap.thermalLevel) {
            ThermalLevel.HOT -> "Hot (${snap.batteryTempC}°C): Lower brightness"
            ThermalLevel.WARM -> "Warm (${snap.batteryTempC}°C): Unplug charger"
            else -> "Cool (${snap.batteryTempC}°C): Optimal thermals"
          }
        refreshTelemetryViews()
      }

    boosterRow.addView(cleanBtn)
    boosterRow.addView(pingBtn)
    boosterRow.addView(coolBtn)
    panel.addView(boosterRow)

    // Quick Launch Game Space Dock
    val launchLabel =
      TextView(this).apply {
        text = "GAME SPACE LAUNCHER"
        setTextColor(Color.parseColor("#6B7B99"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(10) }
      }
    panel.addView(launchLabel)

    val launchRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(6) }
      }

    val ffBtn =
      makeChipButton("Free Fire", "#1A2233", "#FF5A36") {
        val launched = DeviceTelemetryMonitor.launchGameOrStore(applicationContext, GamePackages.FREE_FIRE)
        statusMessage = if (launched) "Launching Free Fire..." else "Opening Play Store..."
        isExpanded = false
        updateExpandedVisibility()
      }
    val ffMaxBtn =
      makeChipButton("Free Fire MAX", "#1A2233", "#00E5FF") {
        val launched =
          DeviceTelemetryMonitor.launchGameOrStore(applicationContext, GamePackages.FREE_FIRE_MAX)
        statusMessage = if (launched) "Launching Free Fire MAX..." else "Opening Play Store..."
        isExpanded = false
        updateExpandedVisibility()
      }

    launchFfButton = ffBtn
    launchFfMaxButton = ffMaxBtn
    launchRow.addView(ffBtn)
    launchRow.addView(ffMaxBtn)
    panel.addView(launchRow)

    // Voice Changer Section inside Floating HUD
    val voiceLabel =
      TextView(this).apply {
        text = "VOICE CHANGER (HEADSET / SPEAKER)"
        setTextColor(Color.parseColor("#6B7B99"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(10) }
      }
    panel.addView(voiceLabel)

    val presetRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(6) }
      }
    val presetBtns = mutableMapOf<VoicePreset, TextView>()
    VoicePreset.entries.forEach { preset ->
      val btn =
        makeChipButton(preset.shortLabel, "#182032", "#A2B0CA") {
          VoiceStudioController.selectPreset(preset)
          statusMessage = "Voice preset: ${preset.label} (${String.format("%.2f", preset.pitch)}x)"
          refreshVoiceViews()
          refreshTelemetryViews()
        }
      presetBtns[preset] = btn
      presetRow.addView(btn)
    }
    voicePresetButtons = presetBtns
    panel.addView(presetRow)

    val voiceActionRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(6) }
      }

    val liveBtn =
      makeChipButton("Live Mic", "#003640", "#00E5FF") {
        if (!hasMicPermission()) {
          openVoiceLabForPermission()
        } else {
          VoiceStudioController.toggleLiveVoice(applicationContext) { msg ->
            statusMessage = msg
            refreshTelemetryViews()
          }
        }
      }
    val recBtn =
      makeChipButton("Rec Clip", "#182032", "#FF5A36") {
        if (!hasMicPermission()) {
          openVoiceLabForPermission()
        } else {
          VoiceStudioController.toggleRecording(applicationContext) { msg ->
            statusMessage = msg
            refreshTelemetryViews()
          }
        }
      }
    val playBtn =
      makeChipButton("Play Clip", "#093622", "#00E676") {
        VoiceStudioController.togglePlayback(applicationContext) { msg ->
          statusMessage = msg
          refreshTelemetryViews()
        }
      }

    voiceLiveButton = liveBtn
    voiceRecButton = recBtn
    voicePlayButton = playBtn
    voiceActionRow.addView(liveBtn)
    voiceActionRow.addView(recBtn)
    voiceActionRow.addView(playBtn)
    panel.addView(voiceActionRow)

    val status =
      TextView(this).apply {
        text = statusMessage
        setTextColor(Color.parseColor("#A2B0CA"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        layoutParams =
          LinearLayout.LayoutParams(
              LinearLayout.LayoutParams.MATCH_PARENT,
              LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            .apply { topMargin = dp(8) }
      }
    hudStatusText = status
    panel.addView(status)

    return panel
  }

  private fun makeActionIconButton(symbol: String, hexColor: String, onClick: () -> Unit): TextView {
    return TextView(this).apply {
      text = symbol
      setTextColor(Color.parseColor(hexColor))
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
      typeface = Typeface.DEFAULT_BOLD
      gravity = Gravity.CENTER
      minimumWidth = dp(48)
      minimumHeight = dp(48)
      setOnClickListener { onClick() }
    }
  }

  private fun makeTelemetryTile(
    label: String,
    initialValue: String,
    accentHex: String,
  ): Pair<LinearLayout, TextView> {
    val tile =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background =
          GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor("#182032"))
          }
        layoutParams =
          LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(4)
          }
      }
    val title =
      TextView(this).apply {
        text = label
        setTextColor(Color.parseColor("#6B7B99"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.DEFAULT_BOLD
      }
    val value =
      TextView(this).apply {
        text = initialValue
        setTextColor(Color.parseColor(accentHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.MONOSPACE
      }
    tile.addView(title)
    tile.addView(value)
    return tile to value
  }

  private fun makeChipButton(
    label: String,
    bgHex: String,
    textHex: String,
    onClick: () -> Unit,
  ): TextView {
    return TextView(this).apply {
      text = label
      setTextColor(Color.parseColor(textHex))
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
      typeface = Typeface.DEFAULT_BOLD
      gravity = Gravity.CENTER
      minimumHeight = dp(48)
      setPadding(dp(8), dp(8), dp(8), dp(8))
      background =
        GradientDrawable().apply {
          cornerRadius = dp(12).toFloat()
          setColor(Color.parseColor(bgHex))
        }
      layoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
          marginEnd = dp(4)
        }
      setOnClickListener { onClick() }
    }
  }

  private fun attachDragBehavior(targetView: View) {
    var initialX = 0
    var initialY = 0
    var touchStartX = 0f
    var touchStartY = 0f
    var dragged = false

    targetView.setOnTouchListener { _, event ->
      val params = layoutParams ?: return@setOnTouchListener false
      when (event.action) {
        MotionEvent.ACTION_DOWN -> {
          initialX = params.x
          initialY = params.y
          touchStartX = event.rawX
          touchStartY = event.rawY
          dragged = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = (event.rawX - touchStartX).roundToInt()
          val dy = (event.rawY - touchStartY).roundToInt()
          if (abs(dx) > 10 || abs(dy) > 10) dragged = true

          val isRightAnchored =
            (params.gravity and Gravity.END) == Gravity.END ||
              (params.gravity and Gravity.RIGHT) == Gravity.RIGHT
          val isBottomAnchored = (params.gravity and Gravity.BOTTOM) == Gravity.BOTTOM

          params.x = if (isRightAnchored) initialX - dx else initialX + dx
          params.y = if (isBottomAnchored) initialY - dy else initialY + dy
          runCatching { windowManager.updateViewLayout(targetView, params) }
          true
        }
        MotionEvent.ACTION_UP -> {
          if (!dragged && !isExpanded) {
            isExpanded = true
            updateExpandedVisibility()
          }
          true
        }
        else -> false
      }
    }
  }

  private fun observeConfigAndTelemetry() {
    serviceScope.launch {
      preferencesRepository.configFlow.collect { config ->
        val anchorChanged = config.anchor != currentConfig.anchor
        currentConfig = config
        applyVisualStyle()
        if (anchorChanged) {
          layoutParams?.let { params ->
            applyAnchorToParams(params, config.anchor)
            rootContainer?.let { view ->
              runCatching { windowManager.updateViewLayout(view, params) }
            }
          }
        }
        refreshTelemetryViews()
      }
    }

    serviceScope.launch {
      VoiceStudioController.state.collect { voiceState ->
        currentVoiceState = voiceState
        refreshVoiceViews()
        refreshTelemetryViews()
      }
    }

    serviceScope.launch {
      var tick = 0
      while (isActive) {
        if (tick % 2 == 0) {
          livePingMs = DeviceTelemetryMonitor.measureSinglePing(currentConfig.selectedEndpoint)
        }
        refreshTelemetryViews()
        tick++
        delay(2000L)
      }
    }
  }

  private fun hasMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED

  private fun openVoiceLabForPermission() {
    statusMessage = "Allow Microphone permission in Voice Lab..."
    refreshTelemetryViews()
    val intent =
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        putExtra(EXTRA_OPEN_VOICE_LAB, true)
      }
    startActivity(intent)
  }

  private fun refreshVoiceViews() {
    voicePresetButtons.forEach { (preset, btn) ->
      val selected = currentVoiceState.selectedPreset == preset
      btn.setTextColor(Color.parseColor(if (selected) "#00E5FF" else "#A2B0CA"))
      btn.background =
        GradientDrawable().apply {
          cornerRadius = dp(10).toFloat()
          setColor(Color.parseColor(if (selected) "#003640" else "#182032"))
          if (selected) setStroke(dp(1), Color.parseColor("#00E5FF"))
        }
    }

    voiceLiveButton?.let { btn ->
      val active = currentVoiceState.isLiveActive
      btn.text = if (active) "Live: ON" else "Live Mic"
      btn.setTextColor(Color.parseColor(if (active) "#071018" else "#00E5FF"))
      btn.background =
        GradientDrawable().apply {
          cornerRadius = dp(12).toFloat()
          setColor(Color.parseColor(if (active) "#00E5FF" else "#003640"))
        }
    }

    voiceRecButton?.let { btn ->
      val rec = currentVoiceState.isRecording
      btn.text = if (rec) "Stop Rec" else "Rec Clip"
      btn.setTextColor(Color.parseColor(if (rec) "#071018" else "#FF5A36"))
      btn.background =
        GradientDrawable().apply {
          cornerRadius = dp(12).toFloat()
          setColor(Color.parseColor(if (rec) "#FF5A36" else "#182032"))
        }
    }

    voicePlayButton?.let { btn ->
      val playing = currentVoiceState.isPlaying
      btn.text = if (playing) "Stop Play" else "Play Clip"
      btn.alpha = if (currentVoiceState.hasRecording || playing) 1.0f else 0.45f
      btn.setTextColor(Color.parseColor(if (playing) "#071018" else "#00E676"))
      btn.background =
        GradientDrawable().apply {
          cornerRadius = dp(12).toFloat()
          setColor(Color.parseColor(if (playing) "#00E676" else "#093622"))
        }
    }
  }

  private fun refreshTelemetryViews() {
    val snap =
      DeviceTelemetryMonitor.readSnapshot(
        applicationContext,
        liveFps,
        liveFrameTimeMs,
        livePingMs,
        liveJitterMs,
      )

    val parts = buildList {
      if (currentConfig.showFps) add("${snap.liveFps} FPS")
      if (currentConfig.showPing) add("${snap.pingMs?.let { "$it ms" } ?: "-- ms"}")
      if (currentConfig.showTemp) add("${String.format("%.1f", snap.batteryTempC)}°C")
      if (currentConfig.showRam) add("${snap.availRamMb}MB")
      if (currentVoiceState.isLiveActive) add("VOX:${currentVoiceState.selectedPreset.shortLabel}")
    }
    pillMetricsText?.text = if (parts.isEmpty()) "HUD" else parts.joinToString(" • ")

    hudFpsTile?.visibility = if (currentConfig.showFps) View.VISIBLE else View.GONE
    hudPingTile?.visibility = if (currentConfig.showPing) View.VISIBLE else View.GONE
    hudTempTile?.visibility = if (currentConfig.showTemp) View.VISIBLE else View.GONE
    hudRamTile?.visibility = if (currentConfig.showRam) View.VISIBLE else View.GONE

    hudFpsValue?.text = "${snap.liveFps} (${snap.displayRefreshHz}Hz)"
    hudPingValue?.text = snap.pingMs?.let { "$it ms" } ?: "Offline"
    hudTempValue?.text = "${String.format("%.1f", snap.batteryTempC)}°C"
    hudRamValue?.text = "${snap.availRamMb} MB"
    hudStatusText?.text = statusMessage

    launchFfButton?.visibility = if (currentConfig.freeFireInSpace) View.VISIBLE else View.GONE
    launchFfMaxButton?.visibility = if (currentConfig.freeFireMaxInSpace) View.VISIBLE else View.GONE
  }

  private fun applyVisualStyle() {
    val alphaByte = (currentConfig.opacity * 255).roundToInt().coerceIn(130, 255)
    val radiusPx = dp(currentConfig.cornerRadiusDp).toFloat()

    val bgColor = Color.argb(alphaByte, 14, 20, 34)
    val strokeColor = Color.argb(200, 0, 229, 255)

    compactPillLayout?.background =
      GradientDrawable().apply {
        cornerRadius = radiusPx
        setColor(bgColor)
        setStroke(dp(1), strokeColor)
      }
    expandedPanelLayout?.background =
      GradientDrawable().apply {
        cornerRadius = radiusPx
        setColor(bgColor)
        setStroke(dp(1), strokeColor)
      }
  }

  private fun updateExpandedVisibility() {
    compactPillLayout?.visibility = if (isExpanded) View.GONE else View.VISIBLE
    expandedPanelLayout?.visibility = if (isExpanded) View.VISIBLE else View.GONE
  }

  private fun applyAnchorToParams(params: WindowManager.LayoutParams, anchor: OverlayAnchor) {
    params.gravity =
      when (anchor) {
        OverlayAnchor.TOP_LEFT -> Gravity.TOP or Gravity.START
        OverlayAnchor.TOP_RIGHT -> Gravity.TOP or Gravity.END
        OverlayAnchor.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.START
        OverlayAnchor.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
      }
    params.x = dp(16)
    params.y = dp(64)
  }

  private fun stopOverlayAndSelf() {
    VoiceStudioController.stopAll()
    fpsTracker.stop()
    rootContainer?.let { view ->
      runCatching { windowManager.removeView(view) }
      rootContainer = null
    }
    _isRunning.value = false
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    VoiceStudioController.stopAll()
    fpsTracker.stop()
    rootContainer?.let { view ->
      runCatching { windowManager.removeView(view) }
      rootContainer = null
    }
    _isRunning.value = false
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.overlay_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.overlay_channel_desc)
          setShowBadge(false)
        }
      val nm = getSystemService(NotificationManager::class.java)
      nm.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, FloatingHudService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_hud_notif)
      .setContentTitle(getString(R.string.overlay_notif_title))
      .setContentText(getString(R.string.overlay_notif_text))
      .setContentIntent(openIntent)
      .setOngoing(true)
      .addAction(0, getString(R.string.overlay_action_stop), stopIntent)
      .build()
  }

  private fun dp(value: Int): Int =
    TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
      )
      .roundToInt()

  companion object {
    const val CHANNEL_ID = "turbospace_hud_channel"
    const val NOTIFICATION_ID = 4041
    const val ACTION_START = "com.example.action.START_HUD"
    const val ACTION_STOP = "com.example.action.STOP_HUD"
    const val EXTRA_OPEN_VOICE_LAB = "open_voice_lab"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context) {
      val intent = Intent(context, FloatingHudService::class.java).apply { action = ACTION_START }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun stop(context: Context) {
      val intent = Intent(context, FloatingHudService::class.java).apply { action = ACTION_STOP }
      context.startService(intent)
    }
  }
}
