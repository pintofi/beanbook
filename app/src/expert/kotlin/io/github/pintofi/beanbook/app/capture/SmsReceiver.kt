package io.github.pintofi.beanbook.app.capture

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import io.github.pintofi.beanbook.core.domain.SmsSenders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reads the text messages that arrive from the senders the person chose (docs/dev/threat-model.md 3.8b).
 *
 * Protected by the permission only the system holds, and switched off in the manifest until the person turns the
 * feature on and allows it. A text is looked at only when its sender is on the list, and not when it carries a code;
 * what a layout reads goes to the capture inbox, and the text and its sender are kept nowhere and logged nowhere.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as? BeancountApplication ?: return
        val rules = app.smsSenderStore.load()
        if (!rules.enabled) return
        val texts = texts(intent, rules.senders)
        if (texts.isEmpty()) return
        val pending = goAsync()
        app.workScope.launch(Dispatchers.IO) {
            try {
                deliver(texts, rules) { CaptureIntake.accept(app, it) }
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        /**
         * The messages in an arriving broadcast as (sender, text), the parts of one long text joined. With [chosen],
         * a message from any other sender is dropped before its body is touched.
         */
        fun texts(intent: Intent, chosen: List<String>? = null): List<Pair<String, String>> =
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
                .orEmpty()
                .filter { chosen == null || SmsSenderRules.matches(chosen, it.originatingAddress) }
                .groupBy { it.originatingAddress.orEmpty() }
                .map { (from, parts) -> from to parts.joinToString("") { it.messageBody.orEmpty() } }

        /** Hands [accept] each text that comes from a chosen sender and carries no one-time code. */
        suspend fun deliver(texts: List<Pair<String, String>>, rules: SmsSenders, accept: suspend (String) -> Unit) {
            for ((from, text) in texts) if (SmsSenderRules.shouldRead(rules, from, text)) accept(text)
        }

        /** Turns the receiver on or off to match the switch and the permission, so a switched-off app is never woken. */
        fun setEnabled(context: Context, on: Boolean) {
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, SmsReceiver::class.java),
                if (on) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
