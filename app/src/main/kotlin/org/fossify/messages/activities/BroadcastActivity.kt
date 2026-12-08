package org.fossify.messages.activities

import android.app.AlarmManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.openRequestExactAlarmSettings
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.value
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.helpers.isSPlus
import org.fossify.messages.BuildConfig
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityBroadcastBinding
import org.fossify.messages.databinding.ItemBroadcastConversationBinding
import org.fossify.messages.dialogs.ScheduleMessageDialog
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.getAddresses
import org.fossify.messages.extensions.getThreadParticipants
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.helpers.generateRandomId
import org.fossify.messages.helpers.refreshConversations
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.messaging.isLongMmsMessage
import org.fossify.messages.messaging.scheduleMessage
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.joda.time.DateTime

/** Send or schedule the same message to several conversations at once. */
class BroadcastActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityBroadcastBinding::inflate)
    private var conversations: List<Conversation> = emptyList()
    private val selected = LinkedHashSet<Long>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomImeAndSystem = listOf(binding.broadcastComposer))

        binding.broadcastSelectAllHolder.setOnClickListener {
            binding.broadcastSelectAll.toggle()
            selected.clear()
            if (binding.broadcastSelectAll.isChecked) selected.addAll(conversations.map { it.threadId })
            binding.broadcastList.adapter?.notifyDataSetChanged()
            updateCount()
        }
        binding.broadcastSendNow.setOnClickListener { confirmSendNow() }
        binding.broadcastSchedule.setOnClickListener { pickScheduleTime() }

        ensureBackgroundThread {
            val list = conversationsDB.getNonArchived()
                .filter { !it.isScheduled && it.threadId > 0 }
                .sortedByDescending { it.date }
            runOnUiThread {
                conversations = list
                binding.broadcastList.adapter = Adapter()
                updateCount()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.broadcastAppbar, NavigationIcon.Arrow)
        updateTextColors(binding.broadcastContent)
        val primary = getProperPrimaryColor()
        binding.broadcastSendNow.apply {
            backgroundTintList = ColorStateList.valueOf(primary)
            setTextColor(primary.getContrastColor())
            iconTint = ColorStateList.valueOf(primary.getContrastColor())
        }
        binding.broadcastSchedule.apply {
            setTextColor(primary)
            iconTint = ColorStateList.valueOf(primary)
            strokeColor = ColorStateList.valueOf(primary)
        }
    }

    private fun updateCount() {
        binding.broadcastSelectedCount.text = getString(R.string.broadcast_selected, selected.size)
        binding.broadcastSelectAll.isChecked = conversations.isNotEmpty() && selected.size == conversations.size
    }

    private fun validate(): String? {
        val text = binding.broadcastMessage.value.trim()
        if (selected.isEmpty()) {
            toast(R.string.broadcast_pick_conversations)
            return null
        }
        if (text.isEmpty()) {
            toast(R.string.broadcast_empty_message)
            return null
        }
        return text
    }

    private fun confirmSendNow() {
        val text = validate() ?: return
        hideKeyboard()
        ConfirmationDialog(this, getString(R.string.broadcast_confirm_send, selected.size)) {
            sendNow(text, selected.toList())
        }
    }

    private fun sendNow(text: String, threadIds: List<Long>) {
        val appContext = applicationContext
        val handler = Handler(Looper.getMainLooper())
        ensureBackgroundThread {
            val targets = threadIds.mapNotNull { id ->
                getThreadParticipants(id, null).getAddresses().takeIf { it.isNotEmpty() }
            }
            // space the messages out a little so the carrier doesn't throttle them
            targets.forEachIndexed { index, addresses ->
                handler.postDelayed({
                    try {
                        appContext.sendMessageCompat(text, addresses, null, emptyList())
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    if (index == targets.lastIndex) {
                        refreshMessages()
                        refreshConversations()
                    }
                }, index * 400L)
            }
            runOnUiThread {
                toast(getString(R.string.broadcast_sent_done, targets.size))
                finish()
            }
        }
    }

    private fun pickScheduleTime() {
        validate() ?: return
        hideKeyboard()
        askForExactAlarmPermissionIfNeeded {
            ScheduleMessageDialog(this, null) { dateTime ->
                if (dateTime != null) {
                    val text = validate() ?: return@ScheduleMessageDialog
                    if (dateTime.millis < System.currentTimeMillis() + 1000L) {
                        toast(R.string.must_pick_time_in_the_future)
                        return@ScheduleMessageDialog
                    }
                    schedule(text, dateTime, selected.toList())
                }
            }
        }
    }

    private fun schedule(text: String, dateTime: DateTime, threadIds: List<Long>) {
        ensureBackgroundThread {
            val baseId = generateRandomId()
            var count = 0
            threadIds.forEachIndexed { index, threadId ->
                val participants = getThreadParticipants(threadId, null)
                if (participants.isEmpty()) return@forEachIndexed
                val messageId = baseId + index
                val message = Message(
                    id = messageId,
                    body = text,
                    type = Telephony.Sms.MESSAGE_TYPE_QUEUED,
                    status = Telephony.Sms.STATUS_NONE,
                    participants = participants,
                    date = (dateTime.millis / 1000).toInt(),
                    read = false,
                    threadId = threadId,
                    isMMS = isLongMmsMessage(text),
                    attachment = MessageAttachment(messageId, text, arrayListOf()),
                    senderPhoneNumber = "",
                    senderName = "",
                    senderPhotoUri = "",
                    subscriptionId = -1,
                    isScheduled = true
                )
                messagesDB.insertOrUpdate(message)
                scheduleMessage(message)
                count++
            }
            refreshMessages()
            refreshConversations()
            runOnUiThread {
                toast(getString(R.string.broadcast_scheduled_done, count))
                finish()
            }
        }
    }

    private fun askForExactAlarmPermissionIfNeeded(callback: () -> Unit) {
        if (isSPlus()) {
            val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
            if (alarmManager.canScheduleExactAlarms()) {
                callback()
            } else {
                PermissionRequiredDialog(
                    activity = this,
                    textId = org.fossify.commons.R.string.allow_alarm_scheduled_messages,
                    positiveActionCallback = { openRequestExactAlarmSettings(BuildConfig.APPLICATION_ID) },
                )
            }
        } else {
            callback()
        }
    }

    private inner class Adapter : RecyclerView.Adapter<Adapter.Holder>() {
        inner class Holder(val item: ItemBroadcastConversationBinding) : RecyclerView.ViewHolder(item.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemBroadcastConversationBinding.inflate(layoutInflater, parent, false))

        override fun getItemCount() = conversations.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val conv = conversations[position]
            val textColor = getProperTextColor()
            holder.item.apply {
                broadcastItemTitle.text = conv.title
                broadcastItemTitle.setTextColor(textColor)
                broadcastItemSubtitle.text = conv.phoneNumber
                broadcastItemSubtitle.setTextColor(textColor)
                broadcastItemCheck.setColors(textColor, getProperPrimaryColor(), 0)
                broadcastItemCheck.isChecked = selected.contains(conv.threadId)
                root.setOnClickListener {
                    if (!selected.remove(conv.threadId)) selected.add(conv.threadId)
                    broadcastItemCheck.isChecked = selected.contains(conv.threadId)
                    updateCount()
                }
            }
        }
    }
}
