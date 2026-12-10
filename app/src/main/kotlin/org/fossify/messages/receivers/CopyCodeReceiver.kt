package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.messages.R
import org.fossify.messages.helpers.EXTRA_CODE
import org.fossify.messages.helpers.copyCodeToClipboard

/** Handles the "Copy code" button on a message notification. */
class CopyCodeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra(EXTRA_CODE) ?: return
        context.copyCodeToClipboard(code)
    }
}
