package io.github.pintofi.beanbook.app

import androidx.compose.ui.res.stringResource

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pintofi.beanbook.core.data.ProjectSummary
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.PostingDraft
import io.github.pintofi.beanbook.core.domain.SharedText
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import io.github.pintofi.beanbook.core.engine.EngineStatus
import java.time.LocalDate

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

/** Shared text on its way to the form: [pending] while a project is picked, then [entry] for the form. */
internal class ShareInbox(private val context: Context, private val openForm: () -> Unit) {
    var entry: TransactionDraft? by mutableStateOf(null)
    var pending: TransactionDraft? by mutableStateOf(null)
    private var pendingText: String? = null

    /** An add-entry request from the tile or the launcher shortcut, waiting for a project to be picked. */
    var pendingAdd: Boolean by mutableStateOf(false)

    private companion object {
        const val KEY = "shared_text_pending"
    }

    /** Opens the form now, or after the person picks a project when there is more than one. */
    fun take(intent: Intent?) {
        val text = sharedTextOf(intent) ?: return
        val draft = entryFrom(context, text) ?: return
        val app = context.applicationContext as BeancountApplication
        val projects = app.projectsState.projects.value.size
        if (projects == 0) {
            val say = "Open or create a project first, then share the text again."
            Toast.makeText(context, say, Toast.LENGTH_LONG).show()
            return
        }
        // Connected to a remote server, the entry goes there whatever local project is open: nothing to choose.
        val several = projects > 1 && app.remoteState.status.value !is EngineStatus.Serving
        if (several) {
            pending = draft
            pendingText = text
        } else {
            entry = draft
        }
        if (!several) openForm()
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

    fun choose() {
        entry = pending
        cancel()
    }

    fun cancel() {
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
                        Button(onClick = onClick) { Text(label) }
                    } else {
                        OutlinedButton(onClick = onClick) { Text(label) }
                    }
                }
            }
        },
        confirmButton = { OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
