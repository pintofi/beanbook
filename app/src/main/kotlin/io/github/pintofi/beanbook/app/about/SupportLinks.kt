package io.github.pintofi.beanbook.app.about

import io.github.pintofi.beanbook.app.MoreSection
import io.github.pintofi.beanbook.app.Surface

/** Where the editions are explained, in the public repository. Nothing is fetched from it. */
internal const val EDITIONS_URL = "https://github.com/PintoFi/beanbook/blob/main/docs/editions.md"

/** The user guide in the public repository. Help opens it in the browser; nothing is fetched by the app. */
internal const val HELP_URL = "https://github.com/PintoFi/beanbook/blob/main/docs/help.md"

private const val GUIDE = "https://github.com/PintoFi/beanbook/blob/main/docs/"

/**
 * The guide page for what is on screen, or null where there is none. Every `when` is exhaustive on purpose:
 * a new screen does not compile until someone decides which page it opens. Pages are never renamed
 * ([HelpLinksTest]), so each address here also goes in shipped-help-urls.txt.
 */
internal fun helpUrl(surface: Surface, section: MoreSection?, adding: Boolean): String? {
    val page = when {
        adding -> "entries.md"
        surface == Surface.MORE && section != null -> sectionPage(section)
        else -> surfacePage(surface)
    }
    return page?.let { GUIDE + it }
}

private fun surfacePage(surface: Surface) = when (surface) {
    Surface.HOME -> "home.md"
    Surface.JOURNAL -> "journal.md"
    Surface.BALANCES -> "balances.md"
    Surface.REPORTS -> "reports.md"
    Surface.MORE -> "help.md"
}

private fun sectionPage(section: MoreSection) = when (section) {
    MoreSection.PROJECTS -> "ledgers.md"
    MoreSection.FILES -> "files-and-editor.md"
    MoreSection.ACCOUNTS -> "accounts.md"
    MoreSection.ENTRY_FILES -> "entry-files.md"
    MoreSection.DOCUMENTS -> "documents-and-scanning.md"
    MoreSection.BACKUP -> "backup-and-restore.md"
    MoreSection.MIRROR -> "mirror.md"
    MoreSection.REMOTE -> "remote.md"
    MoreSection.SHARING -> "share-on-wifi.md"
    MoreSection.PLUGINS -> "plugins.md"
    MoreSection.APPEARANCE -> "appearance.md"
    MoreSection.SCRIPTS -> "scripts.md"
    MoreSection.DIAGNOSTICS -> "troubleshooting.md#reporting-a-problem"
    MoreSection.LICENCES, MoreSection.ABOUT -> null
}

/** The list of language and number format codes, behind the help button of the setup field. */
internal const val LOCALE_FORMATS_URL = "https://www.localeplanet.com/icu/"

/** A guide page and what it is about, for the Help action in the top bar. */
internal data class HelpLink(val url: String, val topic: String)

/** The Help action for what is on screen, or null where the guide has no page for it. */
internal fun helpLink(surface: Surface, section: MoreSection?, adding: Boolean): HelpLink? {
    val url = helpUrl(surface, section, adding) ?: return null
    val topic = when {
        adding -> "the entry form"
        surface == Surface.MORE && section != null -> section.label
        else -> surface.label
    }
    return HelpLink(url, topic)
}

/** Another edition, as the one running describes it. */
internal data class OtherEdition(
    val name: String,
    val summary: String,
    val differences: List<String>,
    val url: String,
)
