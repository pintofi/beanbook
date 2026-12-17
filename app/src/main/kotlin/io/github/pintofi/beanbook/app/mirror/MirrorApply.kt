package io.github.pintofi.beanbook.app.mirror

import kotlinx.coroutines.CancellationException

/** Applies a pass's actions one by one, so one file that cannot be handled does not stop the others. */
internal object MirrorApply {

    /**
     * Runs [effect] for each action and returns a line for every one that threw.
     *
     * The folder going away (a revoked grant, an unreachable folder) ends the whole pass, as does cancellation:
     * nothing after it could work either, and the caller reports that as a lost folder.
     */
    @Suppress("TooGenericExceptionCaught", "ThrowsCount") // any one file may fail in any way
    suspend fun <A> each(
        actions: List<A>,
        name: (A) -> String,
        effect: suspend (A) -> Unit,
    ): List<String> {
        val failed = mutableListOf<String>()
        for (action in actions) {
            try {
                effect(action)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                if (e.message?.contains("no longer reachable") == true) throw e
                failed += "${name(action)}: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return failed
    }
}
