package org.fossify.messages.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.helpers.EXTRA_REMINDER_COUNT
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.UnreadReminder

class UnreadReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getLongExtra(THREAD_ID, 0L)
        val count = intent.getIntExtra(EXTRA_REMINDER_COUNT, 0)
        val pending = goAsync()
        ensureBackgroundThread {
            try {
                UnreadReminder.fire(context.applicationContext, threadId, count)
            } finally {
                pending.finish()
            }
        }
    }
}
