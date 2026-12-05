package com.dubstream.studio.engine

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.dubstream.studio.model.AudioTrackInfo
import com.dubstream.studio.model.ContainerFormat
import com.dubstream.studio.model.DownloadMode
import com.dubstream.studio.model.SavedMediaItem
import com.dubstream.studio.model.VideoInfoResult
import com.dubstream.studio.model.VideoQualityInfo
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

object YtDlpEngine {

    private val iso2ToIso3 = mapOf(
        "ar" to "ara", "bn" to "ben", "de" to "deu", "en" to "eng",
        "es" to "spa", "fr" to "fra", "gu" to "guj", "hi" to "hin",
        "id" to "ind", "it" to "ita", "ja" to "jpn", "kn" to "kan",
        "ko" to "kor", "ml" to "mal", "mr" to "mar", "ne" to "nep",
        "pa" to "pan", "pl" to "pol", "pt" to "por", "ru" to "rus",
        "ta" to "tam", "te" to "tel", "th" to "tha", "tr" to "tur",
        "ur" to "urd", "vi" to "vie", "zh" to "zho"
    )

    fun isValidYouTubeUrl(raw: String): Boolean {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        return trimmed.startsWith("http://") || trimmed.startsWith("https://") &&
            (trimmed.contains("youtube.com") || trimmed.contains("youtu.be"))
    }

    fun getAppDownloadsDir(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(base, "DubStream")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listSavedFiles(context: Context): List<SavedMediaItem> {
        val dir = getAppDownloadsDir(context)
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(".part") }
            .sortedByDescending { it.lastModified() }
            .map {
                SavedMediaItem(
                    name = it.name,
                    path = it.absolutePath,
                    sizeBytes = it.length(),
                    lastModifiedMs = it.lastModified()
                )
            }
    }

    fun fetchVideoInfo(url: String): VideoInfoResult {
        val request = YoutubeDLRequest(url.trim()).apply {
            addOption("--dump-single-json")
            addOption("--no-playlist")
            addOption("--no-warnings")
        }
        val response = YoutubeDL.getInstance().execute(request)
        val json = JSONObject(response.out)
        val formats = json.optJSONArray("formats") ?: JSONArray()

        val audioMap = LinkedHashMap<String, Pair<Double, AudioTrackInfo>>()
        val videoMap = LinkedHashMap<Int, Pair<Double, VideoQualityInfo>>()

        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val vcodec = f.optString("vcodec", "none")
            val acodec = f.optString("acodec", "none")
            val ext = f.optString("ext", "")
            val formatId = f.optString("format_id", "")
            if (formatId.isBlank()) continue

            if (vcodec == "none" && acodec != "none") {
                val lang = f.optString("language", "und").ifBlank { "und" }.trim()
                val note = f.optString("format_note", "")
                val langPref = f.optDouble("language_preference", 0.0)
                val isOrig = langPref > 0 ||
                    note.contains("original", ignoreCase = true) ||
                    note.contains("default", ignoreCase = true)
                val isDub = note.contains("dubbed", ignoreCase = true) || langPref < 0

                val score = scoreAudio(f)
                val prev = audioMap[lang]
                if (prev == null || score > prev.first) {
                    val abrVal = if (f.has("abr") && !f.isNull("abr")) {
                        f.optDouble("abr", 0.0).roundToInt().takeIf { it > 0 }
                    } else null
                    val track = AudioTrackInfo(
                        langCode = lang,
                        iso639_2 = toIso3(lang),
                        displayName = displayLanguageName(lang, note),
                        formatId = formatId,
                        ext = ext,
                        acodec = acodec,
                        abr = abrVal,
                        isOriginal = (prev?.second?.isOriginal == true) || isOrig,
                        isDubbed = (prev?.second?.isDubbed == true) || isDub,
                        note = note
                    )
                    audioMap[lang] = score to track
                } else if (isOrig && !prev.second.isOriginal) {
                    audioMap[lang] = prev.first to prev.second.copy(isOriginal = true)
                }
            } else if (vcodec != "none" && acodec == "none") {
                val height = f.optInt("height", 0)
                if (height <= 0) continue
                val score = scoreVideo(f)
                val prev = videoMap[height]
                if (prev == null || score > prev.first) {
                    val fps = if (f.has("fps") && !f.isNull("fps")) {
                        f.optDouble("fps", 0.0).roundToInt().takeIf { it > 0 }
                    } else null
                    val size = when {
                        f.has("filesize") && !f.isNull("filesize") -> f.optLong("filesize")
                        f.has("filesize_approx") && !f.isNull("filesize_approx") -> f.optLong("filesize_approx")
                        else -> null
                    }?.takeIf { it > 0L }

                    videoMap[height] = score to VideoQualityInfo(
                        height = height,
                        label = "${height}p",
                        formatId = formatId,
                        ext = ext,
                        vcodec = vcodec,
                        fps = fps,
                        filesizeBytes = size
                    )
                }
            }
        }

        val audioTracks = audioMap.values
            .map { it.second }
            .sortedWith(
                compareByDescending<AudioTrackInfo> { it.isOriginal }
                    .thenByDescending { it.langCode == "hi" }
                    .thenBy { it.displayName }
            )

        val videoQualities = videoMap.values
            .map { it.second }
            .sortedByDescending { it.height }

        return VideoInfoResult(
            id = json.optString("id", ""),
            title = json.optString("title", "YouTube Video"),
            channel = json.optString("channel", json.optString("uploader", "")),
            durationSec = json.optLong("duration", 0L),
            thumbnailUrl = json.optString("thumbnail", ""),
            webpageUrl = json.optString("webpage_url", url),
            audioTracks = audioTracks,
            videoQualities = videoQualities
        )
    }

    fun download(
        context: Context,
        info: VideoInfoResult,
        videoQuality: VideoQualityInfo?,
        selectedTracks: List<AudioTrackInfo>,
        mode: DownloadMode,
        container: ContainerFormat,
        onProgress: (Float, String) -> Unit
    ): List<SavedMediaItem> {
        val outDir = getAppDownloadsDir(context)
        val safeTitle = sanitizeFilename(info.title)
        val createdFiles = mutableListOf<File>()

        when (mode) {
            DownloadMode.MULTI_AUDIO -> {
                val videoFmt = videoQuality?.formatId ?: "bestvideo"
                val audioChain = selectedTracks.joinToString("+") { it.formatId }
                val langTags = selectedTracks.joinToString("+") { sanitizeFilename(it.langCode) }.take(32)
                val qTag = videoQuality?.label?.let { "_$it" } ?: ""
                val outTemplate = File(outDir, "${safeTitle}${qTag} [$langTags].%(ext)s").absolutePath

                val req = YoutubeDLRequest(info.webpageUrl).apply {
                    addOption("-f", "$videoFmt+$audioChain")
                    if (selectedTracks.size > 1) {
                        addOption("--audio-multistreams")
                    }
                    addOption("--merge-output-format", container.ext)
                    addOption("--concurrent-fragments", "8")
                    addOption("--downloader", "libaria2c.so")
                    addOption("--external-downloader-args", "aria2c:--max-connection-per-server=16 --split=16 --min-split-size=1M")
                    addOption("--no-playlist")
                    addOption("--no-warnings")
                    addOption("-o", outTemplate)
                }

                val before = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
                YoutubeDL.getInstance().execute(req) { progress, eta, line ->
                    val pct = progress.coerceIn(0f, 100f)
                    val msg = if (eta > 0) "Downloading & merging (${eta}s left)..." else line.take(60)
                    onProgress(pct, msg)
                }
                val after = outDir.listFiles()?.filter { it.isFile && it.name !in before && !it.name.endsWith(".part") }.orEmpty()
                createdFiles.addAll(after)
            }

            DownloadMode.SEPARATE_MP4 -> {
                val videoFmt = videoQuality?.formatId ?: "bestvideo"
                val qTag = videoQuality?.label?.let { "_$it" } ?: ""
                selectedTracks.forEachIndexed { idx, track ->
                    val langTag = sanitizeFilename(track.langCode)
                    val outTemplate = File(outDir, "${safeTitle}${qTag} [$langTag].%(ext)s").absolutePath
                    val req = YoutubeDLRequest(info.webpageUrl).apply {
                        addOption("-f", "$videoFmt+${track.formatId}")
                        addOption("--merge-output-format", "mp4")
                        addOption("--concurrent-fragments", "8")
                        addOption("--downloader", "libaria2c.so")
                        addOption("--external-downloader-args", "aria2c:--max-connection-per-server=16 --split=16 --min-split-size=1M")
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        addOption("-o", outTemplate)
                    }
                    val before = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
                    YoutubeDL.getInstance().execute(req) { progress, eta, _ ->
                        val base = (idx.toFloat() / selectedTracks.size) * 100f
                        val part = (progress.coerceIn(0f, 100f) / selectedTracks.size)
                        val msg = "Downloading ${track.displayName} (${idx + 1}/${selectedTracks.size})" +
                            if (eta > 0) " • ${eta}s" else ""
                        onProgress(base + part, msg)
                    }
                    val after = outDir.listFiles()?.filter { it.isFile && it.name !in before && !it.name.endsWith(".part") }.orEmpty()
                    createdFiles.addAll(after)
                }
            }

            DownloadMode.AUDIO_ONLY -> {
                selectedTracks.forEachIndexed { idx, track ->
                    val langTag = sanitizeFilename(track.langCode)
                    val outTemplate = File(outDir, "$safeTitle [$langTag].%(ext)s").absolutePath
                    val req = YoutubeDLRequest(info.webpageUrl).apply {
                        addOption("-f", track.formatId)
                        addOption("--concurrent-fragments", "8")
                        addOption("--downloader", "libaria2c.so")
                        addOption("--external-downloader-args", "aria2c:--max-connection-per-server=16 --split=16 --min-split-size=1M")
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        addOption("-o", outTemplate)
                    }
                    val before = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
                    YoutubeDL.getInstance().execute(req) { progress, eta, _ ->
                        val base = (idx.toFloat() / selectedTracks.size) * 100f
                        val part = (progress.coerceIn(0f, 100f) / selectedTracks.size)
                        val msg = "Audio: ${track.displayName} (${idx + 1}/${selectedTracks.size})" +
                            if (eta > 0) " • ${eta}s" else ""
                        onProgress(base + part, msg)
                    }
                    val after = outDir.listFiles()?.filter { it.isFile && it.name !in before && !it.name.endsWith(".part") }.orEmpty()
                    createdFiles.addAll(after)
                }
            }
        }

        // Also export copies to Android public Downloads/DubStream on Android 10+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            createdFiles.forEach { file ->
                exportToPublicDownloads(context, file)
            }
        }

        return createdFiles.map {
            SavedMediaItem(
                name = it.name,
                path = it.absolutePath,
                sizeBytes = it.length(),
                lastModifiedMs = it.lastModified()
            )
        }
    }

    private fun exportToPublicDownloads(context: Context, file: File) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val ext = file.extension.lowercase(Locale.ROOT)
        val mime = when (ext) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "m4a" -> "audio/mp4"
            else -> "application/octet-stream"
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DubStream")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
        }
    }

    private fun scoreAudio(f: JSONObject): Double {
        val ext = f.optString("ext", "")
        val acodec = f.optString("acodec", "")
        val protocol = f.optString("protocol", "")
        val isM4a = ext == "m4a" || acodec.startsWith("mp4a")
        val isWebm = ext == "webm" || acodec.contains("opus")
        val isDirect = protocol.startsWith("http") && !protocol.contains("m3u8")
        val abr = f.optDouble("abr", 0.0)
        return (if (isDirect) 10000.0 else 0.0) +
            (if (isM4a) 5000.0 else if (isWebm) 2000.0 else 0.0) +
            abr
    }

    private fun scoreVideo(f: JSONObject): Double {
        val ext = f.optString("ext", "")
        val vcodec = f.optString("vcodec", "")
        val protocol = f.optString("protocol", "")
        val isDirect = protocol.startsWith("http") && !protocol.contains("m3u8")
        val isMp4 = ext == "mp4"
        val isH264 = vcodec.startsWith("avc1")
        val fps = f.optDouble("fps", 0.0)
        val tbr = f.optDouble("tbr", 0.0)
        return (if (isDirect) 10000.0 else 0.0) +
            (if (isMp4) 3000.0 else 0.0) +
            (if (isH264) 2000.0 else if (vcodec.startsWith("vp9") || vcodec.startsWith("vp09")) 1000.0 else 0.0) +
            fps * 10.0 + tbr
    }

    private fun toIso3(lang: String): String {
        val primary = lang.lowercase(Locale.ROOT).split('-', '_').firstOrNull().orEmpty()
        return iso2ToIso3[primary] ?: if (primary.length == 3) primary else "und"
    }

    private fun displayLanguageName(code: String, note: String): String {
        if (code == "und" || code.isBlank()) return "Original Audio"
        val locale = Locale.forLanguageTag(code)
        val english = locale.getDisplayName(Locale.ENGLISH)
        val native = locale.getDisplayName(locale)
        return when {
            native.isNotBlank() && english.isNotBlank() && !native.equals(english, ignoreCase = true) ->
                "$native ($english)"
            english.isNotBlank() -> english
            note.isNotBlank() -> note
            else -> code
        }
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.replace(Regex("[<>:\"/\\\\|?*\\x00-\\x1F]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
            .ifBlank { "video" }
    }
}
