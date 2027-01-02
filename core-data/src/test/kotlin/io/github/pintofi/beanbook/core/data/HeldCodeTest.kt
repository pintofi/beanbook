package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.PluginPolicy
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What arrives by import or restore is marked, so its code stays off until allowed. */
class HeldCodeTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "heldcode-${System.nanoTime()}")
        .apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    private object Expert : PluginPolicy {
        override val allowsUserCode = true
        override val allowsNativeCode = true
        override val allowsAndroidBridge = true
        override val allowsPackageDownload = true
        override val name = "expert"
    }

    private fun folder(name: String, vararg files: Pair<String, String>): File {
        val dir = File(root, name)
        for ((path, text) in files) File(dir, path).apply { parentFile.mkdirs() }.writeText(text)
        return dir
    }

    private fun import(source: File, id: String = "p") =
        ProjectImporter(workspace).import(DirectoryImportSource(source), id, "main.beancount")

    @Test fun `an import is held`() {
        import(folder("in", "main.beancount" to ""))
        assertTrue(HeldCode.isHeld(workspace.projectDir("p")))
        HeldCode.allow(workspace.projectDir("p"))
        assertFalse(HeldCode.isHeld(workspace.projectDir("p")))
    }

    @Test fun `an import does not bring in a plugin already switched on`() {
        val made = folder("made", "main.beancount" to "").also { it.mkdirs() }
        val store = PluginStore(made)
        val body = File(root, "tidy.py").apply { writeText("__plugins__ = []\n") }
        val installed = (store.install(body, Expert, "somewhere") as InstallResult.Installed).plugin
        store.setEnabled(installed.id, true)

        import(made)

        assertEquals(listOf(false), PluginStore(workspace.projectDir("p")).list().map { it.enabled })
    }

    @Test fun `a mark that arrived as a folder is replaced`() {
        import(folder("in", "main.beancount" to "", "plugins/code-held/x" to ""))
        assertTrue(File(workspace.projectDir("p"), "plugins/code-held").isFile)
    }

    @Test fun `a restore in place is held again, also when the plugin list is damaged`() {
        workspace.createProject("r", title = "R")
        HeldCode.allow(workspace.projectDir("r"))
        val staging = folder("staging", "main.beancount" to "", "plugins/installed.json" to "{ not json")

        RestorePlan(workspace, Expert).activate("r", staging)

        assertTrue(HeldCode.isHeld(workspace.projectDir("r")))
    }

    @Test fun `the mark stays on this phone`() {
        import(folder("in", "main.beancount" to ""))
        assertTrue(BackupArchive(workspace).entries("p").none { it.path.endsWith("code-held") })
    }
}
