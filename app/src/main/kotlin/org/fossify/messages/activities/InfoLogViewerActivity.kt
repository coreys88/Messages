package org.fossify.messages.activities

import android.content.Intent
import android.os.Bundle
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityInfoLogViewerBinding
import org.fossify.messages.helpers.EXTRA_INFO_LOG_FILE
import org.fossify.messages.helpers.EXTRA_INFO_LOG_NAME
import org.fossify.messages.helpers.InfoLog
import java.io.File

/** Shows one contact's saved-info document, with share and delete. */
class InfoLogViewerActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityInfoLogViewerBinding::inflate)
    private lateinit var file: File

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomSystem = listOf(binding.viewerScrollview))
        setupMaterialScrollListener(binding.viewerScrollview, binding.viewerAppbar)

        val path = intent.getStringExtra(EXTRA_INFO_LOG_FILE)
        val name = intent.getStringExtra(EXTRA_INFO_LOG_NAME)
        file = when {
            path != null -> File(path)
            name != null -> InfoLog.fileFor(this, name)
            else -> {
                finish()
                return
            }
        }
        binding.viewerToolbar.title = file.nameWithoutExtension
        binding.viewerToolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.viewer_share -> share()
                R.id.viewer_delete -> confirmDelete()
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.viewerAppbar, NavigationIcon.Arrow)
        updateTextColors(binding.viewerScrollview)
        binding.viewerText.setLinkTextColor(getProperPrimaryColor())
        val exists = file.exists()
        binding.viewerText.text = if (exists) file.readText() else getString(R.string.info_log_empty_contact)
        binding.viewerText.setTextColor(getProperTextColor())
        binding.viewerToolbar.menu.findItem(R.id.viewer_share).isVisible = exists
        binding.viewerToolbar.menu.findItem(R.id.viewer_delete).isVisible = exists
    }

    private fun share() {
        val text = file.readText()
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            putExtra(Intent.EXTRA_TEXT, text)
            startActivity(Intent.createChooser(this, getString(org.fossify.commons.R.string.share)))
        }
    }

    private fun confirmDelete() {
        ConfirmationDialog(this, getString(R.string.info_log_delete_confirm, file.nameWithoutExtension)) {
            InfoLog.delete(this, file)
            finish()
        }
    }
}
