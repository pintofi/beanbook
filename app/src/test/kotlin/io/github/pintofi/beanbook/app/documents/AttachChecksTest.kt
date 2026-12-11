package io.github.pintofi.beanbook.app.documents

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AttachChecksTest {
    private val own = "io.github.pintofi.beanbook.documents"

    private fun refusal(scheme: String = "content", authority: String = "media", mime: String?, ext: String) =
        AttachChecks.refusal(scheme, authority, own, mime, ext, shared = true)

    @Test fun `a jpeg png or pdf whose extension agrees is accepted`() {
        assertNull(refusal(mime = "image/jpeg", ext = "jpg"))
        assertNull(refusal(mime = "image/jpeg", ext = "jpeg"))
        assertNull(refusal(mime = "image/png", ext = "png"))
        assertNull(refusal(mime = "application/pdf", ext = "pdf"))
    }

    @Test fun `a file link or Beanbook's own provider is refused`() {
        assertNotNull(refusal(scheme = "file", mime = "image/png", ext = "png"))
        assertNotNull(refusal(authority = own, mime = "image/png", ext = "png"))
    }

    @Test fun `a type that can carry script is refused`() {
        assertNotNull(refusal(mime = "image/svg+xml", ext = "svg"))
        assertNotNull(refusal(mime = "text/html", ext = "html"))
    }

    @Test fun `an allowed type with a wrong extension is refused`() {
        assertNotNull(refusal(mime = "image/png", ext = "svg"))
        assertNotNull(refusal(mime = "application/pdf", ext = "html"))
        assertNotNull(refusal(mime = null, ext = "pdf"))
    }

    @Test fun `a picked file is not limited to the three types`() {
        assertNull(AttachChecks.refusal("content", "media", own, "image/webp", "webp", shared = false))
    }

    @Test fun `a copy over the cap stops and says so`() {
        val out = ByteArrayOutputStream()
        val copied = AttachChecks.copyCapped(ByteArrayInputStream(ByteArray(10)), out, max = 10)
        assertEquals(10L, copied)
        val over = ByteArrayInputStream(ByteArray(11))
        assertNotNull(runCatching { AttachChecks.copyCapped(over, ByteArrayOutputStream(), 10) }.exceptionOrNull())
    }
}
