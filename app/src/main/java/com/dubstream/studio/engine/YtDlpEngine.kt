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

    private val priorityOrder = listOf(
        "hi", "en", "en-us", "en-gb", "ta", "te", "bn", "mr", "pa",
        "gu", "kn", "ml", "ur", "es", "fr", "de", "ja", "ko", "ar"
    )

    private val progressRegex = Regex("""\[download\]\s+(\d+(?:\.\d+)?)%\s+of\s+\S+(?:\s+at\s+(\S+))?(?:\s+ETA\s+(\S+))?""")

    fun isValidYouTubeUrl(raw: String): Boolean {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        return (trimmed.startsWith("http://") || trimmed.startsWith("https://")) &&
            (trimmed.contains("youtube.com") || trimmed.contains("youtu.be"))
    }

    fun extractFirstYouTubeUrl(raw: String): String? {
        val match = Regex("""https?://\S+""").find(raw) ?: return null
        val url = match.value.trimEnd(',', '.', ')', ']')
        return url.takeIf { isValidYouTubeUrl(it) }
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
                val width = f.optInt("width", 0)
                val effectiveQuality = if (width in 1 until height) width else height
                val score = scoreVideo(f)
                val prev = videoMap[effectiveQuality]
                if (prev == null || score > prev.first) {
                    val fps = if (f.has("fps") && !f.isNull("fps")) {
                        f.optDouble("fps", 0.0).roundToInt().takeIf { it > 0 }
                    } else null
                    val size = when {
                        f.has("filesize") && !f.isNull("filesize") -> f.optLong("filesize")
                        f.has("filesize_approx") && !f.isNull("filesize_approx") -> f.optLong("filesize_approx")
                        else -> null
                    }?.takeIf { it > 0L }

                    videoMap[effectiveQuality] = score to VideoQualityInfo(
                        height = effectiveQuality,
                        label = "${effectiveQuality}p",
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
                compareBy<AudioTrackInfo> { languageRank(it) }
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

    private fun languageRank(track: AudioTrackInfo): Int {
        val code = track.langCode.lowercase(Locale.ROOT)
        if (code == "hi" || code.startsWith("hi-")) return 0
        if (track.isOriginal) return 1
        val idx = priorityOrder.indexOfFirst { code == it || code.startsWith("$it-") }
        return if (idx >= 0) idx + 2 else 100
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

                val needsAudioAac = container == ContainerFormat.MP4 &&
                    selectedTracks.any { it.ext == "webm" || it.acodec.contains("opus", ignoreCase = true) }

                val req = YoutubeDLRequest(info.webpageUrl).apply {
                    addOption("-f", "$videoFmt+$audioChain")
                    if (selectedTracks.size > 1) {
                        addOption("--audio-multistreams")
                    }
                    addOption("--merge-output-format", container.ext)
                    if (needsAudioAac) {
                        addOption("--postprocessor-args", "Merger+ffmpeg:-c:v copy -c:a aac -b:a 192k")
                    }
                    addFastNativeOptions(this)
                    addOption("-o", outTemplate)
                }

                val totalStreams = 1 + selectedTracks.size
                var streamIdx = -1
                var lastOverall = 0f

                val before = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()
                YoutubeDL.getInstance().execute(req) { progress, eta, line ->
                    val trimmed = line.trim()
                    if (trimmed.contains("[download] Destination:") ||
                        trimmed.contains("has already been downloaded")
                    ) {
                        streamIdx = (streamIdx + 1).coerceAtMost(totalStreams - 1)
                    }

                    if (trimmed.startsWith("[Merger]") || trimmed.startsWith("[Fixup")) {
                        lastOverall = maxOf(lastOverall, 94f)
                        onProgress(lastOverall, "Merging video & audio with FFmpeg...")
                        return@execute
                    }

                    val match = progressRegex.find(trimmed)
                    val parsedPct = match?.groupValues?.getOrNull(1)?.toFloatOrNull()
                        ?: progress.takeIf { it >= 0f }
                    val speed = match?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
                    val etaStr = match?.groupValues?.getOrNull(3)?.takeIf { it.isNotBlank() }
                        ?: eta.takeIf { it > 0L }?.let { "${it}s" }

                    if (parsedPct != null) {
                        val activeIdx = streamIdx.coerceAtLeast(0)
                        val overall = ((activeIdx + parsedPct.coerceIn(0f, 100f) / 100f) / totalStreams) * 92f
                        lastOverall = maxOf(lastOverall, overall.coerceIn(0f, 92f))
                        val label = if (activeIdx == 0) "Video" else {
                            selectedTracks.getOrNull(activeIdx - 1)?.displayName ?: "Audio"
                        }
                        val meta = listOfNotNull(speed, etaStr?.let { "ETA $it" }).joinToString(" • ")
                        val msg = if (meta.isNotEmpty()) "Downloading $label • $meta" else "Downloading $label..."
                        onProgress(lastOverall, msg)
                    }
                }
                val after = outDir.listFiles()?.filter {
                    it.isFile && it.name !in before && !it.name.endsWith(".part")
                }.orEmpty()
                createdFiles.addAll(after)
            }

            DownloadMode.SEPARATE_MP4 -> {
                val videoFmt = videoQuality?.formatId ?: "bestvideo"
                val qTag = videoQuality?.label?.let { "_$it" } ?: ""
                val totalStreams = selectedTracks.size * 2
                var globalStreamIdx = -1

                selectedTracks.forEachIndexed { idx, track ->
                    val langTag = sanitizeFilename(track.langCode)
                    val outTemplate = File(outDir, "${safeTitle}${qTag} [$langTag].%(ext)s").absolutePath
                    val needsAudioAac = track.ext == "webm" || track.acodec.contains("opus", ignoreCase = true)

                    val req = YoutubeDLRequest(info.webpageUrl).apply {
                        addOption("-f", "$videoFmt+${track.formatId}")
                        addOption("--merge-output-format", "mp4")
                        if (needsAudioAac) {
                            addOption("--postprocessor-args", "Merger+ffmpeg:-c:v copy -c:a aac -b:a 192k")
                        }
                        addFastNativeOptions(this)
                        addOption("-o", outTemplate)
                    }

                    val minIdx = idx * 2
                    var localStream = -1
                    var lastOverall = (idx.toFloat() / selectedTracks.size) * 92f
                    val before = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()

                    YoutubeDL.getInstance().execute(req) { progress, eta, line ->
                        val trimmed = line.trim()
                        if (trimmed.contains("[download] Destination:") ||
                            trimmed.contains("has already been downloaded")
                        ) {
                            localStream = (localStream + 1).coerceAtMost(1)
                            globalStreamIdx = (minIdx + localStream).coerceAtMost(totalStreams - 1)
                        }
                        if (trimmed.startsWith("[Merger]")) {
                            val mergePct = ((idx + 0.95f) / selectedTracks.size) * 92f
                            lastOverall = maxOf(lastOverall, mergePct)
                            onProgress(lastOverall, "Merging ${track.displayName} MP4...")
                            return@execute
                        }

                        val match = progressRegex.find(trimmed)
                        val parsedPct = match?.groupValues?.getOrNull(1)?.toFloatOrNull()
                            ?: progress.takeIf { it >= 0f }
                        val speed = match?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }

                        if (parsedPct != null) {
                            val activeGlobal = globalStreamIdx.coerceAtLeast(minIdx)
                            val overall = ((activeGlobal + parsedPct.coerceIn(0f, 100f) / 100f) / totalStreams) * 92f
                            lastOverall = maxOf(lastOverall, overall.coerceIn(0f, 92f))
                            val sub = if (localStream <= 0) "Video" else track.displayName
                            val speedPart = speed?.let { " • $it" } ?: ""
                            onProgress(lastOverall, "Downloading $sub (${idx + 1}/${selectedTracks.size})$speedPart")
                        }
                    }
                    val after = outDir.listFiles()?.filter {
                        it.isFile && it.name !in before && !it.name.endsWith(".part")
                    }.orEmpty()
                    createdFiles.addAll(after)
                }
            }

            DownloadMode.AUDIO_ONLY -> {
                selectedTracks.forEachIndexed { idx, track ->
                    val langTag = sanitizeFilename(track.langCode)
                    val outTemplate = File(outDir, "$safeTitle [$langTag].%(ext)s").absolutePath
                    val req = YoutubeDLRequest(info.webpageUrl).apply {
                        addOption("-f", track.formatId)
                        addFastNativeOptions(this)
                        addOption("-o", outTemplate)
                    }
                    var lastOverall = (idx.toFloat() / selectedTracks.size) * 95f
                    val before = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()

                    YoutubeDL.getInstance().execute(req) { progress, eta, line ->
                        val match = progressRegex.find(line.trim())
                        val parsedPct = match?.groupValues?.getOrNull(1)?.toFloatOrNull()
                            ?: progress.takeIf { it >= 0f }
                        val speed = match?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
                        if (parsedPct != null) {
                            val overall = ((idx + parsedPct.coerceIn(0f, 100f) / 100f) / selectedTracks.size) * 95f
                            lastOverall = maxOf(lastOverall, overall.coerceIn(0f, 95f))
                            val speedPart = speed?.let { " • $it" } ?: ""
                            onProgress(lastOverall, "Audio: ${track.displayName} (${idx + 1}/${selectedTracks.size})$speedPart")
                        }
                    }
                    val after = outDir.listFiles()?.filter {
                        it.isFile && it.name !in before && !it.name.endsWith(".part")
                    }.orEmpty()
                    createdFiles.addAll(after)
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && createdFiles.isNotEmpty()) {
            onProgress(98f, "Saving to Downloads/DubStream...")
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

    private fun addFastNativeOptions(req: YoutubeDLRequest) {
        req.addOption("--concurrent-fragments", "8")
        req.addOption("--http-chunk-size", "10M")
        req.addOption("--buffer-size", "16K")
        req.addOption("--retries", "10")
        req.addOption("--fragment-retries", "10")
        req.addOption("--newline")
        req.addOption("--no-playlist")
        req.addOption("--no-warnings")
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
            (if (isMp4) 4000.0 else 0.0) +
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
