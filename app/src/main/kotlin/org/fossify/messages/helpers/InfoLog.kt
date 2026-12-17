package org.fossify.messages.helpers

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import androidx.documentfile.provider.DocumentFile
import org.fossify.messages.R
import org.fossify.messages.extensions.config
import java.io.File

/**
 * Keeps one running text document per contact with the links, email addresses, phone numbers, addresses and
 * number strings they've sent, each entry dated.
 *
 * Files always live in the app's private storage (shown in the "Saved info" screen) and are
 * optionally mirrored to a folder the user picked, e.g. Documents, so other apps can open them.
 */
object InfoLog {
    private val lock = Any()

    fun dir(context: Context) = File(context.filesDir, "info_log").apply { mkdirs() }

    fun fileNameFor(name: String): String {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_").trim().trim('.').take(80)
        return (safe.ifEmpty { "Unknown" }) + ".txt"
    }

    fun fileFor(context: Context, name: String) = File(dir(context), fileNameFor(name))

    fun listFiles(context: Context): List<File> =
        dir(context).listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    /** Must be called from a background thread. */
    fun maybeRecord(context: Context, senderName: String, address: String, body: String, dateMillis: Long) {
        try {
            val config = context.config
            if (!config.infoLogEnabled || body.isBlank()) return

            if (config.infoLogSkipCodes && MessageInfoExtractor.isVerificationMessage(body, address)) return

            val items = MessageInfoExtractor.extract(
                body = body,
                phones = config.infoLogPhones,
                addresses = config.infoLogAddresses,
                numbers = config.infoLogNumbers,
                skipCode = null,
                links = config.infoLogLinks,
                emails = config.infoLogEmails
            )
            if (items.isEmpty()) return

            val name = senderName.ifBlank { address }
            val entry = buildEntry(context, items, body, dateMillis, config.infoLogIncludeMessage)
            synchronized(lock) {
                val file = fileFor(context, name)
                val isNew = !file.exists()
                val header = if (isNew) buildHeader(context, name, address) else ""
                file.appendText(header + entry)
                mirrorToFolder(context, file.name, header + entry)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun buildHeader(context: Context, name: String, address: String): String {
        val title = context.getString(R.string.info_log_file_title, name)
        val line = if (address.isNotBlank() && address != name) "$title ($address)" else title
        return "$line\n${"=".repeat(line.length.coerceAtMost(60))}\n"
    }

    private fun buildEntry(
        context: Context,
        items: List<MessageInfoExtractor.Item>,
        body: String,
        dateMillis: Long,
        includeMessage: Boolean,
    ): String {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR or
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_ABBREV_MONTH
        val date = DateUtils.formatDateTime(context, dateMillis, flags)
        return buildString {
            append("\n").append(date).append("\n")
            items.forEach { item ->
                val label = context.getString(
                    when (item.kind) {
                        MessageInfoExtractor.Kind.LINK -> R.string.info_log_link
                        MessageInfoExtractor.Kind.EMAIL -> R.string.info_log_email
                        MessageInfoExtractor.Kind.PHONE -> R.string.info_log_phone
                        MessageInfoExtractor.Kind.ADDRESS -> R.string.info_log_address
                        MessageInfoExtractor.Kind.NUMBER -> R.string.info_log_number
                    }
                )
                append("  ").append(label).append(": ").append(item.value).append("\n")
            }
            if (includeMessage) {
                val oneLine = body.replace(Regex("\\s+"), " ").trim()
                append("  ").append(context.getString(R.string.info_log_message)).append(": \"").append(oneLine).append("\"\n")
            }
        }
    }

    private fun mirrorToFolder(context: Context, fileName: String, text: String) {
        val folderUri = context.config.infoLogFolderUri
        if (folderUri.isEmpty()) return
        try {
            val folder = DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) ?: return
            if (!folder.canWrite()) return
            val doc = folder.findFile(fileName) ?: folder.createFile("text/plain", fileName.removeSuffix(".txt")) ?: return
            val appended = try {
                context.contentResolver.openOutputStream(doc.uri, "wa")?.use { it.write(text.toByteArray()) } != null
            } catch (e: Exception) {
                false
            }
            if (!appended) {
                // some storage providers can't append, so rewrite the whole file from our private copy
                val full = fileFor(context, fileName.removeSuffix(".txt")).readText()
                context.contentResolver.openOutputStream(doc.uri, "wt")?.use { it.write(full.toByteArray()) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** Copies every saved file into the chosen folder, e.g. right after the folder is picked. */
    fun syncAllToFolder(context: Context) {
        val folderUri = context.config.infoLogFolderUri
        if (folderUri.isEmpty()) return
        try {
            val folder = DocumentFile.fromTreeUri(context, Uri.parse(folderUri)) ?: return
            synchronized(lock) {
                listFiles(context).forEach { file ->
                    val doc = folder.findFile(file.name) ?: folder.createFile("text/plain", file.nameWithoutExtension)
                    doc?.let { context.contentResolver.openOutputStream(it.uri, "wt")?.use { out -> out.write(file.readBytes()) } }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /** One dated block of a document: its date line and its item lines ("  Link: …", "  Message: …"). */
    class Entry(val date: String, val items: MutableList<String>)

    class Parsed(val header: List<String>, val entries: List<Entry>)

    /** Splits a document into its title lines and dated entries, as written by [maybeRecord]. */
    fun parse(text: String): Parsed {
        val lines = text.lines()
        var i = 0
        val header = mutableListOf<String>()
        if (lines.size >= 2 && lines[1].startsWith("=")) {
            header.add(lines[0]); header.add(lines[1]); i = 2
        }
        val entries = mutableListOf<Entry>()
        var current: Entry? = null
        while (i < lines.size) {
            val line = lines[i++]
            when {
                line.isBlank() -> current = null
                line.startsWith(" ") && current != null -> current.items.add(line)
                current == null -> current = Entry(line, mutableListOf()).also { entries.add(it) }
                // an unexpected unindented line inside an entry is kept as an item
                else -> current.items.add(line)
            }
        }
        return Parsed(header, entries)
    }

    /**
     * Removes the given items, each as (entry index, item index). An entry with nothing left is dropped, and the
     * file is deleted when no entries remain. The copy in the chosen folder is left alone.
     */
    fun deleteItems(context: Context, file: File, toRemove: Set<Pair<Int, Int>>) {
        synchronized(lock) {
            if (!file.exists()) return
            val parsed = parse(file.readText())
            val kept = parsed.entries.mapIndexedNotNull { e, entry ->
                val items = entry.items.filterIndexed { k, _ -> (e to k) !in toRemove }
                if (items.isEmpty()) null else Entry(entry.date, items.toMutableList())
            }
            if (kept.isEmpty()) {
                file.delete()
                return
            }
            val text = buildString {
                parsed.header.forEach { append(it).append("\n") }
                kept.forEach { entry ->
                    append("\n").append(entry.date).append("\n")
                    entry.items.forEach { append(it).append("\n") }
                }
            }
            file.writeText(text)
        }
    }

    fun delete(context: Context, file: File) {
        synchronized(lock) { file.delete() }
    }
}
