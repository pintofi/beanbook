package io.github.pintofi.beanbook.app

import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.plugins.UpdateNotice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateNoticeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** What is showing after the system has had a moment: posting and cancelling are handed to another process. */
    private fun shown(expected: Set<Int>): Set<Int> {
        repeat(30) {
            val now = manager.activeNotifications.map { it.id }.filter { it in 7204..7205 }.toSet()
            if (now == expected) return now
            Thread.sleep(100)
        }
        return manager.activeNotifications.map { it.id }.filter { it in 7204..7205 }.toSet()
    }

    @Before fun allow() = grantNotifications()

    @After fun clear() {
        manager.cancel(7204)
        manager.cancel(7205)
    }

    @Test
    fun theNoticeThatUpdatesWereFoundGoesWhenTheyHaveBeenInstalled() {
        UpdateNotice.post(context)
        assertEquals(setOf(7204), shown(setOf(7204)))

        UpdateNotice.postInstalled(context)

        assertEquals("only the answer stays", setOf(7205), shown(setOf(7205)))
    }

    @Test
    fun aKeptBackUpdateAlsoReplacesTheFoundNotice() {
        UpdateNotice.post(context)

        UpdateNotice.postNotKept(context)

        assertEquals(setOf(7205), shown(setOf(7205)))
    }
}
