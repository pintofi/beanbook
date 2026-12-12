package io.github.pintofi.beanbook.app.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * The features new in this minor release, one page each, in a sheet like What's new and the tour. Skip is on
 * every page; Back, a tap outside and a swipe down close it too. A feature with an [Feature.open] target has a
 * button that closes the sheet and goes there.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun NewFeaturesSheet(
    version: String,
    features: List<Feature>,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val feature = features[index.coerceIn(0, features.lastIndex)]
    val last = index >= features.lastIndex
    val title = stringResource(R.string.new_features_title, version.substringBeforeLast('.'))
    // The app's own theme choice, not the system's, so a night resource folder would show the wrong picture.
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = BeanbookShape.sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = Measure.gutter)
                .padding(bottom = Measure.section)
                .semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(Measure.snug),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Measure.snug),
            ) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(feature.title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                )
                val alt = stringResource(feature.alt)
                Image(
                    painter = painterResource(if (dark) feature.dark else feature.light),
                    contentDescription = alt,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                )
                Text(stringResource(feature.body), style = MaterialTheme.typography.bodyLarge)
            }
            if (features.size > 1) {
                Text(
                    stringResource(R.string.tour_progress, index + 1, features.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val skipDescription = stringResource(R.string.new_features_skip_describe)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Measure.snug),
                verticalArrangement = Arrangement.spacedBy(Measure.snug),
            ) {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.semantics { contentDescription = skipDescription },
                ) { Text(stringResource(R.string.tour_skip)) }
                if (index > 0) {
                    OutlinedButton(onClick = { index-- }) { Text(stringResource(R.string.tour_previous)) }
                }
                feature.open?.let { page ->
                    OutlinedButton(onClick = { onOpen(page) }) { Text(stringResource(R.string.new_features_open)) }
                }
                Button(onClick = { if (last) onClose() else index++ }) {
                    Text(stringResource(if (last) R.string.done else R.string.tour_next))
                }
            }
        }
    }
}
