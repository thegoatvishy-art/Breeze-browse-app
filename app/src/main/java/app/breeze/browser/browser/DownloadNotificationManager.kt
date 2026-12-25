package app.breeze.browser.browser

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.breeze.browser.MainActivity
import app.breeze.browser.R
import app.breeze.browser.data.DownloadItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.Locale

data class DownloadNotificationAction(
    val action: String,
    val downloadId: Long
)

/**
 * Chrome-style download progress, paused, completed, and failed notifications
 * with interactive Pause / Resume / Cancel action buttons.
 */
object DownloadNotificationManager {

    const val CHANNEL_ID = "breeze_downloads"
    const val ACTION_PAUSE = "app.breeze.browser.action.DOWNLOAD_PAUSE"
    const val ACTION_RESUME = "app.breeze.browser.action.DOWNLOAD_RESUME"
    const val ACTION_CANCEL = "app.breeze.browser.action.DOWNLOAD_CANCEL"
    const val EXTRA_DOWNLOAD_ID = "extra_download_id"
    const val EXTRA_OPEN_DOWNLOADS = "extra_open_downloads"

    private val _actions = MutableSharedFlow<DownloadNotificationAction>(extraBufferCapacity = 32)
    val actions: SharedFlow<DownloadNotificationAction> = _actions.asSharedFlow()

    fun emitAction(action: String, downloadId: Long) {
        _actions.tryEmit(DownloadNotificationAction(action = action, downloadId = downloadId))
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows active download progress and completion alerts"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun notificationId(downloadId: Long): Int = (40_000L + (downloadId % 100_000L)).toInt()

    private fun openDownloadsPendingIntent(context: Context, downloadId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
            putExtra(EXTRA_DOWNLOAD_ID, downloadId)
        }
        return PendingIntent.getActivity(
            context,
            notificationId(downloadId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPendingIntent(
        context: Context,
        action: String,
        downloadId: Long,
        requestOffset: Int
    ): PendingIntent {
        val intent = Intent(context, DownloadActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_DOWNLOAD_ID, downloadId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId(downloadId) * 10 + requestOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showProgress(context: Context, item: DownloadItem) {
        if (!hasPermission(context)) return
        ensureChannel(context)

        val total = item.totalBytes
        val downloaded = item.downloadedBytes.coerceAtLeast(0L)
        val remaining = if (total > 0L) (total - downloaded).coerceAtLeast(0L) else 0L
        val permille = if (total > 0L) ((downloaded * 1000L) / total).toInt().coerceIn(0, 1000) else 0
        val isPaused = item.status == DownloadItem.STATUS_PAUSED

        val subText = when {
            isPaused && total > 0L ->
                "Paused · ${fmtBytes(downloaded)} / ${fmtBytes(total)} · ${fmtBytes(remaining)} left"
            isPaused ->
                "Paused · ${fmtBytes(downloaded)}"
            item.status == DownloadItem.STATUS_QUEUED ->
                "Queued · Waiting to start"
            total > 0L -> {
                val speed = if (item.speedBytesPerSec > 0L) " · ${fmtSpeed(item.speedBytesPerSec)}" else ""
                val eta = if (item.speedBytesPerSec > 0L && remaining > 0L) " · ${fmtEta(remaining, item.speedBytesPerSec)} left" else ""
                "${fmtBytes(downloaded)} / ${fmtBytes(total)} (${fmtBytes(remaining)} left)$speed$eta"
            }
            else -> {
                val speed = if (item.speedBytesPerSec > 0L) " · ${fmtSpeed(item.speedBytesPerSec)}" else ""
                "Downloaded ${fmtBytes(downloaded)}$speed"
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(item.fileName)
            .setContentText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subText))
            .setContentIntent(openDownloadsPendingIntent(context, item.id))
            .setOnlyAlertOnce(true)
            .setOngoing(!isPaused)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(1000, permille, total <= 0L && !isPaused)

        if (isPaused) {
            builder.addAction(
                0,
                "Resume",
                actionPendingIntent(context, ACTION_RESUME, item.id, 1)
            )
        } else {
            builder.addAction(
                0,
                "Pause",
                actionPendingIntent(context, ACTION_PAUSE, item.id, 1)
            )
        }
        builder.addAction(
            0,
            "Cancel",
            actionPendingIntent(context, ACTION_CANCEL, item.id, 2)
        )

        try {
            NotificationManagerCompat.from(context).notify(notificationId(item.id), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked concurrently.
        }
    }

    fun showCompleted(context: Context, item: DownloadItem) {
        if (!hasPermission(context)) return
        ensureChannel(context)

        val size = maxOf(item.totalBytes, item.downloadedBytes)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(item.fileName)
            .setContentText("Download complete · ${fmtBytes(size)}")
            .setContentIntent(openDownloadsPendingIntent(context, item.id))
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, false)

        try {
            NotificationManagerCompat.from(context).notify(notificationId(item.id), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked concurrently.
        }
    }

    fun showFailed(context: Context, item: DownloadItem, reason: String) {
        if (!hasPermission(context)) return
        ensureChannel(context)

        val msg = reason.ifBlank { "Download failed" }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(item.fileName)
            .setContentText("Failed · $msg")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Failed · $msg"))
            .setContentIntent(openDownloadsPendingIntent(context, item.id))
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(0, 0, false)
            .addAction(
                0,
                "Resume",
                actionPendingIntent(context, ACTION_RESUME, item.id, 1)
            )
            .addAction(
                0,
                "Cancel",
                actionPendingIntent(context, ACTION_CANCEL, item.id, 2)
            )

        try {
            NotificationManagerCompat.from(context).notify(notificationId(item.id), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked concurrently.
        }
    }

    fun cancel(context: Context, downloadId: Long) {
        try {
            NotificationManagerCompat.from(context).cancel(notificationId(downloadId))
        } catch (_: Exception) {
            // Ignore cancellation errors.
        }
    }

    fun fmtBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
            mb >= 10.0 -> "${mb.toInt()} MB"
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            bytes >= 1024L -> "${bytes / 1024L} KB"
            else -> "$bytes B"
        }
    }

    /**
     * Always formats speed in KB/s below 1 MB/s, and MB/s at or above 1 MB/s.
     */
    fun fmtSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val oneMb = 1024.0 * 1024.0
        return if (bytesPerSec < oneMb) {
            val kbps = bytesPerSec / 1024.0
            if (kbps >= 10.0) "${kbps.toInt()} KB/s" else String.format(Locale.US, "%.1f KB/s", maxOf(0.1, kbps))
        } else {
            val mbps = bytesPerSec / oneMb
            if (mbps >= 100.0) "${mbps.toInt()} MB/s" else String.format(Locale.US, "%.2f MB/s", mbps)
        }
    }

    fun fmtEta(remainingBytes: Long, speedBps: Long): String {
        if (speedBps <= 0L || remainingBytes <= 0L) return "—"
        val sec = (remainingBytes / speedBps).coerceAtLeast(1L)
        return when {
            sec < 60 -> "${sec}s"
            sec < 3600 -> "${sec / 60}m ${sec % 60}s"
            else -> "${sec / 3600}h ${(sec % 3600) / 60}m"
        }
    }
}
