package org.fossify.messages.helpers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream
import org.fossify.messages.R
import org.fossify.messages.activities.BackupActivity
import org.fossify.messages.extensions.config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Scheduled export of the message history to a folder picked through Android's folder picker,
 * which can be a cloud folder such as Proton Drive. The file uses the app's own export format,
 * so it can be restored with Settings → Import messages.
 */
object AutoBackup {
    private const val WORK_SCHEDULED = "auto_backup_scheduled"
    private const val WORK_NOW = "auto_backup_now"
    private const val KEY_MANUAL = "manual"
    private const val CHANNEL_ID = "auto_backup"
    private const val NOTIFICATION_ID = 0x5B4C

    /** (Re)plans the next scheduled backup from the current settings. */
    fun reschedule(context: Context, fromRunningWorker: Boolean = false) {
        val config = context.config
        val workManager = WorkManager.getInstance(context)
        if (!config.backupEnabled || !config.isBackupDestinationSet) {
            workManager.cancelUniqueWork(WORK_SCHEDULED)
            return
        }

        val delay = (nextRunMillis(context) - System.currentTimeMillis()).coerceAtLeast(60_000L)
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(constraints(context))
            .build()
        // a running scheduled backup queues the next one behind itself instead of cancelling itself
        val policy = if (fromRunningWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        workManager.enqueueUniqueWork(WORK_SCHEDULED, policy, request)
    }

    fun backUpNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setInputData(workDataOf(KEY_MANUAL to true))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.KEEP, request)
    }

    private fun constraints(context: Context) = Constraints.Builder()
        .setRequiredNetworkType(if (context.config.backupWifiOnly) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED)
        .setRequiresStorageNotLow(true)
        .build()

    /** Next time a scheduled backup is due, based on the last successful one. */
    fun nextRunMillis(context: Context): Long {
        val config = context.config
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, config.backupHour)
            set(Calendar.MINUTE, config.backupMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val last = config.backupLastTime
        val intervalDays = config.backupFrequency
        if (last > 0 && config.backupLastResult.isEmpty()) {
            // not before the interval since the last good backup has passed
            val earliest = Calendar.getInstance().apply {
                timeInMillis = last
                add(Calendar.DAY_OF_YEAR, intervalDays)
                set(Calendar.HOUR_OF_DAY, config.backupHour)
                set(Calendar.MINUTE, config.backupMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (earliest.after(next)) next.timeInMillis = earliest.timeInMillis
        }
        while (!next.after(now)) next.add(Calendar.DAY_OF_YEAR, 1)
        return next.timeInMillis
    }

    /** Writes one backup. Returns null on success or an error message. Runs on a background thread. */
    @OptIn(ExperimentalSerializationApi::class)
    fun runBackup(context: Context): String? {
        val config = context.config
        if (!config.backupIncludeSms && !config.backupIncludeMms) return context.getString(R.string.backup_error_nothing)
        if (!config.isBackupDestinationSet) return context.getString(R.string.backup_error_no_folder)

        var messages = emptyList<org.fossify.messages.models.MessagesBackup>()
        MessagesReader(context).getMessagesToExport(config.backupIncludeSms, config.backupIncludeMms) {
            messages = it
        }
        if (messages.isEmpty()) return context.getString(R.string.backup_error_empty)

        val json = Json { encodeDefaults = true }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        val fileName = "$BACKUP_FILE_PREFIX$stamp.json"

        return when (config.backupDestination) {
            BACKUP_DEST_FILE -> try {
                // one file chosen once (e.g. in Proton Drive), overwritten with the latest backup each time
                val out = context.contentResolver.openOutputStream(Uri.parse(config.backupFileUri), "wt")
                    ?: return context.getString(R.string.backup_error_file_access)
                out.buffered().use { json.encodeToStream(messages, it) }
                null
            } catch (e: Throwable) {
                context.getString(R.string.backup_error_file_access) + " (" + (e.localizedMessage ?: e.toString()) + ")"
            }

            BACKUP_DEST_UPLOAD -> try {
                // keep it inside the app and offer a one-tap upload to Proton Drive
                val file = java.io.File(localBackupDir(context), fileName)
                file.outputStream().buffered().use { json.encodeToStream(messages, it) }
                pruneLocalBackups(context, config.backupKeepCount)
                notifyUploadReady(context, file)
                null
            } catch (e: Throwable) {
                e.localizedMessage ?: e.toString()
            }

            else -> {
                val folder = DocumentFile.fromTreeUri(context, Uri.parse(config.backupFolderUri))
                if (folder == null || !folder.canWrite()) return context.getString(R.string.backup_error_folder_access)
                var created: DocumentFile? = null
                try {
                    created = folder.createFile("application/json", fileName)
                        ?: return context.getString(R.string.backup_error_folder_access)
                    context.contentResolver.openOutputStream(created.uri, "w")!!.buffered().use { out ->
                        json.encodeToStream(messages, out)
                    }
                    pruneOldBackups(folder, config.backupKeepCount)
                    null
                } catch (e: Throwable) {
                    try {
                        created?.delete()
                    } catch (_: Exception) {
                    }
                    e.localizedMessage ?: e.toString()
                }
            }
        }
    }

    fun localBackupDir(context: Context) = java.io.File(context.filesDir, "backups").apply { mkdirs() }

    fun latestLocalBackup(context: Context): java.io.File? =
        localBackupDir(context).listFiles { f -> f.name.startsWith(BACKUP_FILE_PREFIX) }?.maxByOrNull { it.name }

    private fun pruneLocalBackups(context: Context, keep: Int) {
        if (keep <= 0) return
        localBackupDir(context).listFiles { f -> f.name.startsWith(BACKUP_FILE_PREFIX) }
            ?.sortedByDescending { it.name }
            ?.drop(keep)
            ?.forEach { it.delete() }
    }

    /** An intent that hands [file] to Proton Drive's upload screen, or to a share chooser if it isn't installed. */
    fun uploadIntent(context: Context, file: java.io.File): Intent {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = android.content.ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val protonInstalled = try {
            context.packageManager.getPackageInfo(PROTON_DRIVE_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
        return if (protonInstalled) {
            send.setPackage(PROTON_DRIVE_PACKAGE)
        } else {
            Intent.createChooser(send, context.getString(R.string.backup_upload)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun ensureChannel(context: Context): NotificationManager {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.backup_title), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        return manager
    }

    private fun notifyUploadReady(context: Context, file: java.io.File) {
        val manager = ensureChannel(context)
        val upload = PendingIntent.getActivity(
            context, NOTIFICATION_ID + 1, uploadIntent(context, file),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_messenger)
            .setContentTitle(context.getString(R.string.backup_ready_title))
            .setContentText(context.getString(R.string.backup_ready_text))
            .setContentIntent(upload)
            .addAction(R.drawable.ic_upload_vector, context.getString(R.string.backup_upload), upload)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID + 1, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun pruneOldBackups(folder: DocumentFile, keep: Int) {
        if (keep <= 0) return
        try {
            folder.listFiles()
                .filter { it.isFile && (it.name ?: "").startsWith(BACKUP_FILE_PREFIX) }
                .sortedByDescending { it.name } // names are timestamped, so this is newest first
                .drop(keep)
                .forEach { it.delete() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun notifyFailure(context: Context, error: String) {
        val manager = ensureChannel(context)
        val intent = PendingIntent.getActivity(
            context, NOTIFICATION_ID, Intent(context, BackupActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_messenger)
            .setContentTitle(context.getString(R.string.backup_failed_title))
            .setContentText(error)
            .setStyle(NotificationCompat.BigTextStyle().bigText(error))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val context = applicationContext
            val manual = inputData.getBoolean(KEY_MANUAL, false)
            val error = runBackup(context)
            val config = context.config
            config.backupLastTime = System.currentTimeMillis()
            config.backupLastResult = error.orEmpty()
            if (error != null) notifyFailure(context, error)
            refreshBackupStatus()
            reschedule(context, fromRunningWorker = !manual)
            return Result.success()
        }
    }

    // lets an open Backup screen refresh its status line
    @Volatile
    var statusListener: (() -> Unit)? = null

    private fun refreshBackupStatus() {
        statusListener?.invoke()
    }
}
