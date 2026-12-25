package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue


/**
 * The app's typing field: Material's Expressive tinted fill and rounded shape. Its label rests inside, moves to the top
 * edge when the field is used, and the placeholder's example takes its place. Use it in place of Material's.
 */
@Composable
internal fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
) {
    androidx.compose.material3.TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = TextFieldDefaults.roundedShape,
        colors = TextFieldDefaults.tonalColors(),
    )
}

/**
 * The app's typing field: Material's Expressive tinted fill and rounded shape. Its label rests inside, moves to the top
 * edge when the field is used, and the placeholder's example takes its place. Use it in place of Material's.
 */
@Composable
internal fun OutlinedTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
) {
    androidx.compose.material3.TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = TextFieldDefaults.roundedShape,
        colors = TextFieldDefaults.tonalColors(),
    )
}

/** The same field over a [TextFieldState], for text that is coloured as it is shown. */
@Composable
internal fun OutlinedTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    outputTransformation: OutputTransformation? = null,
) {
    androidx.compose.material3.TextField(
        state = state,
        modifier = modifier,
        textStyle = textStyle,
        label = label?.let { { it() } },
        placeholder = placeholder,
        outputTransformation = outputTransformation,
        shape = TextFieldDefaults.roundedShape,
        colors = TextFieldDefaults.tonalColors(),
    )
}

/** The same field for a secret. Use [PasswordField], which is this one with the app's rules. */
@Composable
internal fun SecretTextField(
    state: TextFieldState,
    inputTransformation: InputTransformation,
    label: @Composable () -> Unit,
    isError: Boolean,
    supportingText: @Composable (() -> Unit)?,
    modifier: Modifier,
) {
    androidx.compose.material3.SecureTextField(
        state = state,
        // The field hides the secret only where it is drawn. Accessibility services are given this text.
        modifier = modifier.semantics { editableText = AnnotatedString("\u2022".repeat(state.text.length)) },
        label = { label() },
        supportingText = supportingText,
        isError = isError,
        inputTransformation = inputTransformation,
        // The default shows the last character typed for a moment.
        textObfuscationMode = TextObfuscationMode.Hidden,
        shape = TextFieldDefaults.roundedShape,
        colors = TextFieldDefaults.tonalColors(),
    )
}

/**
 * Tells the owner of a [TextFieldState]'s text about every change, once. What is typed or pasted is told at once,
 * as the field's [InputTransformation], so nothing that reads the owner's copy (Save, Back) is a keystroke behind.
 * Undo, redo and [TextFieldState.edit] skip input transformations, so those are told by [rememberTextReporter].
 */
internal class TextReporter(initial: String, private val onText: (String) -> Unit) : InputTransformation {
    /** The text the owner was last told, or gave. */
    var told: String = initial
        private set

    override fun TextFieldBuffer.transformInput() = tell(asCharSequence().toString())

    fun tell(text: String) {
        if (text == told) return
        told = text
        onText(text)
    }

    /** The owner changed the text to [text] itself. */
    fun adopt(text: String) {
        told = text
    }
}

@Composable
internal fun rememberTextReporter(state: TextFieldState, onText: (String) -> Unit): TextReporter {
    val latest = rememberUpdatedState(onText)
    val reporter = remember(state) { TextReporter(state.text.toString()) { latest.value(it) } }
    LaunchedEffect(state, reporter) { snapshotFlow { state.text.toString() }.collect(reporter::tell) }
    return reporter
}
