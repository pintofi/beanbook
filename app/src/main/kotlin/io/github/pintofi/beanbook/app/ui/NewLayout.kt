package io.github.pintofi.beanbook.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.capture.NOTIFICATION_SAMPLES
import io.github.pintofi.beanbook.app.capture.NotificationSamples
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class NewLayoutStep { CLOSED, PASTE, NOTIFICATION }

/**
 * What New layout has open. A ViewModel, because turning the phone rebuilds the page: this keeps the message
 * in memory through that without putting it into saved state.
 */
internal class NewLayoutState : ViewModel() {
    var step by mutableStateOf(NewLayoutStep.CLOSED)
    var sample by mutableStateOf<String?>(null)
    var pasted by mutableStateOf("")
    private var onScreen = 0

    fun shown() {
        onScreen++
    }

    /** The page is also rebuilt when the phone turns, so the message is forgotten only if it stays gone. */
    fun left() {
        onScreen--
        viewModelScope.launch {
            delay(REBUILD_MILLIS)
            if (onScreen == 0) {
                step = NewLayoutStep.CLOSED
                sample = null
                pasted = ""
            }
        }
    }
}

private const val REBUILD_MILLIS = 500L

/** Window height in dp, divided by the text scale, from which the two choices can stay above the list. */
private const val MIN_HEIGHT_TO_PIN = 600

/**
 * A layout from a message the person has: pasted, or in the Expert edition picked from the notifications
 * showing now. A sheet takes the message and the builder then fills the screen. The message is held in memory only;
 * closing either one or leaving the page forgets it.
 */
@Composable
internal fun NewLayout(accounts: List<String>, currency: String, full: Boolean, onSave: (MessageLayout) -> Unit) {
    val state = viewModel<NewLayoutState>()
    DisposableEffect(state) {
        state.shown()
        onDispose { state.left() }
    }
    val close = {
        state.step = NewLayoutStep.CLOSED
        state.pasted = ""
    }
    val use = { text: String ->
        state.sample = text
        close()
    }
    TonalButton(
        onClick = { state.step = NewLayoutStep.PASTE },
        enabled = !full,
        shapes = ButtonDefaults.shapes(),
    ) { Text(stringResource(R.string.layout_new)) }

    if (state.step != NewLayoutStep.CLOSED) NewLayoutSheet(state, onPick = use, onDismiss = close)

    state.sample?.let { text ->
        LayoutBuilderDialog(
            sample = text,
            accounts = accounts,
            currency = currency,
            onDismiss = { state.sample = null },
            onSave = onSave,
        )
    }
}

/** Where the message comes from, and the message: a box to paste into, or the notifications showing now. */
@Composable
private fun NewLayoutSheet(state: NewLayoutState, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val pasting = state.step == NewLayoutStep.PASTE
    val tooLong = state.pasted.trim().length > MessageLayouts.MAX_TEMPLATE
    // Held above the list only where that leaves the list room: not on a phone on its side or with very large text.
    val density = LocalDensity.current
    val tall = LocalWindowInfo.current.containerSize.height / density.density / density.fontScale
    val pinChoices = NOTIFICATION_SAMPLES && tall >= MIN_HEIGHT_TO_PIN
    val focus = LocalFocusManager.current
    val choices: @Composable ColumnScope.() -> Unit = {
        SourceChoices(pasting) {
            // The keyboard leaving while the list arrives would move everything twice.
            focus.clearFocus()
            state.step = it
        }
    }
    FormSheet(
        title = stringResource(R.string.layout_new),
        dirty = state.pasted.isNotEmpty(),
        onDismiss = onDismiss,
        confirm = {
            // A notification is picked from its list, so only a pasted message has a Next.
            if (pasting) {
                Button(
                    onClick = { onPick(state.pasted.trim()) },
                    enabled = state.pasted.isNotBlank() && !tooLong,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.layout_next)) }
            }
        },
        pinned = choices.takeIf { pinChoices },
        fill = NOTIFICATION_SAMPLES,
    ) {
        if (NOTIFICATION_SAMPLES && !pinChoices) choices()
        Crossfade(targetState = pasting, animationSpec = MotionRole.fade(), label = "source") { paste ->
            if (paste) {
                OutlinedTextField(
                    value = state.pasted,
                    onValueChange = { state.pasted = it.take(MessageLayouts.MAX_MESSAGE) },
                    label = { Text(stringResource(R.string.layout_message)) },
                    isError = tooLong,
                    supportingText = if (tooLong) {
                        { Text(stringResource(R.string.layout_message_too_long, MessageLayouts.MAX_TEMPLATE)) }
                    } else {
                        null
                    },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                NotificationSamples(onPick)
            }
        }
    }
}

@Composable
private fun SourceChoices(pasting: Boolean, onSelect: (NewLayoutStep) -> Unit) {
    val paste = stringResource(R.string.layout_from_text)
    val pasteDetail = stringResource(R.string.layout_from_text_detail)
    val notification = stringResource(R.string.layout_from_notification)
    val notificationDetail = stringResource(R.string.layout_from_notification_detail)
    Column(Modifier.selectableGroup()) {
        FolioGroup {
            item { FolioRadioRow(paste, pasteDetail, pasting) { onSelect(NewLayoutStep.PASTE) } }
            item {
                FolioRadioRow(notification, notificationDetail, !pasting) { onSelect(NewLayoutStep.NOTIFICATION) }
            }
        }
    }
}
