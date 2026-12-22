package com.example.domain.engine

import kotlinx.coroutines.flow.StateFlow

sealed class AudioPlaybackState {
    data object Idle : AudioPlaybackState()
    data class Loading(val ayahGlobalNumber: Int) : AudioPlaybackState()
    data class Playing(val ayahGlobalNumber: Int, val surahNumber: Int, val ayahNumber: Int) : AudioPlaybackState()
    data class Paused(val ayahGlobalNumber: Int, val surahNumber: Int, val ayahNumber: Int) : AudioPlaybackState()
    data class Error(val messageTr: String) : AudioPlaybackState()
}

interface ReferenceAudioPlayer {
    val playbackState: StateFlow<AudioPlaybackState>
    fun playAyah(ayahGlobalNumber: Int, surahNumber: Int, ayahNumber: Int, url: String)
    fun pause()
    fun resume()
    fun stop()
    fun release()
    fun setPlaybackSpeed(speed: Float) = Unit
    fun setOnAyahCompletedListener(listener: ((surahNumber: Int, ayahNumber: Int) -> Unit)?) = Unit
}
