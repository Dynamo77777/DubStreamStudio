package com.dubstream.studio.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.dubstream.studio.DownloadJobState
import com.dubstream.studio.EngineInitState
import com.dubstream.studio.engine.YtDlpEngine
import com.dubstream.studio.model.AudioTrackInfo
import com.dubstream.studio.model.ContainerFormat
import com.dubstream.studio.model.DownloadMode
import com.dubstream.studio.model.DownloadStatus
import com.dubstream.studio.model.SavedMediaItem
import com.dubstream.studio.model.UiLang
import com.dubstream.studio.ui.theme.DubColors
import com.dubstream.studio.viewmodel.MainViewModel
import java.io.File
import java.util.Locale

private const val COLLAPSED_LANGUAGE_COUNT = 4

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsState()
    val engineState by viewModel.engineState.collectAsState()
    val dlState by viewModel.downloadState.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val en = state.uiLang == UiLang.EN

    Scaffold(
        containerColor = DubColors.BgObsidian
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x30FF2E63), DubColors.BgObsidian),
                        radius = 900f
                    )
                )
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                item {
                    StudioTopBar(
                        en = en,
                        engineState = engineState,
                        onToggleLang = viewModel::toggleUiLang
                    )
                }

                // URL Card
                item {
                    GlassCard {
                        Text(
                            text = if (en) "PASTE YOUTUBE VIDEO LINK" else "YOUTUBE वीडियो लिंक डालें",
                            color = DubColors.CyanNeon,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.urlInput,
                            onValueChange = { viewModel.setUrl(it, autoFetchIfPasted = true) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = {
                                Text("https://www.youtube.com/watch?v=...", color = DubColors.TextMuted)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = DubColors.GlassCard,
                                unfocusedContainerColor = DubColors.GlassCard,
                                focusedBorderColor = DubColors.RoseNeon,
                                unfocusedBorderColor = DubColors.BorderSoft,
                                focusedTextColor = DubColors.TextPrimary,
                                unfocusedTextColor = DubColors.TextPrimary
                            )
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val clipText = clipboard.getText()?.text?.trim().orEmpty()
                                    if (clipText.isNotEmpty()) {
                                        val url = YtDlpEngine.extractFirstYouTubeUrl(clipText) ?: clipText
                                        viewModel.fetchVideo(url)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DubColors.BorderSoft),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (en) "Paste" else "पेस्ट", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.fetchVideo("https://www.youtube.com/watch?v=0e3GPea1Tyg")
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DubColors.BorderSoft),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, null, Modifier.size(16.dp), tint = DubColors.CyanNeon)
                                Spacer(Modifier.width(4.dp))
                                Text(if (en) "Sample" else "सैंपल", fontSize = 12.sp)
                            }
                            Spacer(Modifier.weight(1f))
                            NeonButton(
                                text = if (en) "Fetch Tracks" else "भाषाएँ देखें",
                                enabled = !state.isFetching && engineState is EngineInitState.Ready,
                                onClick = { viewModel.fetchVideo() }
                            )
                        }
                        state.fetchError?.let { err ->
                            Spacer(Modifier.height(10.dp))
                            ErrorBanner(err)
                        }
                    }
                }

                // Loading Card
                if (state.isFetching) {
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = DubColors.RoseNeon
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = if (en) "Inspecting video & dubbed audio tracks..." else "वीडियो और डब्ड ऑडियो ट्रैक लोड हो रहे हैं...",
                                    color = DubColors.TextPrimary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                // Video Info + Language Selection + Options
                val info = state.videoInfo
                if (info != null) {
                    item {
                        GlassCard {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(DubColors.GlassCard)
                            ) {
                                AsyncImage(
                                    model = info.thumbnailUrl,
                                    contentDescription = info.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp),
                                    color = Color(0xCC06080F),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = formatDuration(info.durationSec),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = info.channel.uppercase(Locale.ROOT),
                                color = DubColors.CyanNeon,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = info.title,
                                color = DubColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            GlowChip(
                                text = if (en) "${info.audioTracks.size} audio track(s) found" else "${info.audioTracks.size} ऑडियो भाषाएँ उपलब्ध",
                                color = DubColors.CyanNeon
                            )
                        }
                    }

                    // Languages Section (Top 4 + More toggle)
                    item {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (en) "1. Audio Language" else "1. ऑडियो भाषा चुनें",
                                        color = DubColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = if (en) "Hindi is pre-selected • Tap More for all" else "Hindi पहले से चुनी है • बाकी के लिए More दबाएँ",
                                        color = DubColors.TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                GlowChip(
                                    text = if (en) "${state.selectedLangCodes.size} selected" else "${state.selectedLangCodes.size} चुनी गईं",
                                    color = DubColors.RoseNeon
                                )
                            }

                            if (state.showAllLanguages || state.langSearch.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = state.langSearch,
                                    onValueChange = viewModel::setLangSearch,
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = DubColors.TextMuted) },
                                    placeholder = {
                                        Text(
                                            if (en) "Search language (Hindi, English, Tamil)..." else "भाषा खोजें...",
                                            color = DubColors.TextMuted,
                                            fontSize = 13.sp
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = DubColors.GlassCard,
                                        unfocusedContainerColor = DubColors.GlassCard,
                                        focusedBorderColor = DubColors.RoseNeon,
                                        unfocusedBorderColor = DubColors.BorderSoft,
                                        focusedTextColor = DubColors.TextPrimary,
                                        unfocusedTextColor = DubColors.TextPrimary
                                    )
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = false,
                                    onClick = viewModel::quickSelectHindiEnglish,
                                    label = { Text("Hindi + English", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = DubColors.TextPrimary)
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = viewModel::selectAllLanguages,
                                    label = { Text(if (en) "Select All" else "सभी चुनें", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = DubColors.TextPrimary)
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = viewModel::clearLanguages,
                                    label = { Text(if (en) "Clear" else "हटाएँ", fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = DubColors.TextPrimary)
                                )
                            }
                            Spacer(Modifier.height(10.dp))

                            val q = state.langSearch.trim().lowercase(Locale.ROOT)
                            val matching = info.audioTracks.filter {
                                q.isEmpty() ||
                                    it.displayName.lowercase(Locale.ROOT).contains(q) ||
                                    it.langCode.lowercase(Locale.ROOT).contains(q)
                            }
                            val visibleTracks = if (state.showAllLanguages || q.isNotEmpty()) {
                                matching
                            } else {
                                val top = matching.take(COLLAPSED_LANGUAGE_COUNT)
                                val extraSelected = matching.drop(COLLAPSED_LANGUAGE_COUNT)
                                    .filter { it.langCode in state.selectedLangCodes }
                                top + extraSelected
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                visibleTracks.forEach { track ->
                                    LanguageRow(
                                        track = track,
                                        selected = track.langCode in state.selectedLangCodes,
                                        onToggle = { viewModel.toggleLanguage(track.langCode) }
                                    )
                                }
                            }

                            if ((q.isEmpty() && matching.size > visibleTracks.size) ||
                                (state.showAllLanguages && matching.size > COLLAPSED_LANGUAGE_COUNT)
                            ) {
                                Spacer(Modifier.height(6.dp))
                                val hiddenCount = (matching.size - visibleTracks.size).coerceAtLeast(0)
                                TextButton(
                                    onClick = viewModel::toggleShowAllLanguages,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = if (state.showAllLanguages) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = DubColors.CyanNeon
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (state.showAllLanguages) {
                                            if (en) "Show less languages" else "कम भाषाएँ दिखाएँ"
                                        } else {
                                            if (en) "More languages (+$hiddenCount)" else "और भाषाएँ देखें (+$hiddenCount)"
                                        },
                                        color = DubColors.CyanNeon,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }

                    // Quality & Output Mode Card
                    item {
                        GlassCard {
                            Text(
                                text = if (en) "2. Quality & Output Mode" else "2. क्वालिटी और डाउनलोड मोड",
                                color = DubColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ModePill(
                                    label = if (en) "Multi-Audio File" else "एक फ़ाइल Multi-Audio",
                                    selected = state.downloadMode == DownloadMode.MULTI_AUDIO,
                                    onClick = { viewModel.setDownloadMode(DownloadMode.MULTI_AUDIO) }
                                )
                                ModePill(
                                    label = if (en) "Separate MP4s" else "अलग MP4 फ़ाइलें",
                                    selected = state.downloadMode == DownloadMode.SEPARATE_MP4,
                                    onClick = { viewModel.setDownloadMode(DownloadMode.SEPARATE_MP4) }
                                )
                                ModePill(
                                    label = if (en) "Audio Only" else "सिर्फ़ ऑडियो",
                                    selected = state.downloadMode == DownloadMode.AUDIO_ONLY,
                                    onClick = { viewModel.setDownloadMode(DownloadMode.AUDIO_ONLY) }
                                )
                            }

                            if (state.downloadMode != DownloadMode.AUDIO_ONLY && info.videoQualities.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                var expandedQ by remember { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(
                                        onClick = { expandedQ = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, DubColors.BorderSoft)
                                    ) {
                                        val qLabel = state.selectedQuality?.let {
                                            "${it.label} (${it.ext.uppercase(Locale.ROOT)})"
                                        } ?: "Select Quality"
                                        Text(
                                            text = (if (en) "Video Resolution: " else "क्वालिटी: ") + qLabel,
                                            color = DubColors.TextPrimary
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = expandedQ,
                                        onDismissRequest = { expandedQ = false }
                                    ) {
                                        info.videoQualities.forEach { quality ->
                                            DropdownMenuItem(
                                                text = {
                                                    val sizeStr = quality.filesizeBytes?.let { " • ${formatBytes(it)}" } ?: ""
                                                    Text("${quality.label} (${quality.ext.uppercase(Locale.ROOT)})$sizeStr")
                                                },
                                                onClick = {
                                                    viewModel.setQuality(quality)
                                                    expandedQ = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.downloadMode == DownloadMode.MULTI_AUDIO) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ModePill(
                                        label = "MP4 (Universal)",
                                        selected = state.container == ContainerFormat.MP4,
                                        onClick = { viewModel.setContainer(ContainerFormat.MP4) }
                                    )
                                    ModePill(
                                        label = "MKV (VLC / MX Player)",
                                        selected = state.container == ContainerFormat.MKV,
                                        onClick = { viewModel.setContainer(ContainerFormat.MKV) }
                                    )
                                }
                            }

                            val activeError = state.validationError ?: dlState.error
                            activeError?.let { err ->
                                Spacer(Modifier.height(10.dp))
                                ErrorBanner(err)
                            }

                            Spacer(Modifier.height(14.dp))
                            NeonButton(
                                text = when {
                                    dlState.isDownloading -> if (en) "Downloading in Background..." else "डाउनलोड चल रहा है..."
                                    dlState.isPaused -> if (en) "Paused (Tap Resume Below)" else "रुका हुआ है"
                                    else -> if (en) "Start Fast Download" else "फ़ास्ट डाउनलोड शुरू करें"
                                },
                                enabled = !dlState.isDownloading && !dlState.isPaused,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = viewModel::startDownload
                            )
                        }
                    }
                }

                // Animated Download Progress Card (with Pause / Resume / Cancel)
                item {
                    AnimatedVisibility(visible = dlState.status != DownloadStatus.IDLE) {
                        AnimatedProgressCard(
                            en = en,
                            dlState = dlState,
                            onPause = viewModel::pauseDownload,
                            onResume = viewModel::resumeDownload,
                            onCancel = viewModel::cancelDownload
                        )
                    }
                }

                // Saved Downloads
                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (en) "Saved Downloads" else "सेव किए गए डाउनलोड",
                                color = DubColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            IconButton(onClick = viewModel::refreshSavedFiles) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = DubColors.CyanNeon)
                            }
                        }
                        if (state.savedFiles.isEmpty()) {
                            Text(
                                text = if (en) "No files downloaded yet." else "अभी कोई फ़ाइल डाउनलोड नहीं हुई है।",
                                color = DubColors.TextMuted,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                items(state.savedFiles, key = { it.path }) { item ->
                    SavedFileRow(
                        item = item,
                        onOpen = { openMediaFile(context, item) },
                        onShare = { shareMediaFile(context, item) },
                        onDelete = { viewModel.deleteFile(item) }
                    )
                }
            }
        }
    }
}

@Composable
fun AnimatedProgressCard(
    en: Boolean,
    dlState: DownloadJobState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val isRunning = dlState.status == DownloadStatus.RUNNING
    val isPaused = dlState.status == DownloadStatus.PAUSED
    val isDone = dlState.status == DownloadStatus.DONE

    val animatedProgress by animateFloatAsState(
        targetValue = (dlState.progressPct / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320),
        label = "progressFill"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "studioAnim")
    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )
    val barPulse1 by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq1"
    )
    val barPulse2 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(510), RepeatMode.Reverse),
        label = "eq2"
    )
    val barPulse3 by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(370), RepeatMode.Reverse),
        label = "eq3"
    )

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (isRunning) {
                    // Animated equalizer bars
                    Row(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DubColors.RoseNeon.copy(alpha = 0.16f))
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        listOf(barPulse1, barPulse2, barPulse3).forEach { h ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(h)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(DubColors.RoseNeon)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                } else if (isDone) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = DubColors.Emerald, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                } else if (isPaused) {
                    Icon(Icons.Rounded.Pause, null, tint = DubColors.CyanNeon, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                }

                Column {
                    Text(
                        text = when (dlState.status) {
                            DownloadStatus.RUNNING -> if (en) "Downloading (Background Active)" else "डाउनलोड चल रहा है"
                            DownloadStatus.PAUSED -> if (en) "Download Paused" else "डाउनलोड रुका हुआ"
                            DownloadStatus.DONE -> if (en) "Download Complete" else "डाउनलोड पूरा हुआ"
                            DownloadStatus.CANCELLED -> if (en) "Download Cancelled" else "डाउनलोड रद्द"
                            DownloadStatus.ERROR -> if (en) "Download Failed" else "डाउनलोड विफल"
                            DownloadStatus.IDLE -> ""
                        },
                        color = DubColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (dlState.title.isNotBlank()) {
                        Text(
                            text = dlState.title,
                            color = DubColors.TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))
            GlowChip(
                text = String.format(Locale.US, "%.1f%%", dlState.progressPct),
                color = when (dlState.status) {
                    DownloadStatus.DONE -> DubColors.Emerald
                    DownloadStatus.PAUSED -> DubColors.CyanNeon
                    else -> DubColors.RoseNeon
                }
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(dlState.stage, color = DubColors.TextMuted, fontSize = 12.sp)

        if (dlState.speed.isNotBlank() || dlState.eta.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dlState.speed.isNotBlank()) {
                    GlowChip("⚡ ${dlState.speed}", DubColors.CyanNeon)
                }
                if (dlState.eta.isNotBlank()) {
                    GlowChip("⏱ ETA ${dlState.eta}", DubColors.OrangeGlow)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Animated Flowing Neon Progress Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(13.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(DubColors.GlassCard)
                .border(1.dp, DubColors.BorderSoft, RoundedCornerShape(99.dp))
        ) {
            val fillBrush = when {
                isDone -> Brush.horizontalGradient(listOf(DubColors.Emerald, Color(0xFF34D399)))
                isPaused -> Brush.horizontalGradient(listOf(DubColors.CyanNeon, Color(0xFF818CF8)))
                else -> Brush.linearGradient(
                    colors = listOf(DubColors.RoseNeon, DubColors.OrangeGlow, DubColors.CyanNeon, DubColors.RoseNeon),
                    start = Offset(shimmerOffset - 300f, 0f),
                    end = Offset(shimmerOffset + 300f, 0f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(99.dp))
                    .background(fillBrush)
            )
        }

        if (isRunning || isPaused) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = if (isPaused) onResume else onPause,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, DubColors.CyanNeon)
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = DubColors.CyanNeon,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPaused) (if (en) "Resume" else "जारी रखें") else (if (en) "Pause" else "रोकें"),
                        color = DubColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, DubColors.RoseNeon)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = DubColors.RoseNeon,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (en) "Cancel" else "रद्द करें",
                        color = DubColors.RoseNeon,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    en: Boolean,
    engineState: EngineInitState,
    onToggleLang: () -> Unit
) {
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(DubColors.RoseNeon, DubColors.OrangeGlow))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "DubStream Studio",
                        color = DubColors.TextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val dotColor = when (engineState) {
                            EngineInitState.Ready -> DubColors.Emerald
                            EngineInitState.Loading -> DubColors.CyanNeon
                            is EngineInitState.Error -> DubColors.RoseNeon
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        val statusText = when (engineState) {
                            EngineInitState.Loading -> if (en) "Starting yt-dlp + FFmpeg..." else "इंजन शुरू हो रहा है..."
                            EngineInitState.Ready -> if (en) "Ready • Multi-Language Downloader" else "तैयार • मल्टी-लैंग्वेज डाउनलोडर"
                            is EngineInitState.Error -> engineState.message
                        }
                        Text(
                            text = statusText,
                            color = DubColors.TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onToggleLang,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, DubColors.BorderBright)
            ) {
                Text(if (en) "हिन्दी" else "EN", color = DubColors.TextPrimary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = DubColors.GlassSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, DubColors.BorderSoft)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun NeonButton(
    text: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = DubColors.RoseNeon,
            contentColor = Color.White,
            disabledContainerColor = DubColors.RoseNeon.copy(alpha = 0.35f)
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun GlowChip(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = CircleShape,
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) DubColors.CyanNeon.copy(alpha = 0.18f) else DubColors.GlassCard,
        border = BorderStroke(1.dp, if (selected) DubColors.CyanNeon else DubColors.BorderSoft)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else DubColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun LanguageRow(
    track: AudioTrackInfo,
    selected: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(if (selected) DubColors.RoseNeon.copy(alpha = 0.14f) else DubColors.GlassCard)
            .border(
                1.dp,
                if (selected) DubColors.RoseNeon else DubColors.BorderSoft,
                RoundedCornerShape(13.dp)
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = selected,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = DubColors.RoseNeon,
                uncheckedColor = DubColors.TextMuted
            )
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(track.displayName, color = DubColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        append(track.langCode)
                        track.abr?.let { append(" • ${it}k ${track.ext}") }
                    },
                    color = DubColors.TextMuted,
                    fontSize = 11.sp
                )
                if (track.isOriginal) GlowChip("Original", DubColors.CyanNeon)
                else if (track.isDubbed) GlowChip("Dubbed", DubColors.Emerald)
            }
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, null, tint = DubColors.RoseNeon, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SavedFileRow(
    item: SavedMediaItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = DubColors.GlassCard,
        border = BorderStroke(1.dp, DubColors.BorderSoft)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, color = DubColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatBytes(item.sizeBytes), color = DubColors.TextMuted, fontSize = 11.sp)
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.Rounded.PlayArrow, "Play", tint = DubColors.Emerald)
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, "Share", tint = DubColors.CyanNeon)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = DubColors.RoseNeon)
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0x28EF4444),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0x70EF4444))
    ) {
        Text(message, color = Color(0xFFFECACA), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
    }
}

private fun openMediaFile(context: Context, item: SavedMediaItem) {
    val file = File(item.path)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val mime = when (file.extension.lowercase(Locale.ROOT)) {
        "mp4" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "m4a" -> "audio/mp4"
        else -> "*/*"
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Open with")) }
}

private fun shareMediaFile(context: Context, item: SavedMediaItem) {
    val file = File(item.path)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "*/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share media")) }
}

private fun formatDuration(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatBytes(bytes: Long): String {
    val units = arrayOf("B", "KB", "MB", "GB")
    var idx = 0
    var v = bytes.toDouble()
    while (v >= 1024.0 && idx < units.lastIndex) {
        v /= 1024.0
        idx += 1
    }
    return if (idx == 0) "${v.toInt()} B" else String.format(Locale.US, "%.1f %s", v, units[idx])
}
