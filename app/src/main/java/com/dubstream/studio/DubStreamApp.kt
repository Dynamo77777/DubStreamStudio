package com.dubstream.studio

import android.app.Application
import com.yausername.youtubedl_android.Aria2c
import com.yausername.youtubedl_android.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface EngineInitState {
    data object Loading : EngineInitState
    data object Ready : EngineInitState
    data class Error(val message: String) : EngineInitState
}

class DubStreamApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _initState = MutableStateFlow<EngineInitState>(EngineInitState.Loading)
    val initState: StateFlow<EngineInitState> = _initState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            try {
                YoutubeDL.getInstance().init(this@DubStreamApp)
                FFmpeg.getInstance().init(this@DubStreamApp)
                Aria2c.getInstance().init(this@DubStreamApp)
                _initState.value = EngineInitState.Ready
            } catch (e: Exception) {
                _initState.value = EngineInitState.Error(
                    e.message ?: "Failed to initialize standalone yt-dlp engine"
                )
            }
        }
    }
}
