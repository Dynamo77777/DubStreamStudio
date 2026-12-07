package com.dubstream.studio.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.dubstream.studio.DubStreamApp
import com.dubstream.studio.MainActivity
import com.dubstream.studio.engine.YtDlpEngine
import com.dubstream.studio.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as DubStreamApp
        when (intent?.action) {
            ACTION_PAUSE -> {
                app.pauseDownload()
                val cur = app.downloadState.value
                stopForegroundCompat(remove = false)
                notifyManager(buildNotification(cur.title, cur.progressPct.roundToInt(), "Paused", ongoing = false, isPaused = true))
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                app.resumeDownload()
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                app.cancelDownload()
                stopForegroundCompat(remove = true)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val jobReq = app.pendingJobRequest
        if (jobReq == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotif = buildNotification(
            title = jobReq.info.title,
            progress = app.downloadState.value.progressPct.roundToInt(),
            text = "Downloading in background...",
            ongoing = true,
            isPaused = false
        )
        startForeground(DubStreamApp.NOTIF_ID, initialNotif)

        serviceScope.launch {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DubStream::DownloadLock")?.apply {
                setReferenceCounted(false)
                acquire(60 * 60 * 1000L)
            }

            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val wifiLock = wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "DubStream::WifiLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }

            val processId = UUID.randomUUID().toString()
            app.activeProcessId = processId
            val resumeFloor = app.downloadState.value.progressPct

            try {
                var lastNotifMs = 0L
                val outputs = YtDlpEngine.download(
                    context = this@DownloadForegroundService,
                    processId = processId,
                    info = jobReq.info,
                    videoQuality = jobReq.videoQuality,
                    selectedTracks = jobReq.selectedTracks,
                    mode = jobReq.mode,
                    container = jobReq.container,
                    initialProgressFloor = resumeFloor
                ) { update ->
                    if (app.pauseRequested || app.cancelRequested) return@download
                    app.updateDownloadState {
                        it.copy(
                            status = DownloadStatus.RUNNING,
                            progressPct = update.progressPct,
                            stage = update.stage,
                            speed = update.speed,
                            eta = update.eta,
                            error = null
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastNotifMs >= 650L) {
                        lastNotifMs = now
                        val text = buildString {
                            append(update.stage)
                            if (update.speed.isNotBlank()) append(" • ${update.speed}")
                        }
                        notifyManager(
                            buildNotification(
                                title = jobReq.info.title,
                                progress = update.progressPct.roundToInt(),
                                text = text,
                                ongoing = true,
                                isPaused = false
                            )
                        )
                    }
                }

                if (!app.pauseRequested && !app.cancelRequested) {
                    app.updateDownloadState {
                        it.copy(
                            status = DownloadStatus.DONE,
                            progressPct = 100f,
                            stage = "Saved to Downloads/DubStream!",
                            speed = "",
                            eta = "",
                            outputs = outputs,
                            error = null
                        )
                    }
                    app.onDownloadCompleteCallback?.invoke()
                    stopForegroundCompat(remove = false)
                    notifyManager(
                        buildNotification(
                            title = jobReq.info.title,
                            progress = 100,
                            text = "Download complete • Saved to Downloads/DubStream",
                            ongoing = false,
                            isPaused = false
                        )
                    )
                }
            } catch (e: Exception) {
                when {
                    app.pauseRequested -> {
                        val cur = app.downloadState.value
                        stopForegroundCompat(remove = false)
                        notifyManager(
                            buildNotification(
                                title = jobReq.info.title,
                                progress = cur.progressPct.roundToInt(),
                                text = "Paused at ${cur.progressPct.roundToInt()}%",
                                ongoing = false,
                                isPaused = true
                            )
                        )
                    }
                    app.cancelRequested -> {
                        YtDlpEngine.cleanupPartFiles(this@DownloadForegroundService)
                        stopForegroundCompat(remove = true)
                    }
                    else -> {
                        val msg = e.message ?: "Download failed"
                        app.updateDownloadState {
                            it.copy(
                                status = DownloadStatus.ERROR,
                                stage = "Failed",
                                speed = "",
                                eta = "",
                                error = msg
                            )
                        }
                        stopForegroundCompat(remove = false)
                        notifyManager(
                            buildNotification(
                                title = jobReq.info.title,
                                progress = 0,
                                text = "Failed: ${msg.take(80)}",
                                ongoing = false,
                                isPaused = false
                            )
                        )
                    }
                }
            } finally {
                app.activeProcessId = null
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                runCatching { if (wifiLock?.isHeld == true) wifiLock.release() }
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun stopForegroundCompat(remove: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(if (remove) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(remove)
        }
    }

    private fun notifyManager(notification: Notification) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(DubStreamApp.NOTIF_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission missing; foreground download still completes safely
        }
    }

    private fun buildNotification(
        title: String,
        progress: Int,
        text: String,
        ongoing: Boolean,
        isPaused: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, DubStreamApp.CHANNEL_ID)
            .setSmallIcon(
                if (ongoing) android.R.drawable.stat_sys_download
                else android.R.drawable.stat_sys_download_done
            )
            .setContentTitle(title.take(45))
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)

        if (ongoing) {
            builder.setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            val pausePi = PendingIntent.getService(
                this,
                1,
                Intent(this, DownloadForegroundService::class.java).setAction(ACTION_PAUSE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelPi = PendingIntent.getService(
                this,
                2,
                Intent(this, DownloadForegroundService::class.java).setAction(ACTION_CANCEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Pause", pausePi)
            builder.addAction(0, "Cancel", cancelPi)
        } else if (isPaused) {
            builder.setProgress(100, progress.coerceIn(0, 100), false)
            val resumePi = PendingIntent.getService(
                this,
                3,
                Intent(this, DownloadForegroundService::class.java).setAction(ACTION_RESUME),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelPi = PendingIntent.getService(
                this,
                4,
                Intent(this, DownloadForegroundService::class.java).setAction(ACTION_CANCEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Resume", resumePi)
            builder.addAction(0, "Cancel", cancelPi)
        } else {
            builder.setProgress(0, 0, false)
        }

        return builder.build()
    }

    companion object {
        const val ACTION_START = "com.dubstream.studio.ACTION_START"
        const val ACTION_PAUSE = "com.dubstream.studio.ACTION_PAUSE"
        const val ACTION_RESUME = "com.dubstream.studio.ACTION_RESUME"
        const val ACTION_CANCEL = "com.dubstream.studio.ACTION_CANCEL"
    }
}
