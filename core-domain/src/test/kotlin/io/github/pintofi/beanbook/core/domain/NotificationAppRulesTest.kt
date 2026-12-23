package io.github.pintofi.beanbook.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationAppRulesTest {
    private val rules = NotificationApps(true, listOf("com.hdfc.bank"))

    @Test fun `only a chosen app is allowed, and never Beanbook itself`() {
        assertTrue(NotificationAppRules.allows(rules, "com.hdfc.bank", "io.beanbook"))
        assertFalse(NotificationAppRules.allows(rules, "com.hdfc.bank.fake", "io.beanbook"))
        assertFalse(NotificationAppRules.allows(rules, "com.other", "io.beanbook"))
        assertFalse(NotificationAppRules.allows(rules, null, "io.beanbook"))
        val ownChosen = NotificationApps(true, listOf("io.beanbook"))
        assertFalse(NotificationAppRules.allows(ownChosen, "io.beanbook", "io.beanbook"))
        assertFalse(NotificationAppRules.allows(rules.copy(enabled = false), "com.hdfc.bank", "io.beanbook"))
    }

    @Test fun `a chosen app can always be unticked, a new one only below the limit`() {
        val full = List(NotificationAppRules.MAX_APPS) { "com.bank.app$it" }
        assertTrue(NotificationAppRules.canChoose(full.drop(1), "com.new.app"))
        assertFalse(NotificationAppRules.canChoose(full, "com.new.app"))
        assertTrue(NotificationAppRules.canChoose(full, "com.bank.app3"))
    }

    @Test fun `a package name is cleaned or refused`() {
        assertEquals("com.hdfc.bank", NotificationAppRules.clean(" com.hdfc.bank "))
        assertNull(NotificationAppRules.clean("hdfc"))
        assertNull(NotificationAppRules.clean("com.hdfc bank"))
        assertNull(NotificationAppRules.clean("com..bank"))
        assertNull(NotificationAppRules.clean(""))
    }
}
