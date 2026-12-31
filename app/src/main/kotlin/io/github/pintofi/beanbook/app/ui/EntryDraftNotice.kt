package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.data.EntryDraft

/**
 * The entry being typed, kept while the app may be killed.
 *
 * @property restored what is kept now, put into the form when it opens. Asked each time: the handle outlives
 * the save or Discard that forgets it.
 * @property onChange keeps the form as it is now, or with null forgets it; called a moment after typing stops.
 * @property onDiscard forgets what was kept, when the person throws the entry away.
 */
class EntryDraftHandle(
    private val kept: () -> EntryDraft?,
    val onChange: suspend (EntryDraft?) -> Unit,
    val onDiscard: () -> Unit,
) {
    val restored: EntryDraft? get() = kept()
}

/** Says the form was filled in from what was kept, and lets the person start again. */
@Composable
internal fun PickedUpNotice(onDiscard: () -> Unit, modifier: Modifier = Modifier) {
    Notice(NoticeTone.QUIET, modifier = modifier.padding(bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Picked up where you left off.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            TonalButton(colors = destructiveButtonColors(),
                onClick = onDiscard,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.discard)) }
        }
    }
}
