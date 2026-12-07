package com.dubstream.studio.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dubstream.studio.DownloadJobState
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
    val showAllLanguages: Boolean = false,
    val selectedLangCodes: Set<String> = emptySet(),
    val selectedQuality: VideoQualityInfo? = null,
    val downloadMode: DownloadMode = DownloadMode.MULTI_AUDIO,
    val container: ContainerFormat = ContainerFormat.MP4,
    val validationError: String? = null,
    val savedFiles: List<SavedMediaItem> = emptyList()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DubStreamApp
    val engineState: StateFlow<EngineInitState> = app.initState
    val downloadState: StateFlow<DownloadJobState> = app.downloadState

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var lastAutoFetchedUrl: String? = null

    init {
        refreshSavedFiles()
    }

    fun toggleUiLang() {
        _state.update { it.copy(uiLang = if (it.uiLang == UiLang.EN) UiLang.HI else UiLang.EN) }
    }

    fun setUrl(raw: String, autoFetchIfPasted: Boolean = true) {
        val prev = _state.value.urlInput
        _state.update { it.copy(urlInput = raw, fetchError = null) }

        if (autoFetchIfPasted) {
            val extracted = YtDlpEngine.extractFirstYouTubeUrl(raw)
            val looksPasted = kotlin.math.abs(raw.length - prev.length) > 8
            if (extracted != null && looksPasted && extracted != lastAutoFetchedUrl) {
                lastAutoFetchedUrl = extracted
                fetchVideo(extracted)
            }
        }
    }

    fun setLangSearch(query: String) {
        _state.update { it.copy(langSearch = query) }
    }

    fun toggleShowAllLanguages() {
        _state.update { it.copy(showAllLanguages = !it.showAllLanguages) }
    }

    fun setDownloadMode(mode: DownloadMode) {
        _state.update { it.copy(downloadMode = mode, validationError = null) }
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
            cur.copy(selectedLangCodes = next, validationError = null)
        }
    }

    fun selectAllLanguages() {
        val tracks = _state.value.videoInfo?.audioTracks ?: return
        _state.update {
            it.copy(
                selectedLangCodes = tracks.map { t -> t.langCode }.toSet(),
                validationError = null
            )
        }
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
        _state.update { it.copy(selectedLangCodes = picked, validationError = null) }
    }

    fun fetchVideo(overrideUrl: String? = null) {
        val rawUrl = (overrideUrl ?: _state.value.urlInput).trim()
        val extracted = YtDlpEngine.extractFirstYouTubeUrl(rawUrl) ?: rawUrl
        if (overrideUrl != null) {
            _state.update { it.copy(urlInput = extracted) }
        }
        if (!YtDlpEngine.isValidYouTubeUrl(extracted)) {
            _state.update {
                it.copy(fetchError = if (it.uiLang == UiLang.EN) "Enter a valid YouTube link." else "कृपया सही YouTube लिंक डालें।")
            }
            return
        }
        if (engineState.value !is EngineInitState.Ready) {
            _state.update {
                it.copy(fetchError = if (it.uiLang == UiLang.EN) "Engine is still starting up, please wait a second..." else "इंजन अभी शुरू हो रहा है, एक सेकंड प्रतीक्षा करें...")
            }
            return
        }

        lastAutoFetchedUrl = extracted
        viewModelScope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    isFetching = true,
                    fetchError = null,
                    videoInfo = null,
                    showAllLanguages = false,
                    validationError = null
                )
            }
            try {
                val info = YtDlpEngine.fetchVideoInfo(app, extracted)
                val hindiTrack = info.audioTracks.firstOrNull {
                    it.langCode.equals("hi", ignoreCase = true) || it.langCode.startsWith("hi-", ignoreCase = true)
                }
                val defaultLangs = if (hindiTrack != null) {
                    setOf(hindiTrack.langCode)
                } else {
                    (info.audioTracks.firstOrNull { it.isOriginal } ?: info.audioTracks.firstOrNull())
                        ?.let { setOf(it.langCode) } ?: emptySet()
                }

                val defaultQuality = info.videoQualities.firstOrNull { it.height == 720 }
                    ?: info.videoQualities.firstOrNull { it.height == 1080 }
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
                it.copy(validationError = if (it.uiLang == UiLang.EN) "Select at least one language." else "कम से कम एक भाषा चुनें।")
            }
            return
        }
        _state.update { it.copy(validationError = null) }
        app.clearDownloadError()
        app.startBackgroundDownload(
            info = info,
            videoQuality = cur.selectedQuality,
            selectedTracks = chosen,
            mode = cur.downloadMode,
            container = cur.container,
            onFinished = { refreshSavedFiles() }
        )
    }

    fun pauseDownload() = app.pauseDownload()
    fun resumeDownload() = app.resumeDownload()
    fun cancelDownload() = app.cancelDownload()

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
