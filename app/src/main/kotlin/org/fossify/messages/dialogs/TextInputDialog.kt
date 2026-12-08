package org.fossify.messages.dialogs

import android.app.Activity
import android.content.DialogInterface.BUTTON_POSITIVE
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.showKeyboard
import org.fossify.messages.databinding.DialogTextInputBinding

/** A simple multi-line text input dialog. */
class TextInputDialog(
    activity: Activity,
    titleId: Int,
    initialText: String,
    hint: String = "",
    callback: (String) -> Unit,
) {
    init {
        val binding = DialogTextInputBinding.inflate(activity.layoutInflater).apply {
            textInputLayout.hint = hint
            textInputEditText.setText(initialText)
            textInputEditText.setSelection(initialText.length)
        }

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                activity.setupDialogStuff(binding.root, this, titleId) { alertDialog ->
                    alertDialog.showKeyboard(binding.textInputEditText)
                    alertDialog.getButton(BUTTON_POSITIVE).setOnClickListener {
                        callback(binding.textInputEditText.text.toString().trim())
                        alertDialog.dismiss()
                    }
                }
            }
    }
}
