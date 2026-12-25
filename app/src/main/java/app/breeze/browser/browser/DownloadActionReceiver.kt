package app.breeze.browser.browser

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives Pause / Resume / Cancel button clicks from download notifications
 * and dispatches them into [DownloadNotificationManager.actions].
 */
class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val downloadId = intent.getLongExtra(DownloadNotificationManager.EXTRA_DOWNLOAD_ID, -1L)
        if (downloadId < 0L) return
        DownloadNotificationManager.emitAction(action, downloadId)
    }
}
