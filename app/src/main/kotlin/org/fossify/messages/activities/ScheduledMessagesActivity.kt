package org.fossify.messages.activities

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.beGone
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityScheduledMessagesBinding
import org.fossify.messages.databinding.ItemScheduledMessageBinding
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.deleteScheduledMessage
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.refreshConversations
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.messaging.cancelScheduleSendPendingIntent
import org.fossify.messages.models.Message

/** Lists scheduled messages across all conversations, or only one chat's when started with THREAD_ID. */
class ScheduledMessagesActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityScheduledMessagesBinding::inflate)

    private data class Row(val message: Message, val title: String)

    /** Set when opened from a chat's menu: show only that chat's scheduled messages. */
    private val filterThreadId by lazy { intent.getLongExtra(THREAD_ID, 0L) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        if (filterThreadId != 0L) {
            binding.scheduledNewBroadcast.beGone()
            intent.getStringExtra(THREAD_TITLE)?.takeIf { it.isNotEmpty() }?.let { binding.scheduledToolbar.subtitle = it }
            binding.scheduledPlaceholder.setText(R.string.scheduled_none_in_chat)
        }
        setupEdgeToEdge(padBottomSystem = listOf(binding.scheduledList))
        setupMaterialScrollListener(binding.scheduledList, binding.scheduledAppbar)
        binding.scheduledNewBroadcast.setOnClickListener {
            startActivity(Intent(this, BroadcastActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.scheduledAppbar, NavigationIcon.Arrow)
        updateTextColors(binding.scheduledContent)
        val primary = getProperPrimaryColor()
        binding.scheduledNewBroadcast.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(primary)
            val contrast = primary.getContrastColor()
            setTextColor(contrast)
            iconTint = android.content.res.ColorStateList.valueOf(contrast)
        }
        load()
    }

    private fun load() {
        ensureBackgroundThread {
            val titles = (conversationsDB.getNonArchived() + conversationsDB.getAllArchived())
                .associate { it.threadId to it.title }
            val rows = messagesDB.getAllScheduledMessages()
                .filter { filterThreadId == 0L || it.threadId == filterThreadId }
                .sortedBy { it.date }
                .map { msg ->
                    val title = titles[msg.threadId]
                        ?: msg.participants.joinToString { it.name.ifEmpty { it.phoneNumbers.firstOrNull()?.value.orEmpty() } }
                    Row(msg, title)
                }
            runOnUiThread { show(rows) }
        }
    }

    private fun show(rows: List<Row>) {
        binding.scheduledPlaceholder.beVisibleIf(rows.isEmpty())
        binding.scheduledList.adapter = Adapter(rows)
    }

    private fun cancel(message: Message) {
        ConfirmationDialog(this, getString(R.string.cancel_scheduled_message_confirm)) {
            ensureBackgroundThread {
                cancelScheduleSendPendingIntent(message.id)
                deleteScheduledMessage(message.id)
                if (message.threadId == message.id) {
                    // temporary thread created only for this scheduled message
                    conversationsDB.deleteThreadId(message.threadId)
                }
                refreshMessages()
                refreshConversations()
                load()
            }
        }
    }

    private inner class Adapter(val rows: List<Row>) : RecyclerView.Adapter<Adapter.Holder>() {
        inner class Holder(val item: ItemScheduledMessageBinding) : RecyclerView.ViewHolder(item.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemScheduledMessageBinding.inflate(layoutInflater, parent, false))

        override fun getItemCount() = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            val textColor = getProperTextColor()
            holder.item.apply {
                scheduledItemTitle.text = row.title
                scheduledItemBody.text = row.message.body
                val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or
                    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL
                val time = DateUtils.formatDateTime(this@ScheduledMessagesActivity, row.message.millis(), flags)
                scheduledItemTime.text = getString(R.string.scheduled_for, time)
                listOf(scheduledItemTitle, scheduledItemBody, scheduledItemTime).forEach { it.setTextColor(textColor) }
                scheduledItemIcon.applyColorFilter(getProperPrimaryColor())
                scheduledItemCancel.applyColorFilter(textColor)
                scheduledItemCancel.setOnClickListener { cancel(row.message) }
                root.setOnClickListener {
                    if (filterThreadId != 0L) {
                        finish() // already came from this chat
                        return@setOnClickListener
                    }
                    Intent(this@ScheduledMessagesActivity, ThreadActivity::class.java).apply {
                        putExtra(THREAD_ID, row.message.threadId)
                        putExtra(THREAD_TITLE, row.title)
                        startActivity(this)
                    }
                }
            }
        }
    }
}
