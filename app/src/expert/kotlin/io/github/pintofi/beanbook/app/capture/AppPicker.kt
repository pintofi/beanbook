package io.github.pintofi.beanbook.app.capture

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.pintofi.beanbook.app.FullPage
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.DiscardQuestion
import io.github.pintofi.beanbook.app.ui.FolioCheckRow
import io.github.pintofi.beanbook.app.ui.FolioNote
import io.github.pintofi.beanbook.app.ui.OutlinedTextField
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.folioContainer
import io.github.pintofi.beanbook.app.ui.scrollbar
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.NotificationAppRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The apps to read notifications from, as a page: a search field, how many are chosen, and a list of rows with
 * the app's own icon, name and a checkbox. Chosen apps come first, in the order the page opened with. Nothing is
 * saved until Done; Back or Cancel asks first when the ticks have changed.
 */
@Composable
internal fun AppPicker(
    apps: List<LaunchableApp>,
    chosen: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var ticked by rememberSaveable { mutableStateOf(ArrayList(chosen)) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val order = remember(apps) { apps.sortedByDescending { it.packageName in chosen } }
    val twins = remember(apps) { apps.groupBy { it.label }.filterValues { it.size > 1 }.keys }
    val query = search.trim()
    val shown = order.filter {
        query.isEmpty() || it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true)
    }
    val icons = remember { mutableMapOf<String, ImageBitmap?>() }
    val changed = ticked.toSet() != chosen.toSet()
    val back = { close: () -> Unit -> if (changed) asking = true else close() }
    FullPage(
        onDismiss = { if (done) onSave(ticked) else onDismiss() },
        onBack = back,
        leaves = !changed,
    ) { close ->
        if (asking) {
            DiscardQuestion(onDiscard = { asking = false; close() }, onKeep = { asking = false })
        }
        Surface(Modifier.fillMaxSize().clearFocusOnBlankTap()) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = Measure.gutter, vertical = Measure.gap),
                verticalArrangement = Arrangement.spacedBy(Measure.snug),
            ) {
                Text(
                    stringResource(R.string.apps_choose),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(stringResource(R.string.apps_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.apps_count, ticked.size, NotificationAppRules.MAX_APPS),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (ticked.size >= NotificationAppRules.MAX_APPS) {
                    FolioNote(stringResource(R.string.apps_full, NotificationAppRules.MAX_APPS))
                }
                if (shown.isEmpty()) FolioNote(stringResource(R.string.apps_no_match))
                val list = rememberLazyListState()
                LazyColumn(
                    state = list,
                    modifier = Modifier.weight(1f).fillMaxWidth().scrollbar(list),
                    verticalArrangement = Arrangement.spacedBy(Measure.seam),
                ) {
                    itemsIndexed(shown, key = { _, app -> app.packageName }) { index, app ->
                        Surface(shape = BeanbookShape.Folio.at(index, shown.size), color = folioContainer()) {
                            FolioCheckRow(
                                title = app.label,
                                checked = app.packageName in ticked,
                                detail = app.packageName.takeIf { app.label in twins },
                                enabled = NotificationAppRules.canChoose(ticked, app.packageName),
                                onCheckedChange = { add ->
                                    ticked = ArrayList(if (add) ticked + app.packageName else ticked - app.packageName)
                                },
                                leading = { AppIcon(app.packageName, icons) },
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Measure.snug, Alignment.End),
                ) {
                    TonalButton(onClick = { back(close) }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        onClick = {
                            done = true
                            close()
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.apps_done)) }
                }
            }
        }
    }
}

/** The app's own icon in a fixed box, loaded off the main thread and kept while the dialog is open. */
@Composable
internal fun AppIcon(packageName: String, cache: MutableMap<String, ImageBitmap?>) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { Measure.badge.roundToPx() }
    val icon by produceState(cache[packageName], packageName) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { loadIcon(context, packageName, px) }.also { cache[packageName] = it }
        }
    }
    Box(Modifier.size(Measure.badge).clip(BeanbookShape.badge)) {
        icon?.let { Image(it, contentDescription = null) }
    }
}

private fun loadIcon(context: Context, packageName: String, px: Int): ImageBitmap? =
    runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(px, px).asImageBitmap() }.getOrNull()
