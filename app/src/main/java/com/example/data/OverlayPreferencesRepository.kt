package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.turboDataStore: DataStore<Preferences> by preferencesDataStore(name = "turbospace_prefs")

enum class OverlayAnchor(val label: String) {
  TOP_LEFT("Top Left"),
  TOP_RIGHT("Top Right"),
  BOTTOM_LEFT("Bottom Left"),
  BOTTOM_RIGHT("Bottom Right"),
}

enum class PingEndpoint(val label: String, val host: String, val port: Int) {
  CLOUDFLARE("Cloudflare Edge", "1.1.1.1", 443),
  GOOGLE_DNS("Google DNS", "8.8.8.8", 53),
  QUAD9("Quad9 Edge", "9.9.9.9", 443),
  OPENDNS("OpenDNS", "208.67.222.222", 53),
}

data class OverlayConfig(
  val cornerRadiusDp: Int = 24,
  val opacity: Float = 0.92f,
  val anchor: OverlayAnchor = OverlayAnchor.TOP_RIGHT,
  val showFps: Boolean = true,
  val showPing: Boolean = true,
  val showTemp: Boolean = true,
  val showRam: Boolean = true,
  val freeFireInSpace: Boolean = true,
  val freeFireMaxInSpace: Boolean = true,
  val coolingDimScreen: Boolean = false,
  val selectedEndpoint: PingEndpoint = PingEndpoint.CLOUDFLARE,
  val lastBoostSummary: String = "",
  val lastBoostTimestamp: Long = 0L,
)

class OverlayPreferencesRepository(private val context: Context) {
  private object Keys {
    val CORNER_RADIUS = intPreferencesKey("overlay_corner_radius")
    val OPACITY = floatPreferencesKey("overlay_opacity")
    val ANCHOR = stringPreferencesKey("overlay_anchor")
    val SHOW_FPS = booleanPreferencesKey("show_fps")
    val SHOW_PING = booleanPreferencesKey("show_ping")
    val SHOW_TEMP = booleanPreferencesKey("show_temp")
    val SHOW_RAM = booleanPreferencesKey("show_ram")
    val FF_IN_SPACE = booleanPreferencesKey("ff_in_space")
    val FF_MAX_IN_SPACE = booleanPreferencesKey("ff_max_in_space")
    val COOLING_DIM = booleanPreferencesKey("cooling_dim")
    val PING_ENDPOINT = stringPreferencesKey("ping_endpoint")
    val LAST_BOOST_SUMMARY = stringPreferencesKey("last_boost_summary")
    val LAST_BOOST_TS = longPreferencesKey("last_boost_ts")
  }

  val configFlow: Flow<OverlayConfig> =
    context.turboDataStore.data.map { prefs ->
      OverlayConfig(
        cornerRadiusDp = prefs[Keys.CORNER_RADIUS] ?: 24,
        opacity = prefs[Keys.OPACITY] ?: 0.92f,
        anchor =
          prefs[Keys.ANCHOR]?.let { name ->
            OverlayAnchor.entries.firstOrNull { it.name == name }
          } ?: OverlayAnchor.TOP_RIGHT,
        showFps = prefs[Keys.SHOW_FPS] ?: true,
        showPing = prefs[Keys.SHOW_PING] ?: true,
        showTemp = prefs[Keys.SHOW_TEMP] ?: true,
        showRam = prefs[Keys.SHOW_RAM] ?: true,
        freeFireInSpace = prefs[Keys.FF_IN_SPACE] ?: true,
        freeFireMaxInSpace = prefs[Keys.FF_MAX_IN_SPACE] ?: true,
        coolingDimScreen = prefs[Keys.COOLING_DIM] ?: false,
        selectedEndpoint =
          prefs[Keys.PING_ENDPOINT]?.let { name ->
            PingEndpoint.entries.firstOrNull { it.name == name }
          } ?: PingEndpoint.CLOUDFLARE,
        lastBoostSummary = prefs[Keys.LAST_BOOST_SUMMARY] ?: "",
        lastBoostTimestamp = prefs[Keys.LAST_BOOST_TS] ?: 0L,
      )
    }

  suspend fun updateCornerRadius(radiusDp: Int) {
    context.turboDataStore.edit { it[Keys.CORNER_RADIUS] = radiusDp.coerceIn(8, 32) }
  }

  suspend fun updateOpacity(opacity: Float) {
    context.turboDataStore.edit { it[Keys.OPACITY] = opacity.coerceIn(0.55f, 1.0f) }
  }

  suspend fun updateAnchor(anchor: OverlayAnchor) {
    context.turboDataStore.edit { it[Keys.ANCHOR] = anchor.name }
  }

  suspend fun updatePillVisibility(
    showFps: Boolean? = null,
    showPing: Boolean? = null,
    showTemp: Boolean? = null,
    showRam: Boolean? = null,
  ) {
    context.turboDataStore.edit { prefs ->
      showFps?.let { prefs[Keys.SHOW_FPS] = it }
      showPing?.let { prefs[Keys.SHOW_PING] = it }
      showTemp?.let { prefs[Keys.SHOW_TEMP] = it }
      showRam?.let { prefs[Keys.SHOW_RAM] = it }
    }
  }

  suspend fun setGameInSpace(packageName: String, enabled: Boolean) {
    context.turboDataStore.edit { prefs ->
      when (packageName) {
        GamePackages.FREE_FIRE -> prefs[Keys.FF_IN_SPACE] = enabled
        GamePackages.FREE_FIRE_MAX -> prefs[Keys.FF_MAX_IN_SPACE] = enabled
      }
    }
  }

  suspend fun setCoolingDimScreen(enabled: Boolean) {
    context.turboDataStore.edit { it[Keys.COOLING_DIM] = enabled }
  }

  suspend fun setPingEndpoint(endpoint: PingEndpoint) {
    context.turboDataStore.edit { it[Keys.PING_ENDPOINT] = endpoint.name }
  }

  suspend fun recordBoost(summary: String) {
    context.turboDataStore.edit {
      it[Keys.LAST_BOOST_SUMMARY] = summary
      it[Keys.LAST_BOOST_TS] = System.currentTimeMillis()
    }
  }
}

object GamePackages {
  const val FREE_FIRE = "com.dts.freefireth"
  const val FREE_FIRE_MAX = "com.dts.freefiremax"
}
