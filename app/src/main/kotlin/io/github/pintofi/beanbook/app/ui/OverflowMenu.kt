package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** One line of an [OverflowMenu]. [describe] is what a screen reader says, naming what it acts on. */
class MenuAction(
    val label: String,
    val describe: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    /** Deletes or removes something: drawn in the error colour, under a line of its own. */
    val removes: Boolean = false,
    val onClick: () -> Unit,
)

/** The three-dot button for what a row can do besides its main action. */
@Composable
fun OverflowMenu(describe: String, actions: List<MenuAction>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = describe },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.MoreVert, contentDescription = null) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.forEach { action ->
                if (action.removes && actions.size > 1) HorizontalDivider()
                val error = MaterialTheme.colorScheme.error
                DropdownMenuItem(
                    text = { Text(action.label) },
                    onClick = {
                        open = false
                        action.onClick()
                    },
                    modifier = Modifier.semantics { contentDescription = action.describe },
                    leadingIcon = { Icon(action.icon, contentDescription = null) },
                    enabled = action.enabled,
                    colors = if (action.removes) {
                        MenuDefaults.itemColors(textColor = error, leadingIconColor = error)
                    } else {
                        MenuDefaults.itemColors()
                    },
                )
            }
        }
    }
}
