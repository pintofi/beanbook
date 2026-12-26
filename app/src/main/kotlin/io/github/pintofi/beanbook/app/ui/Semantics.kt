package io.github.pintofi.beanbook.app.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** A content description read from resources where composition still is, which a semantics block is not. */
internal fun Modifier.describedAs(description: String): Modifier = semantics { contentDescription = description }
