package io.github.pintofi.beanbook.app.remote

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.data.PendingSubmission
import io.github.pintofi.beanbook.core.data.PendingSubmissionStore
import io.github.pintofi.beanbook.core.domain.PostingDraft
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import io.github.pintofi.beanbook.core.engine.EngineStatus
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** An entry a server cannot keep whole is not sent, and the message says where it is now. */
@RunWith(AndroidJUnit4::class)
class RemoteRefusalTest {
    private val dir = File(
        InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
        "remote-${System.nanoTime()}",
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val draft = TransactionDraft(
        "2026-01-02",
        // A posting comment: one of the things the kept entry still carries when it is read back.
        postings = listOf(PostingDraft("Assets:Fund", comment = "why"), PostingDraft("Assets:Cash")),
    )

    @After fun cleanUp() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test fun aRefusedEntryStaysAndIsSaidToStay() = runBlocking {
        PendingSubmissionStore(File(dir, "remote-pending")).save(PendingSubmission(draft, "k"))
        val state = RemoteState(dir, scope)
        // Nothing listens there; only the refusal, which comes before any request, is looked at.
        state.connect("http://127.0.0.1:1", null, null)
        withTimeout(60_000) { state.status.first { it is EngineStatus.Failed } }

        assertFalse(state.submit(draft))
        assertTrue(state.message.value, state.message.value.orEmpty().endsWith("Your entry is still in the form."))

        state.retryPending()
        val said = state.message.value.orEmpty()
        assertTrue(said, "It is still kept here." in said && "may have reached the server" in said)
    }
}
