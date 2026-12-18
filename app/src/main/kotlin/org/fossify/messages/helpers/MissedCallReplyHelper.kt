package org.fossify.messages.helpers

import android.content.Context
import android.provider.CallLog
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.helpers.PERMISSION_READ_CALL_LOG
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.getThreadId

/**
 * After a call ends, finds calls that rang out unanswered (or that I declined) in the call log and
 * hands each caller to [AutoReplyHelper]. The phone app writes the call-log entry a moment after the
 * call ends, so this waits and retries briefly.
 */
object MissedCallReplyHelper {
    /** Never reply to calls older than this, e.g. right after the feature is switched on. */
    private const val MAX_AGE_MS = 10 * 60_000L
    private val lock = Any()

    /** Blocking; call from a background thread. */
    fun onCallEnded(context: Context) {
        val config = context.config
        if (!config.missedCallReplyEnabled || !context.hasPermission(PERMISSION_READ_CALL_LOG)) return
        for (wait in longArrayOf(1500, 2000, 2000, 2500)) {
            Thread.sleep(wait)
            if (processNewCalls(context)) return
        }
    }

    /** True once the call log holds a call newer than the last one handled (of any type). */
    private fun processNewCalls(context: Context): Boolean = synchronized(lock) {
        val config = context.config
        val since = maxOf(config.missedCallLastHandled, System.currentTimeMillis() - MAX_AGE_MS)
        val wanted = buildSet {
            add(CallLog.Calls.MISSED_TYPE)
            if (config.missedCallReplyDeclined) add(CallLog.Calls.REJECTED_TYPE)
        }
        val calls = mutableListOf<String>()
        var newest = 0L
        val projection = arrayOf(
            CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.NUMBER_PRESENTATION,
        )
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI, projection, "${CallLog.Calls.DATE} > ?", arrayOf(since.toString()),
                "${CallLog.Calls.DATE} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    newest = maxOf(newest, c.getLong(1))
                    val number = c.getString(0) ?: continue
                    val allowed = c.getInt(3) == CallLog.Calls.PRESENTATION_ALLOWED
                    if (c.getInt(2) in wanted && allowed && AutoReplyHelper.isReplyableAddress(number)) calls += number
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return true // e.g. permission revoked: don't keep retrying
        }
        if (newest == 0L) return false
        config.missedCallLastHandled = newest

        for (number in calls.distinct()) {
            val threadId = context.getThreadId(number)
            AutoReplyHelper.maybeAutoReply(context, number, threadId, subscriptionId = -1, missedCall = true)
        }
        return true
    }
}
