package io.github.pintofi.beanbook.app

import androidx.lifecycle.lifecycleScope
import io.github.pintofi.beanbook.app.reminders.ReminderEntry
import kotlinx.coroutines.launch

/**
 * Where a request to open a page goes. The entry form is not a page: it opens over whichever one is showing, so a
 * request for it is a count that only ever opens the form, and never moves the person to Home or closes a form
 * that is already open with something typed in it.
 */
internal fun MainActivity.route(page: String?) {
    when (page?.substringBefore('#')) {
        OpenPage.ADD -> addRequests++
        // A recreated activity or a replay from Recents only shows Home: a rotation must not reopen the form.
        OpenPage.DUE -> requestedSurface = page.replaceFirst(OpenPage.DUE, Surface.HOME.name)
        // A replay only shows Plugins: the check is run again only by the tap itself (see openUpdates).
        OpenPage.UPDATES -> requestedSurface = page.replaceFirst(OpenPage.UPDATES, OpenPage.PLUGINS)
        OpenPage.CAPTURED -> requestedSurface = page.replaceFirst(OpenPage.CAPTURED, Surface.HOME.name)
        else -> requestedSurface = page
    }
}

/**
 * A page asked for by something outside the app. The entry form asks which project first, as shared text does;
 * every other page goes straight there.
 */
internal fun MainActivity.routeFromOutside(page: String?) {
    when (page?.substringBefore('#')) {
        OpenPage.ADD -> share.takeAdd()
        OpenPage.DUE -> openDue(page)
        OpenPage.UPDATES -> openUpdates(page)
        OpenPage.CAPTURED -> openCaptured(page)
        else -> route(page)
    }
}

/**
 * A reminder notice was tapped. What is due is worked out now from the app's own files: with one entry due the form
 * opens for it, otherwise Home shows the list. The tap carried no template or project, so nothing here trusts it.
 */
internal fun MainActivity.openDue(page: String) {
    val app = applicationContext as BeancountApplication
    lifecycleScope.launch {
        val due = app.remindersState.load()
        val only = due.singleOrNull()
        if (only != null) {
            app.remindersState.requested.value = ReminderEntry(only.projectId, only.template, only.dates.first())
        } else {
            route(page)
        }
    }
}

/**
 * A "bank message ready" notice was tapped. What waits is read now from the app's own file: with one entry the form
 * opens for it, with several Home opens and shows the full list, and with none Home just shows. The tap carried no
 * entry, so nothing here trusts it.
 */
internal fun MainActivity.openCaptured(page: String) {
    val app = applicationContext as BeancountApplication
    lifecycleScope.launch {
        val waiting = app.captureInboxState.refresh()
        val only = waiting.singleOrNull()
        if (only != null) {
            app.captureInboxState.requested.value = only
        } else {
            app.captureInboxState.listRequested.value = waiting.size > 1
            route(page)
        }
    }
}

/**
 * The "updates found" notice was tapped. Plugins opens, and if the app was closed since the scheduled check, so
 * the found updates are gone, the check runs again: the tap counts as the person asking. Otherwise the buttons
 * would fall back to the version the catalogue pins.
 */
internal fun MainActivity.openUpdates(page: String) {
    val app = applicationContext as BeancountApplication
    route(page)
    if (app.catalogueState.updates.value.isEmpty() && app.packagesState.updates.value.isEmpty()) {
        app.catalogueState.checkForUpdates()
        app.packagesState.checkForUpdates()
    }
}

/** An intent that reached the running activity: it becomes the activity's intent, then a share or a page request. */
internal fun MainActivity.arrived(intent: android.content.Intent) {
    setIntent(intent)
    share.take(intent)
    OpenPage.request(intent)?.let(::routeFromOutside)
}
