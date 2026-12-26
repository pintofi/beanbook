package io.github.pintofi.beanbook.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.app.ui.theme.motionSpec

/** A group opening downwards from its heading: the rows stay where they will be and the page makes room. */
@Composable
internal fun Unfold(visible: Boolean, content: @Composable () -> Unit) {
    val open = remember { Animatable(if (visible) 1f else 0f) }
    val spec = motionSpec<Float> { MotionRole.replaceHeight() }
    val motion = LocalMotionEnabled.current
    LaunchedEffect(visible) {
        val target = if (visible) 1f else 0f
        if (open.value == target) return@LaunchedEffect
        if (motion && open.value == 0f) awaitRows()
        open.animateTo(target, spec)
    }
    val there by remember { derivedStateOf { open.value > 0f } }
    if (visible || there) Box(Modifier.unfolded { open.value }) { content() }
}

/**
 * As tall as [open] says, and never travelling further than from where it starts to the foot of the window: a long
 * list opens as fast as a short one, and none of the movement is spent out of sight.
 */
@Composable
internal fun Modifier.unfolded(open: () -> Float): Modifier {
    val window = LocalWindowInfo.current.containerSize.height
    var top by remember { mutableIntStateOf(0) }
    val placed = onGloballyPositioned { top = it.positionInWindow().y.toInt() }.clipToBounds()
    return placed.layout { measurable, constraints ->
        val rows = measurable.measure(constraints)
        val part = open()
        // Near the foot there is little way to go, and too little would look like a jump.
        // `top` is read only while moving, so that scrolling does not lay open groups out again.
        val height = if (part >= 1f) {
            rows.height
        } else {
            (minOf(rows.height, maxOf(window - top, window / LEAST_OF_WINDOW)) * part).toInt()
        }
        layout(rows.width, height) { rows.place(0, 0) }
    }
}

/** The one branch of a lazy tree that is opening or closing; its rows are drawn as one block until it settles. */
@Stable
internal class Folding(private val expanded: MutableList<String>) {
    var name by mutableStateOf<String?>(null)
        private set
    var opening by mutableStateOf(false)
        private set
    val open = Animatable(1f)

    fun isOpen(branch: String) = if (branch == name) opening else branch in expanded

    suspend fun toggle(branch: String, motion: Boolean) {
        val opens = !isOpen(branch)
        if (name != branch) {
            settle()
            open.snapTo(if (opens) 0f else 1f)
        }
        opening = opens
        name = branch
        if (opens && branch !in expanded) expanded.add(branch)
        if (motion) {
            if (open.value == 0f) awaitRows()
            // Another tap may have come while waiting.
            if (name != branch || opening != opens) return
            open.animateTo(if (opens) 1f else 0f, MotionRole.replaceHeight())
        }
        settle()
    }

    private fun settle() {
        name?.let { if (!opening) expanded.remove(it) }
        name = null
    }
}

private const val LEAST_OF_WINDOW = 6

/** Building the rows can take a long frame, which would otherwise be taken out of the start of the movement. */
private suspend fun awaitRows() = repeat(2) { withFrameNanos {} }

/** Enough rows to fill any window while a branch moves. */
internal const val FOLDING_ROWS = 40
