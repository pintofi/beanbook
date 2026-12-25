package io.github.pintofi.beanbook.app.ui

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

/** Plain text, ready for the clipboard. */
internal fun plainClip(text: String) = ClipEntry(ClipData.newPlainText(null, text))
