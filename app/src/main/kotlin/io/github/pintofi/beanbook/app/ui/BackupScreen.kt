package io.github.pintofi.beanbook.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Label
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.backup.AppDataItem
import io.github.pintofi.beanbook.app.backup.Clash
import io.github.pintofi.beanbook.app.backup.RestoreItem
import io.github.pintofi.beanbook.app.backup.RestoreStatus
import io.github.pintofi.beanbook.app.backup.readableMoment
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.app.ui.theme.motionSpec
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.core.data.AppDataGroup
import io.github.pintofi.beanbook.core.data.RestoreStaged
import io.github.pintofi.beanbook.core.data.setAsideAt
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Whether scheduled backups are encrypted, and how to change it: [onChange] gets the passphrase
 * to turn encryption on, or null to turn it off.
 */
class ScheduleEncryption(val enabled: Boolean, val onChange: (CharArray?) -> Unit)

/**
 * How many scheduled backups of each ledger are kept (null: all), how to change that, and the names of the
 * files a lower number would remove after the next backup. [wouldDelete] reads the folder's record.
 */
class ScheduleKeep(
    val current: Int?,
    val onChange: (Int?) -> Unit,
    val wouldDelete: (Int) -> List<String>,
)

/** What the Backup page needs, handed down as one thing: its state, and what each button does. */
data class BackupUi(
    val pendingRestore: RestoreStaged.Ready?,
    val passphraseNeeded: Boolean,
    val onUnlockRestore: (CharArray) -> Unit,
    val onBackUpNow: (CharArray?, Set<String>?) -> Unit,
    val message: String?,
    val scheduleEnabled: Boolean,
    val scheduleFolder: String?,
    val lastRun: String?,
    val rollbackPoints: List<String>,
    val onChooseRestoreFile: () -> Unit,
    val onCheckBackupFile: () -> Unit,
    val onAcceptRestore: (Set<String>, Clash) -> Unit,
    val loadAppData: () -> AppDataUi,
    val onDiscardRestore: () -> Unit,
    val onChooseScheduleFolder: () -> Unit,
    val onScheduleChanged: (Boolean) -> Unit,
    val scheduleEncryption: ScheduleEncryption,
    val scheduleKeep: ScheduleKeep,
)

/**
 * Back up, restore, and schedule (docs/dev/storage-and-backup.md §7).
 *
 * The screen's job is to make one thing impossible: restoring without seeing what it would
 * change. A staged restore always shows its diff first, and the confirmation names what is
 * about to be lost rather than asking "are you sure?".
 */
@Composable
fun BackupScreen(
    projectTitle: String,
    pendingRestore: RestoreStaged.Ready?,
    passphraseNeeded: Boolean,
    scheduleEnabled: Boolean,
    scheduleFolder: String?,
    lastRun: String?,
    rollbackPoints: List<String>,
    onBackUpNow: (CharArray?, Set<String>?) -> Unit,
    onUnlockRestore: (CharArray) -> Unit,
    onChooseRestoreFile: () -> Unit,
    onAcceptRestore: (Set<String>, Clash) -> Unit,
    onDiscardRestore: () -> Unit,
    onChooseScheduleFolder: () -> Unit,
    onScheduleChanged: (Boolean) -> Unit,
    scheduleEncryption: ScheduleEncryption,
    modifier: Modifier = Modifier,
    message: String? = null,
    loadAppData: () -> AppDataUi = { AppDataUi() },
    scheduleKeep: ScheduleKeep = ScheduleKeep(null, {}) { emptyList() },
    onCheckBackupFile: () -> Unit = {},
) {
    // Read when this screen opens and again after a backup or a restore, never from a list made at launch: a
    // template, plugin or script made since would be missing from it.
    val appData by androidx.compose.runtime.produceState(AppDataUi(), message, pendingRestore, projectTitle) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { loadAppData() }
    }
    var ticked by remember(appData.available) {
        mutableStateOf(appData.available.filter { it.onByDefault }.map { it.key }.toSet())
    }
    var includeAppData by remember { mutableStateOf(false) }
    // What the restore brings back from the app data: new items start ticked, except code and a server address,
    // and anything that would replace a setting here starts off. A file is only a checksum away from being altered.
    var restoreTicked by remember(appData.restoreItems) {
        mutableStateOf(appData.restoreItems.filter { it.startsTicked() }.map { it.key }.toSet())
    }
    var clash by remember { mutableStateOf(Clash.KEEP_MINE) }
    var askingSchedulePassphrase by remember { mutableStateOf(false) }
    var schedulePassphrase by remember { mutableStateOf("") }
    var scheduleConfirmation by remember { mutableStateOf("") }
    val schedulePassphrasesMatch = schedulePassphrase.isNotEmpty() && schedulePassphrase == scheduleConfirmation
    var encrypt by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var unlockPassphrase by remember { mutableStateOf("") }

    val passphrasesMatch = passphrase.isNotEmpty() && passphrase == confirmation

    // Held still while a finger is on the slider, or a drag that starts a little up or down scrolls instead.
    var sliding by remember { mutableStateOf(false) }
    Column(modifier = modifier.verticalScroll(rememberScrollState(), enabled = !sliding)) {
    FolioPage(modifier = Modifier.readableMeasureCentred()) {
        BackupHero(scheduleEnabled, lastRun)

        FolioHeading("Back up now")
        FolioGroup {
            item {
                FolioSwitchRow(
                    title = stringResource(R.string.encrypt_with_a_passphrase),
                    checked = encrypt,
                    onCheckedChange = { encrypt = it },
                    icon = Icons.Outlined.Lock,
                    describe = "Encrypt with a passphrase",
                )
            }
            if (encrypt) {
                item {
                    FolioBody {
                        // The warning is deliberately blunt and sits *above* the fields, where it
                        // is read before a passphrase is chosen rather than after
                        // (docs/dev/storage-and-backup.md 7).
                        Notice(NoticeTone.PROBLEM) {
                            Text(
                                stringResource(R.string.backup_passphrase_warning),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        PasswordField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = stringResource(R.string.passphrase),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Passphrase" },
                        )
                        PasswordField(
                            value = confirmation,
                            onValueChange = { confirmation = it },
                            label = stringResource(R.string.passphrase_again),
                            isError = confirmation.isNotEmpty() && !passphrasesMatch,
                            supportingText = if (confirmation.isNotEmpty() && !passphrasesMatch) {
                                "The two passphrases are different."
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Passphrase again" },
                        )
                    }
                }
            }
        }
        if (appData.available.isNotEmpty()) {
            FolioGroup {
                item {
                    FolioSwitchRow(
                        title = stringResource(R.string.also_include_app_data),
                        checked = includeAppData,
                        onCheckedChange = { includeAppData = it },
                        icon = Icons.Outlined.Tune,
                        detail = "Templates, plugins, scripts, preferences and more",
                        describe = "Also include app data",
                    )
                }
            }
            if (includeAppData) {
                FolioNote(stringResource(R.string.backup_app_data_note))
                AppDataSections(
                    rows = appData.available.map { it.asRow() },
                    ticked = ticked,
                    onTicked = { ticked = it },
                )
                val readable = ticked.any { it.startsWith("script:") || it == "remote" }
                if (!encrypt && readable) {
                    Notice(NoticeTone.ATTENTION, modifier = Modifier.padding(horizontal = Measure.indent)) {
                        Text(
                            stringResource(R.string.backup_unencrypted_secrets),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        FolioNote(stringResource(R.string.backup_file_note))
        Button(
            onClick = {
                onBackUpNow(
                    if (encrypt) passphrase.toCharArray() else null,
                    if (includeAppData) ticked else null,
                )
            },
            enabled = !encrypt || passphrasesMatch,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ButtonDefaults.MediumContainerHeight)
                .semantics { contentDescription = "Back up $projectTitle now" },
            shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
        ) { Text(if (encrypt) "Back up, encrypted" else "Back up now") }

        message?.let {
            StatusLine(
                it, modifier = Modifier.padding(horizontal = Measure.indent),
                onDismissError = rememberClear { a -> a.backupController.clearMessage() },
            )
        }

        FolioHeading("Restore")
        FolioGroup {
            if (pendingRestore == null) {
                item {
                    FolioRow(
                        title = stringResource(R.string.choose_a_backup_file),
                        detail = "Nothing is overwritten until you confirm. You see what would change first.",
                        icon = Icons.Outlined.SettingsBackupRestore,
                        onClick = onChooseRestoreFile,
                        opens = true,
                    )
                }
                item {
                    FolioRow(
                        title = stringResource(R.string.check_a_backup),
                        detail = stringResource(R.string.check_a_backup_detail),
                        icon = Icons.Outlined.Verified,
                        onClick = onCheckBackupFile,
                        opens = true,
                    )
                }
                if (passphraseNeeded) {
                    item {
                        FolioBody {
                            PasswordField(
                                value = unlockPassphrase,
                                onValueChange = { unlockPassphrase = it },
                                label = stringResource(R.string.passphrase_for_this_backup),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = "Passphrase for this backup" },
                            )
                            Button(
                                onClick = { onUnlockRestore(unlockPassphrase.toCharArray()) },
                                enabled = unlockPassphrase.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                                shapes = ButtonDefaults.shapes(),
                            ) { Text(stringResource(R.string.open_this_backup)) }
                        }
                    }
                }
            } else {
                item { FolioBody { RestoreSummary(staged = pendingRestore) } }
            }
        }
        if (pendingRestore != null) {
            RestoreAppData(
                items = appData.restoreItems,
                ticked = restoreTicked,
                onTicked = { restoreTicked = it },
                clash = clash,
                onClash = { clash = it },
            )
            FolioNote(stringResource(R.string.backup_restore_kept))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = Measure.indent),
            ) {
                Button(
                    onClick = { onAcceptRestore(restoreTicked, clash) },
                    modifier = Modifier.semantics {
                        contentDescription = "Restore this backup over the current ledger"
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.restore)) }
                TonalButton(
                    onClick = onDiscardRestore,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.cancel)) }
            }
        }
        val installAgain = appData.installAgain
        if (appData.reinstall.isNotEmpty() && installAgain != null) {
            val names = appData.reinstall.take(3).joinToString(", ") +
                if (appData.reinstall.size > 3) " and ${appData.reinstall.size - 3} more" else ""
            Button(
                onClick = installAgain,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Install again: $names") }
        }

        if (rollbackPoints.isNotEmpty()) {
            FolioHeading("Kept from earlier restores")
            FolioGroup {
                rollbackPoints.forEach { name ->
                    item { FolioRow(title = rollbackTitle(name), icon = Icons.Outlined.History) }
                }
            }
        }

        // The folder first, then the switch that needs it (device audit 2026-10-10): the switch
        // sat above "Choose a folder", disabled, with nothing beside it saying why.
        FolioHeading("Scheduled backups")
        FolioGroup {
            item {
                // The whole row chooses or changes the folder: a button beside the words
                // squeezed them into a narrow column on a phone.
                FolioRow(
                    title = scheduleFolder?.let { humanFolder(it) } ?: "Choose a folder",
                    detail = if (scheduleFolder == null) {
                        "Where scheduled backups are written"
                    } else {
                        "Backups go to this folder."
                    },
                    icon = Icons.Outlined.Folder,
                    tone = if (scheduleFolder == null) FolioTone.PLAIN else FolioTone.ACCENT,
                    onClick = onChooseScheduleFolder,
                    opens = true,
                    describe = if (scheduleFolder == null) {
                        "Choose a folder for scheduled backups"
                    } else {
                        "Backups go to ${humanFolder(scheduleFolder)}. Change the folder"
                    },
                )
            }
            item {
                FolioSwitchRow(
                    title = stringResource(R.string.back_up_automatically),
                    checked = scheduleEnabled,
                    onCheckedChange = onScheduleChanged,
                    enabled = scheduleFolder != null,
                    // Said plainly rather than implied: Android decides when this actually runs.
                    detail = if (scheduleFolder == null) {
                        "Choose a folder first."
                    } else {
                        "Every ledger, about once a day. Android decides the exact moment."
                    },
                    icon = Icons.Outlined.Schedule,
                    describe = "Back up automatically",
                )
            }
            item {
                FolioSwitchRow(
                    title = stringResource(R.string.encrypt_scheduled_backups),
                    checked = scheduleEncryption.enabled || askingSchedulePassphrase,
                    onCheckedChange = { on ->
                        if (on) {
                            askingSchedulePassphrase = true
                        } else {
                            askingSchedulePassphrase = false
                            schedulePassphrase = ""
                            scheduleConfirmation = ""
                            scheduleEncryption.onChange(null)
                        }
                    },
                    detail = if (askingSchedulePassphrase && !scheduleEncryption.enabled) {
                        "Choose a passphrase below."
                    } else if (scheduleEncryption.enabled) {
                        stringResource(R.string.backup_schedule_on)
                    } else {
                        stringResource(R.string.backup_schedule_off)
                    },
                    icon = Icons.Outlined.Lock,
                    describe = "Encrypt scheduled backups",
                )
            }
            if (askingSchedulePassphrase) {
                item {
                    FolioBody {
                        Notice(NoticeTone.PROBLEM) {
                            Text(
                                stringResource(R.string.backup_schedule_passphrase_warning),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        PasswordField(
                            value = schedulePassphrase,
                            onValueChange = { schedulePassphrase = it },
                            label = stringResource(R.string.passphrase_for_scheduled_backups),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Passphrase for scheduled backups" },
                        )
                        PasswordField(
                            value = scheduleConfirmation,
                            onValueChange = { scheduleConfirmation = it },
                            label = stringResource(R.string.passphrase_again),
                            isError = scheduleConfirmation.isNotEmpty() && !schedulePassphrasesMatch,
                            supportingText = if (scheduleConfirmation.isNotEmpty() && !schedulePassphrasesMatch) {
                                "The two passphrases are different."
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Scheduled backups passphrase again" },
                        )
                        Button(
                            onClick = {
                                val chars = schedulePassphrase.toCharArray()
                                scheduleEncryption.onChange(chars)
                                chars.fill('\u0000')
                                schedulePassphrase = ""
                                scheduleConfirmation = ""
                                askingSchedulePassphrase = false
                            },
                            enabled = schedulePassphrasesMatch,
                            modifier = Modifier.fillMaxWidth(),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(stringResource(R.string.encrypt_scheduled_backups)) }
                    }
                }
            }
            item { KeepBackups(scheduleKeep) { sliding = it } }
        }
    }
    }
}

/** The limit on scheduled backups. A number that would remove files is confirmed with their names first. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun KeepBackups(keep: ScheduleKeep, onTouched: (Boolean) -> Unit = {}) {
    var chosen by remember { mutableStateOf(keep.current) }
    // Where the thumb is while it is dragged; nothing is set until it is let go.
    var position by remember { mutableStateOf(positionOf(keep.current)) }
    var asking by remember { mutableStateOf<Pair<Int, List<String>>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val set = { value: Int? ->
        keep.onChange(value)
        chosen = value
        position = positionOf(value)
    }
    val choose = choose@{ at: Int ->
        position = at
        // Let go where it started: nothing to set.
        if (at == positionOf(chosen)) return@choose
        val value = at.takeIf { it <= KEEP_MAX }
        if (value == null) {
            set(null)
        } else {
            scope.launch {
                val going = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    keep.wouldDelete(value)
                }
                if (going.isEmpty()) set(value) else asking = value to going
            }
        }
    }
    FolioBody {
        val label = if (position > KEEP_MAX) stringResource(R.string.keep_all) else position.toString()
        Text(stringResource(R.string.backups_to_keep), style = MaterialTheme.typography.titleSmall)
        Text(
            label,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        val described = stringResource(R.string.backups_to_keep)
        val held = remember { MutableInteractionSource() }
        // Under a finger the thumb is exactly where the finger put it; only a tap makes it glide there.
        val dragged by held.collectIsDraggedAsState()
        val glide by animateFloatAsState(position.toFloat(), motionSpec { MotionRole.press() }, label = "keep")
        val shown = if (dragged) position.toFloat() else glide
        // One step a number, so any number can be picked and a screen reader moves by one.
        val state = rememberSliderState(position.toFloat(), KEEP_MAX - 1, 1f..(KEEP_MAX + 1).toFloat())
        // Or the state would round the glide back to whole numbers.
        state.shouldAutoSnap = false
        SideEffect { state.value = shown }
        val notch = MaterialTheme.colorScheme.onSurfaceVariant
        val reach = with(LocalDensity.current) { EDGE_REACH.toPx() }
        val passed = MaterialTheme.colorScheme.onPrimary
        // A number is picked by sliding a little, so a drag starts at the first move. The page's scroll is
        // already held while the slider is touched, so nothing else is waiting to claim the finger.
        val touch = LocalViewConfiguration.current
        val eager = remember(touch) {
            object : ViewConfiguration by touch {
                override val touchSlop = 0f
            }
        }
        CompositionLocalProvider(LocalViewConfiguration provides eager) {
            Slider(
                state = state,
                onValueChange = { position = it.roundToInt() },
                onValueChangeFinished = { choose(position) },
                interactionSource = held,
                thumb = {
                    Label(label = { PlainTooltip { Text(label) } }, interactionSource = held) {
                        SliderDefaults.Thumb(held)
                    }
                },
                colors = SliderDefaults.colors(
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
                // Room above, or the bubble covers the number it repeats. Its ends are near the screen's edges, where a
                // drag would otherwise be taken for Back.
                modifier = Modifier.padding(top = 24.dp).reportsTouch(onTouched).systemGestureExclusion { at ->
                    // Out to the screen's edges: the thumb is wider than the track's end.
                    val beyond = reach
                    Rect(-beyond, 0f, at.size.width + beyond, at.size.height.toFloat())
                }.drawWithContent {
                    drawContent()
                    // A notch at every ten; one for each number would be a solid line. None under the thumb.
                    for (number in NOTCH until KEEP_MAX step NOTCH) {
                        if (abs(number - shown) < 2f) continue
                        val inset = 2.dp.toPx()
                        val across = inset + (size.width - 2 * inset) * (number - 1f) / KEEP_MAX
                        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - across else across
                        drawCircle(if (number < shown) passed else notch, 2.dp.toPx(), Offset(x, center.y))
                    }
                }.semantics {
                    contentDescription = described
                    stateDescription = label
                },
            )
        }
        Text(stringResource(R.string.backups_to_keep_note), style = MaterialTheme.typography.bodySmall)
    }
    asking?.let { (value, names) ->
        AlertDialog(
            onDismissRequest = {
                asking = null
                position = positionOf(chosen)
            },
            title = { Text(pluralStringResource(R.plurals.keep_only_backups, value, value)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.delete_old_backups_note))
                    names.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(colors = destructiveButtonColors(), onClick = {
                    set(value)
                    asking = null
                }) { Text(stringResource(R.string.keep_number, value)) }
            },
            dismissButton = {
                FilledTonalButton(onClick = {
                    asking = null
                    position = positionOf(chosen)
                }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** The largest limit the slider offers; one step past it keeps every backup. */
private const val KEEP_MAX = 100
private const val NOTCH = 10
private val EDGE_REACH = 32.dp

private fun positionOf(keep: Int?) = keep?.coerceAtMost(KEEP_MAX) ?: (KEEP_MAX + 1)

/** Tells [onTouched] while a finger is down here, before anything has decided what the finger is doing. */
private fun Modifier.reportsTouch(onTouched: (Boolean) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onTouched(true)
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
        } finally {
            onTouched(false)
        }
    }
}

/** Whether scheduled backups run, and what became of the last one. Backups made by hand are not recorded. */
@Composable
private fun BackupHero(scheduleEnabled: Boolean, lastRun: String?) {
    val failed = lastRun != null && noticeKindOf(lastRun) == NoticeKind.ERROR
    PageHero(tone = if (failed) FolioTone.PROBLEM else FolioTone.ACCENT) {
        HeroWords(
            stringResource(
                when {
                    failed -> R.string.backup_hero_failed
                    scheduleEnabled -> R.string.backup_hero_on
                    else -> R.string.backup_hero_off
                },
            ),
            lastRun ?: stringResource(R.string.backup_hero_none),
        )
    }
}

/** What a restore would do, before it does it. */
@Composable
private fun RestoreSummary(staged: RestoreStaged.Ready) {
    Column(verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
        run {
            Text(
                "Backup of \"${staged.manifest.projectTitle}\"",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(bottom = Measure.snug),
            )
            Text(
                pluralStringResource(
                    R.plurals.backup_taken,
                    staged.manifest.files.size,
                    readableMoment(staged.manifest.createdAt),
                    staged.manifest.files.size,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(staged.diff.describe(), style = MaterialTheme.typography.bodyMedium)

            // The list that matters most: files that exist now and are not in the backup.
            if (staged.diff.removed.isNotEmpty()) {
                MessageBox(
                    stringResource(R.string.backup_files_left_out),
                    kind = NoticeKind.ERROR,
                )
                staged.diff.removed.take(REMOVED_SHOWN).forEach {
                    Text("· $it", style = MaterialTheme.typography.bodySmall)
                }
                if (staged.diff.removed.size > REMOVED_SHOWN) {
                    Text(
                        "· and ${staged.diff.removed.size - REMOVED_SHOWN} more",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (staged.diff.changed.isNotEmpty()) {
                Text(stringResource(R.string.replaced), style = MaterialTheme.typography.bodySmall)
                staged.diff.changed.take(REMOVED_SHOWN).forEach {
                    Text("· $it", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private const val REMOVED_SHOWN = 5

/** What the Backup screen needs to offer app data: what can go in, and what a chosen backup holds. */
data class AppDataUi(
    /** Catalogue plugins the last restore listed; offered for installing again. */
    val reinstall: List<String> = emptyList(),
    /** Starts installing [reinstall]; null where this edition cannot download plugins. */
    val installAgain: (() -> Unit)? = null,
    val available: List<AppDataItem> = emptyList(),
    val restoreItems: List<RestoreItem> = emptyList(),
)

/** One line of either checklist, so the two share their layout. */
private class AppDataRow(
    val key: String,
    val group: AppDataGroup,
    val title: String,
    val detail: String,
    /** False for a line that is only information: no checkbox. */
    val selectable: Boolean,
)

private fun AppDataItem.asRow() = AppDataRow(
    key, group, title,
    listOf(detail, bytes.takeIf { it > 0 }?.let { formatBytes(it) }.orEmpty()).filter { it.isNotEmpty() }
        .joinToString(" · "),
    selectable,
)

private fun RestoreItem.asRow() = AppDataRow(
    key, group, title,
    listOf(
        detail,
        when (status) {
            RestoreStatus.CLASH -> "Already here"
            RestoreStatus.REPLACES -> "Replaces what is set here"
            else -> ""
        },
    ).filter { it.isNotEmpty() }.joinToString(" · "),
    selectable,
)

/** Whether a restore ticks this item by itself: new things, but never code or a server address. */
private fun RestoreItem.startsTicked() =
    selectable && status == RestoreStatus.NEW && group != AppDataGroup.SCRIPTS && group != AppDataGroup.REMOTE

/** The headings app data is grouped under, in the order shown, with the groups each one holds. */
private val SECTIONS = listOf(
    "Entry templates" to setOf(AppDataGroup.TEMPLATES),
    "Where entries are saved" to setOf(AppDataGroup.ENTRY_FILES),
    "Rules for shared text" to setOf(AppDataGroup.SHARE_RULES),
    "Bank message layouts" to setOf(AppDataGroup.MESSAGE_LAYOUTS),
    "Plugins in this ledger" to setOf(AppDataGroup.PLUGINS),
    "Catalogue plugins, names only" to setOf(AppDataGroup.CATALOGUE),
    "Saved scripts" to setOf(AppDataGroup.SCRIPTS),
    "Preferences" to setOf(AppDataGroup.PREFERENCES, AppDataGroup.COLOUR),
    "Remote server" to setOf(AppDataGroup.REMOTE),
)

/** More items than this in a kind and it starts folded, with how many are ticked in its heading. */
private const val FOLD_ABOVE = 5

/**
 * [rows] under a heading for each kind, each kind in its own group, with a way to tick or clear a kind at once.
 * A long kind (many templates or scripts) starts folded, so the page stays short; its heading says how many of
 * its items are ticked.
 */
@Composable
private fun AppDataSections(rows: List<AppDataRow>, ticked: Set<String>, onTicked: (Set<String>) -> Unit) {
    SECTIONS.forEach { (title, groups) ->
        val inSection = rows.filter { it.group in groups }
        if (inSection.isEmpty()) return@forEach
        val choosable = inSection.filter { it.selectable }.map { it.key }
        val allTicked = choosable.isNotEmpty() && choosable.all { it in ticked }
        val folds = inSection.size > FOLD_ABOVE
        var open by rememberSaveable(title) { mutableStateOf(!folds) }
        val tickAll: @Composable () -> Unit = {
            TonalButton(
                onClick = { onTicked(if (allTicked) ticked - choosable.toSet() else ticked + choosable) },
                modifier = Modifier.semantics {
                    contentDescription = if (allTicked) "Clear every $title item" else "Tick every $title item"
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (allTicked) "None" else "All") }
        }
        if (folds) {
            FolioToggleHeading(
                text = title,
                count = "${choosable.count { it in ticked }} of ${inSection.size}",
                expanded = open,
                onToggle = { open = !open },
            )
        } else {
            FolioHeading(title, trailing = if (choosable.size > 1) tickAll else null)
        }
        Unfold(open) {
            Column(verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
                if (folds && choosable.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Measure.indent),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        tickAll()
                    }
                }
                FolioGroup {
                    inSection.forEach { row ->
                        item {
                            if (row.selectable) {
                                FolioCheckRow(
                                    title = row.title,
                                    checked = row.key in ticked,
                                    onCheckedChange = { on ->
                                        onTicked(if (on) ticked + row.key else ticked - row.key)
                                    },
                                    detail = row.detail.ifEmpty { null },
                                )
                            } else {
                                FolioRow(title = row.title, detail = row.detail.ifEmpty { null })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** What a restore would bring back besides the ledger, each kind together, and how a clash is settled. */
@Composable
private fun RestoreAppData(
    items: List<RestoreItem>,
    ticked: Set<String>,
    onTicked: (Set<String>) -> Unit,
    clash: Clash,
    onClash: (Clash) -> Unit,
) {
    if (items.isEmpty()) return
    FolioNote(stringResource(R.string.app_data_in_backup))
    AppDataSections(items.map { it.asRow() }, ticked, onTicked)
    if (items.any { it.status == RestoreStatus.CLASH }) {
        FolioNote("When a template or script has the same name as one here:")
        Column(Modifier.selectableGroup().padding(horizontal = Measure.indent)) {
            Clash.entries.forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = clash == option, role = Role.RadioButton) { onClash(option) },
                ) {
                    RadioButton(selected = clash == option, onClick = null)
                    Text(option.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
    if (items.any { it.group == AppDataGroup.SCRIPTS }) {
        FolioNote("Scripts come back saved. None runs until you run it.")
    }
}

/** The folder a restore set aside is named after the ledger and the moment; the person is shown the moment. */
@Composable
private fun rollbackTitle(name: String): String {
    val at = setAsideAt(name) ?: return name
    return stringResource(R.string.kept_before_restore, readableMoment(Instant.ofEpochMilli(at)))
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "${bytes / 1000} KB"
    else -> "$bytes B"
}
