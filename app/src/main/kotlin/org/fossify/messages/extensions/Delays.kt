package org.fossify.messages.extensions

import android.content.Context
import org.fossify.commons.models.RadioItem
import org.fossify.messages.R

fun Context.formatDelaySeconds(seconds: Int): String = when {
    seconds <= 0 -> getString(R.string.send_delay_off)
    seconds == 1 -> getString(R.string.one_second)
    else -> getString(R.string.seconds_value, seconds)
}

/** Radio items for "off" plus 1 to 15 seconds. */
fun Context.getDelayRadioItems(): ArrayList<RadioItem> {
    val items = arrayListOf(RadioItem(0, formatDelaySeconds(0)))
    (1..15).forEach { items.add(RadioItem(it, formatDelaySeconds(it))) }
    return items
}
