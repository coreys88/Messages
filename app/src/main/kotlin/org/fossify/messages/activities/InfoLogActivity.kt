package org.fossify.messages.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityInfoLogBinding
import org.fossify.messages.databinding.ItemAutoReplyRuleBinding
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.EXTRA_INFO_LOG_FILE
import org.fossify.messages.helpers.InfoLog
import java.io.File

/** Settings for the saved-info documents plus the list of contacts that have one. */
class InfoLogActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityInfoLogBinding::inflate)

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                contentResolver.takePersistableUriPermission(uri, flags)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            releaseOldFolder()
            config.infoLogFolderUri = uri.toString()
            updateFolder()
            ensureBackgroundThread { InfoLog.syncAllToFolder(this) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomSystem = listOf(binding.infoLogScrollview))
        setupMaterialScrollListener(binding.infoLogScrollview, binding.infoLogAppbar)
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.infoLogAppbar, NavigationIcon.Arrow)
        setupSwitches()
        updateFolder()
        loadFiles()
        updateTextColors(binding.infoLogScrollview)
        binding.infoLogWhatLabel.setTextColor(getProperPrimaryColor())
        binding.infoLogFilesLabel.setTextColor(getProperPrimaryColor())
    }

    private fun setupSwitches() = binding.apply {
        fun bind(switch: org.fossify.commons.views.MyMaterialSwitch, holder: android.view.View, get: () -> Boolean, set: (Boolean) -> Unit) {
            switch.isChecked = get()
            holder.setOnClickListener {
                switch.toggle()
                set(switch.isChecked)
                updateEnabledState()
            }
        }
        bind(infoLogEnabled, infoLogEnabledHolder, { config.infoLogEnabled }, { config.infoLogEnabled = it })
        bind(infoLogLinks, infoLogLinksHolder, { config.infoLogLinks }, { config.infoLogLinks = it })
        bind(infoLogEmails, infoLogEmailsHolder, { config.infoLogEmails }, { config.infoLogEmails = it })
        bind(infoLogPhones, infoLogPhonesHolder, { config.infoLogPhones }, { config.infoLogPhones = it })
        bind(infoLogAddresses, infoLogAddressesHolder, { config.infoLogAddresses }, { config.infoLogAddresses = it })
        bind(infoLogNumbers, infoLogNumbersHolder, { config.infoLogNumbers }, { config.infoLogNumbers = it })
        bind(infoLogSkipCodes, infoLogSkipCodesHolder, { config.infoLogSkipCodes }, { config.infoLogSkipCodes = it })
        bind(infoLogIncludeMessage, infoLogIncludeMessageHolder, { config.infoLogIncludeMessage }, { config.infoLogIncludeMessage = it })
        infoLogFolderHolder.setOnClickListener { pickFolder.launch(null) }
        infoLogFolderStop.setOnClickListener {
            releaseOldFolder()
            config.infoLogFolderUri = ""
            updateFolder()
        }
        updateEnabledState()
    }

    private fun updateEnabledState() = binding.apply {
        val enabled = config.infoLogEnabled
        listOf(
            infoLogLinksHolder, infoLogEmailsHolder, infoLogPhonesHolder, infoLogAddressesHolder, infoLogNumbersHolder,
            infoLogSkipCodesHolder, infoLogIncludeMessageHolder, infoLogFolderHolder
        ).forEach {
            it.alpha = if (enabled) 1f else 0.5f
            it.isEnabled = enabled
        }
    }

    private fun releaseOldFolder() {
        val old = config.infoLogFolderUri
        if (old.isNotEmpty()) {
            try {
                contentResolver.releasePersistableUriPermission(
                    Uri.parse(old),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun updateFolder() {
        val uri = config.infoLogFolderUri
        binding.infoLogFolder.text = if (uri.isEmpty()) {
            getString(R.string.info_log_folder_none)
        } else {
            DocumentFile.fromTreeUri(this, Uri.parse(uri))?.name ?: uri
        }
        binding.infoLogFolderStop.beVisibleIf(uri.isNotEmpty())
    }

    private fun loadFiles() {
        ensureBackgroundThread {
            val files = InfoLog.listFiles(this)
            runOnUiThread { showFiles(files) }
        }
    }

    private fun showFiles(files: List<File>) {
        binding.infoLogFiles.removeAllViews()
        binding.infoLogNoFiles.beVisibleIf(files.isEmpty())
        files.forEach { file ->
            val row = ItemAutoReplyRuleBinding.inflate(layoutInflater, binding.infoLogFiles, false)
            row.ruleTitle.text = file.nameWithoutExtension
            val updated = DateUtils.getRelativeTimeSpanString(file.lastModified())
            row.ruleSummary.text = getString(R.string.info_log_entries, updated)
            row.root.setOnClickListener {
                Intent(this, InfoLogViewerActivity::class.java).apply {
                    putExtra(EXTRA_INFO_LOG_FILE, file.absolutePath)
                    startActivity(this)
                }
            }
            binding.infoLogFiles.addView(row.root)
        }
        updateTextColors(binding.infoLogFiles)
    }
}
