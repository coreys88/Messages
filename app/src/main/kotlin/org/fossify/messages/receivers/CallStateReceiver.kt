package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.MissedCallReplyHelper

/** When a call ends, checks for missed or declined calls to auto-reply to. */
class CallStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) != TelephonyManager.EXTRA_STATE_IDLE) return
        if (!context.config.missedCallReplyEnabled) return
        val pending = goAsync()
        val appContext = context.applicationContext
        ensureBackgroundThread {
            try {
                MissedCallReplyHelper.onCallEnded(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}
