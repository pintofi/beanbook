package io.github.pintofi.beanbook.app.capture

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.domain.SmsSenders
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsReceiverTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** An SMS-DELIVER PDU from an alphanumeric sender, in the GSM 7-bit alphabet, as the radio hands it over. */
    private fun pdu(from: String, text: String): ByteArray {
        fun septets(s: String) = s.map { c ->
            when (c) { '@' -> 0; '$' -> 2; '_' -> 0x11; else -> c.code }
        }
        fun pack(sept: List<Int>): ByteArray {
            val out = ByteArray((sept.size * 7 + 7) / 8)
            sept.forEachIndexed { i, v ->
                val bit = i * 7
                out[bit / 8] = (out[bit / 8].toInt() or ((v shl (bit % 8)) and 0xFF)).toByte()
                if (bit % 8 > 1) out[bit / 8 + 1] = (out[bit / 8 + 1].toInt() or (v shr (8 - bit % 8))).toByte()
            }
            return out
        }
        val address = septets(from)
        val body = septets(text)
        return byteArrayOf(0x00, 0x04, ((address.size * 7 + 3) / 4).toByte(), 0xD0.toByte()) + pack(address) +
            byteArrayOf(0x00, 0x00, 0x62, 0x21, 0x71, 0x11, 0x00, 0x00, 0x00, body.size.toByte()) + pack(body)
    }

    private fun broadcast(vararg messages: Pair<String, String>) = Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
        .putExtra("pdus", messages.map { pdu(it.first, it.second) }.toTypedArray())
        .putExtra("format", "3gpp")

    @Test fun aBroadcastIsReadBackAsItsSenderAndText() {
        val text = "Rs.450.00 debited from a/c **1234 on 12-Dec-26 to VPA zomato@upi Ref 998877."
        assertEquals(listOf("VM-HDFCBK" to text), SmsReceiver.texts(broadcast("VM-HDFCBK" to text)))
    }

    @Test fun onlyTextsFromChosenSendersWithoutACodeAreHandedOn() = runBlocking {
        val taken = mutableListOf<String>()
        val texts = SmsReceiver.texts(
            broadcast(
                "VM-HDFCBK" to "Rs.450.00 debited to zomato@upi",
                "AD-HDFCBK-S" to "Your OTP is 482913 for Rs.450.00",
                "VM-ICICIB" to "Rs.99.50 spent at AMAZON",
                "+919812345678" to "Rs.10.00 debited",
            ),
        )
        assertEquals(4, texts.size)
        SmsReceiver.deliver(texts, SmsSenders(true, listOf("HDFCBK"))) { taken += it }
        assertEquals(listOf("Rs.450.00 debited to zomato@upi"), taken)
        taken.clear()
        SmsReceiver.deliver(texts, SmsSenders(false, listOf("HDFCBK"))) { taken += it }
        assertTrue(taken.isEmpty())
    }

    @Test fun aTextFromAnotherSenderIsDroppedBeforeItsBodyIsJoined() {
        val texts = SmsReceiver.texts(
            broadcast("VM-HDFCBK" to "Rs.450.00 debited", "VM-ICICIB" to "Rs.99.50 spent"),
            chosen = listOf("HDFCBK"),
        )
        assertEquals(listOf("VM-HDFCBK" to "Rs.450.00 debited"), texts)
    }

    @Test fun theReceiverIsOffUntilSwitchedOnAndOnlyTheSystemMayDeliver() {
        val name = ComponentName(context, SmsReceiver::class.java)
        val info = context.packageManager.getReceiverInfo(name, PackageManager.MATCH_DISABLED_COMPONENTS)
        assertEquals("android.permission.BROADCAST_SMS", info.permission)
        SmsReceiver.setEnabled(context, false)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            context.packageManager.getComponentEnabledSetting(name),
        )
        SmsReceiver.setEnabled(context, true)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            context.packageManager.getComponentEnabledSetting(name),
        )
        SmsReceiver.setEnabled(context, false)
    }
}
