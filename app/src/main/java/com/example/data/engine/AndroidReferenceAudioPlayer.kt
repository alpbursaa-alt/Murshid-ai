package com.example.data.engine

import android.media.AudioAttributes
import android.media.MediaPlayer
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.engine.ReferenceAudioPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidReferenceAudioPlayer : ReferenceAudioPlayer {

    private val _playbackState = MutableStateFlow<AudioPlaybackState>(AudioPlaybackState.Idle)
    override val playbackState: StateFlow<AudioPlaybackState> = _playbackState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var currentGlobalNumber: Int = -1
    private var currentSurahNumber: Int = -1
    private var currentAyahNumber: Int = -1

    override fun playAyah(ayahGlobalNumber: Int, surahNumber: Int, ayahNumber: Int, url: String) {
        if (url.isBlank()) {
            _playbackState.value = AudioPlaybackState.Error("Bu ayet için ses bağlantısı bulunamadı.")
            return
        }

        val current = _playbackState.value
        if (current is AudioPlaybackState.Playing && current.ayahGlobalNumber == ayahGlobalNumber) {
            pause()
            return
        }
        if (current is AudioPlaybackState.Paused && current.ayahGlobalNumber == ayahGlobalNumber) {
            resume()
            return
        }

        releaseInternal()
        currentGlobalNumber = ayahGlobalNumber
        currentSurahNumber = surahNumber
        currentAyahNumber = ayahNumber
        _playbackState.value = AudioPlaybackState.Loading(ayahGlobalNumber)

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { mp ->
                    mp.start()
                    _playbackState.value = AudioPlaybackState.Playing(
                        ayahGlobalNumber = ayahGlobalNumber,
                        surahNumber = surahNumber,
                        ayahNumber = ayahNumber
                    )
                }
                setOnCompletionListener {
                    _playbackState.value = AudioPlaybackState.Idle
                }
                setOnErrorListener { _, _, _ ->
                    _playbackState.value = AudioPlaybackState.Error("Ses akışı oynatılamadı. İnternet bağlantınızı kontrol edin.")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            _playbackState.value = AudioPlaybackState.Error("Referans tilavet başlatılamadı.")
        }
    }

    override fun pause() {
        mediaPlayer?.let { mp ->
            if (mp.isPlaying) {
                mp.pause()
                _playbackState.value = AudioPlaybackState.Paused(
                    ayahGlobalNumber = currentGlobalNumber,
                    surahNumber = currentSurahNumber,
                    ayahNumber = currentAyahNumber
                )
            }
        }
    }

    override fun resume() {
        mediaPlayer?.let { mp ->
            mp.start()
            _playbackState.value = AudioPlaybackState.Playing(
                ayahGlobalNumber = currentGlobalNumber,
                surahNumber = currentSurahNumber,
                ayahNumber = currentAyahNumber
            )
        }
    }

    override fun stop() {
        releaseInternal()
        _playbackState.value = AudioPlaybackState.Idle
    }

    override fun release() {
        releaseInternal()
        _playbackState.value = AudioPlaybackState.Idle
    }

    private fun releaseInternal() {
        mediaPlayer?.let { mp ->
            runCatching {
                mp.setOnPreparedListener(null)
                mp.setOnCompletionListener(null)
                mp.setOnErrorListener(null)
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }
}
