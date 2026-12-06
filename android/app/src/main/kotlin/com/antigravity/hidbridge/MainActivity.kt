package com.antigravity.hidbridge

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.hidbridge.ble.HidKeyCodes
import com.antigravity.hidbridge.ui.BridgeViewModel
import com.antigravity.hidbridge.ui.BridgeViewModelFactory
import com.antigravity.hidbridge.ui.navigation.BridgeDestination
import com.antigravity.hidbridge.ui.navigation.BridgeNavScaffold
import com.antigravity.hidbridge.ui.theme.S3HIDBridgeTheme
import com.antigravity.hidbridge.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    private val viewModel: BridgeViewModel by viewModels {
        val app = application as HidBridgeApplication
        BridgeViewModelFactory(app, app.bleClient, app.settingsRepository)
    }

    private var activeDestination: BridgeDestination = BridgeDestination.TRACKPAD

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val initialDest = BridgeDestination.fromShortcutExtra(intent?.getStringExtra("mode"))
        activeDestination = initialDest

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val windowSizeClass = calculateWindowSizeClass(this)
            val systemDark = isSystemInDarkTheme()
            val isDarkUi = when (uiState.settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.AMOLED -> true
            }

            DisposableEffect(isDarkUi) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkUi) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkUi) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            S3HIDBridgeTheme(
                themeMode = uiState.settings.themeMode,
                dynamicColor = uiState.settings.dynamicColor,
            ) {
                BridgeNavScaffold(
                    viewModel = viewModel,
                    initialDestination = initialDest,
                    windowSizeClass = windowSizeClass,
                    onDestinationChanged = { activeDestination = it },
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (activeDestination == BridgeDestination.REMOTE && state.volumeShutterIntercept) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                viewModel.sendConsumerTap(HidKeyCodes.CONSUMER_VOLUME_UP)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
