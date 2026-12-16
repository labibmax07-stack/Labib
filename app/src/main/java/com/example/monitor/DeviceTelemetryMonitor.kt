package com.example.monitor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.view.Choreographer
import android.view.Display
import com.example.data.GamePackages
import com.example.data.PingEndpoint
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ThermalLevel(val label: String) {
  COOL("Cool"),
  NORMAL("Nominal"),
  WARM("Warm"),
  HOT("Throttling Risk"),
}

data class TelemetrySnapshot(
  val batteryTempC: Float = 32.0f,
  val batteryPercent: Int = 80,
  val isCharging: Boolean = false,
  val thermalLevel: ThermalLevel = ThermalLevel.NORMAL,
  val availRamMb: Long = 0L,
  val totalRamMb: Long = 0L,
  val ramUsedPercent: Int = 0,
  val freeStorageGb: Float = 0f,
  val totalStorageGb: Float = 0f,
  val displayRefreshHz: Int = 60,
  val liveFps: Int = 60,
  val frameTimeMs: Float = 16.6f,
  val pingMs: Int? = null,
  val jitterMs: Int = 0,
  val networkLabel: String = "Checking...",
  val isOnline: Boolean = false,
)

data class CleanBoosterResult(
  val clearedCacheKb: Long,
  val availBeforeMb: Long,
  val availAfterMb: Long,
)

data class PingScanResult(
  val endpoint: PingEndpoint,
  val samplesMs: List<Int>,
  val avgMs: Int?,
  val minMs: Int?,
  val maxMs: Int?,
  val jitterMs: Int,
)

data class GameEntry(
  val packageName: String,
  val displayName: String,
  val subtitle: String,
  val isInstalled: Boolean,
  val versionName: String?,
  val inGameSpace: Boolean,
)

class FpsTracker(private val onFpsUpdated: (fps: Int, frameTimeMs: Float) -> Unit) :
  Choreographer.FrameCallback {
  private var running = false
  private var frameCount = 0
  private var windowStartNs = 0L
  private var lastFrameNs = 0L
  private var totalFrameDeltaNs = 0L

  fun start() {
    if (running) return
    running = true
    frameCount = 0
    windowStartNs = 0L
    lastFrameNs = 0L
    totalFrameDeltaNs = 0L
    Choreographer.getInstance().postFrameCallback(this)
  }

  fun stop() {
    if (!running) return
    running = false
    Choreographer.getInstance().removeFrameCallback(this)
  }

  override fun doFrame(frameTimeNanos: Long) {
    if (!running) return
    if (windowStartNs == 0L) {
      windowStartNs = frameTimeNanos
      lastFrameNs = frameTimeNanos
    } else {
      frameCount++
      totalFrameDeltaNs += (frameTimeNanos - lastFrameNs)
      lastFrameNs = frameTimeNanos
      val elapsedNs = frameTimeNanos - windowStartNs
      if (elapsedNs >= 500_000_000L && frameCount > 0) {
        val fps = ((frameCount * 1_000_000_000.0) / elapsedNs).roundToInt().coerceAtLeast(1)
        val avgFrameMs = (totalFrameDeltaNs.toFloat() / frameCount) / 1_000_000f
        onFpsUpdated(fps, avgFrameMs)
        frameCount = 0
        totalFrameDeltaNs = 0L
        windowStartNs = frameTimeNanos
      }
    }
    Choreographer.getInstance().postFrameCallback(this)
  }
}

object DeviceTelemetryMonitor {

  fun readSnapshot(
    context: Context,
    liveFps: Int,
    frameTimeMs: Float,
    lastPingMs: Int?,
    lastJitterMs: Int,
  ): TelemetrySnapshot {
    val batteryIntent =
      context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320
    val batteryTempC = tempRaw / 10f
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val batteryPercent = if (level >= 0 && scale > 0) (level * 100) / scale else 100
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging =
      status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL

    val thermalLevel = resolveThermalLevel(context, batteryTempC)

    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memInfo)
    val availRamMb = memInfo.availMem / (1024L * 1024L)
    val totalRamMb = memInfo.totalMem / (1024L * 1024L)
    val ramUsedPercent =
      if (totalRamMb > 0L) {
        (((totalRamMb - availRamMb).toFloat() / totalRamMb.toFloat()) * 100f).roundToInt()
      } else 0

    val statFs = StatFs(Environment.getDataDirectory().path)
    val freeStorageGb = (statFs.availableBytes.toFloat() / (1024f * 1024f * 1024f))
    val totalStorageGb = (statFs.totalBytes.toFloat() / (1024f * 1024f * 1024f))

    val displayHz = readDisplayRefreshRate(context)
    val (online, netLabel) = readNetworkInfo(context)

    return TelemetrySnapshot(
      batteryTempC = batteryTempC,
      batteryPercent = batteryPercent,
      isCharging = isCharging,
      thermalLevel = thermalLevel,
      availRamMb = availRamMb,
      totalRamMb = totalRamMb,
      ramUsedPercent = ramUsedPercent.coerceIn(0, 100),
      freeStorageGb = freeStorageGb,
      totalStorageGb = totalStorageGb,
      displayRefreshHz = displayHz,
      liveFps = liveFps.coerceIn(1, displayHz.coerceAtLeast(60)),
      frameTimeMs = frameTimeMs,
      pingMs = lastPingMs,
      jitterMs = lastJitterMs,
      networkLabel = netLabel,
      isOnline = online,
    )
  }

  private fun resolveThermalLevel(context: Context, batteryTempC: Float): ThermalLevel {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
      when (powerManager.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_SEVERE,
        PowerManager.THERMAL_STATUS_CRITICAL,
        PowerManager.THERMAL_STATUS_EMERGENCY,
        PowerManager.THERMAL_STATUS_SHUTDOWN -> return ThermalLevel.HOT
        PowerManager.THERMAL_STATUS_MODERATE -> return ThermalLevel.WARM
      }
    }
    return when {
      batteryTempC >= 42.0f -> ThermalLevel.HOT
      batteryTempC >= 37.5f -> ThermalLevel.WARM
      batteryTempC <= 32.0f -> ThermalLevel.COOL
      else -> ThermalLevel.NORMAL
    }
  }

  private fun readDisplayRefreshRate(context: Context): Int {
    val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    val display = dm.getDisplay(Display.DEFAULT_DISPLAY)
    return display?.mode?.refreshRate?.roundToInt() ?: 60
  }

  private fun readNetworkInfo(context: Context): Pair<Boolean, String> {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = cm.activeNetwork ?: return false to "Offline"
    val caps = cm.getNetworkCapabilities(network) ?: return false to "Offline"
    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val label =
      when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Connected"
      }
    return hasInternet to label
  }

  suspend fun runCleanBooster(context: Context): CleanBoosterResult =
    withContext(Dispatchers.IO) {
      val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
      val beforeInfo = ActivityManager.MemoryInfo()
      activityManager.getMemoryInfo(beforeInfo)
      val availBeforeMb = beforeInfo.availMem / (1024L * 1024L)

      val freedBytes = clearDirContents(context.cacheDir)
      context.externalCacheDir?.let { clearDirContents(it) }
      Runtime.getRuntime().gc()

      val afterInfo = ActivityManager.MemoryInfo()
      activityManager.getMemoryInfo(afterInfo)
      val availAfterMb = afterInfo.availMem / (1024L * 1024L)

      CleanBoosterResult(
        clearedCacheKb = freedBytes / 1024L,
        availBeforeMb = availBeforeMb,
        availAfterMb = availAfterMb,
      )
    }

  private fun clearDirContents(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var cleared = 0L
    dir.listFiles()?.forEach { child ->
      if (child.isDirectory) {
        cleared += clearDirContents(child)
        child.delete()
      } else {
        val len = child.length()
        if (child.delete()) cleared += len
      }
    }
    return cleared
  }

  suspend fun measureSinglePing(endpoint: PingEndpoint, timeoutMs: Int = 1500): Int? =
    withContext(Dispatchers.IO) {
      try {
        Socket().use { socket ->
          val start = System.nanoTime()
          socket.connect(InetSocketAddress(endpoint.host, endpoint.port), timeoutMs)
          val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).toInt()
          elapsedMs.coerceAtLeast(1)
        }
      } catch (_: Exception) {
        null
      }
    }

  suspend fun runPingScan(endpoint: PingEndpoint, count: Int = 5): PingScanResult =
    withContext(Dispatchers.IO) {
      val samples = mutableListOf<Int>()
      repeat(count) {
        measureSinglePing(endpoint)?.let { samples.add(it) }
      }
      if (samples.isEmpty()) {
        PingScanResult(endpoint, emptyList(), null, null, null, 0)
      } else {
        val avg = samples.average().roundToInt()
        val jitter =
          if (samples.size > 1) {
            samples.zipWithNext { a, b -> abs(a - b) }.average().roundToInt()
          } else 0
        PingScanResult(
          endpoint = endpoint,
          samplesMs = samples,
          avgMs = avg,
          minMs = samples.min(),
          maxMs = samples.max(),
          jitterMs = jitter,
        )
      }
    }

  fun queryGameEntries(
    context: Context,
    freeFireInSpace: Boolean,
    freeFireMaxInSpace: Boolean,
  ): List<GameEntry> {
    val pm = context.packageManager
    return listOf(
      buildGameEntry(
        pm = pm,
        packageName = GamePackages.FREE_FIRE,
        displayName = "Free Fire",
        subtitle = "Standard Edition • com.dts.freefireth",
        inSpace = freeFireInSpace,
      ),
      buildGameEntry(
        pm = pm,
        packageName = GamePackages.FREE_FIRE_MAX,
        displayName = "Free Fire MAX",
        subtitle = "Ultra HD Edition • com.dts.freefiremax",
        inSpace = freeFireMaxInSpace,
      ),
    )
  }

  private fun buildGameEntry(
    pm: PackageManager,
    packageName: String,
    displayName: String,
    subtitle: String,
    inSpace: Boolean,
  ): GameEntry {
    return try {
      val info =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
          @Suppress("DEPRECATION") pm.getPackageInfo(packageName, 0)
        }
      GameEntry(
        packageName = packageName,
        displayName = displayName,
        subtitle = subtitle,
        isInstalled = true,
        versionName = info.versionName,
        inGameSpace = inSpace,
      )
    } catch (_: PackageManager.NameNotFoundException) {
      GameEntry(
        packageName = packageName,
        displayName = displayName,
        subtitle = subtitle,
        isInstalled = false,
        versionName = null,
        inGameSpace = inSpace,
      )
    }
  }

  fun launchGameOrStore(context: Context, packageName: String): Boolean {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
    return if (launchIntent != null) {
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(launchIntent)
      true
    } else {
      openStoreListing(context, packageName)
      false
    }
  }

  fun openStoreListing(context: Context, packageName: String) {
    val marketIntent =
      Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    try {
      context.startActivity(marketIntent)
    } catch (_: Exception) {
      val webIntent =
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
          )
          .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      runCatching { context.startActivity(webIntent) }
    }
  }

  fun openAppDetailsSettings(context: Context, packageName: String) {
    val intent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching { context.startActivity(intent) }
  }

  fun openOverlayPermissionSettings(context: Context) {
    val intent =
      Intent(
          Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:${context.packageName}"),
        )
        .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
  }

  fun openSystemSettings(context: Context, action: String) {
    val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    runCatching { context.startActivity(intent) }
  }
}
