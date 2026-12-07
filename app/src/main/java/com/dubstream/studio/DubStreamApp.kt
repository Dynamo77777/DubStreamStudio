package com.dubstream.studio

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.dubstream.studio.engine.YtDlpEngine
import com.dubstream.studio.model.AudioTrackInfo
import com.dubstream.studio.model.ContainerFormat
import com.dubstream.studio.model.DownloadJobRequest
import com.dubstream.studio.model.DownloadMode
import com.dubstream.studio.model.DownloadStatus
import com.dubstream.studio.model.SavedMediaItem
import com.dubstream.studio.model.VideoInfoResult
import com.dubstream.studio.model.VideoQualityInfo
import com.dubstream.studio.service.DownloadForegroundService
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

sealed interface EngineInitState {
    data object Loading : EngineInitState
    data object Ready : EngineInitState
    data class Error(val message: String) : EngineInitState
}

data class DownloadJobState(
    val status: DownloadStatus = DownloadStatus.IDLE,
    val progressPct: Float = 0f,
    val stage: String = "",
    val speed: String = "",
    val eta: String = "",
    val title: String = "",
    val error: String? = null,
    val outputs: List<SavedMediaItem> = emptyList()
) {
    val isDownloading: Boolean get() = status == DownloadStatus.RUNNING
    val isPaused: Boolean get() = status == DownloadStatus.PAUSED
}

class DubStreamApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _initState = MutableStateFlow<EngineInitState>(EngineInitState.Loading)
    val initState: StateFlow<EngineInitState> = _initState.asStateFlow()

    private val _downloadState = MutableStateFlow(DownloadJobState())
    val downloadState: StateFlow<DownloadJobState> = _downloadState.asStateFlow()

    @Volatile
    var pendingJobRequest: DownloadJobRequest? = null

    @Volatile
    var activeProcessId: String? = null

    @Volatile
    var pauseRequested: Boolean = false

    @Volatile
    var cancelRequested: Boolean = false

    @Volatile
    var onDownloadCompleteCallback: (() -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        appScope.launch {
            try {
                YoutubeDL.getInstance().init(this@DubStreamApp)
                FFmpeg.getInstance().init(this@DubStreamApp)
                _initState.value = EngineInitState.Ready
                // Pre-update yt-dlp in background so YouTube 403 errors are avoided
                YtDlpEngine.updateEngineIfNeeded(this@DubStreamApp)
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
        if (_downloadState.value.status == DownloadStatus.RUNNING) return

        pendingJobRequest = DownloadJobRequest(info, videoQuality, selectedTracks, mode, container)
        onDownloadCompleteCallback = onFinished
        pauseRequested = false
        cancelRequested = false

        _downloadState.value = DownloadJobState(
            status = DownloadStatus.RUNNING,
            progressPct = 0f,
            stage = "Starting background download...",
            title = info.title
        )

        val intent = Intent(this, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
    }

    fun pauseDownload() {
        if (_downloadState.value.status != DownloadStatus.RUNNING) return
        pauseRequested = true
        activeProcessId?.let { id ->
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
            runCatching { YoutubeDL.getInstance().destroyProcessById("${id}_retry") }
        }
        _downloadState.update {
            it.copy(
                status = DownloadStatus.PAUSED,
                stage = "Paused • Tap Resume to continue",
                speed = "",
                eta = ""
            )
        }
    }

    fun resumeDownload() {
        if (_downloadState.value.status != DownloadStatus.PAUSED || pendingJobRequest == null) return
        pauseRequested = false
        cancelRequested = false
        _downloadState.update {
            it.copy(
                status = DownloadStatus.RUNNING,
                stage = "Resuming download...",
                error = null
            )
        }
        val intent = Intent(this, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
    }

    fun cancelDownload() {
        cancelRequested = true
        pauseRequested = false
        activeProcessId?.let { id ->
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
            runCatching { YoutubeDL.getInstance().destroyProcessById("${id}_retry") }
        }
        appScope.launch {
            YtDlpEngine.cleanupPartFiles(this@DubStreamApp)
        }
        val intent = Intent(this, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_CANCEL
        }
        startService(intent)
        _downloadState.value = DownloadJobState(
            status = DownloadStatus.CANCELLED,
            progressPct = 0f,
            stage = "Download cancelled"
        )
    }

    internal fun updateDownloadState(transform: (DownloadJobState) -> DownloadJobState) {
        _downloadState.update(transform)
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
                description = "Keeps multi-language YouTube downloads running smoothly in background"
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "dubstream_downloads"
        const val NOTIF_ID = 7001
    }
}
