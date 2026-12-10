package org.fossify.messages.helpers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.fossify.messages.BuildConfig
import org.fossify.messages.R
import org.fossify.messages.extensions.config
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Checks once a day whether Fossify has published a newer Messages release than the one
 * Messages+ is built on, and posts a notification if so. Only talks to api.github.com and
 * sends nothing about the user.
 */
object UpstreamUpdateChecker {
    private const val WORK_NAME = "fossify_update_check"
    private const val CHANNEL_ID = "fossify_updates"
    private const val NOTIFICATION_ID = 7301
    private const val API_URL = "https://api.github.com/repos/FossifyOrg/Messages/releases/latest"
    const val RELEASES_URL = "https://github.com/FossifyOrg/Messages/releases"

    /** Fossify version this build is based on, e.g. "1.10.3" from "1.10.3-plus9". */
    val baseVersion: String get() = BuildConfig.VERSION_NAME.substringBefore("-")

    data class Release(val version: String, val url: String)

    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (!context.config.upstreamCheckEnabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<CheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(15, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Network call; run off the main thread. Returns null if the check failed. */
    fun fetchLatest(): Release? = try {
        val conn = URL(API_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "Messages-Plus-update-check")
        try {
            if (conn.responseCode != 200) {
                null
            } else {
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tag = json.optString("tag_name").trim().removePrefix("v").removePrefix("V")
                if (tag.isEmpty()) null else Release(tag, json.optString("html_url").ifEmpty { RELEASES_URL })
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    /** True if [a] is a higher version number than [b] (compares 1.10.3 style numbers). */
    fun isNewer(a: String, b: String): Boolean {
        val pa = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Runs a check, records the result and notifies once per new version. Returns the latest release or null. */
    fun check(context: Context, notify: Boolean): Release? {
        val config = context.config
        val latest = fetchLatest() ?: return null
        config.upstreamLatestVersion = latest.version
        config.upstreamLatestUrl = latest.url
        config.upstreamLastCheck = System.currentTimeMillis()
        if (notify && isNewer(latest.version, baseVersion) && config.upstreamNotifiedVersion != latest.version) {
            showNotification(context, latest)
            config.upstreamNotifiedVersion = latest.version
        }
        return latest
    }

    fun openReleasePage(context: Context, url: String = context.config.upstreamLatestUrl.ifEmpty { RELEASES_URL }) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun showNotification(context: Context, release: Release) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.upstream_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(Intent.ACTION_VIEW, Uri.parse(release.url)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = context.getString(R.string.upstream_notification_text, release.version, baseVersion)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_messenger)
            .setContentTitle(context.getString(R.string.upstream_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            if (!applicationContext.config.upstreamCheckEnabled) return Result.success()
            check(applicationContext, notify = true)
            return Result.success()
        }
    }
}
