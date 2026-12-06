package com.dubstream.studio

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dubstream.studio.engine.YtDlpEngine
import com.dubstream.studio.model.ContainerFormat
import com.dubstream.studio.model.DownloadMode
import com.dubstream.studio.model.VideoInfoResult
import com.dubstream.studio.model.VideoQualityInfo
import com.dubstream.studio.ui.theme.DubColors
import com.dubstream.studio.ui.theme.DubStreamTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class ShareDownloadActivity : ComponentActivity() {

    private var sharedUrlState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractSharedUrl(intent)
        setContent {
            DubStreamTheme {
                SharePopupSheet(
                    app = application as DubStreamApp,
                    sharedUrl = sharedUrlState.value,
                    onDismiss = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractSharedUrl(intent)
    }

    private fun extractSharedUrl(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            sharedUrlState.value = YtDlpEngine.extractFirstYouTubeUrl(text) ?: text.trim()
        }
    }
}

@Composable
private fun SharePopupSheet(
    app: DubStreamApp,
    sharedUrl: String?,
    onDismiss: () -> Unit
) {
    val engineState by app.initState.collectAsState()
    val dlState by app.downloadState.collectAsState()

    var isFetching by remember { mutableStateOf(true) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var videoInfo by remember { mutableStateOf<VideoInfoResult?>(null) }
    var selectedLangs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedQuality by remember { mutableStateOf<VideoQualityInfo?>(null) }
    var showAllLangs by remember { mutableStateOf(false) }
    var startedFromPopup by remember { mutableStateOf(false) }

    LaunchedEffect(sharedUrl, engineState) {
        val url = sharedUrl
        if (url.isNullOrBlank() || !YtDlpEngine.isValidYouTubeUrl(url)) {
            isFetching = false
            fetchError = "No valid YouTube link found."
            return@LaunchedEffect
        }
        if (engineState is EngineInitState.Error) {
            isFetching = false
            fetchError = (engineState as EngineInitState.Error).message
            return@LaunchedEffect
        }
        if (engineState !is EngineInitState.Ready) return@LaunchedEffect

        isFetching = true
        fetchError = null
        try {
            val info = withContext(Dispatchers.IO) { YtDlpEngine.fetchVideoInfo(url) }
            videoInfo = info

            val hindi = info.audioTracks.firstOrNull {
                it.langCode.equals("hi", ignoreCase = true) || it.langCode.startsWith("hi-", ignoreCase = true)
            }
            selectedLangs = if (hindi != null) {
                setOf(hindi.langCode)
            } else {
                (info.audioTracks.firstOrNull { it.isOriginal } ?: info.audioTracks.firstOrNull())
                    ?.let { setOf(it.langCode) } ?: emptySet()
            }
            selectedQuality = info.videoQualities.firstOrNull { it.height == 720 }
                ?: info.videoQualities.firstOrNull { it.height == 1080 }
                ?: info.videoQualities.firstOrNull()
            isFetching = false
        } catch (e: Exception) {
            isFetching = false
            fetchError = e.message ?: "Failed to load video info"
        }
    }

    // Translucent backdrop; tapping outside dismisses back to YouTube
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(24.dp),
            color = DubColors.GlassSurface,
            border = BorderStroke(1.dp, DubColors.BorderBright)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick Download • MP4",
                        color = DubColors.CyanNeon,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Close", tint = DubColors.TextMuted)
                    }
                }

                Spacer(Modifier.height(8.dp))

                when {
                    isFetching -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = DubColors.RoseNeon
                            )
                            Spacer(Modifier.width(12.dp))
                            Text("Loading Hindi & dubbed tracks...", color = DubColors.TextPrimary, fontSize = 13.sp)
                        }
                    }

                    fetchError != null -> {
                        Text(fetchError ?: "Error", color = Color(0xFFFECACA), fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                            Text("Close")
                        }
                    }

                    videoInfo != null -> {
                        val info = videoInfo!!
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = info.thumbnailUrl,
                                contentDescription = info.title,
                                modifier = Modifier
                                    .size(width = 104.dp, height = 58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DubColors.GlassCard),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.title,
                                    color = DubColors.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = info.channel,
                                    color = DubColors.TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text("Audio Language:", color = DubColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))

                        val tracksToShow = if (showAllLangs) info.audioTracks else info.audioTracks.take(4)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tracksToShow.forEach { track ->
                                val isSel = track.langCode in selectedLangs
                                PopupChip(
                                    text = track.displayName,
                                    selected = isSel,
                                    accent = DubColors.RoseNeon,
                                    onClick = {
                                        val next = selectedLangs.toMutableSet()
                                        if (!next.add(track.langCode)) next.remove(track.langCode)
                                        selectedLangs = next
                                    }
                                )
                            }
                            if (!showAllLangs && info.audioTracks.size > 4) {
                                PopupChip(
                                    text = "More (+${info.audioTracks.size - 4})",
                                    selected = false,
                                    accent = DubColors.CyanNeon,
                                    onClick = { showAllLangs = true }
                                )
                            }
                        }

                        if (info.videoQualities.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text("Quality (MP4):", color = DubColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                info.videoQualities.take(5).forEach { q ->
                                    PopupChip(
                                        text = q.label,
                                        selected = selectedQuality?.formatId == q.formatId,
                                        accent = DubColors.CyanNeon,
                                        onClick = { selectedQuality = q }
                                    )
                                }
                            }
                        }

                        if (startedFromPopup || dlState.isDownloading) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(dlState.stage, color = DubColors.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    String.format(Locale.US, "%.1f%%", dlState.progressPct),
                                    color = DubColors.Emerald,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (dlState.progressPct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                                color = DubColors.RoseNeon,
                                trackColor = DubColors.GlassCard
                            )
                            dlState.error?.let { err ->
                                Spacer(Modifier.height(6.dp))
                                Text(err, color = Color(0xFFFECACA), fontSize = 11.sp)
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (startedFromPopup && dlState.isDownloading) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, DubColors.BorderBright)
                                ) {
                                    Text("Download in Background", color = DubColors.TextPrimary)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val chosen = info.audioTracks.filter { it.langCode in selectedLangs }
                                            .ifEmpty { info.audioTracks.take(1) }
                                        startedFromPopup = true
                                        app.clearDownloadError()
                                        app.startBackgroundDownload(
                                            info = info,
                                            videoQuality = selectedQuality,
                                            selectedTracks = chosen,
                                            mode = DownloadMode.MULTI_AUDIO,
                                            container = ContainerFormat.MP4
                                        )
                                    },
                                    enabled = !dlState.isDownloading,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = DubColors.RoseNeon),
                                    contentPadding = PaddingValues(vertical = 13.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (startedFromPopup && dlState.progressPct >= 99.9f) {
                                            "Saved to Downloads/DubStream ✓"
                                        } else {
                                            "Download MP4 Now"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupChip(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else DubColors.GlassCard,
        border = BorderStroke(1.dp, if (selected) accent else DubColors.BorderSoft)
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else DubColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}
