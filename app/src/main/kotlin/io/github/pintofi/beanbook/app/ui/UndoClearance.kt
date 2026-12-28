package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Where the controls at the foot of a screen start, so the Undo bar can sit above them.
 *
 * The scaffold that hosts the bar knows its own bottom bar and add button, and nothing a screen draws inside its
 * content. Every such control at the foot of a screen says where it is with [keepClearOfUndoBar].
 */
internal class UndoClearance {
    private val tops = mutableStateMapOf<Any, Float>()

    fun put(control: Any, top: Float) {
        tops[control] = top
    }

    fun remove(control: Any) {
        tops.remove(control)
    }

    /** How far the bar has to rise for its foot, at [barBottom] pixels down the window, to clear every control. */
    fun lift(barBottom: Float): Float = tops.values.minOrNull()?.let { (barBottom - it).coerceAtLeast(0f) } ?: 0f
}

/** The clearance of the page this is drawn in; null where no Undo bar is hosted. */
internal val LocalUndoClearance = compositionLocalOf<UndoClearance?> { null }

/** Keeps the Undo bar above this control for as long as it is on screen. */
@Composable
internal fun Modifier.keepClearOfUndoBar(): Modifier {
    val clearance = LocalUndoClearance.current ?: return this
    val control = remember { Any() }
    DisposableEffect(clearance) { onDispose { clearance.remove(control) } }
    return onGloballyPositioned {
        val bounds = it.boundsInWindow()
        // Nothing of it is in the window, so there is nothing to cover.
        if (bounds.isEmpty) clearance.remove(control) else clearance.put(control, bounds.top)
    }
}
