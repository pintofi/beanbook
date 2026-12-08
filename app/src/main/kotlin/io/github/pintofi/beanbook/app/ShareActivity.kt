package io.github.pintofi.beanbook.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Where text shared from another app arrives. It has no screen: it forwards only the text to [MainActivity] in
 * Beanbook's own task and finishes. Taking the share in MainActivity itself would start a second copy of it in the
 * sender's task, whose start-up recovery and engine would run beside the first copy's.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT) }.getOrNull()?.toString().orEmpty()
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP,
                    ),
            )
        }
        finish()
    }
}
