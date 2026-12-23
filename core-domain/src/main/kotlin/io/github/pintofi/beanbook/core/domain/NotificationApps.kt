package io.github.pintofi.beanbook.core.domain

/** The apps whose notifications are read, and whether reading is on at all. */
data class NotificationApps(val enabled: Boolean = false, val packages: List<String> = emptyList())

/** Which notifications are read: only those posted by an app the person chose, and never one with a code in it. */
object NotificationAppRules {
    const val MAX_APPS = 20

    /** An app already chosen can always be unticked; a new one only while there is room. */
    fun canChoose(chosen: List<String>, packageName: String): Boolean =
        packageName in chosen || chosen.size < MAX_APPS

    private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    /** The package name as it is kept, or null when it cannot be one. */
    fun clean(typed: String): String? = typed.trim().takeIf { it.length <= 150 && PACKAGE.matches(it) }

    /**
     * Whether a notification from [packageName] may be looked at. This is asked before any of its text is read, so a
     * notification from any other app, or from Beanbook itself, is never opened.
     */
    fun allows(rules: NotificationApps, packageName: String?, own: String): Boolean =
        rules.enabled && packageName != null && packageName != own && packageName in rules.packages
}
