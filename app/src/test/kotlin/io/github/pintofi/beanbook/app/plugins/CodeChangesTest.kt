package io.github.pintofi.beanbook.app.plugins

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeChangesTest {

    @Test
    fun a_second_change_is_refused_until_the_first_ends() {
        assertTrue(CodeChanges.tryStart())
        try {
            assertFalse(CodeChanges.tryStart())
        } finally {
            CodeChanges.finish()
        }
        assertTrue(CodeChanges.tryStart())
        CodeChanges.finish()
    }

    @Test
    fun finishing_without_a_turn_is_harmless() {
        CodeChanges.finish()
        assertTrue(CodeChanges.tryStart())
        CodeChanges.finish()
    }
}
