package org.fossify.messages.helpers

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import org.json.JSONObject

/**
 * Records what the phone's connection looked like at the moment an SMS was sent or received
 * (carrier, network type, signal, roaming, Wi-Fi, SMS centre, network timestamps) so it can be
 * shown later in the message's Properties. Stored only on the phone, keyed by message id.
 */
object ConnectionInfo {
    private const val PREFS = "connection_info"
    private const val MAX_ENTRIES = 5000

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key(messageId: Long, isMms: Boolean) = (if (isMms) "mms_" else "sms_") + messageId

    fun get(context: Context, messageId: Long, isMms: Boolean): JSONObject? =
        prefs(context).getString(key(messageId, isMms), null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun put(context: Context, messageId: Long, isMms: Boolean, json: JSONObject) {
        val p = prefs(context)
        p.edit().putString(key(messageId, isMms), json.toString()).apply()
        if (p.all.size > MAX_ENTRIES) prune(context)
    }

    private fun update(context: Context, messageId: Long, isMms: Boolean, block: (JSONObject) -> Unit) {
        val json = get(context, messageId, isMms) ?: JSONObject()
        block(json)
        put(context, messageId, isMms, json)
    }

    private fun prune(context: Context) {
        val p = prefs(context)
        val entries = p.all.mapNotNull { (k, v) ->
            val t = runCatching { JSONObject(v as String).optLong("t") }.getOrDefault(0L)
            k to t
        }.sortedBy { it.second }
        val editor = p.edit()
        entries.take(entries.size - MAX_ENTRIES + 500).forEach { editor.remove(it.first) }
        editor.apply()
    }

    /** Snapshot of the current radio state for [subscriptionId] (or the default SMS SIM). */
    @SuppressLint("MissingPermission")
    fun snapshot(context: Context, subscriptionId: Int): JSONObject {
        val json = JSONObject()
        json.put("t", System.currentTimeMillis())
        val subId = if (subscriptionId >= 0) subscriptionId else SmsManager.getDefaultSmsSubscriptionId()
        val base = context.getSystemService(TelephonyManager::class.java)
        val tm = if (subId >= 0) base?.createForSubscriptionId(subId) else base
        if (tm != null) {
            runCatching { tm.networkOperatorName }.getOrNull()?.takeIf { it.isNotBlank() }?.let { json.put("network", it) }
            runCatching { tm.simOperatorName }.getOrNull()?.takeIf { it.isNotBlank() }?.let { json.put("simCarrier", it) }
            runCatching { tm.isNetworkRoaming }.getOrNull()?.let { json.put("roaming", it) }
            runCatching { networkTypeName(tm.voiceNetworkType) }.getOrNull()?.let { json.put("voiceType", it) }
            runCatching { networkTypeName(tm.dataNetworkType) }.getOrNull()?.let { json.put("dataType", it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { tm.signalStrength }.getOrNull()?.let { ss ->
                    json.put("level", ss.level)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ss.cellSignalStrengths.firstOrNull()?.dbm?.takeIf { it != Int.MAX_VALUE && it < 0 }?.let { json.put("dbm", it) }
                    }
                }
            }
        }
        runCatching {
            val sm = context.getSystemService(SubscriptionManager::class.java)
            sm?.getActiveSubscriptionInfo(subId)?.let { info ->
                json.put("sim", "${info.displayName} (SIM ${info.simSlotIndex + 1})")
            }
        }
        runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            json.put("wifi", caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true)
            json.put("mobileData", caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true)
        }
        return json
    }

    /** Called from SmsReceiver with the PDUs of the incoming message. */
    fun recordReceived(context: Context, messageId: Long, subscriptionId: Int, parts: Array<android.telephony.SmsMessage>, receivedAt: Long) {
        runCatching {
            val json = snapshot(context, subscriptionId)
            json.put("dir", "in")
            json.put("receivedAt", receivedAt)
            json.put("parts", parts.size)
            val last = parts.last()
            runCatching { last.serviceCenterAddress }.getOrNull()?.takeIf { it.isNotBlank() }?.let { json.put("smsc", it) }
            val networkTime = runCatching { last.timestampMillis }.getOrDefault(0L)
            if (networkTime > 0) json.put("networkTime", networkTime)
            put(context, messageId, false, json)
        }
    }

    /** Called when the radio reports the result of sending an SMS. */
    fun recordSent(context: Context, messageUri: Uri?, resultCode: Int, errorCode: Int) {
        runCatching {
            val messageId = messageUri?.lastPathSegment?.toLongOrNull() ?: return
            var subId = -1
            var parts = 0
            context.contentResolver.query(messageUri, arrayOf(Telephony.Sms.SUBSCRIPTION_ID, Telephony.Sms.BODY), null, null, null)?.use {
                if (it.moveToFirst()) {
                    subId = it.getInt(0)
                    parts = runCatching { SmsManager.getDefault().divideMessage(it.getString(1).orEmpty()).size }.getOrDefault(0)
                }
            }
            val existing = get(context, messageId, false)
            // a long message reports once per part; keep the first snapshot, update the result
            val json = existing ?: snapshot(context, subId)
            json.put("dir", "out")
            if (!json.has("sentAt")) json.put("sentAt", System.currentTimeMillis())
            if (parts > 0) json.put("parts", parts)
            json.put("result", resultCode)
            if (errorCode != -1) json.put("errorCode", errorCode)
            put(context, messageId, false, json)
        }
    }

    /** Called when a delivery report arrives for a sent SMS. */
    fun recordDelivered(context: Context, messageUri: Uri?, status: Int) {
        runCatching {
            val messageId = messageUri?.lastPathSegment?.toLongOrNull() ?: return
            update(context, messageId, false) {
                it.put("deliveredAt", System.currentTimeMillis())
                it.put("deliveryStatus", status)
            }
        }
    }

    private fun networkTypeName(type: Int): String? = when (type) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G (NR)"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
        TelephonyManager.NETWORK_TYPE_IWLAN -> "Wi-Fi (IWLAN / Wi-Fi calling)"
        TelephonyManager.NETWORK_TYPE_HSPAP -> "3G HSPA+"
        TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA -> "3G HSPA"
        TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
        TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G TD-SCDMA"
        TelephonyManager.NETWORK_TYPE_EVDO_0, TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G EV-DO"
        TelephonyManager.NETWORK_TYPE_EHRPD -> "3G eHRPD"
        TelephonyManager.NETWORK_TYPE_EDGE -> "2G EDGE"
        TelephonyManager.NETWORK_TYPE_GPRS -> "2G GPRS"
        TelephonyManager.NETWORK_TYPE_GSM -> "2G GSM"
        TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT -> "2G CDMA"
        TelephonyManager.NETWORK_TYPE_IDEN -> "2G iDEN"
        else -> null
    }

    /** Human-readable lines (label resource -> value) for the Properties dialog. */
    fun describe(context: Context, json: JSONObject, formatTime: (Long) -> String): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        val incoming = json.optString("dir") == "in"
        val yes = context.getString(org.fossify.messages.R.string.conn_yes)
        val no = context.getString(org.fossify.messages.R.string.conn_no)

        json.optString("network").takeIf { it.isNotEmpty() }?.let {
            val sim = json.optString("simCarrier")
            out += org.fossify.messages.R.string.conn_network to (if (sim.isNotEmpty() && sim != it) "$it (SIM: $sim)" else it)
        }
        json.optString("sim").takeIf { it.isNotEmpty() }?.let { out += org.fossify.messages.R.string.conn_sim to it }
        val voice = json.optString("voiceType")
        val data = json.optString("dataType")
        when {
            voice.isNotEmpty() -> out += org.fossify.messages.R.string.conn_type to voice
            data.isNotEmpty() -> out += org.fossify.messages.R.string.conn_type to data
        }
        if (json.has("level")) {
            val bars = context.getString(org.fossify.messages.R.string.conn_bars, json.optInt("level"))
            out += org.fossify.messages.R.string.conn_signal to (if (json.has("dbm")) "$bars, ${json.optInt("dbm")} dBm" else bars)
        }
        if (json.has("roaming")) out += org.fossify.messages.R.string.conn_roaming to (if (json.optBoolean("roaming")) yes else no)
        if (json.has("wifi")) {
            val internet = when {
                json.optBoolean("wifi") -> context.getString(org.fossify.messages.R.string.conn_internet_wifi)
                json.optBoolean("mobileData") -> context.getString(org.fossify.messages.R.string.conn_internet_mobile)
                else -> context.getString(org.fossify.messages.R.string.conn_internet_none)
            }
            out += org.fossify.messages.R.string.conn_internet to internet
        }
        if (json.optInt("parts") > 1) out += org.fossify.messages.R.string.conn_parts to json.optInt("parts").toString()

        if (incoming) {
            json.optString("smsc").takeIf { it.isNotEmpty() }?.let { out += org.fossify.messages.R.string.conn_smsc to it }
            val networkTime = json.optLong("networkTime")
            val receivedAt = json.optLong("receivedAt")
            if (networkTime > 0) {
                out += org.fossify.messages.R.string.conn_network_time to formatTime(networkTime)
                if (receivedAt > 0) {
                    val delay = (receivedAt - networkTime) / 1000
                    if (delay >= 0) out += org.fossify.messages.R.string.conn_delay to formatSeconds(context, delay)
                }
            }
        } else {
            if (json.has("result")) {
                val ok = json.optInt("result") == android.app.Activity.RESULT_OK
                val text = if (ok) {
                    context.getString(org.fossify.messages.R.string.conn_result_ok)
                } else {
                    context.getString(org.fossify.messages.R.string.conn_result_failed, json.optInt("result")) +
                        (if (json.has("errorCode")) " / ${json.optInt("errorCode")}" else "")
                }
                out += org.fossify.messages.R.string.conn_result to text
            }
            val sentAt = json.optLong("sentAt")
            if (sentAt > 0) out += org.fossify.messages.R.string.conn_sent_at to formatTime(sentAt)
            val deliveredAt = json.optLong("deliveredAt")
            if (deliveredAt > 0) {
                val status = json.optInt("deliveryStatus", -1)
                val label = when (status) {
                    Telephony.Sms.STATUS_COMPLETE -> context.getString(org.fossify.messages.R.string.conn_delivered)
                    Telephony.Sms.STATUS_PENDING -> context.getString(org.fossify.messages.R.string.conn_delivery_pending)
                    Telephony.Sms.STATUS_FAILED -> context.getString(org.fossify.messages.R.string.conn_delivery_failed)
                    else -> context.getString(org.fossify.messages.R.string.conn_delivered)
                }
                var text = "$label, ${formatTime(deliveredAt)}"
                if (sentAt > 0 && deliveredAt >= sentAt) text += " (" + formatSeconds(context, (deliveredAt - sentAt) / 1000) + ")"
                out += org.fossify.messages.R.string.conn_delivery to text
            }
        }
        return out
    }

    private fun formatSeconds(context: Context, seconds: Long): String = when {
        seconds < 60 -> context.getString(org.fossify.messages.R.string.conn_seconds, seconds)
        seconds < 3600 -> context.getString(org.fossify.messages.R.string.conn_minutes, seconds / 60, seconds % 60)
        else -> context.getString(org.fossify.messages.R.string.conn_hours, seconds / 3600, (seconds % 3600) / 60)
    }
}
