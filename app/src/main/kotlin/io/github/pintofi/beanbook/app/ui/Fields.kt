package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.coerceIn
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * A date, typed or picked.
 *
 * The text field stays: a date in a ledger is `YYYY-MM-DD` and somebody who knows that types
 * it faster than any calendar. What was missing is the other half — the calendar itself, for
 * "the Tuesday before last", which nobody holds in their head as a number. Both write the
 * same string, so nothing downstream has to know which was used.
 *
 * The picker opens on whatever the field currently holds when that parses, and on today when
 * it does not, because a half-typed date should not send the calendar to 1970.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Date",
    today: LocalDate = LocalDate.now(),
    imeAction: ImeAction = ImeAction.Default,
) {
    var picking by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(stringResource(R.string.hint_date)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        trailingIcon = {
            IconButton(
                onClick = { picking = true },
                modifier = Modifier.semantics { contentDescription = "Pick $label from a calendar" },
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Filled.DateRange, contentDescription = null) }
        },
        modifier = modifier,
    )

    if (picking) {
        val start = runCatching { LocalDate.parse(value.trim()) }.getOrDefault(today)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        // UTC throughout: the picker hands back midnight UTC for the day the
                        // user tapped, and reading it back in the device's zone can land on
                        // the day before. A ledger date is a calendar day, not an instant.
                        state.selectedDateMillis?.let { millis ->
                            onValueChange(
                                Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC)
                                    .toLocalDate().toString(),
                            )
                        }
                        picking = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.use_this_date)) }
            },
            dismissButton = { TonalButton(
                onClick = { picking = false },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.cancel)) } },
        ) {
            // No pencil: the field the picker belongs to is already a text box, and the toggle
            // between calendar and text input resized the whole dialog on every press.
            DatePicker(state = state, showModeToggle = false)
        }
    }
}

/**
 * A text field that offers what the ledger already contains, narrowing as you type.
 *
 * The app knew every account, payee, narration and commodity in the open ledger and offered
 * them as a row of chips under some fields and nowhere else, so most typing was still
 * typing. This shows the list on focus and filters it letter by letter -- which is what
 * makes a long account name a two-tap job rather than forty characters.
 *
 * **Inline, not a popup.** The suggestions used to open in an `ExposedDropdownMenu`,
 * which is a separate window laid over the keyboard. A second window over the IME is what
 * left the app with a blank band where the keyboard had been: the popup and the activity
 * disagreed about the keyboard's insets as it moved, the activity's inset animation never
 * reached its end, and `imePadding` stayed at a fraction of the keyboard's height until the
 * process died -- which is why closing the app was the only thing that fixed it. The list is
 * now part of the page, directly under the field it belongs to, so there is one window and
 * one set of insets, and nothing can be left behind.
 *
 * **The cursor goes to the end of what was chosen.** The field used to take a plain
 * `String`, so a picked suggestion replaced the text and Compose kept the cursor at the index
 * it had been at -- mid-word, where the person stopped typing. The field now owns its
 * selection, and choosing a suggestion puts the cursor after the last character, which is
 * where the next keystroke belongs.
 *
 * **Never for an amount.** A suggestion list of numbers you have entered before invites
 * tapping one that is nearly right, and a nearly-right amount is a wrong ledger.
 */
@Composable
fun SuggestingField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    suggestions: List<String>,
    modifier: Modifier = Modifier,
    describe: String = label,
    trailingIcon: @Composable (() -> Unit)? = null,
    /** Applied to what is typed, before it reaches the caller: tags refuse spaces, say. */
    transform: (String) -> String = { it },
    /**
     * An example of what to type, shown inside the empty field once it is being used.
     */
    placeholder: String? = null,
    /** What an empty field stands for, such as the commodity a posting falls back to: said beside the label. */
    fallback: String? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    /**
     * How typed text picks from [suggestions] and orders what it picks, when a substring match
     * in the order given is not the right rule: accounts match the way Fava's entry form does.
     */
    matcher: ((typed: String, suggestions: List<String>) -> List<String>)? = null,
    imeAction: ImeAction = ImeAction.Default,
    /** Called after a suggestion is tapped, so the form can move on to the next box. */
    onPicked: () -> Unit = {},
) {
    // The field's own copy, so the selection survives the caller's round trip. It follows the
    // caller whenever the caller's value is something the field did not produce -- a template
    // applied, a draft cloned -- and keeps the cursor at the end in that case too.
    var field by remember {
        mutableStateOf(TextFieldValue(value, selection = TextRange(value.length)))
    }
    // Read, not written back: a state write during composition would recompose again for
    // nothing. The next edit starts from this, so the stale copy is simply never used.
    val current = if (field.text == value) {
        field
    } else {
        TextFieldValue(value, selection = TextRange(value.length))
    }
    var focused by remember { mutableStateOf(false) }
    var fieldWidth by remember { mutableStateOf(0) }
    // Where the field is in the window and how much of the window is usable above the keyboard and the
    // navigation bar, so the list opens where the person can see it.
    var room by remember { mutableStateOf(SuggestionRoom()) }
    val view = androidx.compose.ui.platform.LocalView.current
    // Set when a suggestion is chosen, cleared by the next keystroke: a list that reopens
    // under a value the person just picked from it is the list getting in the way.
    var chosen by remember { mutableStateOf(false) }

    val needle = value.trim()
    val offered = remember(suggestions, needle, matcher) {
        val matching = if (needle.isEmpty()) {
            suggestions
        } else if (matcher != null) {
            matcher(needle, suggestions)
        } else {
            suggestions.filter { it.contains(needle, ignoreCase = true) }
        }
        // The suggestion that is exactly what was typed stays, first. It used to be dropped as
        // "saying nothing", so typing "Samue" showed Samuel and typing the last letter took it
        // away, with nothing left to tap. It does say something: the ledger already has this
        // name, which for an account is the difference between valid and "not an account in
        // this ledger". Tapping it also settles the capitalisation to the ledger's own.
        matching.sortedBy { !it.equals(needle, ignoreCase = true) }.take(MAX_SUGGESTIONS)
    }
    val open = focused && !chosen && offered.isNotEmpty()

    androidx.compose.foundation.layout.Column(
        modifier = modifier.onSizeChanged { fieldWidth = it.width },
    ) {
        OutlinedTextField(
            value = current,
            onValueChange = { next ->
                val text = transform(next.text)
                field = next.copy(
                    text = text,
                    selection = if (text == next.text) {
                        next.selection
                    } else {
                        TextRange(text.length)
                    },
                )
                if (text != value) {
                    chosen = false
                    onValueChange(text)
                }
            },
            // A resting, empty field shows its label in the box, where Material hides the
            // placeholder; so the fallback rides on the label until the field is touched
            // ("Commodity · PKR"), then moves into the box as the placeholder.
            label = {
                Text(
                    if (fallback != null && value.isEmpty() && !focused) "$label · $fallback" else label,
                    maxLines = 1,
                )
            },
            placeholder = (placeholder ?: fallback)?.let { { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            trailingIcon = trailingIcon,
            leadingIcon = leadingIcon,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInWindow()
                    // Read from the root view: a parent that pads for the keyboard has consumed the insets
                    // Compose would hand down, and the popup is a window of its own that ignores that padding.
                    val insets = androidx.core.view.ViewCompat.getRootWindowInsets(view)
                    val bars = androidx.core.view.WindowInsetsCompat.Type.statusBars()
                    val bottom = androidx.core.view.WindowInsetsCompat.Type.ime() or
                        androidx.core.view.WindowInsetsCompat.Type.navigationBars()
                    room = SuggestionRoom(
                        fieldLeft = bounds.left.toInt(),
                        fieldTop = bounds.top.toInt(),
                        fieldBottom = bounds.bottom.toInt(),
                        usableTop = insets?.getInsets(bars)?.top ?: 0,
                        usableBottom = view.rootView.height - (insets?.getInsets(bottom)?.bottom ?: 0),
                    )
                }
                .semantics { contentDescription = describe },
        )
        // An overlay on the fields below, not a part of the layout: inline, the list pushed
        // every field under it down, and in a dialog it resized and moved the whole dialog as it
        // opened. A popup anchored under the field floats above them, takes the field's width,
        // flips above the field when there is no room below, and never takes the focus, so the
        // keyboard stays up while it is open.
        if (open) {
            val shown = remember(offered) { offered }
            val density = androidx.compose.ui.platform.LocalDensity.current
            val placement = suggestionPlacement(
                room,
                wantedPx = with(density) { SUGGESTION_LIST_HEIGHT.roundToPx() },
                minPx = with(density) { (MIN_SUGGESTION_ROWS * 48).dp.roundToPx() },
            )
            androidx.compose.ui.window.Popup(
                popupPositionProvider = SuggestionsAt(placement.above, room),
                properties = androidx.compose.ui.window.PopupProperties(focusable = false),
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier
                        .width(with(androidx.compose.ui.platform.LocalDensity.current) { fieldWidth.toDp() })
                        .heightIn(max = with(density) { placement.maxHeightPx.toDp() })
                        .shadow(4.dp, io.github.pintofi.beanbook.app.ui.theme.BeanbookShape.control)
                        .clip(io.github.pintofi.beanbook.app.ui.theme.BeanbookShape.control)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .verticalScroll(rememberScrollState()),
                ) {
                    shown.forEach { suggestion ->
                        Text(
                            suggestion,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chosen = true
                                    field = TextFieldValue(
                                        suggestion,
                                        selection = TextRange(suggestion.length),
                                    )
                                    onValueChange(suggestion)
                                    onPicked()
                                }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .semantics { contentDescription = "Use $suggestion" },
                        )
                    }
                }
            }
        }
    }
}

/** Where the field sits in the window and the part of the window that is not under a system bar or the keyboard. */
internal data class SuggestionRoom(
    val fieldLeft: Int = 0,
    val fieldTop: Int = 0,
    val fieldBottom: Int = 0,
    val usableTop: Int = 0,
    val usableBottom: Int = Int.MAX_VALUE,
)

/** Which side of the field the list opens on, and the most height it may take there. */
internal data class SuggestionPlacement(val above: Boolean, val maxHeightPx: Int)

/**
 * The list opens below the field when at least [minPx] fit between the field and the keyboard, and above it when
 * there is less room below than above. Either way it is no taller than the room on its side, so it never covers
 * the keyboard or runs off the screen.
 */
internal fun suggestionPlacement(room: SuggestionRoom, wantedPx: Int, minPx: Int): SuggestionPlacement {
    val below = (room.usableBottom - room.fieldBottom).coerceAtLeast(0)
    val above = (room.fieldTop - room.usableTop).coerceAtLeast(0)
    val goAbove = below < minPx && above > below
    return SuggestionPlacement(goAbove, minOf(wantedPx, if (goAbove) above else below))
}

/**
 * Level with the field's left edge, directly under it or directly over it. It goes by the bounds the field itself
 * measured, not by the anchor the popup is given: that one is not updated while the keyboard moves the field, and
 * the list was left where the field used to be.
 */
private class SuggestionsAt(
    private val above: Boolean,
    private val room: SuggestionRoom,
) : androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: androidx.compose.ui.unit.IntRect,
        windowSize: androidx.compose.ui.unit.IntSize,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        popupContentSize: androidx.compose.ui.unit.IntSize,
    ): androidx.compose.ui.unit.IntOffset {
        val y = if (above) (room.fieldTop - popupContentSize.height).coerceAtLeast(0) else room.fieldBottom
        return androidx.compose.ui.unit.IntOffset(room.fieldLeft, y)
    }
}

/** How many 48dp rows the room below the field must hold before the list opens there. */
private const val MIN_SUGGESTION_ROWS = 2

private val SUGGESTION_LIST_HEIGHT = 240.dp

/** Enough to be useful, few enough that the menu does not become its own screen. */
private const val MAX_SUGGESTIONS = 40

/**
 * `value` with its sign switched: a leading minus is removed, a leading plus becomes a minus, and
 * anything else gets a minus in front. An empty box becomes a lone "-" to type the digits after.
 */
internal fun withSignToggled(value: String): String {
    val text = value.trim()
    return when {
        text.startsWith("-") -> text.removePrefix("-").trimStart()
        text.startsWith("+") -> "-" + text.removePrefix("+").trimStart()
        else -> "-$text"
    }
}

/**
 * [field] with its sign switched and the cursor kept on the character it was on.
 *
 * The text changes the way [withSignToggled] says. A sign added in front pushes everything one place
 * to the right, so the cursor goes one place right with it: after the 0 of 1230 stays after the 0
 * of -1230. A sign taken away moves it one place left. Anything in the text that was cut off in
 * front (spaces, a plus) is taken out of the cursor's position the same way.
 */
internal fun withSignToggled(field: TextFieldValue): TextFieldValue {
    val text = field.text
    val toggled = withSignToggled(text)
    val lead = text.length - text.trimStart().length
    val trimmed = text.trimStart()
    val signLength = if (trimmed.startsWith("-") || trimmed.startsWith("+")) 1 else 0
    val afterSign = trimmed.drop(signLength)
    val removedInFront = lead + signLength + (afterSign.length - afterSign.trimStart().length)
    val addedInFront = if (toggled.startsWith("-")) 1 else 0
    fun moved(position: Int) =
        (position - removedInFront).coerceAtLeast(0).plus(addedInFront).coerceIn(0, toggled.length)
    return TextFieldValue(toggled, TextRange(moved(field.selection.start), moved(field.selection.end)))
}

/**
 * An amount box with a button that switches it between positive and negative.
 *
 * The number keyboard Android shows for a decimal field has digits and a point and no minus, so a
 * posting could be typed positive but never negative without switching to the full keyboard.
 * Compose has no flag for the signed number keyboard, and not every keyboard app honours it, so
 * the sign is a control of the form's own: always there, whichever keyboard is installed.
 *
 * This is the one field for a figure that can have a point and a sign. The cursor is kept by the
 * field (a string alone loses it), so the sign button leaves it on the character it was on.
 */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Amount",
    placeholder: String? = null,
    imeAction: ImeAction = ImeAction.Default,
) {
    var selection by remember { mutableStateOf(TextRange(value.length)) }
    val field = TextFieldValue(value, selection.coerceIn(0, value.length))
    OutlinedTextField(
        value = field,
        onValueChange = {
            selection = it.selection
            onValueChange(it.text)
        },
        label = { Text(label) },
        placeholder = { Text(placeholder ?: stringResource(R.string.hint_amount)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        trailingIcon = {
            IconButton(
                onClick = {
                    val toggled = withSignToggled(field)
                    selection = toggled.selection
                    onValueChange(toggled.text)
                },
                modifier = Modifier.semantics {
                    contentDescription = "Switch the $label between positive and negative"
                },
                shapes = IconButtonDefaults.shapes(),
            ) { Text("\u00B1", style = MaterialTheme.typography.titleMedium) }
        },
        modifier = modifier,
    )
}

/**
 * The one field for a whole number in a range, such as the decimal places of a currency.
 *
 * Shows the number keyboard and accepts only digits, no more than the range's largest value has.
 * The box may be empty while it is being retyped, which a field bound straight to a number cannot
 * do: it would refuse the backspace that clears the only digit, and then refuse every digit that
 * would make a two-digit number. [onValueChange] is told only about numbers that are in [range], and
 * the box goes back to the last good number when it loses focus empty.
 */
@Composable
fun NumberField(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    label: String,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf(value.toString()) }
    // The number changed from outside (another field set it): show it, unless this box already says it.
    androidx.compose.runtime.LaunchedEffect(value) {
        if (text.toIntOrNull() != value) text = value.toString()
    }
    val width = range.last.toString().length
    val parsed = text.toIntOrNull()
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            val digits = typed.filter { it.isDigit() }.take(width)
            text = digits
            digits.toIntOrNull()?.takeIf { it in range }?.let(onValueChange)
        },
        label = { Text(label) },
        singleLine = true,
        isError = parsed == null || parsed !in range,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.onFocusChanged { focus ->
            if (!focus.isFocused && (text.toIntOrNull()?.let { it in range } != true)) text = value.toString()
        },
    )
}

/**
 * The one field for a password or passphrase.
 *
 * Hidden as it is typed, and asks the keyboard for its password mode, which turns off suggestions
 * and autocorrect so the keyboard does not learn the word. Several boxes asked only for the
 * hiding, and the keyboard was free to remember a backup passphrase.
 */
@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    // Not rememberTextFieldState: that one is saveable, and a passphrase must not be written to saved state.
    val field = remember { TextFieldState(value) }
    val reporter = rememberTextReporter(field, onValueChange)
    // The caller set another value, such as clearing it once it is used.
    LaunchedEffect(value) {
        if (value != reporter.told) {
            reporter.adopt(value)
            field.setTextAndPlaceCursorAtEnd(value)
            field.undoState.clearHistory()
        }
    }
    SecretTextField(
        state = field,
        inputTransformation = reporter,
        label = { Text(label) },
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        modifier = modifier,
    )
}

/**
 * Calls [onLeft] when focus has been in this element (or one inside it) and has gone: the person has been
 * through the field and moved on. Not when it is first reached, and not while it is typed in.
 */
fun Modifier.whenLeft(onLeft: () -> Unit): Modifier = composed {
    var had by remember { mutableStateOf(false) }
    onFocusChanged { state ->
        if (had && !state.hasFocus) onLeft()
        had = state.hasFocus
    }
}
