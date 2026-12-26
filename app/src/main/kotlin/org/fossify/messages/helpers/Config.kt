package org.fossify.messages.helpers

import android.content.Context
import org.fossify.commons.helpers.BaseConfig
import org.fossify.messages.extensions.getDefaultKeyboardHeight
import org.fossify.messages.models.Conversation

class Config(context: Context) : BaseConfig(context) {
    companion object {
        fun newInstance(context: Context) = Config(context)
    }

    fun saveUseSIMIdAtNumber(number: String, SIMId: Int) {
        prefs.edit().putInt(USE_SIM_ID_PREFIX + number, SIMId).apply()
    }

    fun getUseSIMIdAtNumber(number: String) = prefs.getInt(USE_SIM_ID_PREFIX + number, 0)

    var showCharacterCounter: Boolean
        get() = prefs.getBoolean(SHOW_CHARACTER_COUNTER, false)
        set(showCharacterCounter) = prefs.edit()
            .putBoolean(SHOW_CHARACTER_COUNTER, showCharacterCounter).apply()

    var useSimpleCharacters: Boolean
        get() = prefs.getBoolean(USE_SIMPLE_CHARACTERS, false)
        set(useSimpleCharacters) = prefs.edit()
            .putBoolean(USE_SIMPLE_CHARACTERS, useSimpleCharacters).apply()

    var sendOnEnter: Boolean
        get() = prefs.getBoolean(SEND_ON_ENTER, false)
        set(sendOnEnter) = prefs.edit().putBoolean(SEND_ON_ENTER, sendOnEnter).apply()

    var enableDeliveryReports: Boolean
        get() = prefs.getBoolean(ENABLE_DELIVERY_REPORTS, false)
        set(enableDeliveryReports) = prefs.edit()
            .putBoolean(ENABLE_DELIVERY_REPORTS, enableDeliveryReports).apply()

    var sendLongMessageMMS: Boolean
        get() = prefs.getBoolean(SEND_LONG_MESSAGE_MMS, false)
        set(sendLongMessageMMS) = prefs.edit().putBoolean(SEND_LONG_MESSAGE_MMS, sendLongMessageMMS)
            .apply()

    var sendGroupMessageMMS: Boolean
        get() = prefs.getBoolean(SEND_GROUP_MESSAGE_MMS, false)
        set(sendGroupMessageMMS) = prefs.edit()
            .putBoolean(SEND_GROUP_MESSAGE_MMS, sendGroupMessageMMS).apply()

    val isGroupMessageMmsPreferenceResolved: Boolean
        get() = prefs.contains(SEND_GROUP_MESSAGE_MMS)

    var lockScreenVisibilitySetting: Int
        get() = prefs.getInt(LOCK_SCREEN_VISIBILITY, LOCK_SCREEN_SENDER_MESSAGE)
        set(lockScreenVisibilitySetting) = prefs.edit()
            .putInt(LOCK_SCREEN_VISIBILITY, lockScreenVisibilitySetting).apply()

    var mmsFileSizeLimit: Long
        get() = prefs.getLong(MMS_FILE_SIZE_LIMIT, FILE_SIZE_200_KB)
        set(mmsFileSizeLimit) = prefs.edit().putLong(MMS_FILE_SIZE_LIMIT, mmsFileSizeLimit).apply()

    var pinnedConversations: Set<String>
        get() = prefs.getStringSet(PINNED_CONVERSATIONS, HashSet<String>())!!
        set(pinnedConversations) = prefs.edit()
            .putStringSet(PINNED_CONVERSATIONS, pinnedConversations).apply()

    fun addPinnedConversationByThreadId(threadId: Long) {
        pinnedConversations = pinnedConversations.plus(threadId.toString())
    }

    fun addPinnedConversations(conversations: List<Conversation>) {
        pinnedConversations = pinnedConversations.plus(conversations.map { it.threadId.toString() })
    }

    fun removePinnedConversationByThreadId(threadId: Long) {
        pinnedConversations = pinnedConversations.minus(threadId.toString())
    }

    fun removePinnedConversations(conversations: List<Conversation>) {
        pinnedConversations =
            pinnedConversations.minus(conversations.map { it.threadId.toString() })
    }

    var blockedKeywords: Set<String>
        get() = prefs.getStringSet(BLOCKED_KEYWORDS, HashSet<String>())!!
        set(blockedKeywords) = prefs.edit().putStringSet(BLOCKED_KEYWORDS, blockedKeywords).apply()

    fun addBlockedKeyword(keyword: String) {
        blockedKeywords = blockedKeywords.plus(keyword)
    }

    fun removeBlockedKeyword(keyword: String) {
        blockedKeywords = blockedKeywords.minus(keyword)
    }

    var exportSms: Boolean
        get() = prefs.getBoolean(EXPORT_SMS, true)
        set(exportSms) = prefs.edit().putBoolean(EXPORT_SMS, exportSms).apply()

    var exportMms: Boolean
        get() = prefs.getBoolean(EXPORT_MMS, true)
        set(exportMms) = prefs.edit().putBoolean(EXPORT_MMS, exportMms).apply()

    var importSms: Boolean
        get() = prefs.getBoolean(IMPORT_SMS, true)
        set(importSms) = prefs.edit().putBoolean(IMPORT_SMS, importSms).apply()

    var importMms: Boolean
        get() = prefs.getBoolean(IMPORT_MMS, true)
        set(importMms) = prefs.edit().putBoolean(IMPORT_MMS, importMms).apply()

    var wasDbCleared: Boolean
        get() = prefs.getBoolean(WAS_DB_CLEARED, false)
        set(wasDbCleared) = prefs.edit().putBoolean(WAS_DB_CLEARED, wasDbCleared).apply()

    var keyboardHeight: Int
        get() = prefs.getInt(SOFT_KEYBOARD_HEIGHT, context.getDefaultKeyboardHeight())
        set(keyboardHeight) = prefs.edit().putInt(SOFT_KEYBOARD_HEIGHT, keyboardHeight).apply()

    var useRecycleBin: Boolean
        get() = prefs.getBoolean(USE_RECYCLE_BIN, false)
        set(useRecycleBin) = prefs.edit().putBoolean(USE_RECYCLE_BIN, useRecycleBin).apply()

    var lastRecycleBinCheck: Long
        get() = prefs.getLong(LAST_RECYCLE_BIN_CHECK, 0L)
        set(lastRecycleBinCheck) = prefs.edit().putLong(LAST_RECYCLE_BIN_CHECK, lastRecycleBinCheck)
            .apply()

    var isArchiveAvailable: Boolean
        get() = prefs.getBoolean(IS_ARCHIVE_AVAILABLE, true)
        set(isArchiveAvailable) = prefs.edit().putBoolean(IS_ARCHIVE_AVAILABLE, isArchiveAvailable)
            .apply()

    var customNotifications: Set<String>
        get() = prefs.getStringSet(CUSTOM_NOTIFICATIONS, HashSet<String>())!!
        set(customNotifications) = prefs.edit()
            .putStringSet(CUSTOM_NOTIFICATIONS, customNotifications).apply()

    fun addCustomNotificationsByThreadId(threadId: Long) {
        customNotifications = customNotifications.plus(threadId.toString())
    }

    fun removeCustomNotificationsByThreadId(threadId: Long) {
        customNotifications = customNotifications.minus(threadId.toString())
    }

    var lastBlockedKeywordExportPath: String
        get() = prefs.getString(LAST_BLOCKED_KEYWORD_EXPORT_PATH, "")!!
        set(lastBlockedNumbersExportPath) = prefs.edit()
            .putString(LAST_BLOCKED_KEYWORD_EXPORT_PATH, lastBlockedNumbersExportPath).apply()

    var keepConversationsArchived: Boolean
        get() = prefs.getBoolean(KEEP_CONVERSATIONS_ARCHIVED, false)
        set(keepConversationsArchived) = prefs.edit()
            .putBoolean(KEEP_CONVERSATIONS_ARCHIVED, keepConversationsArchived).apply()

    // ---- Auto-reply ----
    var autoReplyEnabled: Boolean
        get() = prefs.getBoolean(AUTO_REPLY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(AUTO_REPLY_ENABLED, value).apply()

    var autoReplyMessage: String
        get() = prefs.getString(AUTO_REPLY_MESSAGE, "")!!
        set(value) = prefs.edit().putString(AUTO_REPLY_MESSAGE, value).apply()

    var autoReplyContactsOnly: Boolean
        get() = prefs.getBoolean(AUTO_REPLY_CONTACTS_ONLY, false)
        set(value) = prefs.edit().putBoolean(AUTO_REPLY_CONTACTS_ONLY, value).apply()

    /** Minimum minutes between two auto-replies to the same sender. 0 = reply to every message. */
    var autoReplyCooldownMinutes: Int
        get() = prefs.getInt(AUTO_REPLY_COOLDOWN_MINUTES, 60)
        set(value) = prefs.edit().putInt(AUTO_REPLY_COOLDOWN_MINUTES, value).apply()

    var autoReplyDelaySeconds: Int
        get() = prefs.getInt(AUTO_REPLY_DELAY_SECONDS, 0)
        set(value) = prefs.edit().putInt(AUTO_REPLY_DELAY_SECONDS, value.coerceIn(0, 15)).apply()

    /** Text people whose calls ring out unanswered (and, if [missedCallReplyDeclined], calls I decline). */
    var missedCallReplyEnabled: Boolean
        get() = prefs.getBoolean(MISSED_CALL_REPLY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(MISSED_CALL_REPLY_ENABLED, value).apply()

    /** Blank means "use [autoReplyMessage]". */
    var missedCallReplyMessage: String
        get() = prefs.getString(MISSED_CALL_REPLY_MESSAGE, "")!!
        set(value) = prefs.edit().putString(MISSED_CALL_REPLY_MESSAGE, value).apply()

    var missedCallReplyDeclined: Boolean
        get() = prefs.getBoolean(MISSED_CALL_REPLY_DECLINED, true)
        set(value) = prefs.edit().putBoolean(MISSED_CALL_REPLY_DECLINED, value).apply()

    /** Call-log date (ms) of the newest call already looked at, so no call is replied to twice. */
    var missedCallLastHandled: Long
        get() = prefs.getLong(MISSED_CALL_LAST_HANDLED, 0L)
        set(value) = prefs.edit().putLong(MISSED_CALL_LAST_HANDLED, value).apply()

    fun getAutoReplyThreadMode(threadId: Long) =
        prefs.getInt(AUTO_REPLY_THREAD_MODE_PREFIX + threadId, AUTO_REPLY_MODE_GLOBAL)

    fun getAutoReplyThreadText(threadId: Long) =
        prefs.getString(AUTO_REPLY_THREAD_TEXT_PREFIX + threadId, "")!!

    fun setAutoReplyForThread(threadId: Long, mode: Int, text: String) {
        prefs.edit()
            .putInt(AUTO_REPLY_THREAD_MODE_PREFIX + threadId, mode)
            .putString(AUTO_REPLY_THREAD_TEXT_PREFIX + threadId, text)
            .apply()
    }

    /** Thread ids that have a per-conversation auto-reply rule (custom or off). */
    fun getThreadsWithAutoReplyRules(): Map<Long, Int> {
        return prefs.all.mapNotNull { (key, value) ->
            if (key.startsWith(AUTO_REPLY_THREAD_MODE_PREFIX) && value is Int && value != AUTO_REPLY_MODE_GLOBAL) {
                key.removePrefix(AUTO_REPLY_THREAD_MODE_PREFIX).toLongOrNull()?.let { it to value }
            } else {
                null
            }
        }.toMap()
    }

    fun getAutoReplyLastSent(address: String) = prefs.getLong(AUTO_REPLY_LAST_SENT_PREFIX + address, 0L)

    fun setAutoReplyLastSent(address: String, millis: Long) {
        prefs.edit().putLong(AUTO_REPLY_LAST_SENT_PREFIX + address, millis).apply()
    }

    // ---- Send delay ----
    var sendDelaySeconds: Int
        get() = prefs.getInt(SEND_DELAY_SECONDS, 0)
        set(value) = prefs.edit().putInt(SEND_DELAY_SECONDS, value.coerceIn(0, 15)).apply()

    // ---- Copy verification code ----
    var copyCodeEnabled: Boolean
        get() = prefs.getBoolean(COPY_CODE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(COPY_CODE_ENABLED, value).apply()

    // ---- Saved info log ----
    var infoLogEnabled: Boolean
        get() = prefs.getBoolean(INFO_LOG_ENABLED, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_ENABLED, value).apply()

    var infoLogPhones: Boolean
        get() = prefs.getBoolean(INFO_LOG_PHONES, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_PHONES, value).apply()

    var infoLogAddresses: Boolean
        get() = prefs.getBoolean(INFO_LOG_ADDRESSES, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_ADDRESSES, value).apply()

    var infoLogNumbers: Boolean
        get() = prefs.getBoolean(INFO_LOG_NUMBERS, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_NUMBERS, value).apply()

    var infoLogLinks: Boolean
        get() = prefs.getBoolean(INFO_LOG_LINKS, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_LINKS, value).apply()

    var infoLogEmails: Boolean
        get() = prefs.getBoolean(INFO_LOG_EMAILS, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_EMAILS, value).apply()

    var graphiteThemeApplied: Boolean
        get() = prefs.getBoolean(GRAPHITE_THEME_APPLIED, false)
        set(value) = prefs.edit().putBoolean(GRAPHITE_THEME_APPLIED, value).apply()

    /** Shows a "Read aloud" button on new-message notifications. */
    var readAloudButton: Boolean
        get() = prefs.getBoolean(READ_ALOUD_BUTTON, true)
        set(value) = prefs.edit().putBoolean(READ_ALOUD_BUTTON, value).apply()

    /** Lets the headset or car play button read a new message aloud. */
    var readAloudHeadsetButton: Boolean
        get() = prefs.getBoolean(READ_ALOUD_HEADSET_BUTTON, false)
        set(value) = prefs.edit().putBoolean(READ_ALOUD_HEADSET_BUTTON, value).apply()

    /** Holding volume up for 2 seconds reads the latest text (needs the accessibility service on). */
    var readAloudVolumeHold: Boolean
        get() = prefs.getBoolean(READ_ALOUD_VOLUME_HOLD, false)
        set(value) = prefs.edit().putBoolean(READ_ALOUD_VOLUME_HOLD, value).apply()

    /** The latest text, kept briefly for the volume key; cleared once read. */
    var readAloudLastSender: String
        get() = prefs.getString(READ_ALOUD_LAST_SENDER, "")!!
        set(value) = prefs.edit().putString(READ_ALOUD_LAST_SENDER, value).apply()

    var readAloudLastBody: String
        get() = prefs.getString(READ_ALOUD_LAST_BODY, "")!!
        set(value) = prefs.edit().putString(READ_ALOUD_LAST_BODY, value).apply()

    var readAloudLastTime: Long
        get() = prefs.getLong(READ_ALOUD_LAST_TIME, 0L)
        set(value) = prefs.edit().putLong(READ_ALOUD_LAST_TIME, value).apply()

    /** [APP_THEME_GRAPHITE] or [APP_THEME_YELLOW_ON_BLACK]. */
    var appTheme: Int
        get() = prefs.getInt(APP_THEME, APP_THEME_GRAPHITE)
        set(value) = prefs.edit().putInt(APP_THEME, value).apply()

    /** [CHAT_SORT_NEWEST], [CHAT_SORT_A_Z] or [CHAT_SORT_Z_A]; follows the old A–Z switch until changed. */
    var chatSortMode: Int
        get() = prefs.getInt(
            CHAT_SORT_MODE,
            if (prefs.getBoolean(SORT_CHATS_ALPHABETICALLY, false)) CHAT_SORT_A_Z else CHAT_SORT_NEWEST
        )
        set(value) = prefs.edit().putInt(CHAT_SORT_MODE, value).apply()

    var infoLogSkipCodes: Boolean
        get() = prefs.getBoolean(INFO_LOG_SKIP_CODES, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_SKIP_CODES, value).apply()

    var infoLogIncludeMessage: Boolean
        get() = prefs.getBoolean(INFO_LOG_INCLUDE_MESSAGE, true)
        set(value) = prefs.edit().putBoolean(INFO_LOG_INCLUDE_MESSAGE, value).apply()

    var infoLogFolderUri: String
        get() = prefs.getString(INFO_LOG_FOLDER_URI, "")!!
        set(value) = prefs.edit().putString(INFO_LOG_FOLDER_URI, value).apply()

    // ---- Unread reminders ----
    /** Minutes after a new message notification to remind again if still unread. 0 = off. */
    var unreadReminderMinutes: Int
        get() = prefs.getInt(UNREAD_REMINDER_MINUTES, 10)
        set(value) = prefs.edit().putInt(UNREAD_REMINDER_MINUTES, value).apply()

    /** How many reminders to send; REMINDER_REPEAT_UNTIL_READ (0) keeps reminding until read. */
    var unreadReminderRepeats: Int
        get() = prefs.getInt(UNREAD_REMINDER_REPEATS, 1)
        set(value) = prefs.edit().putInt(UNREAD_REMINDER_REPEATS, value).apply()

    // ---- Automatic backups ----
    var backupEnabled: Boolean
        get() = prefs.getBoolean(BACKUP_ENABLED, false)
        set(value) = prefs.edit().putBoolean(BACKUP_ENABLED, value).apply()

    var backupFolderUri: String
        get() = prefs.getString(BACKUP_FOLDER_URI, "")!!
        set(value) = prefs.edit().putString(BACKUP_FOLDER_URI, value).apply()

    var backupFrequency: Int
        get() = prefs.getInt(BACKUP_FREQUENCY, BACKUP_FREQ_DAILY)
        set(value) = prefs.edit().putInt(BACKUP_FREQUENCY, value).apply()

    var backupHour: Int
        get() = prefs.getInt(BACKUP_HOUR, 3)
        set(value) = prefs.edit().putInt(BACKUP_HOUR, value).apply()

    var backupMinute: Int
        get() = prefs.getInt(BACKUP_MINUTE, 0)
        set(value) = prefs.edit().putInt(BACKUP_MINUTE, value).apply()

    var backupIncludeSms: Boolean
        get() = prefs.getBoolean(BACKUP_INCLUDE_SMS, true)
        set(value) = prefs.edit().putBoolean(BACKUP_INCLUDE_SMS, value).apply()

    var backupIncludeMms: Boolean
        get() = prefs.getBoolean(BACKUP_INCLUDE_MMS, false)
        set(value) = prefs.edit().putBoolean(BACKUP_INCLUDE_MMS, value).apply()

    /** How many backups to keep in the folder; 0 keeps all. */
    var backupKeepCount: Int
        get() = prefs.getInt(BACKUP_KEEP_COUNT, 5)
        set(value) = prefs.edit().putInt(BACKUP_KEEP_COUNT, value).apply()

    var backupWifiOnly: Boolean
        get() = prefs.getBoolean(BACKUP_WIFI_ONLY, false)
        set(value) = prefs.edit().putBoolean(BACKUP_WIFI_ONLY, value).apply()

    var backupLastTime: Long
        get() = prefs.getLong(BACKUP_LAST_TIME, 0L)
        set(value) = prefs.edit().putLong(BACKUP_LAST_TIME, value).apply()

    /** "" = success, otherwise the error message of the last attempt. */
    var backupLastResult: String
        get() = prefs.getString(BACKUP_LAST_RESULT, "")!!
        set(value) = prefs.edit().putString(BACKUP_LAST_RESULT, value).apply()

    var backupDestination: Int
        // 1 was the removed "one file, overwritten" mode, which Proton Drive can't support:
        // those settings move to tap-to-upload.
        get() = prefs.getInt(BACKUP_DESTINATION, BACKUP_DEST_FOLDER).let { if (it == 1) BACKUP_DEST_UPLOAD else it }
        set(value) = prefs.edit().putInt(BACKUP_DESTINATION, value).apply()

    val isBackupDestinationSet: Boolean
        get() = when (backupDestination) {
            BACKUP_DEST_UPLOAD -> true
            else -> backupFolderUri.isNotEmpty()
        }

    var upstreamCheckEnabled: Boolean
        get() = prefs.getBoolean("upstream_check_enabled", true)
        set(value) = prefs.edit().putBoolean("upstream_check_enabled", value).apply()

    var upstreamLatestVersion: String
        get() = prefs.getString("upstream_latest_version", "")!!
        set(value) = prefs.edit().putString("upstream_latest_version", value).apply()

    var upstreamLatestUrl: String
        get() = prefs.getString("upstream_latest_url", "")!!
        set(value) = prefs.edit().putString("upstream_latest_url", value).apply()

    var upstreamNotifiedVersion: String
        get() = prefs.getString("upstream_notified_version", "")!!
        set(value) = prefs.edit().putString("upstream_notified_version", value).apply()

    var upstreamLastCheck: Long
        get() = prefs.getLong("upstream_last_check", 0L)
        set(value) = prefs.edit().putLong("upstream_last_check", value).apply()
}
