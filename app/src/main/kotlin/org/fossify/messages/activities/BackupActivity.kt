package org.fossify.messages.activities

import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getDatePickerDialogTheme
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.models.RadioItem
import org.fossify.commons.views.MyMaterialSwitch
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityBackupBinding
import org.fossify.messages.extensions.config
import org.fossify.messages.helpers.AutoBackup
import org.fossify.messages.helpers.BACKUP_DEST_FILE
import org.fossify.messages.helpers.BACKUP_DEST_FOLDER
import org.fossify.messages.helpers.BACKUP_DEST_UPLOAD
import org.fossify.messages.helpers.BACKUP_FREQ_DAILY
import org.fossify.messages.helpers.BACKUP_FREQ_MONTHLY
import org.fossify.messages.helpers.BACKUP_FREQ_WEEKLY
import java.util.Calendar

/** Settings for scheduled message backups, e.g. to a Proton Drive folder. */
class BackupActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityBackupBinding::inflate)

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                contentResolver.takePersistableUriPermission(uri, flags)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            val old = config.backupFolderUri
            if (old.isNotEmpty() && old != uri.toString()) {
                try {
                    contentResolver.releasePersistableUriPermission(Uri.parse(old), flags)
                } catch (_: Exception) {
                }
            }
            config.backupFolderUri = uri.toString()
            config.backupDestination = BACKUP_DEST_FOLDER
            if (!config.backupEnabled) config.backupEnabled = true
            settingsChanged()
        }
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                contentResolver.takePersistableUriPermission(uri, flags)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            val old = config.backupFileUri
            if (old.isNotEmpty() && old != uri.toString()) {
                try {
                    contentResolver.releasePersistableUriPermission(Uri.parse(old), flags)
                } catch (_: Exception) {
                }
            }
            config.backupFileUri = uri.toString()
            config.backupDestination = BACKUP_DEST_FILE
            if (!config.backupEnabled) config.backupEnabled = true
            settingsChanged()
            // write the first backup right away so the file isn't left empty
            AutoBackup.backUpNow(this)
        }
    }

    private fun chooseDestination() {
        val items = arrayListOf(
            RadioItem(BACKUP_DEST_FILE, getString(R.string.backup_dest_file)),
            RadioItem(BACKUP_DEST_UPLOAD, getString(R.string.backup_dest_upload)),
            RadioItem(BACKUP_DEST_FOLDER, getString(R.string.backup_dest_folder)),
        )
        RadioGroupDialog(this, items, config.backupDestination, R.string.backup_dest_title) {
            when (it as Int) {
                BACKUP_DEST_FILE -> pickFile.launch("Messages-backup.json")
                BACKUP_DEST_FOLDER -> pickFolder.launch(null)
                else -> {
                    config.backupDestination = BACKUP_DEST_UPLOAD
                    if (!config.backupEnabled) config.backupEnabled = true
                    settingsChanged()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomSystem = listOf(binding.backupScrollview))
        setupMaterialScrollListener(binding.backupScrollview, binding.backupAppbar)
        setupViews()
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.backupAppbar, NavigationIcon.Arrow)
        AutoBackup.statusListener = { runOnUiThread { refresh() } }
        refresh()
        updateTextColors(binding.backupScrollview)
        val primary = getProperPrimaryColor()
        listOf(binding.backupWhatLabel, binding.backupStatusLabel).forEach { it.setTextColor(primary) }
        binding.backupNow.apply {
            backgroundTintList = ColorStateList.valueOf(primary)
            setTextColor(primary.getContrastColor())
            iconTint = ColorStateList.valueOf(primary.getContrastColor())
        }
    }

    override fun onPause() {
        super.onPause()
        AutoBackup.statusListener = null
    }

    private fun setupViews() = binding.apply {
        fun bind(switch: MyMaterialSwitch, holder: android.view.View, set: (Boolean) -> Unit) {
            holder.setOnClickListener {
                switch.toggle()
                set(switch.isChecked)
                settingsChanged()
            }
        }
        bind(backupEnabled, backupEnabledHolder) {
            if (it && !config.isBackupDestinationSet) {
                backupEnabled.isChecked = false
                chooseDestination()
            } else {
                config.backupEnabled = it
            }
        }
        bind(backupSms, backupSmsHolder) { config.backupIncludeSms = it }
        bind(backupMms, backupMmsHolder) { config.backupIncludeMms = it }
        bind(backupWifi, backupWifiHolder) { config.backupWifiOnly = it }

        backupFolderHolder.setOnClickListener { chooseDestination() }

        backupUploadLatest.setOnClickListener {
            val file = AutoBackup.latestLocalBackup(this@BackupActivity)
            if (file == null) {
                toast(R.string.backup_no_local)
            } else {
                try {
                    startActivity(AutoBackup.uploadIntent(this@BackupActivity, file))
                } catch (e: Exception) {
                    toast(e.localizedMessage ?: e.toString())
                }
            }
        }

        backupFrequencyHolder.setOnClickListener {
            val items = arrayListOf(
                RadioItem(BACKUP_FREQ_DAILY, getString(R.string.backup_daily)),
                RadioItem(BACKUP_FREQ_WEEKLY, getString(R.string.backup_weekly)),
                RadioItem(BACKUP_FREQ_MONTHLY, getString(R.string.backup_monthly)),
            )
            RadioGroupDialog(this@BackupActivity, items, config.backupFrequency) {
                config.backupFrequency = it as Int
                settingsChanged()
            }
        }

        backupTimeHolder.setOnClickListener {
            TimePickerDialog(
                this@BackupActivity,
                getDatePickerDialogTheme(),
                { _, hour, minute ->
                    config.backupHour = hour
                    config.backupMinute = minute
                    settingsChanged()
                },
                config.backupHour,
                config.backupMinute,
                DateFormat.is24HourFormat(this@BackupActivity)
            ).show()
        }

        backupKeepHolder.setOnClickListener {
            val items = ArrayList(listOf(3, 5, 10, 30, 0).map { RadioItem(it, keepText(it)) })
            RadioGroupDialog(this@BackupActivity, items, config.backupKeepCount) {
                config.backupKeepCount = it as Int
                refresh()
            }
        }

        backupNow.setOnClickListener {
            if (!config.isBackupDestinationSet) {
                toast(R.string.backup_pick_folder_first)
                chooseDestination()
            } else {
                AutoBackup.backUpNow(this@BackupActivity)
                toast(R.string.backup_started)
            }
        }
    }

    private fun settingsChanged() {
        AutoBackup.reschedule(this)
        refresh()
    }

    private fun keepText(n: Int) = if (n <= 0) getString(R.string.backup_keep_all) else getString(R.string.backup_keep_n, n)

    private fun formatTime(hour: Int, minute: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }
        return DateFormat.getTimeFormat(this).format(cal.time)
    }

    private fun formatDateTime(millis: Long) = DateUtils.formatDateTime(
        this, millis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL
    )

    private fun refresh() = binding.apply {
        backupEnabled.isChecked = config.backupEnabled && config.isBackupDestinationSet
        backupSms.isChecked = config.backupIncludeSms
        backupMms.isChecked = config.backupIncludeMms
        backupWifi.isChecked = config.backupWifiOnly

        backupFolder.text = when (config.backupDestination) {
            BACKUP_DEST_FILE -> if (config.backupFileUri.isEmpty()) {
                getString(R.string.backup_folder_none)
            } else {
                val uri = Uri.parse(config.backupFileUri)
                getString(R.string.backup_dest_file_value, DocumentFile.fromSingleUri(this@BackupActivity, uri)?.name ?: uri.lastPathSegment)
            }

            BACKUP_DEST_UPLOAD -> getString(R.string.backup_dest_upload_value)
            else -> if (config.backupFolderUri.isEmpty()) {
                getString(R.string.backup_folder_none)
            } else {
                val uri = Uri.parse(config.backupFolderUri)
                getString(R.string.backup_dest_folder_value, DocumentFile.fromTreeUri(this@BackupActivity, uri)?.name ?: uri.toString())
            }
        }
        backupUploadLatest.visibility =
            if (config.backupDestination == BACKUP_DEST_UPLOAD) android.view.View.VISIBLE else android.view.View.GONE
        backupKeepHolder.visibility =
            if (config.backupDestination == BACKUP_DEST_FILE) android.view.View.GONE else android.view.View.VISIBLE
        backupFrequency.text = getString(
            when (config.backupFrequency) {
                BACKUP_FREQ_WEEKLY -> R.string.backup_weekly
                BACKUP_FREQ_MONTHLY -> R.string.backup_monthly
                else -> R.string.backup_daily
            }
        )
        backupTime.text = formatTime(config.backupHour, config.backupMinute)
        backupKeep.text = keepText(config.backupKeepCount)

        val last = config.backupLastTime
        val lines = ArrayList<String>()
        lines.add(
            when {
                last == 0L -> getString(R.string.backup_never)
                config.backupLastResult.isEmpty() -> getString(R.string.backup_last_ok, formatDateTime(last))
                else -> getString(R.string.backup_last_failed, formatDateTime(last), config.backupLastResult)
            }
        )
        if (backupEnabled.isChecked) {
            lines.add(getString(R.string.backup_next, formatDateTime(AutoBackup.nextRunMillis(this@BackupActivity))))
        }
        backupStatus.text = lines.joinToString("\n")

        val enabled = backupEnabled.isChecked
        listOf(backupFrequencyHolder, backupTimeHolder).forEach { it.alpha = if (enabled) 1f else 0.5f }
    }
}
