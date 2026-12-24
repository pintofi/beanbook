package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** One line of an [OverflowMenu]. [describe] is what a screen reader says when [label] does not name enough. */
class MenuAction(
    val label: String,
    val describe: String? = null,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    /** Deletes or removes something: drawn in the error colour, in a group of its own. */
    val removes: Boolean = false,
    val onClick: () -> Unit,
)

/** The three-dot button for what a row or screen can do besides its main action, in grouped menus. */
@Composable
fun OverflowMenu(describe: String, actions: List<MenuAction>, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        IconButton(
            onClick = { open = true },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = describe },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.MoreVert, contentDescription = null) }
        DropdownMenuPopup(expanded = open, onDismissRequest = { open = false }) {
            val groups = actions.partition { !it.removes }.toList().filter { it.isNotEmpty() }
            groups.forEachIndexed { index, group ->
                if (index > 0) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(index, groups.size)) {
                    group.forEachIndexed { at, action ->
                        MenuLine(action, menuItemShape(at, group.size)) { open = false }
                    }
                }
            }
        }
    }
}

/** The shape of item [at] of [count] within one group of a menu. */
@Composable
internal fun menuItemShape(at: Int, count: Int): Shape = when {
    count == 1 -> MenuDefaults.standaloneItemShape
    at == 0 -> MenuDefaults.leadingItemShape
    at == count - 1 -> MenuDefaults.trailingItemShape
    else -> MenuDefaults.middleItemShape
}

@Composable
private fun MenuLine(action: MenuAction, shape: Shape, onChosen: () -> Unit) {
    val error = MaterialTheme.colorScheme.error
    val describe = action.describe
    DropdownMenuItem(
        onClick = {
            onChosen()
            action.onClick()
        },
        text = { Text(action.label) },
        shape = shape,
        modifier = if (describe != null) Modifier.semantics { contentDescription = describe } else Modifier,
        leadingIcon = action.icon?.let { icon -> { Icon(icon, contentDescription = null) } },
        enabled = action.enabled,
        colors = if (action.removes) {
            MenuDefaults.itemColors(textColor = error, leadingIconColor = error)
        } else {
            MenuDefaults.itemColors()
        },
    )
}

/** A menu's chosen item in the accent's container, not Material's tertiary one, which this app uses nowhere. */
@Composable
internal fun menuChoiceColours() = MenuDefaults.selectableItemColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
)
