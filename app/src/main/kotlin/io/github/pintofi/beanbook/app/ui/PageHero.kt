package io.github.pintofi.beanbook.app.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * The one filled surface of a page, holding what the page is about: the open ledger, the last backup, the
 * address to open. Home's cover in the colours of [tone]. A page has one, or none.
 */
@Composable
fun PageHero(
    modifier: Modifier = Modifier,
    tone: FolioTone = FolioTone.ACCENT,
    content: @Composable ColumnScope.() -> Unit,
) {
    val (ground, ink) = tone.colours()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = ground,
        contentColor = ink,
    ) {
        Column(
            modifier = Modifier.padding(Measure.gutter),
            verticalArrangement = Arrangement.spacedBy(Measure.gap),
            content = content,
        )
    }
}

/** What a hero says: a large line, and the words under it. */
@Composable
fun HeroWords(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Measure.tight)) {
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
        Text(detail, style = MaterialTheme.typography.bodyMedium)
    }
}

/** An address as the subject of the page: large, selectable, with a button that copies it. */
@Composable
fun AddressHero(address: String, content: @Composable ColumnScope.() -> Unit = {}) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(address) { mutableStateOf(false) }
    PageHero {
        SelectionContainer {
            Text(address, style = LedgerType.figure.copy(textAlign = TextAlign.Start))
        }
        content()
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(address))
                // Android 13 and later says so itself.
                copied = Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2
            },
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current),
            border = BorderStroke(Measure.hairline, LocalContentColor.current),
        ) { Text(stringResource(if (copied) R.string.address_copied else R.string.copy_address)) }
    }
}
