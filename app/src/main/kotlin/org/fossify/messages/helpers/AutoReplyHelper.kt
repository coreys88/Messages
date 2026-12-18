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
import org.fossify.commons.helpers.ContactLookupResult
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.getMessages
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.messaging.isShortCodeWithLetters
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.receivers.AutoReplyReceiver

/**
 * Decides whether an incoming message should get an automatic reply, and sends it.
 *
 * Rules:
 *  - A per-conversation rule wins over the global one: "custom" always replies with its own text
 *    (even if the global auto-reply is off), "off" never replies.
 *  - Short codes and alphanumeric senders (banks, carriers, 2FA codes) never get a reply.
 *  - The same sender gets at most one reply per cooldown window, and never more than one per minute,
 *    which also stops two auto-repliers from looping forever. The window is shared by texts and
 *    missed calls, so someone who calls and then texts gets one reply, not two.
 *  - Missed calls use their own message (falling back to the text reply message); the contacts-only,
 *    cooldown, delay and per-conversation rules apply to them the same way.
 */
object AutoReplyHelper {
    private const val MIN_INTERVAL_MS = 60_000L

    fun resolveReplyText(context: Context, threadId: Long): String? {
        val config = context.config
        return when (config.getAutoReplyThreadMode(threadId)) {
            AUTO_REPLY_MODE_OFF -> null
            AUTO_REPLY_MODE_CUSTOM -> config.getAutoReplyThreadText(threadId).takeIf { it.isNotBlank() }
            else -> if (config.autoReplyEnabled) config.autoReplyMessage.takeIf { it.isNotBlank() } else null
        }
    }

    fun resolveMissedCallText(context: Context, threadId: Long): String? {
        val config = context.config
        return when (config.getAutoReplyThreadMode(threadId)) {
            AUTO_REPLY_MODE_OFF -> null
            AUTO_REPLY_MODE_CUSTOM -> config.getAutoReplyThreadText(threadId).takeIf { it.isNotBlank() }
            else -> config.missedCallReplyMessage.ifBlank { config.autoReplyMessage }.takeIf { it.isNotBlank() }
        }
    }

    fun isReplyableAddress(address: String): Boolean {
        if (address.isBlank() || isShortCodeWithLetters(address)) return false
        val digits = address.filter { it.isDigit() }
        return digits.length > 6
    }

    /** Must be called from a background thread. */
    fun maybeAutoReply(
        context: Context, address: String, threadId: Long, subscriptionId: Int, missedCall: Boolean = false,
    ) {
        try {
            val text = (if (missedCall) resolveMissedCallText(context, threadId) else resolveReplyText(context, threadId))
                ?: return
            if (!isReplyableAddress(address)) return

            val config = context.config
            val isCustomRule = config.getAutoReplyThreadMode(threadId) == AUTO_REPLY_MODE_CUSTOM
            if (config.autoReplyContactsOnly && !isCustomRule) {
                val cursor = context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
                val result = SimpleContactsHelper(context).existsSync(address, cursor)
                if (result == ContactLookupResult.NotFound) return
            }

            val now = System.currentTimeMillis()
            val cooldownMs = maxOf(config.autoReplyCooldownMinutes * 60_000L, MIN_INTERVAL_MS)
            if (now - config.getAutoReplyLastSent(address) < cooldownMs) return
            config.setAutoReplyLastSent(address, now)

            val delaySeconds = config.autoReplyDelaySeconds
            if (delaySeconds <= 0) {
                sendNow(context, address, text, subscriptionId, threadId)
            } else {
                scheduleSend(context, address, text, subscriptionId, delaySeconds)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun scheduleSend(context: Context, address: String, text: String, subId: Int, delaySeconds: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (!canExact) {
            // without exact alarms the system could postpone the reply by minutes, so wait in-process instead
            val appContext = context.applicationContext
            Handler(Looper.getMainLooper()).postDelayed({
                sendNow(appContext, address, text, subId, null)
            }, delaySeconds * 1000L)
            return
        }

        val intent = Intent(context, AutoReplyReceiver::class.java).apply {
            putExtra(EXTRA_AUTO_REPLY_ADDRESS, address)
            putExtra(EXTRA_AUTO_REPLY_TEXT, text)
            putExtra(EXTRA_AUTO_REPLY_SUB_ID, subId)
        }
        val requestCode = (address.hashCode() * 31) + (System.currentTimeMillis() % 100000).toInt()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, flags)
        val triggerAt = System.currentTimeMillis() + delaySeconds * 1000L
        AlarmManagerCompat.setExactAndAllowWhileIdle(alarmManager, AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
    }

    fun sendNow(context: Context, address: String, text: String, subId: Int, threadId: Long?) {
        val appContext = context.applicationContext
        Handler(Looper.getMainLooper()).post {
            try {
                appContext.sendMessageCompat(text, listOf(address), subId.takeIf { it >= 0 }, emptyList())
            } catch (e: Exception) {
                e.printStackTrace()
            }

            ensureBackgroundThread {
                try {
                    val id = threadId ?: appContext.getThreadId(address)
                    if (id != 0L) {
                        appContext.getMessages(id, limit = 1).forEach { appContext.messagesDB.insertOrUpdate(it) }
                    }
                } catch (_: Exception) {
                }
                refreshMessages()
                refreshConversations()
            }
        }
    }
}
