package io.github.pintofi.beanbook.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.mirror.MirrorStatus

/**
 * Reads the Files folder again when a mirror pass ends, so a pushed file stops saying "Changed since last
 * mirrored". An extension for the reason the others here are: `MainActivity` is at detekt's `LargeClass` limit.
 */
@Suppress("UnusedReceiverParameter")
@Composable
internal fun MainActivity.RefreshFilesAfterMirror(app: BeancountApplication) {
    val status by app.mirror.status.collectAsStateWithLifecycle()
    val running = status is MirrorStatus.Comparing || status is MirrorStatus.Copying
    LaunchedEffect(status) { if (!running) app.editorController.refresh() }
}

/** Marks the rows again when the files the ledger reads change, for example after an include is added. */
@Suppress("UnusedReceiverParameter")
@Composable
internal fun MainActivity.FollowLedgerFiles(app: BeancountApplication) {
    val ledger by app.ledgerState.snapshot.collectAsStateWithLifecycle()
    val files = ledger?.includedFiles.orEmpty().toSet()
    LaunchedEffect(files) { app.editorController.ledgerFilesChanged(files) }
}
