package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.web.FavaWebView
import io.github.pintofi.beanbook.app.web.RetainedWebView
import io.github.pintofi.beanbook.core.engine.OriginAllowlist
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A restarted server or another ledger changes the retained page's address; its cover has to lift again. */
@RunWith(AndroidJUnit4::class)
class ReportAddressChangeTest {

    @get:Rule val compose = createComposeRule()

    private val socket = ServerSocket(0, 0, java.net.InetAddress.getByName("127.0.0.1"))

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (e: java.io.IOException) { break }
                thread(isDaemon = true) {
                    client.use {
                        val reader = it.getInputStream().bufferedReader()
                        while (!reader.readLine().isNullOrBlank()) { /* the request headers */ }
                        it.getOutputStream().write(
                            "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nConnection: close\r\n\r\n<p>report</p>"
                                .toByteArray(),
                        )
                    }
                }
            }
        }
    }

    @After fun stop() {
        socket.close()
    }

    @Test fun theCoverLiftsForASecondAddress() {
        val origin = "http://127.0.0.1:${socket.localPort}"
        var url by mutableStateOf("$origin/first/")
        compose.setContent {
            val page = remember { RetainedWebView() }
            FavaWebView(url = url, allowlist = OriginAllowlist(setOf(origin)), retained = page)
        }
        fun uncovered() = compose.onAllNodesWithText("Drawing the report…").fetchSemanticsNodes().isEmpty()
        compose.waitUntil(20_000) { uncovered() }

        compose.runOnIdle { url = "$origin/second/" }
        compose.waitUntil(20_000) { uncovered() }
    }
}
