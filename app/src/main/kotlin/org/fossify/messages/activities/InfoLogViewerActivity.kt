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
import org.fossify.messages.databinding.ItemInfoLogEntryBinding
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.views.MyTextView
import android.util.TypedValue
import org.fossify.messages.helpers.EXTRA_INFO_LOG_FILE
import org.fossify.messages.helpers.EXTRA_INFO_LOG_NAME
import org.fossify.messages.helpers.InfoLog
import java.io.File

/** Shows one contact's saved-info document, with share and delete. */
class InfoLogViewerActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityInfoLogViewerBinding::inflate)
    private lateinit var file: File
    private var selecting = false
    private val selected = mutableSetOf<Pair<Int, Int>>()
    private var parsed: InfoLog.Parsed? = null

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
                R.id.viewer_select -> startSelecting()
                R.id.viewer_select_all -> toggleSelectAll()
                R.id.viewer_delete_selected -> confirmDeleteSelected()
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.viewerAppbar, NavigationIcon.Arrow)
        binding.viewerToolbar.setNavigationOnClickListener {
            if (selecting) stopSelecting() else finish()
        }
        updateTextColors(binding.viewerScrollview)
        binding.viewerText.setLinkTextColor(getProperPrimaryColor())
        refresh()
    }

    override fun onBackPressedCompat(): Boolean {
        return if (selecting) {
            stopSelecting()
            true
        } else {
            false
        }
    }

    private fun refresh() {
        val exists = file.exists()
        binding.viewerText.text = if (exists) file.readText() else getString(R.string.info_log_empty_contact)
        binding.viewerText.setTextColor(getProperTextColor())
        parsed = if (exists) InfoLog.parse(file.readText()) else null
        if (parsed?.entries.isNullOrEmpty()) selecting = false
        binding.viewerText.beVisibleIf(!selecting)
        binding.viewerHint.beVisibleIf(!selecting && !parsed?.entries.isNullOrEmpty())
        binding.viewerEntries.beVisibleIf(selecting)
        if (selecting) buildRows()
        updateToolbar()
    }

    private fun buildRows() {
        val list = binding.viewerEntries
        list.removeAllViews()
        val primary = getProperPrimaryColor()
        val margin = resources.getDimensionPixelSize(org.fossify.commons.R.dimen.activity_margin)
        parsed?.entries?.forEachIndexed { e, entry ->
            list.addView(MyTextView(this).apply {
                text = entry.date
                setTextColor(primary)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(org.fossify.commons.R.dimen.smaller_text_size))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(margin, margin, margin, margin / 4)
            })
            entry.items.forEachIndexed { k, item ->
                val row = ItemInfoLogEntryBinding.inflate(layoutInflater, list, false)
                row.entryText.text = item.trim()
                row.entryText.setTextColor(getProperTextColor())
                row.entryCheckbox.isChecked = (e to k) in selected
                row.root.tag = e to k
                row.root.setOnClickListener { toggle(e to k) }
                list.addView(row.root)
            }
        }
        updateTextColors(list)
    }

    private fun allItems(): Set<Pair<Int, Int>> =
        parsed?.entries?.flatMapIndexed { e, entry -> entry.items.indices.map { e to it } }?.toSet().orEmpty()

    private fun startSelecting() {
        selecting = true
        selected.clear()
        refresh()
    }

    private fun stopSelecting() {
        selecting = false
        selected.clear()
        refresh()
    }

    private fun toggle(key: Pair<Int, Int>) {
        if (!selected.remove(key)) selected.add(key)
        refreshChecks()
    }

    private fun toggleSelectAll() {
        val all = allItems()
        if (selected.containsAll(all)) selected.clear() else selected.addAll(all)
        refreshChecks()
    }

    private fun refreshChecks() {
        val list = binding.viewerEntries
        for (i in 0 until list.childCount) {
            val view = list.getChildAt(i)
            val key = view.tag as? Pair<*, *> ?: continue
            ItemInfoLogEntryBinding.bind(view).entryCheckbox.isChecked = key in selected
        }
        updateToolbar()
    }

    private fun updateToolbar() {
        val exists = file.exists()
        val toolbar = binding.viewerToolbar
        toolbar.title = if (selecting) getString(R.string.info_log_selected, selected.size) else file.nameWithoutExtension
        toolbar.menu.apply {
            findItem(R.id.viewer_share).isVisible = exists && !selecting
            findItem(R.id.viewer_delete).isVisible = exists && !selecting
            findItem(R.id.viewer_select).isVisible = !selecting && !parsed?.entries.isNullOrEmpty()
            findItem(R.id.viewer_select_all).isVisible = selecting
            findItem(R.id.viewer_delete_selected).isVisible = selecting && selected.isNotEmpty()
        }
    }

    private fun confirmDeleteSelected() {
        if (selected.isEmpty()) return
        val count = selected.size
        val message = resources.getQuantityString(R.plurals.info_log_delete_items_confirm, count, count)
        ConfirmationDialog(this, message) {
            InfoLog.deleteItems(this, file, selected.toSet())
            selecting = false
            selected.clear()
            if (file.exists()) refresh() else finish()
        }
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
