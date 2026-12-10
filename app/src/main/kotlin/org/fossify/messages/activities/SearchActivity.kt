package org.fossify.messages.activities

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.inputmethod.EditorInfo
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getDatePickerDialogTheme
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.onTextChangeListener
import org.fossify.commons.extensions.showKeyboard
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.value
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.adapters.SearchResultsAdapter
import org.fossify.messages.databinding.ActivitySearchBinding
import org.fossify.messages.helpers.MessageSearch
import org.fossify.messages.helpers.SEARCHED_MESSAGE_ID
import org.fossify.messages.helpers.SEARCH_INITIAL_KEYWORD
import org.fossify.messages.helpers.SEARCH_THREAD_TITLE
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.SearchResult
import java.util.Calendar

/**
 * Search messages by keyword, date and time, either across every conversation
 * or inside one conversation (when started with THREAD_ID).
 */
class SearchActivity : SimpleActivity() {
    private val binding by viewBinding(ActivitySearchBinding::inflate)
    private val handler = Handler(Looper.getMainLooper())
    private var threadId: Long? = null
    private var fromMillis: Long? = null
    private var toMillis: Long? = null
    private var searchGeneration = 0
    private val runSearchRunnable = Runnable { runSearch() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomImeAndSystem = listOf(binding.searchResults))

        threadId = intent.getLongExtra(THREAD_ID, -1L).takeIf { it > 0L }
        val threadTitle = intent.getStringExtra(SEARCH_THREAD_TITLE).orEmpty()
        binding.searchToolbar.title = if (threadId != null && threadTitle.isNotEmpty()) {
            getString(R.string.search_in_title, threadTitle)
        } else if (threadId != null) {
            getString(R.string.search_in_conversation)
        } else {
            getString(R.string.advanced_search)
        }

        binding.apply {
            searchKeyword.onTextChangeListener {
                searchKeywordClear.beVisibleIf(it.isNotEmpty())
                scheduleSearch()
            }
            searchKeyword.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideKeyboard()
                    runSearch()
                    true
                } else {
                    false
                }
            }
            searchKeywordClear.setOnClickListener { searchKeyword.setText("") }
            searchFromHolder.setOnClickListener { pickDateTime(isFrom = true) }
            searchToHolder.setOnClickListener { pickDateTime(isFrom = false) }
            searchQuickToday.setOnClickListener { setRelativeRange(daysBack = 0) }
            searchQuickWeek.setOnClickListener { setRelativeRange(daysBack = 6) }
            searchQuickMonth.setOnClickListener { setRelativeRange(daysBack = 29) }
            searchQuickClear.setOnClickListener {
                fromMillis = null
                toMillis = null
                updateDateLabels()
                runSearch()
            }
        }
        updateDateLabels()
        val initialKeyword = intent.getStringExtra(SEARCH_INITIAL_KEYWORD).orEmpty()
        if (initialKeyword.isNotEmpty()) {
            binding.searchKeyword.setText(initialKeyword)
            binding.searchKeyword.setSelection(initialKeyword.length)
            runSearch()
        } else {
            handler.postDelayed({ showKeyboard(binding.searchKeyword) }, 250)
        }
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.searchAppbar, NavigationIcon.Arrow)
        updateTextColors(binding.searchContent)
        val textColor = getProperTextColor()
        binding.searchFieldIcon.applyColorFilter(textColor)
        binding.searchKeywordClear.applyColorFilter(textColor)
        binding.searchFromLabel.setTextColor(getProperPrimaryColor())
        binding.searchToLabel.setTextColor(getProperPrimaryColor())
    }

    private fun setRelativeRange(daysBack: Int) {
        val start = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysBack)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        fromMillis = start.timeInMillis
        toMillis = null
        updateDateLabels()
        runSearch()
    }

    private fun pickDateTime(isFrom: Boolean) {
        hideKeyboard()
        val cal = Calendar.getInstance()
        (if (isFrom) fromMillis else toMillis)?.let { cal.timeInMillis = it }
        DatePickerDialog(
            this,
            getDatePickerDialogTheme(),
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, day, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val existing = if (isFrom) fromMillis else toMillis
                val initHour: Int
                val initMinute: Int
                if (existing != null) {
                    val e = Calendar.getInstance().apply { timeInMillis = existing }
                    initHour = e.get(Calendar.HOUR_OF_DAY)
                    initMinute = e.get(Calendar.MINUTE)
                } else if (isFrom) {
                    initHour = 0; initMinute = 0
                } else {
                    initHour = 23; initMinute = 59
                }
                TimePickerDialog(
                    this,
                    getDatePickerDialogTheme(),
                    { _, hour, minute ->
                        picked.set(Calendar.HOUR_OF_DAY, hour)
                        picked.set(Calendar.MINUTE, minute)
                        if (!isFrom) {
                            picked.set(Calendar.SECOND, 59)
                            picked.set(Calendar.MILLISECOND, 999)
                        }
                        applyPicked(isFrom, picked.timeInMillis)
                    },
                    initHour,
                    initMinute,
                    DateFormat.is24HourFormat(this)
                ).apply {
                    // cancelling the time step keeps the whole day
                    setOnCancelListener {
                        if (!isFrom) {
                            picked.set(Calendar.HOUR_OF_DAY, 23)
                            picked.set(Calendar.MINUTE, 59)
                            picked.set(Calendar.SECOND, 59)
                        }
                        applyPicked(isFrom, picked.timeInMillis)
                    }
                }.show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun applyPicked(isFrom: Boolean, millis: Long) {
        if (isFrom) {
            fromMillis = millis
            if (toMillis != null && toMillis!! < millis) toMillis = null
        } else {
            toMillis = millis
            if (fromMillis != null && fromMillis!! > millis) fromMillis = null
        }
        updateDateLabels()
        runSearch()
    }

    private fun updateDateLabels() {
        binding.searchFromValue.text = fromMillis?.let { formatDateTime(it) } ?: getString(R.string.search_any_time)
        binding.searchToValue.text = toMillis?.let { formatDateTime(it) } ?: getString(R.string.search_any_time)
    }

    private fun formatDateTime(millis: Long): String {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or
            DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_YEAR
        return DateUtils.formatDateTime(this, millis, flags)
    }

    private fun scheduleSearch() {
        handler.removeCallbacks(runSearchRunnable)
        handler.postDelayed(runSearchRunnable, 300)
    }

    private fun runSearch() {
        handler.removeCallbacks(runSearchRunnable)
        val keyword = binding.searchKeyword.value.trim()
        val from = fromMillis
        val to = toMillis
        val generation = ++searchGeneration

        if (keyword.isEmpty() && from == null && to == null) {
            showResults(emptyList(), keyword, criteriaMissing = true)
            return
        }

        binding.searchProgress.beVisibleIf(true)
        ensureBackgroundThread {
            val hits = MessageSearch.search(this, keyword, from, to, threadId)
            val labels = MessageSearch.getThreadLabels(this)
            val results = hits.map { hit ->
                val label = labels[hit.threadId]
                SearchResult(
                    messageId = hit.messageId,
                    title = label?.first ?: hit.address,
                    snippet = hit.body,
                    date = formatDateTime(hit.dateMillis),
                    threadId = hit.threadId,
                    photoUri = label?.second.orEmpty()
                )
            }
            runOnUiThread {
                if (generation == searchGeneration && !isDestroyed) {
                    showResults(results, keyword, criteriaMissing = false)
                }
            }
        }
    }

    private fun showResults(results: List<SearchResult>, keyword: String, criteriaMissing: Boolean) {
        binding.searchProgress.beGone()
        binding.searchEmptyPlaceholder.text = getString(
            if (criteriaMissing) R.string.search_enter_criteria else R.string.search_no_results
        )
        binding.searchEmptyPlaceholder.beVisibleIf(results.isEmpty())
        binding.searchResults.beVisibleIf(results.isNotEmpty())
        binding.searchResultsCount.beVisibleIf(!criteriaMissing)
        binding.searchResultsCount.text = if (results.size >= MessageSearch.MAX_RESULTS) {
            getString(R.string.search_results_count, results.size) + "+"
        } else {
            getString(R.string.search_results_count, results.size)
        }

        val list = ArrayList(results)
        val adapter = binding.searchResults.adapter as? SearchResultsAdapter
        if (adapter == null) {
            binding.searchResults.adapter = SearchResultsAdapter(this, list, binding.searchResults, keyword) {
                openResult(it as SearchResult)
            }
        } else {
            adapter.updateItems(list, keyword)
        }
    }

    private fun openResult(result: SearchResult) {
        hideKeyboard()
        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, result.threadId)
            putExtra(THREAD_TITLE, result.title)
            putExtra(SEARCHED_MESSAGE_ID, result.messageId)
            if (threadId != null) {
                // go back to the conversation we came from and jump to the message
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(this)
        }
        if (threadId != null) finish()
    }
}
