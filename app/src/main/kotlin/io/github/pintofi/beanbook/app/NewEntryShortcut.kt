package io.github.pintofi.beanbook.app

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import io.github.pintofi.beanbook.app.R

/**
 * The launcher's long-press "New entry". It opens the entry form through [OpenPage] like the add-entry
 * widget does, and the page name is checked there; nothing is written until the person presses Save.
 *
 * Added at start-up rather than declared in XML, because a static shortcut names its package as text and the
 * two editions and the debug builds have different ones.
 */
internal object NewEntryShortcut {

    const val ID = "new_entry"

    fun install(context: Context) {
        runCatching {
            val shortcut = ShortcutInfo.Builder(context, ID)
                .setShortLabel(context.getString(R.string.shortcut_new_entry_short))
                .setLongLabel(context.getString(R.string.shortcut_new_entry_long))
                .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_new_entry))
                .setIntent(
                    Intent(context, MainActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .putExtra(OpenPage.EXTRA, OpenPage.ADD)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
                .build()
            context.getSystemService(ShortcutManager::class.java)?.dynamicShortcuts = listOf(shortcut)
        }
    }
}
