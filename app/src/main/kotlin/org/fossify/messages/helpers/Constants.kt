package org.fossify.messages.helpers

import org.fossify.messages.models.Events
import org.greenrobot.eventbus.EventBus
import org.joda.time.DateTime
import org.joda.time.DateTimeZone
import kotlin.math.abs
import kotlin.random.Random

const val THREAD_ID = "thread_id"
const val THREAD_TITLE = "thread_title"
const val THREAD_TEXT = "thread_text"
const val THREAD_NUMBER = "thread_number"
const val THREAD_ATTACHMENT_URI = "thread_attachment_uri"
const val THREAD_ATTACHMENT_URIS = "thread_attachment_uris"
const val SEARCHED_MESSAGE_ID = "searched_message_id"
const val USE_SIM_ID_PREFIX = "use_sim_id_"
const val NOTIFICATION_CHANNEL_ID = "fossify_messages"
const val SHOW_CHARACTER_COUNTER = "show_character_counter"
const val USE_SIMPLE_CHARACTERS = "use_simple_characters"
const val SEND_ON_ENTER = "send_on_enter"
const val LOCK_SCREEN_VISIBILITY = "lock_screen_visibility"
const val ENABLE_DELIVERY_REPORTS = "enable_delivery_reports"
const val SEND_LONG_MESSAGE_MMS = "send_long_message_mms"
const val SEND_GROUP_MESSAGE_MMS = "send_group_message_mms"
const val MMS_FILE_SIZE_LIMIT = "mms_file_size_limit"
const val PINNED_CONVERSATIONS = "pinned_conversations"
const val BLOCKED_KEYWORDS = "blocked_keywords"
const val LAST_BLOCKED_KEYWORD_EXPORT_PATH = "last_blocked_keyword_export_path"
const val EXPORT_SMS = "export_sms"
const val EXPORT_MMS = "export_mms"
const val JSON_FILE_EXTENSION = ".json"
const val JSON_MIME_TYPE = "application/json"
const val XML_MIME_TYPE = "text/xml"
const val TXT_MIME_TYPE = "text/plain"
const val IMPORT_SMS = "import_sms"
const val IMPORT_MMS = "import_mms"
const val WAS_DB_CLEARED = "was_db_cleared_4"
const val EXTRA_VCARD_URI = "vcard"
const val SCHEDULED_MESSAGE_ID = "scheduled_message_id"
const val SOFT_KEYBOARD_HEIGHT = "soft_keyboard_height"
const val IS_MMS = "is_mms"
const val MESSAGE_ID = "message_id"
const val USE_RECYCLE_BIN = "use_recycle_bin"
const val LAST_RECYCLE_BIN_CHECK = "last_recycle_bin_check"
const val IS_RECYCLE_BIN = "is_recycle_bin"
const val IS_ARCHIVE_AVAILABLE = "is_archive_available"
const val CUSTOM_NOTIFICATIONS = "custom_notifications"
const val IS_LAUNCHED_FROM_SHORTCUT = "is_launched_from_shortcut"
const val KEEP_CONVERSATIONS_ARCHIVED = "keep_conversations_archived"

private const val PATH = "org.fossify.org.fossify.messages.action."
const val MARK_AS_READ = PATH + "mark_as_read"
const val REPLY = PATH + "reply"

// view types for the thread list view
const val THREAD_DATE_TIME = 1
const val THREAD_RECEIVED_MESSAGE = 2
const val THREAD_SENT_MESSAGE = 3
const val THREAD_SENT_MESSAGE_ERROR = 4
const val THREAD_SENT_MESSAGE_SENT = 5
const val THREAD_SENT_MESSAGE_SENDING = 6
const val THREAD_TYPE_BITS = 3
const val THREAD_KEY_BITS = Long.SIZE_BITS - THREAD_TYPE_BITS
const val THREAD_TYPE_SHIFT = THREAD_KEY_BITS
const val THREAD_KEY_MASK = (1L shl THREAD_KEY_BITS) - 1

// view types for attachment list
const val ATTACHMENT_DOCUMENT = 7
const val ATTACHMENT_MEDIA = 8
const val ATTACHMENT_VCARD = 9
const val ATTACHMENT_AUDIO = 10

// lock screen visibility constants
const val LOCK_SCREEN_SENDER_MESSAGE = 1
const val LOCK_SCREEN_SENDER = 2
const val LOCK_SCREEN_NOTHING = 3

const val FILE_SIZE_NONE = -1L
const val FILE_SIZE_100_KB = 102_400L
const val FILE_SIZE_200_KB = 204_800L
const val FILE_SIZE_300_KB = 307_200L
const val FILE_SIZE_600_KB = 614_400L
const val FILE_SIZE_1_MB = 1_048_576L
const val FILE_SIZE_2_MB = 2_097_152L

const val MESSAGES_LIMIT = 50
const val MAX_MESSAGE_LENGTH = 5000

// intent launch request codes
const val PICK_PHOTO_INTENT = 42
const val PICK_VIDEO_INTENT = 49
const val PICK_SAVE_FILE_INTENT = 43
const val CAPTURE_PHOTO_INTENT = 44
const val CAPTURE_VIDEO_INTENT = 45
const val CAPTURE_AUDIO_INTENT = 46
const val PICK_DOCUMENT_INTENT = 47
const val PICK_CONTACT_INTENT = 48
const val PICK_SAVE_DIR_INTENT = 50

const val BLOCKED_KEYWORDS_EXPORT_DELIMITER = ","
const val BLOCKED_KEYWORDS_EXPORT_EXTENSION = ".txt"

fun refreshMessages() {
    EventBus.getDefault().post(Events.RefreshMessages())
}

fun refreshConversations() {
    EventBus.getDefault().post(Events.RefreshConversations())
}

/** Not to be used with real messages persisted in the telephony db. This is for internal use only (e.g. scheduled messages, notification ids etc). */
fun generateRandomId(length: Int = 9): Long {
    val millis = DateTime.now(DateTimeZone.UTC).millis
    val random = abs(Random(millis).nextLong())
    return random.toString().takeLast(length).toLong()
}

fun generateStableId(type: Int, key: Long): Long {
    require(type in 0 until (1 shl THREAD_TYPE_BITS))
    return (type.toLong() shl THREAD_TYPE_SHIFT) or (key and THREAD_KEY_MASK)
}

// Custom additions: auto-reply, send delay
const val AUTO_REPLY_ENABLED = "auto_reply_enabled"
const val AUTO_REPLY_MESSAGE = "auto_reply_message"
const val AUTO_REPLY_CONTACTS_ONLY = "auto_reply_contacts_only"
const val AUTO_REPLY_COOLDOWN_MINUTES = "auto_reply_cooldown_minutes"
const val AUTO_REPLY_DELAY_SECONDS = "auto_reply_delay_seconds"
const val AUTO_REPLY_THREAD_MODE_PREFIX = "auto_reply_thread_mode_"
const val AUTO_REPLY_THREAD_TEXT_PREFIX = "auto_reply_thread_text_"
const val AUTO_REPLY_LAST_SENT_PREFIX = "auto_reply_last_sent_"
const val MISSED_CALL_REPLY_ENABLED = "missed_call_reply_enabled"
const val MISSED_CALL_REPLY_MESSAGE = "missed_call_reply_message"
const val MISSED_CALL_REPLY_DECLINED = "missed_call_reply_declined"
const val MISSED_CALL_LAST_HANDLED = "missed_call_last_handled"
const val SEND_DELAY_SECONDS = "send_delay_seconds"

// per-conversation auto-reply modes
const val AUTO_REPLY_MODE_GLOBAL = 0
const val AUTO_REPLY_MODE_CUSTOM = 1
const val AUTO_REPLY_MODE_OFF = 2

const val EXTRA_AUTO_REPLY_ADDRESS = "auto_reply_address"
const val EXTRA_AUTO_REPLY_TEXT = "auto_reply_text"
const val EXTRA_AUTO_REPLY_SUB_ID = "auto_reply_sub_id"
const val SEARCH_THREAD_TITLE = "search_thread_title"
const val SEARCH_INITIAL_KEYWORD = "search_initial_keyword"

// Custom additions: copy code, saved info log
const val COPY_CODE_ENABLED = "copy_code_enabled"
const val INFO_LOG_ENABLED = "info_log_enabled"
const val INFO_LOG_PHONES = "info_log_phones"
const val INFO_LOG_ADDRESSES = "info_log_addresses"
const val INFO_LOG_NUMBERS = "info_log_numbers"
const val INFO_LOG_LINKS = "info_log_links"
const val INFO_LOG_EMAILS = "info_log_emails"
const val GRAPHITE_THEME_APPLIED = "graphite_theme_applied"
const val APP_THEME = "app_theme"
const val READ_ALOUD_BUTTON = "read_aloud_button"
const val READ_ALOUD_HEADSET_BUTTON = "read_aloud_headset_button"
const val READ_ALOUD_VOLUME_HOLD = "read_aloud_volume_hold"
const val READ_ALOUD_LAST_SENDER = "read_aloud_last_sender"
const val READ_ALOUD_LAST_BODY = "read_aloud_last_body"
const val READ_ALOUD_LAST_TIME = "read_aloud_last_time"
const val APP_THEME_GRAPHITE = 0
const val APP_THEME_YELLOW_ON_BLACK = 1 // matches Simple Keyboard's yellow on black theme
const val SORT_CHATS_ALPHABETICALLY = "sort_chats_alphabetically" // old on/off A–Z setting, read once to migrate
const val CHAT_SORT_MODE = "chat_sort_mode"
const val CHAT_SORT_NEWEST = 0
const val CHAT_SORT_A_Z = 1
const val CHAT_SORT_Z_A = 2
const val INFO_LOG_SKIP_CODES = "info_log_skip_codes"
const val INFO_LOG_INCLUDE_MESSAGE = "info_log_include_message"
const val INFO_LOG_FOLDER_URI = "info_log_folder_uri"
const val EXTRA_CODE = "extra_code"
const val EXTRA_INFO_LOG_FILE = "extra_info_log_file"
const val EXTRA_INFO_LOG_NAME = "extra_info_log_name"

// Custom additions: unread reminders
const val UNREAD_REMINDER_MINUTES = "unread_reminder_minutes"
const val UNREAD_REMINDER_REPEATS = "unread_reminder_repeats"
const val EXTRA_REMINDER_COUNT = "extra_reminder_count"
const val REMINDER_REPEAT_UNTIL_READ = 0

// Custom additions: automatic backups
const val BACKUP_ENABLED = "backup_enabled"
const val BACKUP_FOLDER_URI = "backup_folder_uri"
const val BACKUP_FREQUENCY = "backup_frequency"
const val BACKUP_HOUR = "backup_hour"
const val BACKUP_MINUTE = "backup_minute"
const val BACKUP_INCLUDE_SMS = "backup_include_sms"
const val BACKUP_INCLUDE_MMS = "backup_include_mms"
const val BACKUP_KEEP_COUNT = "backup_keep_count"
const val BACKUP_WIFI_ONLY = "backup_wifi_only"
const val BACKUP_LAST_TIME = "backup_last_time"
const val BACKUP_LAST_RESULT = "backup_last_result"
const val BACKUP_FREQ_DAILY = 1
const val BACKUP_FREQ_WEEKLY = 7
const val BACKUP_FREQ_MONTHLY = 30
const val BACKUP_FILE_PREFIX = "Messages-backup-"
const val BACKUP_DESTINATION = "backup_destination"
const val BACKUP_DEST_FOLDER = 0
const val BACKUP_DEST_UPLOAD = 2
const val PROTON_DRIVE_PACKAGE = "me.proton.android.drive"
