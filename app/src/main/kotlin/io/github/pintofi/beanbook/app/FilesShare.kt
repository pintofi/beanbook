package io.github.pintofi.beanbook.app

import android.content.Intent
import androidx.core.content.FileProvider
import io.github.pintofi.beanbook.core.data.FolderEntry
import java.io.File

/**
 * Hands one file from Files to whatever the person picks. The file is copied into the cache first, so the
 * temporary read grant covers that copy and nothing else in the ledger; the copy is replaced on the next share.
 * An extension for the reason the others here are: `MainActivity` is at detekt's `LargeClass` limit.
 */
internal fun MainActivity.shareLedgerFile(app: BeancountApplication, projectId: String, entry: FolderEntry) {
    val source = File(app.workspace.projectDir(projectId), entry.relativePath)
    val shared = runCatching {
        val dir = File(cacheDir, "shared-files").apply { deleteRecursively(); mkdirs() }
        val copy = source.copyTo(File(dir, entry.name), overwrite = true)
        FileProvider.getUriForFile(this, "$packageName.documents", copy)
    }.getOrNull()
    if (shared == null) {
        saveMessage = getString(R.string.files_share_failed)
        return
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = contentResolver.getType(shared) ?: "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, shared)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { startActivity(Intent.createChooser(intent, getString(R.string.files_share_chooser))) }
        .onFailure { saveMessage = getString(R.string.files_share_failed) }
}
