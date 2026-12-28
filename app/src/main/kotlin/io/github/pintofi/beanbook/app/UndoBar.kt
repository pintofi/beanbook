package io.github.pintofi.beanbook.app

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.ui.UndoClearance
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.app.undo.UndoController
import kotlinx.coroutines.delay

/**
 * The Undo bar: "Deleted 1 entry. Undo", over whatever screen is open.
 *
 * It rises above the controls a screen has at its foot ([UndoClearance]).
 *
 * Hosted in the shell's snackbar slot, so Material's scaffold places it above the bottom bar and
 * lifts the add button over it rather than letting either cover the other. What it offers is
 * backed by the write protocol's durable snapshot ([UndoController], invariant 8); the bar only
 * shows the offer and asks for it. It steps away after the time Android recommends for a message
 * with an action -- longer while a screen reader is on -- and the offer stays good until then.
 *
 * The outcome of an undo is said once, politely, and then cleared. Both appear and leave through
 * [RisingBar], so with animations off they are simply there and then gone.
 */
@Composable
internal fun UndoBar(clearance: UndoClearance, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Not every host is the app (a test may compose the shell on its own), and a missing
    // controller means there is nothing to offer, not an error.
    val undo = remember(context) { (context.applicationContext as? BeancountApplication)?.undo } ?: return
    UndoBar(undo, onUndone = {
        (context.applicationContext as? BeancountApplication)?.ledgerState?.reload()
    }, clearance = clearance, modifier = modifier)
}

@Composable
private fun UndoBar(undo: UndoController, onUndone: () -> Unit, clearance: UndoClearance, modifier: Modifier) {
    val offer by undo.offer.collectAsStateWithLifecycle()
    val message by undo.message.collectAsStateWithLifecycle()
    val accessibility = LocalAccessibilityManager.current
    val haptics = io.github.pintofi.beanbook.app.ui.rememberOutcomeHaptics()

    LaunchedEffect(offer) {
        val current = offer ?: return@LaunchedEffect
        // A write landed: the one buzz that says so, for the person who is not looking at the screen.
        haptics.confirm()
        val wait = accessibility?.calculateRecommendedTimeoutMillis(
            OFFER_MS,
            containsIcons = false,
            containsText = true,
            containsControls = true,
        ) ?: OFFER_MS
        delay(wait)
        // Only the offer that was shown: a newer write has replaced it and starts its own wait.
        if (undo.offer.value == current) undo.dismiss()
    }
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        val wait = accessibility?.calculateRecommendedTimeoutMillis(
            MESSAGE_MS,
            containsIcons = false,
            containsText = true,
            containsControls = false,
        ) ?: MESSAGE_MS
        delay(wait)
        undo.clearMessage()
    }

    // The slot's foot stays put while the bar is lifted inside it, so it is what the lift is measured from.
    var foot by remember { mutableFloatStateOf(0f) }
    val lift = Modifier.padding(bottom = with(LocalDensity.current) { clearance.lift(foot).toDp() })

    Column(
        modifier = modifier
            .onGloballyPositioned { foot = it.boundsInWindow().bottom }
            .padding(horizontal = Measure.gutter, vertical = Measure.snug),
        verticalArrangement = Arrangement.spacedBy(Measure.snug),
    ) {
        RisingBar(visible = offer != null, label = stringResource(R.string.undooffer)) {
            // Held while it leaves, so the words do not vanish a frame before the bar.
            val shown = lastOf(offer) ?: return@RisingBar
            val words = shown.what.replaceFirstChar { it.uppercase() } + "."
            Snackbar(
                shape = BeanbookShape.notice,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = lift.semantics { liveRegion = LiveRegionMode.Polite },
                action = {
                    TextButton(
                        onClick = { undo.undo(onUndone) },
                        modifier = Modifier.semantics { contentDescription = "Undo: ${shown.what}" },
                    ) {
                        Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inversePrimary)
                    }
                },
            ) {
                Text(words, style = MaterialTheme.typography.bodyMedium)
            }
        }
        RisingBar(visible = message != null && offer == null, label = stringResource(R.string.undomessage)) {
            val shown = lastOf(message).orEmpty()
            Snackbar(
                shape = BeanbookShape.notice,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = lift.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(shown, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** [value], or the last one there was once it is gone, for something still on its way out. */
@Composable
private fun <T : Any> lastOf(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    return last.value
}

/**
 * The bar coming up from the edge it sits on, on the control spring, and going back down.
 *
 * Its room opens beside the slide, on the calm spring, so the add button above is lifted by it rather than
 * jumping. With animations off it is simply there and then gone.
 */
@Composable
private fun RisingBar(
    visible: Boolean,
    label: String,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val animate = LocalMotionEnabled.current
    AnimatedVisibility(
        visible = visible,
        label = label,
        enter = if (animate) {
            slideInVertically(MotionRole.control()) { it } +
                expandVertically(MotionRole.local(), clip = false) +
                fadeIn(MotionRole.fade())
        } else {
            EnterTransition.None
        },
        exit = if (animate) {
            slideOutVertically(MotionRole.local()) { it } +
                shrinkVertically(MotionRole.local(), clip = false) +
                fadeOut(MotionRole.fade())
        } else {
            ExitTransition.None
        },
        content = content,
    )
}

/** How long the offer stays before the recommended adjustment: Material's long duration. */
private const val OFFER_MS = 10_000L

/** How long the outcome is shown. */
private const val MESSAGE_MS = 4_000L
