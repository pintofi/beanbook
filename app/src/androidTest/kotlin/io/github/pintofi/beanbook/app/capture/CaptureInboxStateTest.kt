package io.github.pintofi.beanbook.app.capture

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.data.CaptureInboxStore
import io.github.pintofi.beanbook.core.data.MessageLayoutStore
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.domain.MessageLayout
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Reading bank messages into the inbox, on a device, with real files. */
@RunWith(AndroidJUnit4::class)
class CaptureInboxStateTest {
    private val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    private val dir = File(cache, "capture-${System.nanoTime()}")
    private val workspace = ProjectWorkspace(dir)
    private val layouts = MessageLayoutStore(workspace)
    private val state = CaptureInboxState(workspace, CaptureInboxStore(workspace), layouts)
    private val message = "Rs.450.00 debited from a/c **1234 on 12-Dec-26 to VPA zomato@upi Ref 998877. OTP is secret"
    private val now = 1_800_000_000_000L

    private val upi = MessageLayout(
        "HDFC UPI", "Rs.{amount} debited from a/c **{ignore} on {date} to VPA {payee} Ref {ignore}",
        currency = "INR", bankAccount = "Assets:Bank:HDFC",
    )

    @After fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun ledger() = workspace.createProject("home", title = "Home")

    @Test fun aMessageALayoutFitsIsKeptAsParsedFieldsOnly() = runBlocking {
        ledger()
        layouts.save("home", listOf(upi))
        val made = state.accept(message, now)!!
        assertEquals("home", made.projectId)
        assertEquals("zomato@upi", made.payee)
        assertEquals(1, state.items.value.size)
        val file = workspace.captureInboxFile.readText()
        assertFalse("the message is not kept", listOf("debited", "1234", "998877").any { it in file })
        assertFalse(file.contains("OTP"))
    }

    @Test fun theSameTransactionAgainIsNotKeptTwice() = runBlocking {
        ledger()
        layouts.save("home", listOf(upi))
        assertTrue(state.accept(message, now) != null)
        assertNull(state.accept(message, now + 60_000))
        assertEquals(1, state.items.value.size)
    }

    @Test fun aMessageNoLayoutFitsIsNotKept() = runBlocking {
        ledger()
        layouts.save("home", listOf(upi))
        assertNull(state.accept("Your OTP is 123456", now))
        assertTrue(state.items.value.isEmpty())
        assertFalse(workspace.captureInboxFile.exists())
    }

    @Test fun removingAnEntryAndAGoneLedgerBothClearIt() = runBlocking {
        ledger()
        layouts.save("home", listOf(upi))
        val made = state.accept(message, now)!!
        state.remove(made.id)
        assertTrue(state.refresh(now).isEmpty())
        state.accept(message, now + 3_600_000)
        workspace.projectDir("home").deleteRecursively()
        assertTrue(state.refresh(now + 3_600_000).isEmpty())
    }

    @Test fun anEntryOlderThanAWeekIsDropped() = runBlocking {
        ledger()
        layouts.save("home", listOf(upi))
        state.accept(message, now)
        assertEquals(1, state.refresh(now + 6L * 24 * 3_600_000).size)
        assertTrue(state.refresh(now + 8L * 24 * 3_600_000).isEmpty())
    }
}
