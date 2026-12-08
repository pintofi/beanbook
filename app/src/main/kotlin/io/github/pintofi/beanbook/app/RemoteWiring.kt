package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.ui.RemoteUi
import io.github.pintofi.beanbook.app.web.AllowlistWebViewClient
import io.github.pintofi.beanbook.core.engine.EngineStatus
import io.github.pintofi.beanbook.core.engine.ReportPath
import io.github.pintofi.beanbook.engine.remote.ServerCapabilities

/** The Remote page state, and the Reports hand-over when a server is connected. Kept out of [MainActivity] for size. */
internal fun remoteUi(
    app: BeancountApplication,
    status: EngineStatus,
    capabilities: ServerCapabilities?,
    pendingRetry: Boolean,
    message: String?,
) = RemoteUi(
    status = status,
    capabilities = capabilities,
    savedAddress = app.remoteState.savedAddress,
    savedUsername = app.remoteState.savedUsername,
    pendingRetry = pendingRetry,
    message = message,
    reports = (status as? EngineStatus.Serving)?.let {
        val url = app.remoteState.reportUrl(ReportPath.INCOME_STATEMENT)
        val origins = app.remoteState.allowedOrigins()
        if (url == null || origins.isEmpty()) {
            null
        } else {
            RemoteReports(url, origins) {
                app.remoteState.httpAuth()?.let { (user, secret) -> AllowlistWebViewClient.HttpAuth(user, secret) }
            }
        }
    },
    onConnect = { address, username, secret ->
        app.remoteState.connect(address, username, secret)
        secret?.fill(' ')
    },
    onDisconnect = { app.remoteState.disconnect() },
    onForget = { app.remoteState.forget() },
    onRetry = { app.remoteState.retryPending() },
    onDiscard = { app.remoteState.discardPending() },
)
