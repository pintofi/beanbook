package io.github.pintofi.beanbook.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import io.github.pintofi.beanbook.app.reminders.ReminderEntry
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.core.data.ProjectSummary
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.CaptureInbox
import io.github.pintofi.beanbook.core.domain.CapturedEntry
import io.github.pintofi.beanbook.core.domain.PostingDraft
import io.github.pintofi.beanbook.core.domain.SharedText
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import io.github.pintofi.beanbook.core.domain.bestEffort
import io.github.pintofi.beanbook.core.engine.EngineStatus
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The text another app shared, when [intent] is a share, else null ("" for a share with no text). It is read once:
 * the intent's action is cleared, so a recreated activity does not turn the same share into a second entry, and a
 * share replayed from Recents (the task's root intent, launched from history) is ignored.
 */
internal fun sharedTextOf(intent: Intent?): String? {
    if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
    intent.action = null
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    return runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT) }.getOrNull()?.toString().orEmpty()
}

private const val MAX_SHARED_FILES = 10

/**
 * The links to the pictures and PDFs another app shared, in a share intent as it arrives from the sender
 * (`EXTRA_STREAM`) or as [ShareActivity] forwards it (`ClipData`); empty when the intent shares none. At most
 * [MAX_SHARED_FILES]; only `content://` links are kept.
 */
internal fun sharedLinksOf(intent: Intent?): List<Uri> {
    val action = intent?.action
    if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return emptyList()
    val found = mutableListOf<Uri>()
    bestEffort {
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { found += it }
        IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { found += it }
        intent.clipData?.let { clip -> (0 until clip.itemCount).mapNotNullTo(found) { clip.getItemAt(it).uri } }
    }
    return found.filter { it.scheme == "content" }.distinct().take(MAX_SHARED_FILES)
}

/** The shared files, read once like [sharedTextOf]; null when this intent is not a file share. */
internal fun sharedFilesOf(intent: Intent?): List<Uri>? {
    if (intent?.action != Intent.ACTION_SEND_MULTIPLE || intent.type == "text/plain") return null
    val links = sharedLinksOf(intent)
    intent.action = null
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    return links
}

/**
 * The entry to open the form with for shared [text]. Text that cannot be used is refused with a sentence. The text
 * only fills the form; it never picks a project, a file or an account.
 */
internal fun entryFrom(context: Context, text: CharSequence?): TransactionDraft? =
    when (val read = SharedText.read(text)) {
        is SharedText.Result.Refused -> {
            Toast.makeText(context, read.reason, Toast.LENGTH_LONG).show()
            null
        }
        is SharedText.Result.Ok -> {
            val number = read.amount
            val code = read.currency
            TransactionDraft(
                date = (read.date ?: LocalDate.now()).toString(),
                narration = read.description,
                postings = listOfNotNull(
                    if (number != null && code != null) PostingDraft("", Amount(number, code)) else null,
                ),
            )
        }
    }

/**
 * Copies files another app shared, then calls [done] on the main thread with how many were attached and, when some
 * were not, the reason for the first. Copied at once: the sender's grant ends with the share.
 */
private fun BeancountApplication.attachShared(
    resolver: android.content.ContentResolver,
    uris: List<Uri>,
    done: (Int, String?) -> Unit,
) {
    workScope.launch {
        documentCapture.clearMessage()
        uris.forEach { documentCapture.attach(resolver, it, shared = true) }
        val attached = documentCapture.files.value.size
        val reason = documentCapture.message.value.takeIf { attached < uris.size }
        withContext(Dispatchers.Main) { done(attached, reason) }
    }
}

/** Shared text on its way to the form: [pending] while a project is picked, then [entry] for the form. */
internal class ShareInbox(private val context: Context, private val openForm: () -> Unit) {
    var entry: TransactionDraft? by mutableStateOf(null)
    var pending: TransactionDraft? by mutableStateOf(null)

    /** The reminder the form was opened for, until its entry is saved or the form refuses it. */
    var reminder: ReminderEntry? = null

    /** The layout that read the bank message the form was opened for, until the form takes or refuses it. */
    var captured: String? = null

    /** Run when the form takes the entry: what it came from is only then safe to forget. */
    private var onTaken: (() -> Unit)? = null
    private var pendingText: String? = null

    /** An add-entry request from the tile or the launcher shortcut, waiting for a project to be picked. */
    var pendingAdd: Boolean by mutableStateOf(false)

    private companion object {
        const val KEY = "shared_text_pending"
    }

    /** Opens the form now, or after the person picks a project when there is more than one. */
    fun take(intent: Intent?) {
        val files = sharedFilesOf(intent)
        if (files != null) {
            takeFiles(files)
            return
        }
        val text = sharedTextOf(intent) ?: return
        val draft = entryFrom(context, text) ?: return
        val app = context.applicationContext as BeancountApplication
        val projects = app.projectsState.projects.value.size
        if (projects == 0) {
            val say = "Open or create a ledger first, then share the text again."
            Toast.makeText(context, say, Toast.LENGTH_LONG).show()
            return
        }
        deliver(draft, text)
    }

    /** Pictures and PDFs: copied in first, while the sender's grant lasts, then the form or the question. */
    private fun takeFiles(uris: List<Uri>) {
        val app = context.applicationContext as BeancountApplication
        val say = when {
            uris.isEmpty() -> R.string.share_files_none
            app.projectsState.projects.value.isEmpty() -> R.string.share_files_no_project
            // The remote save carries no documents.
            app.remoteState.status.value is EngineStatus.Serving -> R.string.share_files_remote
            // One capture session serves the form and the Documents screen; a share must not join its batch.
            app.documentCapture.busy -> R.string.share_files_busy
            else -> null
        }
        if (say != null) {
            Toast.makeText(context, say, Toast.LENGTH_LONG).show()
            return
        }
        app.attachShared(context.contentResolver, uris) { attached, reason ->
            if (reason != null) Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
            if (attached > 0) {
                filesPending = true
                deliver(TransactionDraft(date = LocalDate.now().toString()), null)
            }
        }
    }

    /** The form now, or the project question first when there is more than one. */
    private fun deliver(draft: TransactionDraft, text: String?) {
        reminder = null
        captured = null
        onTaken = null
        val app = context.applicationContext as BeancountApplication
        // Connected to a remote server, the entry goes there whatever local project is open: nothing to choose.
        val several = app.projectsState.projects.value.size > 1 && app.remoteState.status.value !is EngineStatus.Serving
        if (several) {
            pending = draft
            pendingText = text
        } else {
            entry = draft
        }
        if (!several) openForm()
    }

    /** Files copied for a share whose entry has not yet been taken by a form; they go if the share does. */
    private var filesPending = false

    /** The form took the shared entry ([used]) or refused it; refused files are not kept. */
    fun applied(used: Boolean) {
        entry = null
        captured = null
        if (used) onTaken?.invoke()
        onTaken = null
        if (!used) reminder = null
        if (!used && filesPending) discardFiles()
        filesPending = false
    }

    private fun discardFiles() {
        (context.applicationContext as BeancountApplication).documentCapture.reset(discardCaptures = true)
    }

    /**
     * The entry form asked for from outside (the Quick Settings tile, the launcher shortcut): opens now, or after
     * the person picks a project when there is more than one, as for shared text.
     */
    fun takeAdd() {
        val app = context.applicationContext as BeancountApplication
        val several = app.projectsState.projects.value.size > 1 &&
            app.remoteState.status.value !is EngineStatus.Serving
        if (several) pendingAdd = true else openForm()
    }

    /** An entry the person asked for from Home: the template on its due day, in the reminder's own project. */
    fun takeReminder(due: ReminderEntry) {
        reminder = due
        onTaken = null
        entry = due.template.apply(due.date)
        openForm()
    }

    /** A bank message that was read, opened from Home or its notice, in its own project. */
    fun takeCaptured(item: CapturedEntry, taken: () -> Unit) {
        reminder = null
        onTaken = taken
        captured = item.layoutName
        entry = CaptureInbox.toDraft(item)
        openForm()
    }

    fun choose() {
        entry = pending
        pending = null
        pendingText = null
        pendingAdd = false
    }

    fun cancel() {
        if (pending != null && filesPending) {
            discardFiles()
            filesPending = false
        }
        pending = null
        pendingText = null
        pendingAdd = false
    }

    /** Kept across the activity being recreated or its process ending while the question is open. */
    fun save(out: Bundle) {
        pendingText?.let { out.putString(KEY, it) }
    }

    /** Asks the question again for a text saved by [save]; it is read afresh, so it is checked afresh. */
    fun restore(saved: Bundle) {
        val text = saved.getString(KEY) ?: return
        entryFrom(context, text)?.let {
            pending = it
            pendingText = text
        }
    }

    /** The question, while there is one; [onChosen] gets the project the person picked. */
    @Composable
    fun AskProject(projects: List<ProjectSummary>, activeId: String?, onChosen: (String) -> Unit) {
        if (pending == null && !pendingAdd) return
        SharedProjectChoice(projects, activeId, onCancel = ::cancel, forAdd = pendingAdd) { id ->
            onChosen(id)
            choose()
            openForm()
        }
    }
}

/**
 * Asked before the form opens when there is more than one project: the text came from another app, and where an
 * entry goes is the person's choice, not the sender's. The open project is the first button.
 */
@Composable
internal fun SharedProjectChoice(
    projects: List<ProjectSummary>,
    activeId: String?,
    onCancel: () -> Unit,
    forAdd: Boolean = false,
    onChoose: (String) -> Unit,
) {
    AlertDialog(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onCancel,
        title = {
            val title = if (forAdd) R.string.add_an_entry_to_which_project else R.string.add_this_to_which_project
            Text(stringResource(title))
        },
        text = {
            Column {
                projects.sortedByDescending { it.id == activeId }.forEach { project ->
                    val label = if (project.id == activeId) "${project.title} (open now)" else project.title
                    val onClick = { onChoose(project.id) }
                    if (project.id == activeId) {
                        Button(onClick = onClick, shapes = ButtonDefaults.shapes()) { Text(label) }
                    } else {
                        TonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) { Text(label) }
                    }
                }
            }
        },
        confirmButton = { TonalButton(
            onClick = onCancel,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}
