package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.NotificationAppRules
import io.github.pintofi.beanbook.core.domain.NotificationApps
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class NotificationAppStoreTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "apps-${System.nanoTime()}").apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val store = NotificationAppStore(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun `no file means off with no apps`() {
        assertEquals(NotificationApps(), store.load())
    }

    @Test fun `apps and the switch survive a save and a load`() {
        store.save(NotificationApps(true, listOf("com.hdfc.bank", "in.icici")))
        assertEquals(NotificationApps(true, listOf("com.hdfc.bank", "in.icici")), store.load())
    }

    @Test fun `off with nothing chosen leaves no file`() {
        store.save(NotificationApps(true, listOf("com.hdfc.bank")))
        store.save(NotificationApps())
        assertFalse(workspace.notificationAppsFile.exists())
    }

    @Test fun `unusable and repeated names are dropped and the list is capped`() {
        val many = (1..30).map { "com.app$it" }
        val read = store.decode("on\nnot a package\ncom.a.b\ncom.a.b\n" + many.joinToString("\n"))
        assertEquals(NotificationAppRules.MAX_APPS, read.packages.size)
        assertEquals(listOf("com.a.b", "com.app1"), read.packages.take(2))
    }
}
