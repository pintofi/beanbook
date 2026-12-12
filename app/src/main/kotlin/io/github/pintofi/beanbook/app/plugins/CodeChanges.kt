package io.github.pintofi.beanbook.app.plugins

import kotlinx.coroutines.sync.Mutex

/**
 * One change to plugin or package code at a time, across every screen and any background run.
 *
 * Installing, updating, going back and removing all move folders the engine reads, and two of them at once
 * would race in the same folders. A change takes the turn with [tryStart], and gives it back with [finish]
 * when it ends, however it ends. A second one is told to try again rather than queued.
 */
object CodeChanges {
    private val turn = Mutex()

    const val BUSY = "Could not start: another install is running. Try again when it ends."

    fun tryStart(): Boolean = turn.tryLock()

    fun finish() {
        if (turn.isLocked) turn.unlock()
    }
}
