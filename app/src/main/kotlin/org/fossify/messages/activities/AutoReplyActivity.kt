package org.fossify.messages.activities

import android.os.Bundle
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_READ_CALL_LOG
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.RadioItem
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityAutoReplyBinding
import org.fossify.messages.databinding.ItemAutoReplyRuleBinding
import org.fossify.messages.dialogs.AutoReplyThreadDialog
import org.fossify.messages.dialogs.TextInputDialog
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.formatDelaySeconds
import org.fossify.messages.extensions.getDelayRadioItems
import org.fossify.messages.helpers.AUTO_REPLY_MODE_CUSTOM
import org.fossify.messages.models.Conversation

class AutoReplyActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityAutoReplyBinding::inflate)
    private val cooldownOptions = listOf(0, 15, 30, 60, 180, 720, 1440)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomImeAndSystem = listOf(binding.autoReplyNestedScrollview))
        setupMaterialScrollListener(binding.autoReplyNestedScrollview, binding.autoReplyAppbar)
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.autoReplyAppbar, NavigationIcon.Arrow)
        setupGlobal()
        setupMissedCalls()
        refreshRules()
        updateTextColors(binding.autoReplyNestedScrollview)
        arrayOf(binding.autoReplyGlobalLabel, binding.missedCallLabel, binding.autoReplyRulesLabel).forEach {
            it.setTextColor(getProperPrimaryColor())
        }
    }

    private fun setupGlobal() = binding.apply {
        autoReplyEnabled.isChecked = config.autoReplyEnabled
        autoReplyEnabledHolder.setOnClickListener {
            if (!autoReplyEnabled.isChecked && config.autoReplyMessage.isBlank()) {
                editGlobalMessage(enableAfter = true)
                return@setOnClickListener
            }
            autoReplyEnabled.toggle()
            config.autoReplyEnabled = autoReplyEnabled.isChecked
        }

        updateMessageSummary()
        autoReplyMessageHolder.setOnClickListener { editGlobalMessage(enableAfter = false) }

        autoReplyContactsOnly.isChecked = config.autoReplyContactsOnly
        autoReplyContactsOnlyHolder.setOnClickListener {
            autoReplyContactsOnly.toggle()
            config.autoReplyContactsOnly = autoReplyContactsOnly.isChecked
        }

        autoReplyCooldown.text = formatCooldown(config.autoReplyCooldownMinutes)
        autoReplyCooldownHolder.setOnClickListener {
            val items = ArrayList(cooldownOptions.map { RadioItem(it, formatCooldown(it)) })
            RadioGroupDialog(this@AutoReplyActivity, items, config.autoReplyCooldownMinutes) {
                config.autoReplyCooldownMinutes = it as Int
                autoReplyCooldown.text = formatCooldown(it)
            }
        }

        autoReplyDelay.text = formatDelaySeconds(config.autoReplyDelaySeconds)
        autoReplyDelayHolder.setOnClickListener {
            RadioGroupDialog(this@AutoReplyActivity, getDelayRadioItems(), config.autoReplyDelaySeconds) {
                config.autoReplyDelaySeconds = it as Int
                autoReplyDelay.text = formatDelaySeconds(it)
            }
        }
    }

    private fun setupMissedCalls() = binding.apply {
        // Switched on but the permission was revoked in Settings: show it as off.
        if (config.missedCallReplyEnabled && !hasPermission(PERMISSION_READ_CALL_LOG)) config.missedCallReplyEnabled = false
        missedCallEnabled.isChecked = config.missedCallReplyEnabled
        missedCallEnabledHolder.setOnClickListener {
            if (missedCallEnabled.isChecked) {
                missedCallEnabled.isChecked = false
                config.missedCallReplyEnabled = false
                return@setOnClickListener
            }
            if (config.missedCallReplyMessage.isBlank() && config.autoReplyMessage.isBlank()) {
                editMissedCallMessage(enableAfter = true)
                return@setOnClickListener
            }
            enableMissedCalls()
        }

        updateMissedCallSummary()
        missedCallMessageHolder.setOnClickListener { editMissedCallMessage(enableAfter = false) }

        missedCallDeclined.isChecked = config.missedCallReplyDeclined
        missedCallDeclinedHolder.setOnClickListener {
            missedCallDeclined.toggle()
            config.missedCallReplyDeclined = missedCallDeclined.isChecked
        }
    }

    private fun enableMissedCalls() {
        handlePermission(PERMISSION_READ_CALL_LOG) { granted ->
            if (!granted) {
                toast(R.string.missed_call_needs_permission)
                return@handlePermission
            }
            // Only calls from now on: never text people about calls missed before this was switched on.
            config.missedCallLastHandled = System.currentTimeMillis()
            config.missedCallReplyEnabled = true
            binding.missedCallEnabled.isChecked = true
        }
    }

    private fun editMissedCallMessage(enableAfter: Boolean) {
        TextInputDialog(
            activity = this,
            titleId = R.string.missed_call_message,
            initialText = config.missedCallReplyMessage,
            hint = getString(R.string.missed_call_message_hint)
        ) { text ->
            config.missedCallReplyMessage = text
            updateMissedCallSummary()
            if (enableAfter && (text.isNotBlank() || config.autoReplyMessage.isNotBlank())) enableMissedCalls()
        }
    }

    private fun updateMissedCallSummary() {
        binding.missedCallMessage.text = config.missedCallReplyMessage.ifBlank {
            if (config.autoReplyMessage.isBlank()) getString(R.string.auto_reply_message_not_set)
            else getString(R.string.missed_call_message_same)
        }
    }

    private fun editGlobalMessage(enableAfter: Boolean) {
        TextInputDialog(
            activity = this,
            titleId = R.string.auto_reply_message,
            initialText = config.autoReplyMessage,
            hint = getString(R.string.auto_reply_message_hint)
        ) { text ->
            config.autoReplyMessage = text
            if (text.isBlank()) {
                config.autoReplyEnabled = false
            } else if (enableAfter) {
                config.autoReplyEnabled = true
            }
            binding.autoReplyEnabled.isChecked = config.autoReplyEnabled
            updateMessageSummary()
            updateMissedCallSummary()
        }
    }

    private fun updateMessageSummary() {
        binding.autoReplyMessage.text = config.autoReplyMessage.ifBlank {
            getString(R.string.auto_reply_message_not_set)
        }
    }

    private fun formatCooldown(minutes: Int): String = when {
        minutes <= 0 -> getString(R.string.auto_reply_cooldown_every)
        minutes < 60 -> getString(R.string.auto_reply_cooldown_minutes, minutes)
        else -> getString(R.string.auto_reply_cooldown_hours, minutes / 60)
    }

    private fun refreshRules() {
        ensureBackgroundThread {
            val rules = config.getThreadsWithAutoReplyRules()
            val conversations = (conversationsDB.getNonArchived() + conversationsDB.getAllArchived())
                .distinctBy { it.threadId }
            val withRules = rules.mapNotNull { (threadId, mode) ->
                conversations.firstOrNull { it.threadId == threadId }?.let { it to mode }
            }
            runOnUiThread { showRules(withRules, conversations) }
        }
    }

    private fun showRules(rules: List<Pair<Conversation, Int>>, conversations: List<Conversation>) {
        binding.autoReplyRulesList.removeAllViews()
        binding.autoReplyNoRules.beVisibleIf(rules.isEmpty())
        rules.forEach { (conversation, mode) ->
            val row = ItemAutoReplyRuleBinding.inflate(layoutInflater, binding.autoReplyRulesList, false)
            row.ruleTitle.text = conversation.title
            row.ruleSummary.text = if (mode == AUTO_REPLY_MODE_CUSTOM) {
                getString(R.string.auto_reply_rule_custom, config.getAutoReplyThreadText(conversation.threadId))
            } else {
                getString(R.string.auto_reply_rule_off)
            }
            row.root.setOnClickListener {
                AutoReplyThreadDialog(this, conversation.threadId, conversation.title) { refreshRules() }
            }
            binding.autoReplyRulesList.addView(row.root)
        }
        updateTextColors(binding.autoReplyRulesList)

        binding.autoReplyAddRule.setOnClickListener {
            if (conversations.isEmpty()) {
                toast(R.string.no_conversations_found)
                return@setOnClickListener
            }
            val sorted = conversations.sortedByDescending { it.date }
            val items = ArrayList(sorted.mapIndexed { index, conv -> RadioItem(index, conv.title) })
            RadioGroupDialog(this, items, -1, R.string.auto_reply_add_rule) {
                val conv = sorted[it as Int]
                AutoReplyThreadDialog(this, conv.threadId, conv.title) { refreshRules() }
            }
        }
    }
}
