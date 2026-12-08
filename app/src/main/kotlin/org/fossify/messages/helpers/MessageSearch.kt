package org.fossify.messages.helpers

import android.content.Context
import android.provider.Telephony.Sms
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.messagesDB

/**
 * Searches messages by keyword and/or date range, across all conversations or a single one.
 *
 * Text messages are read straight from the phone's SMS store, so old messages are found even if
 * they were never opened in this app. Picture messages (MMS) come from the app's own cache.
 */
object MessageSearch {
    const val MAX_RESULTS = 500

    data class Hit(
        val messageId: Long,
        val threadId: Long,
        val body: String,
        val dateMillis: Long,
        val address: String,
        val isOutgoing: Boolean,
    )

    fun search(
        context: Context,
        keyword: String,
        fromMillis: Long?,
        toMillis: Long?,
        threadId: Long?,
    ): List<Hit> {
        val hits = LinkedHashMap<String, Hit>()
        searchSms(context, keyword, fromMillis, toMillis, threadId).forEach { hits["s${it.messageId}"] = it }

        try {
            val fromSec = ((fromMillis ?: 0L) / 1000).toInt()
            val toSec = ((toMillis ?: (Int.MAX_VALUE * 1000L)) / 1000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            context.messagesDB.searchMessages("%$keyword%", fromSec, toSec, threadId ?: -1L, MAX_RESULTS)
                .filter { it.isMMS }
                .forEach { msg ->
                    hits.putIfAbsent(
                        "m${msg.id}",
                        Hit(
                            messageId = msg.id,
                            threadId = msg.threadId,
                            body = msg.body,
                            dateMillis = msg.date * 1000L,
                            address = msg.senderPhoneNumber,
                            isOutgoing = msg.isReceivedMessage().not()
                        )
                    )
                }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return hits.values.sortedByDescending { it.dateMillis }.take(MAX_RESULTS)
    }

    private fun searchSms(
        context: Context,
        keyword: String,
        fromMillis: Long?,
        toMillis: Long?,
        threadId: Long?,
    ): List<Hit> {
        val selection = StringBuilder("${Sms.TYPE} != ${Sms.MESSAGE_TYPE_DRAFT}")
        val args = ArrayList<String>()
        if (keyword.isNotEmpty()) {
            selection.append(" AND ${Sms.BODY} LIKE ?")
            args.add("%$keyword%")
        }
        if (fromMillis != null) {
            selection.append(" AND ${Sms.DATE} >= ?")
            args.add(fromMillis.toString())
        }
        if (toMillis != null) {
            selection.append(" AND ${Sms.DATE} <= ?")
            args.add(toMillis.toString())
        }
        if (threadId != null) {
            selection.append(" AND ${Sms.THREAD_ID} = ?")
            args.add(threadId.toString())
        }

        val projection = arrayOf(Sms._ID, Sms.THREAD_ID, Sms.BODY, Sms.DATE, Sms.ADDRESS, Sms.TYPE)
        val hits = ArrayList<Hit>()
        try {
            context.contentResolver.query(
                Sms.CONTENT_URI,
                projection,
                selection.toString(),
                args.toTypedArray(),
                "${Sms.DATE} DESC LIMIT $MAX_RESULTS"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val type = cursor.getInt(5)
                    hits.add(
                        Hit(
                            messageId = cursor.getLong(0),
                            threadId = cursor.getLong(1),
                            body = cursor.getString(2).orEmpty(),
                            dateMillis = cursor.getLong(3),
                            address = cursor.getString(4).orEmpty(),
                            isOutgoing = type != Sms.MESSAGE_TYPE_INBOX
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return hits
    }

    /** threadId -> (title, photoUri) for labelling results. */
    fun getThreadLabels(context: Context): Map<Long, Pair<String, String>> {
        return try {
            (context.conversationsDB.getNonArchived() + context.conversationsDB.getAllArchived())
                .associate { it.threadId to (it.title to it.photoUri) }
        } catch (e: Exception) {
            emptyMap()
        }
    }
}
