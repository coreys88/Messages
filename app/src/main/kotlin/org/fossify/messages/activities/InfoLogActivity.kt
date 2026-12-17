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
import org.fossify.messages.databinding.ItemInfoLogFileBinding
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.EXTRA_INFO_LOG_FILE
import org.fossify.messages.helpers.InfoLog
import java.io.File

/** Settings for the saved-info documents plus the list of contacts that have one. */
class InfoLogActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityInfoLogBinding::inflate)

    private var files: List<File> = emptyList()
    private var selecting = false
    private val selected = mutableSetOf<String>()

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
        binding.infoLogToolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.info_log_select -> startSelecting(null)
                R.id.info_log_select_all -> toggleSelectAll()
                R.id.info_log_delete_selected -> confirmDeleteSelected()
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
    }

    override fun onBackPressedCompat(): Boolean {
        return if (selecting) {
            stopSelecting()
            true
        } else {
            false
        }
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.infoLogAppbar, NavigationIcon.Arrow)
        binding.infoLogToolbar.setNavigationOnClickListener {
            if (selecting) stopSelecting() else finish()
        }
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

    private fun showFiles(newFiles: List<File>) {
        files = newFiles
        selected.retainAll(files.map { it.absolutePath }.toSet())
        if (files.isEmpty()) selecting = false
        binding.infoLogFiles.removeAllViews()
        binding.infoLogNoFiles.beVisibleIf(files.isEmpty())
        files.forEach { file ->
            val row = ItemInfoLogFileBinding.inflate(layoutInflater, binding.infoLogFiles, false)
            row.fileTitle.text = file.nameWithoutExtension
            val updated = DateUtils.getRelativeTimeSpanString(file.lastModified())
            row.fileSummary.text = getString(R.string.info_log_entries, updated)
            row.fileCheckbox.beVisibleIf(selecting)
            row.fileCheckbox.isChecked = file.absolutePath in selected
            row.root.setOnClickListener {
                if (selecting) {
                    toggle(file)
                } else {
                    Intent(this, InfoLogViewerActivity::class.java).apply {
                        putExtra(EXTRA_INFO_LOG_FILE, file.absolutePath)
                        startActivity(this)
                    }
                }
            }
            row.root.setOnLongClickListener {
                if (selecting) toggle(file) else startSelecting(file)
                true
            }
            binding.infoLogFiles.addView(row.root)
        }
        updateTextColors(binding.infoLogFiles)
        updateToolbar()
    }

    private fun startSelecting(first: File?) {
        selecting = true
        selected.clear()
        first?.let { selected.add(it.absolutePath) }
        showFiles(files)
        // bring the list into view, since it sits below the settings
        binding.infoLogScrollview.post {
            binding.infoLogScrollview.smoothScrollTo(0, binding.infoLogFilesLabel.top)
        }
    }

    private fun stopSelecting() {
        selecting = false
        selected.clear()
        showFiles(files)
    }

    private fun toggle(file: File) {
        if (!selected.remove(file.absolutePath)) selected.add(file.absolutePath)
        refreshChecks()
    }

    private fun toggleSelectAll() {
        if (selected.size == files.size) selected.clear() else selected.addAll(files.map { it.absolutePath })
        refreshChecks()
    }

    private fun refreshChecks() {
        for (i in 0 until binding.infoLogFiles.childCount) {
            val row = ItemInfoLogFileBinding.bind(binding.infoLogFiles.getChildAt(i))
            row.fileCheckbox.isChecked = files.getOrNull(i)?.absolutePath in selected
        }
        updateToolbar()
    }

    private fun updateToolbar() {
        val toolbar = binding.infoLogToolbar
        toolbar.title = if (selecting) getString(R.string.info_log_selected, selected.size) else getString(R.string.info_log_title)
        toolbar.menu.findItem(R.id.info_log_select)?.isVisible = !selecting && files.isNotEmpty()
        toolbar.menu.findItem(R.id.info_log_select_all)?.isVisible = selecting
        toolbar.menu.findItem(R.id.info_log_delete_selected)?.isVisible = selecting && selected.isNotEmpty()
    }

    private fun confirmDeleteSelected() {
        val toDelete = files.filter { it.absolutePath in selected }
        if (toDelete.isEmpty()) return
        val message = resources.getQuantityString(R.plurals.info_log_delete_selected_confirm, toDelete.size, toDelete.size)
        ConfirmationDialog(this, message) {
            ensureBackgroundThread {
                toDelete.forEach { InfoLog.delete(this, it) }
                runOnUiThread {
                    selecting = false
                    selected.clear()
                    loadFiles()
                }
            }
        }
    }
}
