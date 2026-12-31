package io.github.pintofi.beanbook.app.about

import io.github.pintofi.beanbook.app.MoreSection
import io.github.pintofi.beanbook.app.Surface

/** Where the editions are explained, on the public Wiki. Nothing is fetched from it. */
internal const val EDITIONS_URL = "https://github.com/PintoFi/beanbook/wiki/Editions"

/** The user guide on the public Wiki. Help opens it in the browser; nothing is fetched by the app. */
internal const val HELP_URL = "https://github.com/PintoFi/beanbook/wiki/Home"

private const val GUIDE = "https://github.com/PintoFi/beanbook/wiki/"

/**
 * The guide page for what is on screen, or null where there is none. Every `when` is exhaustive on purpose:
 * a new screen does not compile until someone decides which page it opens. Pages are never renamed
 * ([HelpLinksTest]), so each address here also goes in shipped-help-urls.txt.
 */
internal fun helpUrl(surface: Surface, section: MoreSection?, adding: Boolean): String? {
    val page = when {
        adding -> "Entries"
        surface == Surface.MORE && section != null -> sectionPage(section)
        else -> surfacePage(surface)
    }
    return page?.let { GUIDE + it }
}

private fun surfacePage(surface: Surface) = when (surface) {
    Surface.HOME -> "Home-screen"
    Surface.JOURNAL -> "Journal"
    Surface.BALANCES -> "Balances"
    Surface.REPORTS -> "Reports"
    Surface.MORE -> "Home"
}

private fun sectionPage(section: MoreSection) = when (section) {
    MoreSection.PROJECTS -> "Ledgers"
    MoreSection.FILES -> "Files-and-editor"
    MoreSection.ACCOUNTS -> "Accounts"
    MoreSection.ENTRY_FILES -> "Entry-files"
    MoreSection.DOCUMENTS -> "Documents-and-scanning"
    MoreSection.BACKUP -> "Backup-and-restore"
    MoreSection.MIRROR -> "Mirror"
    MoreSection.REMOTE -> "Remote"
    MoreSection.SHARING -> "Share-on-wifi"
    MoreSection.PLUGINS -> "Plugins"
    MoreSection.APPEARANCE -> "Appearance"
    MoreSection.SCRIPTS -> "Scripts"
    MoreSection.DIAGNOSTICS -> "Troubleshooting#reporting-a-problem"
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
