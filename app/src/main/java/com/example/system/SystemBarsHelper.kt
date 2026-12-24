package com.example.system

import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Global CompositionLocal exposing whether the user enabled app-wide immersive fullscreen mode.
 * Used by headers, fullscreen dialogs, and the fullscreen flip clock to coordinate safe cutout padding
 * and avoid re-showing system bars on overlay dismissal when immersive mode is enabled.
 */
val LocalImmersiveFullscreen = staticCompositionLocalOf { false }

/**
 * Callback allowing fullscreen immersive overlays (such as the Flip Clock) to register their
 * active state with MainActivity so onResume / onWindowFocusChanged / onConfigurationChanged
 * never accidentally restore status bar icons or navigation keys while the overlay is open.
 */
val LocalImmersiveClockStateSetter = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

/**
 * Configures native Android edge-to-edge display cutout handling and hides/shows system bars
 * (top status bar including notification source icons + bottom navigation/gesture bar)
 * without affecting the app's own bottom dock.
 *
 * Uses [WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE] so swiping from top
 * or bottom edges transiently reveals system bars and auto-hides them afterward.
 */
fun applyImmersiveSystemBars(window: Window, enabled: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(window, false)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val attrs = window.attributes
        if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            window.attributes = attrs
        }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val attrs = window.attributes
        if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
    }

    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

    val systemBarTypes = WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars()
    if (enabled) {
        @Suppress("DEPRECATION")
        window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
        controller.hide(systemBarTypes)
    } else {
        controller.show(systemBarTypes)
    }
}

/**
 * Applies [applyImmersiveSystemBars] immediately and, when hiding bars, schedules short follow-up
 * passes on the decorView queue to defeat OEM ROM bar-rebound after orientation or focus changes.
 */
fun enforceImmersiveSystemBars(
    window: Window,
    enabled: Boolean,
    shouldStillHide: () -> Boolean = { enabled }
) {
    applyImmersiveSystemBars(window, enabled)
    if (enabled) {
        val decor = window.decorView
        decor.post {
            if (shouldStillHide()) {
                applyImmersiveSystemBars(window, enabled = true)
            }
        }
        decor.postDelayed(
            {
                if (shouldStillHide()) {
                    applyImmersiveSystemBars(window, enabled = true)
                }
            },
            180L
        )
    }
}

/**
 * Synchronizes immersive fullscreen state on fullscreen Compose [androidx.compose.ui.window.Dialog]
 * windows (such as Settings or Rich-Text Editor) so toggling the switch takes effect immediately
 * and never causes system bars to flash back while inside a fullscreen sheet.
 */
@Composable
fun SyncDialogImmersiveSystemBars(enabled: Boolean = LocalImmersiveFullscreen.current) {
    val view = LocalView.current
    SideEffect {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
        applyImmersiveSystemBars(dialogWindow, enabled)
    }
}
