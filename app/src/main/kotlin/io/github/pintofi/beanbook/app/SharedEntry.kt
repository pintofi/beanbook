package io.github.pintofi.beanbook.app

import android.content.Context
import android.content.Intent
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
import java.time.LocalDate

/**
 * The entry to open the form with when [intent] is text another app shared, or null. Text that cannot be used
 * is refused with a sentence. The share is read once: the intent's action is cleared, so a recreated activity
 * does not turn the same share into a second entry. The text only fills the form; it never picks a project,
 * a file or an account.
 */
internal fun sharedEntryFrom(context: Context, intent: Intent?): TransactionDraft? {
    if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
    intent.action = null
    val text = runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT) }.getOrNull()
    return when (val read = SharedText.read(text)) {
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
}

/** Shared text on its way to the form: [pending] while a project is picked, then [entry] for the form. */
internal class ShareInbox(private val context: Context, private val openForm: () -> Unit) {
    var entry: TransactionDraft? by mutableStateOf(null)
    var pending: TransactionDraft? by mutableStateOf(null)

    /** Opens the form now, or after the person picks a project when there is more than one. */
    fun take(intent: Intent?) {
        val draft = sharedEntryFrom(context, intent) ?: return
        val projects = (context.applicationContext as BeancountApplication).projectsState.projects.value.size
        if (projects == 0) {
            val say = "Open or create a project first, then share the text again."
            Toast.makeText(context, say, Toast.LENGTH_LONG).show()
            return
        }
        val several = projects > 1
        if (several) pending = draft else entry = draft
        if (!several) openForm()
    }

    fun choose() {
        entry = pending
        pending = null
    }

    fun cancel() {
        pending = null
    }

    /** The question, while there is one; [onChosen] gets the project the person picked. */
    @Composable
    fun AskProject(projects: List<ProjectSummary>, activeId: String?, onChosen: (String) -> Unit) {
        if (pending == null) return
        SharedProjectChoice(projects, activeId, onCancel = ::cancel) { id ->
            choose()
            onChosen(id)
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
    onChoose: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Add this to which project?") },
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
        confirmButton = { OutlinedButton(onClick = onCancel) { Text("Cancel") } },
    )
}
