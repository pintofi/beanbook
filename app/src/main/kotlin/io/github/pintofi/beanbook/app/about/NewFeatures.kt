package io.github.pintofi.beanbook.app.about

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

/** One new feature on the page shown after What's new: a picture, a title and a line or two. */
internal class Feature(
    @StringRes val title: Int,
    @StringRes val body: Int,
    /** What the picture shows, for a screen reader. */
    @StringRes val alt: Int,
    @DrawableRes val light: Int,
    @DrawableRes val dark: Int,
    /** An [io.github.pintofi.beanbook.app.OpenPage] value to offer a button that opens that page. */
    val open: String? = null,
    /** Left out of the Play edition, which does not have the feature. */
    val expertOnly: Boolean = false,
)

/**
 * The page for the current minor release, as its version and features, or null while there is none.
 *
 * Replaced, not added to, at each x.y.0: the earlier page's strings and pictures are deleted with it, so the
 * app never carries old pages and never repeats one (the version shown is remembered by `WhatsNewRecord`).
 * `NewFeaturesTest` fails a build whose version has reached a new minor without its page.
 */
internal val NEW_FEATURES: Pair<String, List<Feature>>? = null

/** [NEW_FEATURES] as this edition shows it: without the Expert-only features in Play, and null when none is left. */
internal fun newFeaturesPage(): Pair<String, List<Feature>>? = NEW_FEATURES?.let { (version, all) ->
    all.filter { !it.expertOnly || io.github.pintofi.beanbook.app.BuildConfig.FLAVOR != "play" }
        .takeIf { it.isNotEmpty() }?.let { version to it }
}
