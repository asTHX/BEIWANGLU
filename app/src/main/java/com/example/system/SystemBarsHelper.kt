package com.example.system

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.ViewParent
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Global CompositionLocal exposing whether the user enabled app-wide immersive fullscreen mode.
 * Used by dialogs, bottom sheets, and the fullscreen flip clock to keep all child Windows
 * synchronized with the Activity's immersive state without flashing system bars.
 */
val LocalImmersiveFullscreen = staticCompositionLocalOf { false }

/**
 * Callback allowing fullscreen immersive overlays (such as the Flip Clock) to register their
 * active state with MainActivity so onResume / onWindowFocusChanged / onConfigurationChanged
 * never accidentally restore status bar icons or navigation keys while the overlay is open.
 */
val LocalImmersiveClockStateSetter = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

/**
 * Single Edge-to-Edge top safe-area inset combining real-time [WindowInsets.statusBars] with
 * [WindowInsets.displayCutout].
 *
 * - When immersive mode is OFF: status bars are visible, so the union clears the full status bar.
 * - When immersive mode is ON: status bars collapse to 0dp, so the union seamlessly shrinks to
 *   the camera display cutout only — switching dynamically with zero manual boolean branching.
 */
@Composable
fun atelierTopBarWindowInsets(): WindowInsets {
    return WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
}

/**
 * Coordinated bottom inset for dialogs, editors, and bottom sheets that contain text inputs.
 * Uses [WindowInsets.navigationBars] union [WindowInsets.ime] so the container lifts cleanly above
 * the soft keyboard when open without double-adding navigation-bar height.
 */
@Composable
fun Modifier.atelierImeNavigationPadding(): Modifier {
    return this.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
}

/**
 * Walks up the [ViewParent] chain to locate the owning [DialogWindowProvider.window] for both
 * Compose [androidx.compose.ui.window.Dialog] and Material 3 [androidx.compose.material3.ModalBottomSheet].
 */
fun View.findDialogWindow(): Window? {
    var current: ViewParent? = parent
    while (current != null) {
        if (current is DialogWindowProvider) {
            return current.window
        }
        current = current.parent
    }
    return null
}

/**
 * Unwraps [ContextWrapper] chains to find the hosting [Activity].
 */
fun Context.findHostActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Unified Edge-to-Edge immersive system-bar controller.
 *
 * Always keeps [WindowCompat.setDecorFitsSystemWindows] set to `false` and ensures
 * [WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE] on every Activity, Dialog, and
 * ModalBottomSheet window so IME insets propagate reliably to Compose.
 */
fun applyImmersiveSystemBars(window: Window, enabled: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(window, false)

    val currentSoftInput = window.attributes.softInputMode
    val adjustPart = currentSoftInput and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
    if (adjustPart != WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) {
        val statePart = currentSoftInput and WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE
        @Suppress("DEPRECATION")
        window.setSoftInputMode(statePart or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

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

    val decorView = window.decorView
    val controller = WindowCompat.getInsetsController(window, decorView)
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

    val systemBarTypes = WindowInsetsCompat.Type.systemBars()
    if (enabled) {
        @Suppress("DEPRECATION")
        window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
        controller.hide(systemBarTypes)
    } else {
        @Suppress("DEPRECATION")
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        controller.show(systemBarTypes)
    }
    ViewCompat.requestApplyInsets(decorView)
}

/**
 * Applies [applyImmersiveSystemBars] immediately and schedules short follow-up passes on the
 * decorView queue for BOTH immersive ON and immersive OFF states:
 * - When ON: defeats OEM ROM bar-rebound after sheet/dialog transitions, IME dismissal, or rotation.
 * - When OFF: guarantees WindowInsets.statusBars re-dispatches to Compose immediately after a
 *   dialog/sheet dismisses and focus returns to the Activity window.
 */
fun enforceImmersiveSystemBars(
    window: Window,
    enabled: Boolean,
    currentExpectedState: () -> Boolean = { enabled }
) {
    applyImmersiveSystemBars(window, enabled)
    val decor = window.decorView
    decor.post {
        if (currentExpectedState() == enabled) {
            applyImmersiveSystemBars(window, enabled = enabled)
        }
    }
    decor.postDelayed(
        {
            if (currentExpectedState() == enabled) {
                applyImmersiveSystemBars(window, enabled = enabled)
            }
        },
        150L
    )
}

/**
 * Watches real-time IME visibility on the current Window (Activity, Dialog, or ModalBottomSheet).
 * Whenever the soft keyboard closes while immersive fullscreen mode is active, automatically
 * re-hides system bars so the status bar and bottom navigation bar never remain stuck visible.
 */
@Composable
fun SyncImmersiveOnImeHide(enabled: Boolean = LocalImmersiveFullscreen.current) {
    val view = LocalView.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val latestEnabled by rememberUpdatedState(enabled)
    val hostActivity = remember(context) { context.findHostActivity() }
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    var wasImeVisible by remember { mutableStateOf(false) }

    LaunchedEffect(imeVisible, latestEnabled) {
        if (wasImeVisible && !imeVisible && latestEnabled) {
            val targetWindow = view.findDialogWindow() ?: hostActivity?.window
            if (targetWindow != null) {
                enforceImmersiveSystemBars(targetWindow, enabled = true) { latestEnabled }
            }
        }
        wasImeVisible = imeVisible
    }
}

/**
 * Synchronizes immersive fullscreen state on any secondary Compose window — including fullscreen
 * [androidx.compose.ui.window.Dialog], [com.example.ui.components.AtelierDialog], and every
 * Material 3 [androidx.compose.material3.ModalBottomSheet].
 *
 * - On attach / composition: configures Edge-to-Edge, `SOFT_INPUT_ADJUST_RESIZE`, and hides/shows
 *   system bars on the sheet's own Window so opening a bottom sheet never pushes the status bar
 *   back over the page header.
 * - On IME dismiss: automatically re-enforces immersive bars if immersive fullscreen is enabled.
 * - On dismiss (`onDispose`): immediately re-enforces the current immersive state and dispatches
 *   fresh insets on the hosting Activity's Window.
 */
@Composable
fun SyncDialogImmersiveSystemBars(enabled: Boolean = LocalImmersiveFullscreen.current) {
    val view = LocalView.current
    val context = LocalContext.current
    val latestEnabled by rememberUpdatedState(enabled)
    val hostActivity = remember(context) { context.findHostActivity() }

    SyncImmersiveOnImeHide(enabled = latestEnabled)

    SideEffect {
        val dialogWindow = view.findDialogWindow()
        if (dialogWindow != null) {
            applyImmersiveSystemBars(dialogWindow, latestEnabled)
        }
    }

    DisposableEffect(view, latestEnabled) {
        val applyToDialogWindow = {
            view.findDialogWindow()?.let { dialogWindow ->
                enforceImmersiveSystemBars(dialogWindow, latestEnabled) { latestEnabled }
            }
        }
        applyToDialogWindow()

        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                applyToDialogWindow()
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        view.addOnAttachStateChangeListener(attachListener)

        onDispose {
            view.removeOnAttachStateChangeListener(attachListener)
            hostActivity?.window?.let { activityWindow ->
                enforceImmersiveSystemBars(activityWindow, latestEnabled) { latestEnabled }
            }
        }
    }
}
