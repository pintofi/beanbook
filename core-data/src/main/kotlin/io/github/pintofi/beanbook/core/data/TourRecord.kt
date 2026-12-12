package io.github.pintofi.beanbook.core.data

import java.io.File

/**
 * Whether the app tour is waiting to be shown: one line in the state folder, `due` or `seen`.
 *
 * A missing or unreadable file means not due, so an install that is updated, or a screenshot run that clears
 * the app's data, never gets the tour. Setting up a ledger marks it due; closing it, however it is closed,
 * marks it seen, and a seen tour never becomes due again.
 */
class TourRecord(private val stateDir: File) {

    private val file get() = File(stateDir, "tour")

    private fun line(): String? = runCatching { file.takeIf { it.isFile }?.readText()?.trim() }.getOrNull()

    fun isDue(): Boolean = line() == DUE

    /** Makes the tour due, unless it has been seen already. */
    fun markDue() {
        if (line() != SEEN) write(DUE)
    }

    fun markSeen() = write(SEEN)

    private fun write(value: String) {
        stateDir.mkdirs()
        val tmp = File(stateDir, "tour.tmp")
        tmp.writeText("$value\n")
        check(tmp.renameTo(file)) { "could not record the tour" }
    }

    private companion object {
        const val DUE = "due"
        const val SEEN = "seen"
    }
}
