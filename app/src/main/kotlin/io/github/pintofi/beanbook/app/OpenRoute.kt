package io.github.pintofi.beanbook.app

/**
 * Where a request to open a page goes. The entry form is not a page: it opens over whichever one is showing, so a
 * request for it is a count that only ever opens the form, and never moves the person to Home or closes a form
 * that is already open with something typed in it.
 */
internal fun MainActivity.route(page: String?) {
    if (page?.substringBefore('#') == OpenPage.ADD) addRequests++ else requestedSurface = page
}

/** An intent that reached the running activity: it becomes the activity's intent, then a share or a page request. */
internal fun MainActivity.arrived(intent: android.content.Intent) {
    setIntent(intent)
    share.take(intent)
    OpenPage.request(intent)?.let(::route)
}
