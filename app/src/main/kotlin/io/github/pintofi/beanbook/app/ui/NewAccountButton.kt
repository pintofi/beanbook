package io.github.pintofi.beanbook.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.opensPage

/** An account wanted by a field of the entry form: opened under [root] by [date], and handed back to [use]. */
internal class AccountRequest(val root: String, val date: String, val use: (String) -> Unit)

/** Opens Accounts over the entry form; null outside it, and where no account can be opened. */
internal val LocalNewAccount = staticCompositionLocalOf<((AccountRequest) -> Unit)?> { null }

/** Set while Accounts is open over the entry form. */
internal val LocalAccountRequest = staticCompositionLocalOf<AccountRequest?> { null }

/** The button at the end of an account field that opens a new account for it. */
@Composable
internal fun newAccountButton(
    field: String,
    typed: String,
    date: String,
    use: (String) -> Unit,
): (@Composable () -> Unit)? {
    val open = LocalNewAccount.current ?: return null
    return {
        val focus = LocalFocusManager.current
        val describe = stringResource(R.string.new_account_for, field)
        IconButton(
            onClick = {
                focus.clearFocus()
                // What is typed says which of the five to start in.
                open(AccountRequest(typed.substringBefore(':'), date, use))
            },
            modifier = Modifier
                .opensPage(TextFieldDefaults.tonalColors().unfocusedContainerColor, 24.dp)
                .semantics { contentDescription = describe },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.Add, contentDescription = null) }
    }
}
