package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.domain.CapturedEntry
import io.github.pintofi.beanbook.core.domain.Direction
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/** A bank message is forgotten only once the form has taken it. */
@RunWith(AndroidJUnit4::class)
class CapturedTakenTest {
    private val item = CapturedEntry(
        id = "1", projectId = "p", receivedAt = 0, layoutName = "Card", direction = Direction.OUT,
        currency = "EUR", bankAccount = "Assets:Bank", amount = BigDecimal("12.00"), payee = "Shop", date = null,
    )

    @Test fun aRefusedMessageIsNotForgotten() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val share = ShareInbox(InstrumentationRegistry.getInstrumentation().targetContext) {}
        var forgotten = 0
        share.takeCaptured(item) { forgotten++ }
        share.applied(used = false)
        assertEquals(0, forgotten)
        share.takeCaptured(item) { forgotten++ }
        share.applied(used = true)
        share.applied(used = true)
        assertEquals(1, forgotten)
    }
}
