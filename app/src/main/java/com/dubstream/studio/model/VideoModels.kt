package com.dubstream.studio.model

enum class UiLang { EN, HI }

enum class DownloadMode {
    MULTI_AUDIO,
    SEPARATE_MP4,
    AUDIO_ONLY
}

enum class ContainerFormat(val ext: String) {
    MP4("mp4"),
    MKV("mkv")
}

enum class DownloadStatus {
    IDLE,
    RUNNING,
    PAUSED,
    DONE,
    CANCELLED,
    ERROR
}

data class AudioTrackInfo(
    val langCode: String,
    val iso639_2: String,
    val displayName: String,
    val formatId: String,
    val ext: String,
    val acodec: String,
    val abr: Int?,
    val isOriginal: Boolean,
    val isDubbed: Boolean,
    val note: String
)

data class VideoQualityInfo(
    val height: Int,
    val label: String,
    val formatId: String,
    val ext: String,
    val vcodec: String,
    val fps: Int?,
    val filesizeBytes: Long?
)

data class VideoInfoResult(
    val id: String,
    val title: String,
    val channel: String,
    val durationSec: Long,
    val thumbnailUrl: String,
    val webpageUrl: String,
    val audioTracks: List<AudioTrackInfo>,
    val videoQualities: List<VideoQualityInfo>
)

data class SavedMediaItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

data class DownloadJobRequest(
    val info: VideoInfoResult,
    val videoQuality: VideoQualityInfo?,
    val selectedTracks: List<AudioTrackInfo>,
    val mode: DownloadMode,
    val container: ContainerFormat
)
