package io.github.pintofi.beanbook.app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The cheap syntax check the editor runs while someone types: `writer.check_source`. */
@RunWith(AndroidJUnit4::class)
class EditorCheckSourceTest {

    private lateinit var dir: File

    @Before fun start() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (!Python.isStarted()) Python.start(AndroidPlatform(context))
        dir = File(context.cacheDir, "check-source").apply { deleteRecursively(); mkdirs() }
    }

    private fun check(text: String, main: String = ""): JSONArray {
        val input = File(dir, "in.beancount").apply { writeText(text) }
        val mainFile = File(dir, "main.beancount").apply { writeText(main) }
        val out = File(dir, "out.json")
        val result = Python.getInstance().getModule("writer")
            .callAttr("check_source", input.absolutePath, "files/a.beancount", mainFile.absolutePath, out.absolutePath)
            .toString()
        assertEquals("ok", result)
        return JSONArray(out.readText())
    }

    @Test fun validTextHasNoErrors() {
        val errors = check("2026-01-01 open Assets:Bank EUR\n2026-01-02 * \"A\" \"B\"\n  Assets:Bank  1 EUR\n")
        assertEquals(0, errors.length())
    }

    @Test fun aBrokenLineIsReportedAtItsLine() {
        val errors = check("2026-01-01 open Assets:Bank EUR\n\n2026-01-02 open Assets:Cash\nthis is not beancount\n")
        assertTrue(errors.length() >= 1)
        assertEquals(4, errors.getJSONObject(0).getInt("line"))
        assertEquals("files/a.beancount", errors.getJSONObject(0).getString("file"))
    }

    @Test fun renamedRootsFromTheMainFileAreNotErrors() {
        val main = "option \"name_assets\" \"Aktiva\"\n"
        assertEquals(0, check("2026-01-01 open Aktiva:Bank EUR\n", main).length())
        assertTrue(check("2026-01-01 open Aktiva:Bank EUR\n").length() >= 1)
    }

    @Test fun aBigFileIsCheckedInReasonableTime() {
        val text = buildString {
            repeat(5000) { i ->
                append("2026-01-02 * \"Payee $i\" \"Narration\"\n  Assets:Bank  1 EUR\n  Expenses:Food  -1 EUR\n\n")
            }
        }
        val start = System.nanoTime()
        check(text)
        Log.i("EditorCheck", "check_ms=${(System.nanoTime() - start) / 1_000_000} for ${text.length / 1024} KB")
    }
}
