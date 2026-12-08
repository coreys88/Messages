package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.messages.helpers.AutoReplyHelper
import org.fossify.messages.helpers.EXTRA_AUTO_REPLY_ADDRESS
import org.fossify.messages.helpers.EXTRA_AUTO_REPLY_SUB_ID
import org.fossify.messages.helpers.EXTRA_AUTO_REPLY_TEXT

/** Sends an auto-reply whose delay has elapsed. */
class AutoReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val address = intent.getStringExtra(EXTRA_AUTO_REPLY_ADDRESS) ?: return
        val text = intent.getStringExtra(EXTRA_AUTO_REPLY_TEXT) ?: return
        val subId = intent.getIntExtra(EXTRA_AUTO_REPLY_SUB_ID, -1)
        AutoReplyHelper.sendNow(context, address, text, subId, null)
    }
}
