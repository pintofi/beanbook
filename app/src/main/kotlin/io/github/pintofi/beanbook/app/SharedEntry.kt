package io.github.pintofi.beanbook.app

import android.content.Context
import android.content.Intent
import android.widget.Toast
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
