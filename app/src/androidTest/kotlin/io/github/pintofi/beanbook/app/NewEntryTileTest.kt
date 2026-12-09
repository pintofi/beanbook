package io.github.pintofi.beanbook.app

import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NewEntryTileTest {

    @Test
    fun the_tile_can_be_bound_only_by_the_system() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val info = ctx.packageManager.getServiceInfo(ComponentName(ctx, NewEntryTile::class.java), 0)
        assertTrue(info.exported)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", info.permission)
    }

    @Test
    fun the_tile_opens_the_entry_form_in_the_existing_task() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = OpenPage.intent(ctx, OpenPage.ADD)
        assertEquals(OpenPage.ADD, intent.getStringExtra(OpenPage.EXTRA))
        val wanted = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
        assertEquals(wanted, intent.flags and wanted)
    }
}
