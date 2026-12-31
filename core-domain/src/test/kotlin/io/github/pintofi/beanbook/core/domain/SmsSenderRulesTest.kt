package io.github.pintofi.beanbook.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmsSenderRulesTest {
    private val hdfc = listOf("HDFCBK")

    @Test fun `a chosen name matches a whole piece between dashes and the whole address`() {
        assertTrue(SmsSenderRules.matches(hdfc, "VM-HDFCBK"))
        assertTrue(SmsSenderRules.matches(hdfc, "AD-HDFCBK-S"))
        assertTrue(SmsSenderRules.matches(hdfc, "hdfcbk"))
        assertTrue(SmsSenderRules.matches(listOf("VM-HDFCBK"), "VM-HDFCBK"))
        assertTrue(SmsSenderRules.matches(listOf("+919812345678"), "+919812345678"))
    }

    @Test fun `a name that is only part of a piece, or another sender, does not match`() {
        assertFalse(SmsSenderRules.matches(listOf("HDFC"), "VM-HDFCBK"))
        assertFalse(SmsSenderRules.matches(hdfc, "VM-NOTHDFCBK"))
        assertFalse(SmsSenderRules.matches(hdfc, "VM-ICICIB"))
        assertFalse(SmsSenderRules.matches(hdfc, "+919812345678"))
        assertFalse(SmsSenderRules.matches(hdfc, null))
        assertFalse(SmsSenderRules.matches(hdfc, ""))
        assertFalse(SmsSenderRules.matches(emptyList(), "VM-HDFCBK"))
    }

    @Test fun `a sender is cleaned or refused`() {
        assertEquals("HDFCBK", SmsSenderRules.clean("  HDFCBK "))
        assertEquals("VM-HDFCBK", SmsSenderRules.clean("VM-HDFCBK"))
        assertEquals("HDFC BANK", SmsSenderRules.clean("HDFC BANK"))
        assertEquals("+00 000 0000000", SmsSenderRules.clean("+00 000 0000000"))
        assertEquals("AD#Bank_1!&", SmsSenderRules.clean("AD#Bank_1!&"))
        assertNull(SmsSenderRules.clean("two\nlines"))
        assertNull(SmsSenderRules.clean(""))
        assertNull(SmsSenderRules.clean("A".repeat(SmsSenderRules.MAX_SENDER + 1)))
    }

    @Test fun `a one-time code is recognised however the bank words it`() {
        listOf(
            "Your OTP is 482913. Do not share it.",
            "OTP: 4829 for your transaction of Rs.500",
            "482913 is your OTP for login",
            "123456 is your verification code",
            "Use code 482913 as your one time password",
            "Your one-time password is 55120943",
            "Security code: 4455",
            "Your OTP is\n482913",
            "Verification code:\r\n123456",
            "123456 is your\nverification code",
            // A full stop inside a name does not end the sentence.
            "482913 is your Amazon.in OTP. Do not share it.",
            "482913 is your Booking.com verification code",
        ).forEach { assertTrue(SmsSenderRules.carriesCode(it), it) }
    }

    @Test fun `a transaction text that only warns about codes is not a code`() {
        listOf(
            "Rs.450.00 debited from a/c **1234 on 12-Dec-26 to VPA zomato@upi Ref 998877. Never share OTP/PIN.",
            "Rs.99.50 spent on card ending 4321 at AMAZON on 15-Dec-26. Avl bal Rs.1000.00",
            "Do not share your OTP or CVV with anyone, including bank staff.",
            "Never share your PIN.\n5000 debited from a/c **1234",
        ).forEach { assertFalse(SmsSenderRules.carriesCode(it), it) }
    }

    @Test fun `the guard comes before the sender`() {
        val on = SmsSenders(true, hdfc)
        assertTrue(SmsSenderRules.shouldRead(on, "VM-HDFCBK", "Rs.450.00 debited"))
        assertFalse(SmsSenderRules.shouldRead(on, "VM-HDFCBK", "Your OTP is 482913 for Rs.450.00"))
        assertFalse(SmsSenderRules.shouldRead(on, "VM-OTHER", "Rs.450.00 debited"))
        assertFalse(SmsSenderRules.shouldRead(SmsSenders(false, hdfc), "VM-HDFCBK", "Rs.450.00 debited"))
    }
}
