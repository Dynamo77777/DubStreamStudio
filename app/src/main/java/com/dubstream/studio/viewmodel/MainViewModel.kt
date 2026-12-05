package com.dubstream.studio.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dubstream.studio.DubStreamApp
import com.dubstream.studio.EngineInitState
import com.dubstream.studio.engine.YtDlpEngine
import com.dubstream.studio.model.ContainerFormat
import com.dubstream.studio.model.DownloadMode
import com.dubstream.studio.model.SavedMediaItem
import com.dubstream.studio.model.UiLang
import com.dubstream.studio.model.VideoInfoResult
import com.dubstream.studio.model.VideoQualityInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class MainUiState(
    val uiLang: UiLang = UiLang.EN,
    val urlInput: String = "",
    val isFetching: Boolean = false,
    val fetchError: String? = null,
    val videoInfo: VideoInfoResult? = null,
    val langSearch: String = "",
    val selectedLangCodes: Set<String> = emptySet(),
    val selectedQuality: VideoQualityInfo? = null,
    val downloadMode: DownloadMode = DownloadMode.MULTI_AUDIO,
    val container: ContainerFormat = ContainerFormat.MKV,
    val isDownloading: Boolean = false,
    val progressPct: Float = 0f,
    val progressStage: String = "",
    val downloadError: String? = null,
    val recentOutputs: List<SavedMediaItem> = emptyList(),
    val savedFiles: List<SavedMediaItem> = emptyList()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DubStreamApp
    val engineState: StateFlow<EngineInitState> = app.initState

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        refreshSavedFiles()
    }

    fun toggleUiLang() {
        _state.update { it.copy(uiLang = if (it.uiLang == UiLang.EN) UiLang.HI else UiLang.EN) }
    }

    fun setUrl(url: String) {
        _state.update { it.copy(urlInput = url, fetchError = null) }
    }

    fun setLangSearch(query: String) {
        _state.update { it.copy(langSearch = query) }
    }

    fun setDownloadMode(mode: DownloadMode) {
        _state.update { it.copy(downloadMode = mode, downloadError = null) }
    }

    fun setContainer(container: ContainerFormat) {
        _state.update { it.copy(container = container) }
    }

    fun setQuality(quality: VideoQualityInfo) {
        _state.update { it.copy(selectedQuality = quality) }
    }

    fun toggleLanguage(langCode: String) {
        _state.update { cur ->
            val next = cur.selectedLangCodes.toMutableSet()
            if (!next.add(langCode)) next.remove(langCode)
            cur.copy(selectedLangCodes = next, downloadError = null)
        }
    }

    fun selectAllLanguages() {
        val tracks = _state.value.videoInfo?.audioTracks ?: return
        _state.update { it.copy(selectedLangCodes = tracks.map { t -> t.langCode }.toSet(), downloadError = null) }
    }

    fun clearLanguages() {
        _state.update { it.copy(selectedLangCodes = emptySet()) }
    }

    fun quickSelectHindiEnglish() {
        val tracks = _state.value.videoInfo?.audioTracks ?: return
        val picked = tracks.filter {
            it.langCode == "hi" || it.langCode.startsWith("hi-") ||
                it.langCode == "en" || it.langCode.startsWith("en-")
        }.map { it.langCode }.toSet()
        _state.update { it.copy(selectedLangCodes = picked, downloadError = null) }
    }

    fun fetchVideo(overrideUrl: String? = null) {
        val rawUrl = (overrideUrl ?: _state.value.urlInput).trim()
        if (overrideUrl != null) {
            _state.update { it.copy(urlInput = rawUrl) }
        }
        if (!YtDlpEngine.isValidYouTubeUrl(rawUrl)) {
            _state.update {
                it.copy(fetchError = if (it.uiLang == UiLang.EN) "Enter a valid YouTube link." else "कृपया सही YouTube लिंक डालें।")
            }
            return
        }
        if (engineState.value !is EngineInitState.Ready) {
            _state.update {
                it.copy(fetchError = if (it.uiLang == UiLang.EN) "Standalone engine is still initializing..." else "स्टैंडअलोन इंजन अभी तैयार हो रहा है...")
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isFetching = true, fetchError = null, videoInfo = null) }
            try {
                val info = YtDlpEngine.fetchVideoInfo(rawUrl)
                val defaultLangs = buildSet {
                    info.audioTracks.firstOrNull { it.langCode == "hi" || it.langCode.startsWith("hi-") }?.let { add(it.langCode) }
                    (info.audioTracks.firstOrNull { it.isOriginal } ?: info.audioTracks.firstOrNull())?.let { add(it.langCode) }
                }
                val defaultQuality = info.videoQualities.firstOrNull { it.height == 720 }
                    ?: info.videoQualities.firstOrNull()

                _state.update {
                    it.copy(
                        isFetching = false,
                        videoInfo = info,
                        selectedLangCodes = defaultLangs,
                        selectedQuality = defaultQuality,
                        langSearch = ""
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(isFetching = false, fetchError = e.message ?: "Failed to inspect video")
                }
            }
        }
    }

    fun startDownload() {
        val cur = _state.value
        val info = cur.videoInfo ?: return
        val chosen = info.audioTracks.filter { it.langCode in cur.selectedLangCodes }
        if (chosen.isEmpty()) {
            _state.update {
                it.copy(downloadError = if (it.uiLang == UiLang.EN) "Select at least one language." else "कम से कम एक भाषा चुनें।")
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    isDownloading = true,
                    progressPct = 0f,
                    progressStage = "Starting Aria2c turbo engine...",
                    downloadError = null,
                    recentOutputs = emptyList()
                )
            }
            try {
                val outputs = YtDlpEngine.download(
                    context = app,
                    info = info,
                    videoQuality = cur.selectedQuality,
                    selectedTracks = chosen,
                    mode = cur.downloadMode,
                    container = cur.container
                ) { pct, stage ->
                    _state.update { it.copy(progressPct = pct, progressStage = stage) }
                }
                _state.update {
                    it.copy(
                        isDownloading = false,
                        progressPct = 100f,
                        progressStage = if (it.uiLang == UiLang.EN) "Saved to Downloads/DubStream!" else "Downloads/DubStream में सेव हो गया!",
                        recentOutputs = outputs
                    )
                }
                refreshSavedFiles()
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isDownloading = false,
                        downloadError = e.message ?: "Download failed"
                    )
                }
            }
        }
    }

    fun refreshSavedFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            val files = YtDlpEngine.listSavedFiles(app)
            _state.update { it.copy(savedFiles = files) }
        }
    }

    fun deleteFile(item: SavedMediaItem) {
        viewModelScope.launch(Dispatchers.IO) {
            File(item.path).delete()
            refreshSavedFiles()
        }
    }
}
