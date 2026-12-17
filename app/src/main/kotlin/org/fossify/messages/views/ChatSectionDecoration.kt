package org.fossify.messages.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.messages.R

/**
 * Draws small "Pinned" and "All chats" headings above the pinned group and the first chat after it.
 * Nothing is drawn when no chat is pinned.
 */
class ChatSectionDecoration(
    private val context: Context,
    private val isPinnedAt: (Int) -> Boolean?,
) : RecyclerView.ItemDecoration() {
    private val density = context.resources.displayMetrics.density
    private val headerHeight = (34 * density).toInt()
    private val pinnedLabel = context.getString(R.string.section_pinned).uppercase()
    private val allLabel = context.getString(R.string.section_all_chats).uppercase()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, context.resources.displayMetrics)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.08f
    }

    private fun labelFor(position: Int): String? {
        if (position == RecyclerView.NO_POSITION) return null
        val pinned = isPinnedAt(position) ?: return null
        if (position == 0) return if (pinned) pinnedLabel else null
        val previousPinned = isPinnedAt(position - 1) ?: return null
        return if (previousPinned && !pinned) allLabel else null
    }

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        if (labelFor(parent.getChildAdapterPosition(view)) != null) {
            outRect.top = headerHeight
        }
    }

    override fun onDraw(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        paint.color = ColorUtils.setAlphaComponent(context.getProperTextColor(), 0xA0)
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val label = labelFor(parent.getChildAdapterPosition(child)) ?: continue
            val baseline = child.top + child.translationY - 10 * density
            c.drawText(label, 20 * density, baseline, paint)
        }
    }
}
