package org.fossify.messages.dialogs

import android.app.Activity
import android.content.DialogInterface.BUTTON_POSITIVE
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.toast
import org.fossify.messages.R
import org.fossify.messages.databinding.DialogAutoReplyThreadBinding
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.AUTO_REPLY_MODE_CUSTOM
import org.fossify.messages.helpers.AUTO_REPLY_MODE_GLOBAL
import org.fossify.messages.helpers.AUTO_REPLY_MODE_OFF

/** Lets the user pick how auto-reply behaves for one conversation. */
class AutoReplyThreadDialog(
    activity: Activity,
    threadId: Long,
    title: String,
    callback: () -> Unit = {},
) {
    init {
        val config = activity.config
        val binding = DialogAutoReplyThreadBinding.inflate(activity.layoutInflater)
        val currentMode = config.getAutoReplyThreadMode(threadId)
        binding.apply {
            autoReplyText.setText(config.getAutoReplyThreadText(threadId))
            autoReplyText.hint = activity.getString(R.string.auto_reply_message_hint)
            autoReplyModeGroup.check(
                when (currentMode) {
                    AUTO_REPLY_MODE_CUSTOM -> R.id.auto_reply_mode_custom
                    AUTO_REPLY_MODE_OFF -> R.id.auto_reply_mode_off
                    else -> R.id.auto_reply_mode_global
                }
            )
            autoReplyTextLayout.beVisibleIf(currentMode == AUTO_REPLY_MODE_CUSTOM)
            autoReplyModeGroup.setOnCheckedChangeListener { _, checkedId ->
                autoReplyTextLayout.beVisibleIf(checkedId == R.id.auto_reply_mode_custom)
            }
        }

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                val dialogTitle = activity.getString(R.string.auto_reply_for_conversation)
                activity.setupDialogStuff(binding.root, this, titleText = "$dialogTitle\n$title") { alertDialog ->
                    alertDialog.getButton(BUTTON_POSITIVE).setOnClickListener {
                        val mode = when (binding.autoReplyModeGroup.checkedRadioButtonId) {
                            R.id.auto_reply_mode_custom -> AUTO_REPLY_MODE_CUSTOM
                            R.id.auto_reply_mode_off -> AUTO_REPLY_MODE_OFF
                            else -> AUTO_REPLY_MODE_GLOBAL
                        }
                        val text = binding.autoReplyText.text.toString().trim()
                        if (mode == AUTO_REPLY_MODE_CUSTOM && text.isEmpty()) {
                            activity.toast(R.string.auto_reply_needs_message)
                            return@setOnClickListener
                        }
                        config.setAutoReplyForThread(threadId, mode, text)
                        callback()
                        alertDialog.dismiss()
                    }
                }
            }
    }
}
