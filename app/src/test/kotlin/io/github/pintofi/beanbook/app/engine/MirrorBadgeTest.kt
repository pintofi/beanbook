package io.github.pintofi.beanbook.app.engine

import io.github.pintofi.beanbook.app.ui.MirrorBadge
import io.github.pintofi.beanbook.core.data.FolderEntry
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals

class MirrorBadgeTest {
    @Test fun `a plugin file is shown as never mirrored`() {
        val entry = FolderEntry("p.py", "plugins/p.py", isFolder = false, sizeBytes = 0, modifiedEpochMs = 0)

        assertEquals(MirrorBadge.NEVER, mirrorBadge(entry, File("plugins/p.py"), emptyMap(), emptySet()))
    }
}
