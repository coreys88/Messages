package org.fossify.messages.helpers

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.AlarmManagerCompat
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.getMessages
import org.fossify.messages.extensions.getNameFromAddress
import org.fossify.messages.extensions.getNotificationBitmap
import org.fossify.messages.extensions.notificationHelper
import org.fossify.messages.receivers.UnreadReminderReceiver

/**
 * Notifies again about a conversation that is still unread some minutes after its notification.
 * A newer message in the same conversation restarts the timer; reading it stops the reminders.
 */
object UnreadReminder {
    private const val REQUEST_CODE_OFFSET = 50_000

    fun schedule(context: Context, threadId: Long, count: Int = 0) {
        val minutes = context.config.unreadReminderMinutes
        if (minutes <= 0 || threadId == 0L) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        val pendingIntent = pendingIntent(context, threadId, count)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(alarmManager, AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            // may arrive a few minutes late without the exact-alarm permission
            AlarmManagerCompat.setAndAllowWhileIdle(alarmManager, AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context, threadId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(context, threadId, 0))
    }

    private fun pendingIntent(context: Context, threadId: Long, count: Int): PendingIntent {
        val intent = Intent(context, UnreadReminderReceiver::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(EXTRA_REMINDER_COUNT, count)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, threadId.hashCode() + REQUEST_CODE_OFFSET, intent, flags)
    }

    /** Called when the alarm fires. Must run on a background thread. */
    fun fire(context: Context, threadId: Long, count: Int) {
        val config = context.config
        if (config.unreadReminderMinutes <= 0) return

        val latestUnread = try {
            context.getMessages(threadId, includeScheduledMessages = false, limit = 20)
                .filter { it.isReceivedMessage() && !it.read }
                .maxByOrNull { it.date }
        } catch (e: Exception) {
            null
        } ?: return // read in the meantime, nothing to remind about

        val address = latestUnread.senderPhoneNumber.ifEmpty {
            latestUnread.participants.firstOrNull()?.phoneNumbers?.firstOrNull()?.normalizedNumber.orEmpty()
        }
        val senderName = latestUnread.senderName.ifEmpty {
            context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true).use {
                context.getNameFromAddress(address, it)
            }
        }
        val photoUri = latestUnread.senderPhotoUri.ifEmpty {
            SimpleContactsHelper(context).getPhotoUriFromPhoneNumber(address)
        }
        val bitmap = context.getNotificationBitmap(photoUri)

        Handler(Looper.getMainLooper()).post {
            context.notificationHelper.showMessageNotification(
                messageId = latestUnread.id,
                isMms = latestUnread.isMMS,
                address = address,
                body = latestUnread.body,
                threadId = threadId,
                bitmap = bitmap,
                sender = senderName,
                alertOnlyOnce = false
            )
        }

        val sent = count + 1
        val maxRepeats = config.unreadReminderRepeats
        if (maxRepeats == REMINDER_REPEAT_UNTIL_READ || sent < maxRepeats) {
            schedule(context, threadId, sent)
        }
    }
}
