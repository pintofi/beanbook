package io.github.pintofi.beanbook.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.FullPage
import io.github.pintofi.beanbook.app.PageStack
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.core.domain.AccountSuggestions
import io.github.pintofi.beanbook.core.domain.Chip
import io.github.pintofi.beanbook.core.domain.DateStyle
import io.github.pintofi.beanbook.core.domain.Direction
import io.github.pintofi.beanbook.core.domain.LayoutBuilder
import io.github.pintofi.beanbook.core.domain.LayoutCheck
import io.github.pintofi.beanbook.core.domain.MarkProblem
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import io.github.pintofi.beanbook.core.domain.NumberStyle
import io.github.pintofi.beanbook.core.domain.Role
import io.github.pintofi.beanbook.core.domain.Why

private val PAINTS = listOf(Role.AMOUNT, Role.PAYEE, Role.DATE, Role.SKIP, Role.TEXT)

@Composable
internal fun Role.label() = stringResource(
    when (this) {
        Role.AMOUNT -> R.string.layout_role_amount
        Role.PAYEE -> R.string.layout_role_payee
        Role.DATE -> R.string.layout_role_date
        Role.SKIP -> R.string.layout_role_skip
        Role.TEXT -> R.string.layout_role_text
    },
)

@Composable
private fun Role.prompt() = stringResource(
    when (this) {
        Role.AMOUNT -> R.string.layout_prompt_amount
        Role.PAYEE -> R.string.layout_prompt_payee
        Role.DATE -> R.string.layout_prompt_date
        Role.SKIP -> R.string.layout_prompt_skip
        Role.TEXT -> R.string.layout_prompt_text
    },
)

internal class RoleStyle(val fill: Color, val ink: Color, val icon: ImageVector, val outlined: Boolean)

/** One look per role, shared by the mark buttons, the message pieces and the result rows, so they read as one. */
@Composable
internal fun Role.style(): RoleStyle {
    val c = MaterialTheme.colorScheme
    return when (this) {
        Role.AMOUNT -> RoleStyle(c.primaryContainer, c.onPrimaryContainer, Icons.Filled.Payments, false)
        Role.PAYEE -> RoleStyle(c.tertiaryContainer, c.onTertiaryContainer, Icons.Filled.Person, false)
        Role.DATE -> RoleStyle(c.secondaryContainer, c.onSecondaryContainer, Icons.Filled.DateRange, false)
        Role.SKIP -> RoleStyle(c.surfaceContainerHighest, c.onSurface, Icons.Filled.Autorenew, true)
        Role.TEXT -> RoleStyle(Color.Transparent, c.onSurface, Icons.Filled.TextFields, false)
    }
}

/** After the amount comes the payee. The mark stays there, since a payee is often more than one word. */
private fun Role.next() = if (this == Role.AMOUNT) Role.PAYEE else this

/**
 * Makes a layout from a message the person has in front of them, or edits a saved one ([editing]; then [sample] is
 * ignored and the pieces come from its template). Step one marks the message, step two names the layout and picks
 * the account. It fills the screen, so the keyboard never moves it. Next and Save are refused, saying why, until
 * the layout reads the message back (a new one) or is still a usable layout (an edit).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun LayoutBuilderDialog(
    sample: String,
    accounts: List<String>,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (MessageLayout) -> Unit,
    editing: MessageLayout? = null,
) {
    val start = remember(sample, editing) {
        editing?.let { LayoutBuilder.fromTemplate(it.template) }
            ?: LayoutBuilder.chips(sample).let { it to LayoutBuilder.suggest(it) }
    }
    val chips = start.first
    // Saveable, so turning the phone keeps the marks. Roles only: the message itself is never saved.
    val roles = rememberSaveable(
        start,
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf(*start.second.toTypedArray()) }
    var paint by rememberSaveable { mutableStateOf(if (Role.AMOUNT in start.second) Role.PAYEE else Role.AMOUNT) }
    var at by rememberSaveable { mutableStateOf(1) }
    var name by rememberSaveable { mutableStateOf(editing?.name.orEmpty()) }
    var direction by rememberSaveable { mutableStateOf(editing?.direction ?: Direction.OUT) }
    var typedCode by rememberSaveable { mutableStateOf(editing?.currency) }
    // The currency beside the amount wins over the ledger's own, so a EUR message is not saved as something else.
    val code = typedCode ?: LayoutBuilder.currencyBeside(chips, roles.toList()) ?: currency
    var account by rememberSaveable { mutableStateOf(editing?.bankAccount.orEmpty()) }
    var numbers by rememberSaveable { mutableStateOf<NumberStyle?>(null) }
    var dates by rememberSaveable { mutableStateOf<DateStyle?>(null) }
    val marks = LayoutCheck.check(chips, roles.toList(), code, numbers, dates, editing)
    var nextPressed by rememberSaveable { mutableStateOf(false) }
    val nextRefused = nextPressed && marks.problems.isNotEmpty()
    // Put right, it is a fresh page again: the next change is a hint before it is a problem.
    LaunchedEffect(marks.problems.isEmpty()) { if (marks.problems.isEmpty()) nextPressed = false }
    var refusals by remember { mutableStateOf(0) }
    var savePressed by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberOutcomeHaptics()
    val marked = LayoutBuilder.assemble(chips, roles.toList()) != null
    fun layout() = if (editing == null) {
        LayoutBuilder.layout(name, chips, roles.toList(), direction, code, account.trim(), numbers, dates)
    } else {
        LayoutBuilder.edited(editing, name, chips, roles.toList(), direction, code, account.trim())
    }
    // A new layout would take its message with it, so it always asks; an edit asks only when something changed.
    val dirty = editing == null || roles.toList() != start.second || name != editing.name ||
        account != editing.bankAccount || direction != editing.direction || code != editing.currency
    var asking by rememberSaveable { mutableStateOf(false) }
    // Save works once: the page takes a moment to leave, and a second press would add the layout again.
    var saved by remember { mutableStateOf(false) }
    FullPage(
        onDismiss = onDismiss,
        onBack = { close -> if (dirty) asking = true else close() },
        leaves = !dirty,
    ) { close ->
        if (asking) DiscardQuestion(onDiscard = { asking = false; close() }, onKeep = { asking = false })
        // Each step is a page of its own, so Next and Back move as the app's pages do.
        val screen: @Composable (Int) -> Unit = { step ->
            Surface(
                modifier = Modifier.fillMaxSize().clearFocusOnBlankTap(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                val screen = LocalConfiguration.current
                // Larger text leaves a pinned heading as little room as a short screen does.
                val short = screen.screenHeightDp < SHORT_SCREEN_DP * screen.fontScale
                val header: @Composable ColumnScope.() -> Unit = {
                    Text(
                        stringResource(if (editing == null) R.string.layout_make else R.string.layout_edit_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        stringResource(
                            R.string.layout_step_line,
                            step,
                            stringResource(if (step == 1) R.string.layout_step_mark else R.string.layout_step_name),
                        ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    // The two steps as rules, filled as far as this one. The line above says it in words.
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { i ->
                            val reached = i < step
                            Box(
                                Modifier.weight(1f).height(4.dp).background(
                                    animateColorAsState(
                                    if (reached) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    moving(MotionRole.fade()),
                                    label = "step",
                                ).value,
                                ),
                            )
                        }
                    }
                    if (step == 1) {
                        SectionLabel(stringResource(R.string.layout_marks_heading))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PAINTS.forEach { role ->
                                val look = role.style()
                                FilterChip(
                                    selected = paint == role,
                                    onClick = { paint = role },
                                    label = { Text(role.label()) },
                                    leadingIcon = { Icon(look.icon, contentDescription = null, Modifier.size(18.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = look.fill.takeIf { it != Color.Transparent }
                                            ?: MaterialTheme.colorScheme.surfaceContainerHighest,
                                        selectedLabelColor = look.ink,
                                        selectedLeadingIconColor = look.ink,
                                    ),
                                    shapes = FilterChipDefaults.shapes(),
                                )
                            }
                        }
                        Text(paint.prompt(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    if (!short) {
                        Column(
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = header,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).scrollsWithBar()
                            .animateContentSize(moving(MotionRole.local())).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (short) header()
                        if (step == 1) {
                            SectionLabel(stringResource(R.string.layout_message_heading))
                            val describe = stringResource(R.string.layout_message_describe)
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = folioContainer(),
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = describe },
                            ) {
                                FlowRow(modifier = Modifier.padding(12.dp)) {
                                    chips.forEachIndexed { i, chip ->
                                        val locked = editing != null && chip.text == LayoutBuilder.BLANK_TEXT
                                        Piece(
                                            text = chip.text,
                                            role = roles[i],
                                            spaced = chip.spaceBefore,
                                            markAs = paint.label(),
                                            wrong = marks.problems.any {
                                                it.role == roles[i] && (nextRefused || shows(it, paint, start, roles))
                                            },
                                            onClick = {
                                                val before = roles.toList()
                                                val after = if (locked) {
                                                    before.toMutableList().also { it[i] = paint }
                                                } else {
                                                    LayoutBuilder.tap(chips, before, i, paint)
                                                }
                                                if (!(locked && paint == Role.TEXT)) {
                                                    after.forEachIndexed { at, role -> roles[at] = role }
                                                    // An answer is about the pieces it was given for.
                                                    if (changed(Role.AMOUNT, before, after)) numbers = null
                                                    if (changed(Role.DATE, before, after)) dates = null
                                                    paint = when {
                                                        Role.AMOUNT !in roles -> Role.AMOUNT
                                                        after[i] == Role.TEXT -> paint
                                                        else -> after[i].next()
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                            SectionLabel(stringResource(R.string.layout_result_heading))
                            LayoutResults(
                                chips = chips,
                                roles = roles.toList(),
                                marks = marks,
                                currency = code,
                                editing = editing != null,
                                refusals = refusals,
                                refused = nextRefused,
                                shows = { nextRefused || shows(it, paint, start, roles) },
                                onNumbers = { numbers = it },
                                onDates = { dates = it },
                            )
                        } else {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                isError = savePressed && MessageLayouts.cleanName(name) == null,
                                label = { Text(stringResource(R.string.layout_name_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(stringResource(R.string.hint_layout_name)) },
                            )
                            SuggestingField(
                                value = account,
                                onValueChange = { account = it.filterNot(Char::isWhitespace) },
                                label = stringResource(R.string.layout_account_label),
                                suggestions = accounts,
                                matcher = AccountSuggestions::matching,
                                placeholder = stringResource(R.string.hint_bank_account),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = direction == Direction.OUT,
                                    onClick = { direction = Direction.OUT },
                                    label = { Text(stringResource(R.string.layout_out)) },
                                    shapes = FilterChipDefaults.shapes(),
                                )
                                FilterChip(
                                    selected = direction == Direction.IN,
                                    onClick = { direction = Direction.IN },
                                    label = { Text(stringResource(R.string.layout_in)) },
                                    shapes = FilterChipDefaults.shapes(),
                                )
                            }
                            OutlinedTextField(
                                value = code,
                                onValueChange = { typedCode = it },
                                isError = savePressed && MessageLayouts.cleanCurrency(code) == null,
                                label = { Text(stringResource(R.string.layout_currency_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(stringResource(R.string.hint_currency)) },
                            )
                        }
                        if (step == 2 && editing == null && marks.problems.isEmpty()) {
                            marks.amount?.let { amount ->
                                MessageBox(
                                    stringResource(
                                        R.string.layout_reads,
                                        amount.toPlainString(),
                                        MessageLayouts.cleanCurrency(code).orEmpty(),
                                        marks.date?.toString() ?: "-",
                                        marks.payee ?: "-",
                                    ),
                                    kind = NoticeKind.INFO,
                                )
                            }
                        }
                        // Last, so a message appearing pushes nothing the person is using.
                        if (step == 2 && savePressed) {
                            saveProblem(name, account.trim(), code, marks, layout() != null)?.let {
                                RevealedError(it, refusals)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        TonalButton(
                            onClick = {
                                    if (step == 2) {
                                        at = 1
                                        savePressed = false
                                    } else if (dirty) {
                                        asking = true
                                    } else {
                                        close()
                                    }
                                },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(if (step == 1) R.string.share_rule_cancel else R.string.layout_back))
                        }
                        if (step == 1) {
                            Button(
                                enabled = marked,
                                onClick = {
                                    nextPressed = marks.problems.isNotEmpty()
                                    if (marks.problems.isEmpty()) {
                                        at = 2
                                    } else {
                                        refusals++
                                        haptics.reject()
                                    }
                                },
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(stringResource(R.string.layout_next)) }
                        } else {
                            Button(
                                enabled = !saved,
                                onClick = {
                                    val made = layout()
                                    if (made == null) {
                                        savePressed = true
                                        refusals++
                                        haptics.reject()
                                    } else {
                                        saved = true
                                        onSave(made)
                                        close()
                                    }
                                },
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(stringResource(R.string.share_rule_save)) }
                        }
                    }
                }
            }
        }
        PageStack(
            pages = if (at == 2) listOf(2) else emptyList(),
            onBack = { at = 1; savePressed = false },
            preview = { true },
            base = { screen(1) },
            sideways = true,
        ) { screen(it) }
    }
}

private fun changed(role: Role, before: List<Role>, after: List<Role>) =
    before.indices.any { (before[it] == role) != (after[it] == role) }

/**
 * Whether a finding is shown as a problem before Next is pressed: once the person has changed that mark and gone on
 * to another. Until then it is a hint, and a question stays a question.
 */
private fun shows(problem: MarkProblem, paint: Role, start: Pair<List<Chip>, List<Role>>, roles: List<Role>) =
    problem.why != Why.CHOOSE && problem.role != null && paint != problem.role &&
        changed(problem.role!!, start.second, roles)

private const val SHORT_SCREEN_DP = 480
internal val RESULT_LABEL_WIDTH = 72.dp

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

/** [spec], or no movement at all where the reader has turned motion off. */
@Composable
private fun <T> moving(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
    if (LocalMotionEnabled.current) spec else snap()

/** One tappable piece of the message: plain words as they are, a marked piece tinted with its role's icon. */
@Composable
private fun Piece(
    text: String,
    role: Role,
    spaced: Boolean,
    markAs: String,
    wrong: Boolean,
    onClick: () -> Unit,
) {
    val look = role.style()
    val roleName = role.label()
    val state = if (wrong) stringResource(R.string.layout_piece_problem, roleName) else roleName
    val clickLabel = stringResource(R.string.layout_mark_as, markAs)
    val shape = RoundedCornerShape(8.dp)
    val outline = MaterialTheme.colorScheme.outline
    Box(modifier = Modifier.padding(start = if (spaced) 4.dp else 0.dp).minimumInteractiveComponentSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(shape)
                .background(animateColorAsState(look.fill, moving(MotionRole.fade()), label = "mark").value)
                .animateContentSize(moving(MotionRole.local()))
                .then(
                    when {
                        wrong -> Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.error), shape)
                        look.outlined -> Modifier.border(BorderStroke(1.dp, outline), shape)
                        else -> Modifier
                    },
                )
                .clickable(onClickLabel = clickLabel, role = SemRole.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { stateDescription = state }
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            if (role != Role.TEXT) {
                val icon = if (wrong) Icons.Filled.Warning else look.icon
                Icon(icon, contentDescription = null, tint = look.ink, modifier = Modifier.size(16.dp))
            }
            Text(text, style = MaterialTheme.typography.bodyLarge, color = look.ink)
        }
    }
}
