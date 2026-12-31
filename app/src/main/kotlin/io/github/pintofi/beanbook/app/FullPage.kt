package io.github.pintofi.beanbook.app

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled

/**
 * A screen-sized task opened from deep inside another screen: its own window, moving as the app's pages do.
 * The content closes it through `close`, which plays the page out before [onDismiss] takes it away.
 */
@Composable
internal fun FullPage(
    onDismiss: () -> Unit,
    dark: Boolean = false,
    /** What Back does. A page that stays, to ask about what would be lost, springs open again. */
    onBack: (close: () -> Unit) -> Unit = { it() },
    /** Off while [onBack] would ask rather than close. */
    leaves: Boolean = true,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    val motion = LocalMotionEnabled.current
    val dismiss by rememberUpdatedState(onDismiss)
    var shown by remember { mutableStateOf(!motion) }
    var leaving by remember { mutableStateOf(false) }
    val close = { if (motion) leaving = true else dismiss() }
    LaunchedEffect(Unit) { shown = true }
    LaunchedEffect(leaving) {
        if (leaving) {
            // Waits on the frame clock, as the page's own move does.
            animate(0f, 1f, animationSpec = tween(TRAVEL_MS.toInt())) { _, _ -> }
            dismiss()
        }
    }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            // The page layer takes Back, so that it can follow the finger.
            dismissOnBackPress = false,
        ),
    ) {
        // The window itself neither dims nor animates: the page does both.
        val view = LocalView.current
        // It is edge to edge, so its system bar icons follow the app's own surface, not the phone's theme.
        val light = !dark && MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setDimAmount(0f)
            window.setWindowAnimations(0)
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
        PageStack(
            pages = if (shown && !leaving) listOf(Unit) else emptyList(),
            onBack = { onBack(close) },
            preview = { true },
            leaves = leaves,
            base = {},
        ) { content(close) }
    }
}
