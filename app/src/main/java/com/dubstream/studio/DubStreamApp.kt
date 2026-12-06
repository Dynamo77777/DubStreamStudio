package com.dubstream.studio

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.dubstream.studio.engine.YtDlpEngine
import com.dubstream.studio.model.AudioTrackInfo
import com.dubstream.studio.model.ContainerFormat
import com.dubstream.studio.model.DownloadMode
import com.dubstream.studio.model.SavedMediaItem
import com.dubstream.studio.model.VideoInfoResult
import com.dubstream.studio.model.VideoQualityInfo
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

sealed interface EngineInitState {
    data object Loading : EngineInitState
    data object Ready : EngineInitState
    data class Error(val message: String) : EngineInitState
}

data class DownloadJobState(
    val isDownloading: Boolean = false,
    val progressPct: Float = 0f,
    val stage: String = "",
    val error: String? = null,
    val outputs: List<SavedMediaItem> = emptyList()
)

class DubStreamApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _initState = MutableStateFlow<EngineInitState>(EngineInitState.Loading)
    val initState: StateFlow<EngineInitState> = _initState.asStateFlow()

    private val _downloadState = MutableStateFlow(DownloadJobState())
    val downloadState: StateFlow<DownloadJobState> = _downloadState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        appScope.launch {
            try {
                YoutubeDL.getInstance().init(this@DubStreamApp)
                FFmpeg.getInstance().init(this@DubStreamApp)
                _initState.value = EngineInitState.Ready
            } catch (e: Exception) {
                _initState.value = EngineInitState.Error(
                    e.message ?: "Failed to initialize yt-dlp / FFmpeg engine"
                )
            }
        }
    }

    fun startBackgroundDownload(
        info: VideoInfoResult,
        videoQuality: VideoQualityInfo?,
        selectedTracks: List<AudioTrackInfo>,
        mode: DownloadMode,
        container: ContainerFormat,
        onFinished: () -> Unit = {}
    ) {
        if (_downloadState.value.isDownloading) return

        _downloadState.value = DownloadJobState(
            isDownloading = true,
            progressPct = 0f,
            stage = "Starting fast download..."
        )
        postProgressNotification(info.title, 0, "Starting download...", ongoing = true)

        appScope.launch {
            try {
                val outputs = YtDlpEngine.download(
                    context = this@DubStreamApp,
                    info = info,
                    videoQuality = videoQuality,
                    selectedTracks = selectedTracks,
                    mode = mode,
                    container = container
                ) { pct, stage ->
                    _downloadState.update {
                        it.copy(
                            isDownloading = true,
                            progressPct = pct,
                            stage = stage
                        )
                    }
                    postProgressNotification(info.title, pct.roundToInt(), stage, ongoing = true)
                }
                _downloadState.value = DownloadJobState(
                    isDownloading = false,
                    progressPct = 100f,
                    stage = "Saved to Downloads/DubStream!",
                    outputs = outputs
                )
                postProgressNotification(
                    info.title,
                    100,
                    "Download complete • Saved to Downloads/DubStream",
                    ongoing = false
                )
                onFinished()
            } catch (e: Exception) {
                val msg = e.message ?: "Download failed"
                _downloadState.value = DownloadJobState(
                    isDownloading = false,
                    progressPct = 0f,
                    stage = "Failed",
                    error = msg
                )
                postProgressNotification(info.title, 0, "Download failed: $msg", ongoing = false)
            }
        }
    }

    fun clearDownloadError() {
        _downloadState.update { it.copy(error = null) }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Video Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows multi-language YouTube download progress"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun postProgressNotification(
        title: String,
        progress: Int,
        text: String,
        ongoing: Boolean
    ) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val builder = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download.takeIf { ongoing }
                    ?: android.R.drawable.stat_sys_download_done)
                .setContentTitle(title.take(45))
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)
            if (ongoing) {
                builder.setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            } else {
                builder.setProgress(0, 0, false)
            }
            nm.notify(NOTIF_ID, builder.build())
        } catch (_: SecurityException) {
            // Notification permission not granted; download continues normally in-app
        }
    }

    companion object {
        private const val CHANNEL_ID = "dubstream_downloads"
        private const val NOTIF_ID = 7001
    }
}
