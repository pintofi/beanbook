package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.documents.DocumentCapture
import io.github.pintofi.beanbook.core.data.DocumentStore
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.domain.CropQuad
import io.github.pintofi.beanbook.core.domain.PageStyle
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A page whose style the scanner chose is chosen again when it is cropped, because the table is no
 * longer in the count; a page the person styled is left alone, and a result that arrives after the
 * person moved on is dropped (#181).
 */
@RunWith(AndroidJUnit4::class)
class AutomaticStyleTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "auto-style-${System.nanoTime()}").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val quad = CropQuad.whole(100f, 100f)

    private val shared = mutableListOf<android.net.Uri>()

    @After fun clean() {
        root.deleteRecursively()
        shared.forEach { context.contentResolver.delete(it, null, null) }
    }

    private fun capture(choose: suspend (File, CropQuad?) -> PageStyle?): DocumentCapture {
        val workspace = ProjectWorkspace(root)
        return DocumentCapture(context, DocumentStore(workspace), scope, chooseStyle = choose)
    }

    private fun page(name: String) = File(root, name).also { it.writeBytes(byteArrayOf(1)) }

    private fun DocumentCapture.styleOfFirst() = pages.value.pages.first().style

    private fun waitFor(condition: () -> Boolean) = runBlocking {
        withTimeout(5_000) { while (!condition()) kotlinx.coroutines.delay(20) }
    }

    @Test fun anAutomaticPageIsChosenAgainWhenItIsCropped() {
        val capture = capture { _, _ -> PageStyle.GREYSCALE }
        capture.add(page("a.jpg"), PageStyle.DOCUMENT, automatic = true)
        capture.crop(0, quad)
        waitFor { capture.styleOfFirst() == PageStyle.GREYSCALE }
        assertTrue("it stays automatic", capture.pages.value.pages.first().automaticStyle)
    }

    @Test fun aPageThePersonStyledIsLeftAlone() {
        var asked = false
        val capture = capture { _, _ -> asked = true; PageStyle.GREYSCALE }
        capture.add(page("a.jpg"), PageStyle.DOCUMENT, automatic = true)
        capture.restyle(0, PageStyle.COLOUR)
        capture.crop(0, quad)
        runBlocking { kotlinx.coroutines.delay(300) }
        assertEquals(PageStyle.COLOUR, capture.styleOfFirst())
        assertFalse(asked)
    }

    @Test fun aResultThatArrivesAfterThePersonMovedOnIsDropped() {
        val gate = CompletableDeferred<Unit>()
        val capture = capture { _, _ -> gate.await(); PageStyle.GREYSCALE }
        capture.add(page("a.jpg"), PageStyle.DOCUMENT, automatic = true)
        capture.crop(0, quad)
        // While the answer is pending, the person picks a style themselves.
        capture.restyle(0, PageStyle.BLACK_AND_WHITE)
        gate.complete(Unit)
        runBlocking { kotlinx.coroutines.delay(300) }
        assertEquals(PageStyle.BLACK_AND_WHITE, capture.styleOfFirst())
        assertFalse(capture.pages.value.pages.first().automaticStyle)
    }

    /** A PNG in the shared Downloads collection, reachable by a content link like a file from another app. */
    private fun sharedPicture(name: String, mime: String, bytes: ByteArray): android.net.Uri {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
        }
        val uri = context.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
        context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        shared += uri
        return uri
    }

    @Test fun anAttachedPictureBecomesACroppedPageAndAPdfStaysAFile() = runBlocking {
        val picked = CompletableDeferred<File>()
        val capture = DocumentCapture(
            context, DocumentStore(ProjectWorkspace(root)), scope,
            chooseStyle = { file, _ -> picked.complete(file); PageStyle.GREYSCALE },
            detectPage = { quad },
        )
        val png = sharedPicture("receipt-${System.nanoTime()}.png", "image/png", byteArrayOf(1, 2, 3))
        val pdf = sharedPicture("invoice-${System.nanoTime()}.pdf", "application/pdf", byteArrayOf(1, 2, 3))
        capture.attach(context.contentResolver, png)
        capture.attach(context.contentResolver, pdf)
        assertEquals(listOf(true, false), capture.picture.first { it.size == 2 })

        assertFalse("a PDF is never turned into a picture", capture.scanFile(1))
        assertTrue(capture.scanFile(0))

        assertEquals("the picture left the attached files", 1, capture.files.value.size)
        val page = capture.pages.value.pages.single()
        assertEquals(quad, page.crop)
        assertEquals(PageStyle.GREYSCALE, page.style)
        assertTrue("its style was chosen by the scanner", page.automaticStyle)
        assertEquals(page.source, withTimeout(5_000) { picked.await() }.name)
    }
}
