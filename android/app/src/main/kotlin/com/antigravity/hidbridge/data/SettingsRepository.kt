package com.antigravity.hidbridge.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.compose.runtime.Immutable
import com.antigravity.hidbridge.ble.HidProtocol.ControllerProfile
import com.antigravity.hidbridge.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hid_bridge_settings")

@Immutable
data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val lastDeviceAddress: String = "",
    val lastDeviceName: String = "",
    val autoReconnect: Boolean = true,
    val trackpadSensitivity: Float = 1.35f,
    val pointerAcceleration: Boolean = true,
    val scrollSpeed: Float = 1.0f,
    val naturalScroll: Boolean = false,
    val invertEdgeScroll: Boolean = false,
    val tapToClick: Boolean = true,
    val typingDelayMs: Int = 8,
    val hapticsEnabled: Boolean = true,
    val gyroSteeringEnabled: Boolean = false,
    val keepScreenAwake: Boolean = true,
    val dongleLedBrightness: Int = 36,
    val controllerProfile: ControllerProfile = ControllerProfile.GENERIC,
    val airMouseSensitivity: Float = 1.4f,
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LAST_DEVICE_ADDRESS = stringPreferencesKey("last_device_address")
        val LAST_DEVICE_NAME = stringPreferencesKey("last_device_name")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val TRACKPAD_SENSITIVITY = floatPreferencesKey("trackpad_sensitivity")
        val POINTER_ACCELERATION = booleanPreferencesKey("pointer_acceleration")
        val SCROLL_SPEED = floatPreferencesKey("scroll_speed")
        val NATURAL_SCROLL = booleanPreferencesKey("natural_scroll")
        val INVERT_EDGE_SCROLL = booleanPreferencesKey("invert_edge_scroll")
        val TAP_TO_CLICK = booleanPreferencesKey("tap_to_click")
        val TYPING_DELAY_MS = intPreferencesKey("typing_delay_ms")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val GYRO_STEERING = booleanPreferencesKey("gyro_steering")
        val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val DONGLE_LED_BRIGHTNESS = intPreferencesKey("dongle_led_brightness")
        val CONTROLLER_PROFILE = stringPreferencesKey("controller_profile")
        val AIR_MOUSE_SENSITIVITY = floatPreferencesKey("air_mouse_sensitivity")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val profileName = prefs[Keys.CONTROLLER_PROFILE] ?: ControllerProfile.GENERIC.name
        UserSettings(
            themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            lastDeviceAddress = prefs[Keys.LAST_DEVICE_ADDRESS] ?: "",
            lastDeviceName = prefs[Keys.LAST_DEVICE_NAME] ?: "",
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            trackpadSensitivity = prefs[Keys.TRACKPAD_SENSITIVITY] ?: 1.35f,
            pointerAcceleration = prefs[Keys.POINTER_ACCELERATION] ?: true,
            scrollSpeed = prefs[Keys.SCROLL_SPEED] ?: 1.0f,
            naturalScroll = prefs[Keys.NATURAL_SCROLL] ?: false,
            invertEdgeScroll = prefs[Keys.INVERT_EDGE_SCROLL] ?: false,
            tapToClick = prefs[Keys.TAP_TO_CLICK] ?: true,
            typingDelayMs = prefs[Keys.TYPING_DELAY_MS] ?: 8,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            gyroSteeringEnabled = prefs[Keys.GYRO_STEERING] ?: false,
            keepScreenAwake = prefs[Keys.KEEP_SCREEN_AWAKE] ?: true,
            dongleLedBrightness = prefs[Keys.DONGLE_LED_BRIGHTNESS] ?: 36,
            controllerProfile = runCatching { ControllerProfile.valueOf(profileName) }
                .getOrDefault(ControllerProfile.GENERIC),
            airMouseSensitivity = prefs[Keys.AIR_MOUSE_SENSITIVITY] ?: 1.4f,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = update { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setLastDevice(address: String, name: String) = update {
        it[Keys.LAST_DEVICE_ADDRESS] = address
        it[Keys.LAST_DEVICE_NAME] = name
    }

    suspend fun clearLastDevice() = update {
        it[Keys.LAST_DEVICE_ADDRESS] = ""
        it[Keys.LAST_DEVICE_NAME] = ""
    }

    suspend fun setAutoReconnect(enabled: Boolean) = update { it[Keys.AUTO_RECONNECT] = enabled }
    suspend fun setTrackpadSensitivity(value: Float) = update { it[Keys.TRACKPAD_SENSITIVITY] = value }
    suspend fun setPointerAcceleration(enabled: Boolean) = update { it[Keys.POINTER_ACCELERATION] = enabled }
    suspend fun setScrollSpeed(value: Float) = update { it[Keys.SCROLL_SPEED] = value }
    suspend fun setNaturalScroll(enabled: Boolean) = update { it[Keys.NATURAL_SCROLL] = enabled }
    suspend fun setInvertEdgeScroll(enabled: Boolean) = update { it[Keys.INVERT_EDGE_SCROLL] = enabled }
    suspend fun setTapToClick(enabled: Boolean) = update { it[Keys.TAP_TO_CLICK] = enabled }
    suspend fun setTypingDelayMs(value: Int) = update { it[Keys.TYPING_DELAY_MS] = value }
    suspend fun setHapticsEnabled(enabled: Boolean) = update { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setGyroSteeringEnabled(enabled: Boolean) = update { it[Keys.GYRO_STEERING] = enabled }
    suspend fun setKeepScreenAwake(enabled: Boolean) = update { it[Keys.KEEP_SCREEN_AWAKE] = enabled }
    suspend fun setDongleLedBrightness(value: Int) = update { it[Keys.DONGLE_LED_BRIGHTNESS] = value }
    suspend fun setControllerProfile(profile: ControllerProfile) = update { it[Keys.CONTROLLER_PROFILE] = profile.name }
    suspend fun setAirMouseSensitivity(value: Float) = update { it[Keys.AIR_MOUSE_SENSITIVITY] = value }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
