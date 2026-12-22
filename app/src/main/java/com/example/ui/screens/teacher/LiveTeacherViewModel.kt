package com.example.ui.screens.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.engine.FastConformerModelState
import com.example.data.engine.WhisperModelState
import com.example.domain.engine.AudioPlaybackState
import com.example.domain.engine.ReferenceAudioPlayer
import com.example.domain.model.LiveRecitationSessionSnapshot
import com.example.domain.model.RecitationCaptureMode
import com.example.domain.model.RecitationFinding
import com.example.domain.model.RecitationSessionState
import com.example.domain.repository.LiveRecitationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LiveTeacherViewModel(
    private val liveRecitationRepository: LiveRecitationRepository,
    private val referenceAudioPlayer: ReferenceAudioPlayer
) : ViewModel() {

    val session: StateFlow<LiveRecitationSessionSnapshot> = liveRecitationRepository.session
    val whisperModelState: StateFlow<WhisperModelState> = liveRecitationRepository.whisperModelState
    val fastConformerModelState: StateFlow<FastConformerModelState> = liveRecitationRepository.fastConformerModelState
    val playbackState: StateFlow<AudioPlaybackState> = referenceAudioPlayer.playbackState

    private val _noticeMessageTr = MutableStateFlow<String?>(null)
    val noticeMessageTr: StateFlow<String?> = _noticeMessageTr.asStateFlow()

    fun downloadWhisperModel() {
        liveRecitationRepository.downloadWhisperModel()
    }

    fun cancelWhisperModelDownload() {
        liveRecitationRepository.cancelWhisperModelDownload()
    }

    fun deleteWhisperModel() {
        liveRecitationRepository.deleteWhisperModel()
        _noticeMessageTr.value = "Whisper Kur’an modeli cihazdan silindi."
    }

    fun downloadFastConformerModel() {
        liveRecitationRepository.downloadFastConformerModel()
    }

    fun cancelFastConformerModelDownload() {
        liveRecitationRepository.cancelFastConformerModelDownload()
    }

    fun deleteFastConformerModel() {
        liveRecitationRepository.deleteFastConformerModel()
        _noticeMessageTr.value = "Tilawi FastConformer modeli cihazdan silindi."
    }

    fun downloadBothModels() {
        liveRecitationRepository.downloadBothModels()
    }

    init {
        viewModelScope.launch {
            liveRecitationRepository.refreshAvailableSurahs()
            liveRecitationRepository.loadSurahRange(surahNumber = 1, startAyah = 1, endAyah = 7)
        }
    }

    fun selectSurah(surahNumber: Int) {
        referenceAudioPlayer.stop()
        liveRecitationRepository.stopSession(logPracticeIfEligible = false)
        viewModelScope.launch {
            liveRecitationRepository.loadSurahRange(surahNumber = surahNumber, startAyah = 1, endAyah = null)
        }
    }

    fun selectAyahRange(startAyah: Int, endAyah: Int) {
        referenceAudioPlayer.stop()
        liveRecitationRepository.stopSession(logPracticeIfEligible = false)
        val surahNo = session.value.surahNumber
        viewModelScope.launch {
            liveRecitationRepository.loadSurahRange(surahNumber = surahNo, startAyah = startAyah, endAyah = endAyah)
        }
    }

    fun setCaptureMode(mode: RecitationCaptureMode) {
        referenceAudioPlayer.stop()
        liveRecitationRepository.setCaptureMode(mode)
    }

    fun startSession() {
        referenceAudioPlayer.stop()
        liveRecitationRepository.startSession()
    }

    fun pauseSession() {
        liveRecitationRepository.pauseSession()
    }

    fun resumeSession() {
        referenceAudioPlayer.stop()
        liveRecitationRepository.resumeSession()
    }

    fun submitAyahRecording() {
        referenceAudioPlayer.stop()
        liveRecitationRepository.submitAyahRecording()
    }

    fun stopSession() {
        liveRecitationRepository.stopSession(logPracticeIfEligible = true)
    }

    fun retryLastSegment() {
        referenceAudioPlayer.stop()
        liveRecitationRepository.retryLastFailedSegment()
    }

    fun stopCaptureOnLeave() {
        val state = session.value.sessionState
        if (state.isActiveCapture || state == RecitationSessionState.Paused) {
            liveRecitationRepository.stopSession(logPracticeIfEligible = true)
        }
    }

    fun selectAyah(ayahNumber: Int) {
        referenceAudioPlayer.stop()
        liveRecitationRepository.selectAyahInRange(ayahNumber)
    }

    fun nextAyah() {
        val snap = session.value
        val next = snap.selectedAyahs.getOrNull(snap.currentAyahIndex + 1) ?: return
        selectAyah(next.numberInSurah)
    }

    fun previousAyah() {
        val snap = session.value
        val prev = snap.selectedAyahs.getOrNull(snap.currentAyahIndex - 1) ?: return
        selectAyah(prev.numberInSurah)
    }

    fun repeatAyah(ayahNumber: Int) {
        referenceAudioPlayer.stop()
        liveRecitationRepository.startRepeatAyah(ayahNumber)
        val surahName = session.value.surahNameTr
        _noticeMessageTr.value = "$surahName $ayahNumber. ayet tekrar moduna alındı. Başlat'a basıp okuyabilirsiniz."
    }

    fun exitRepeatMode() {
        liveRecitationRepository.stopRepeatMode()
    }

    fun playReferenceAudio(surahNumber: Int? = null, ayahNumber: Int? = null) {
        val snap = session.value
        val targetSurah = surahNumber ?: snap.currentAyah?.surahNumber ?: return
        val targetAyah = ayahNumber ?: snap.currentAyah?.numberInSurah ?: return
        val ayahGlobal = snap.allAvailableAyahs
            .firstOrNull { it.surahNumber == targetSurah && it.numberInSurah == targetAyah }
            ?.globalNumber ?: (targetSurah * 1000 + targetAyah)

        viewModelScope.launch {
            val ref = liveRecitationRepository.resolveReferenceAudio(targetSurah, targetAyah)
            if (ref == null || ref.audioUri.isBlank()) {
                _noticeMessageTr.value = "Bu ayet için doğrulanmış referans ses bağlantısı bulunamadı."
                return@launch
            }
            referenceAudioPlayer.playAyah(
                ayahGlobalNumber = ayahGlobal,
                surahNumber = targetSurah,
                ayahNumber = targetAyah,
                url = ref.audioUri
            )
        }
    }

    fun stopReferenceAudio() {
        referenceAudioPlayer.stop()
    }

    fun askTeacherGuidance(questionTr: String? = null, finding: RecitationFinding? = null) {
        liveRecitationRepository.requestTeacherGuidance(
            questionTr = questionTr,
            finding = finding
        )
    }

    fun clearNotice() {
        _noticeMessageTr.value = null
    }

    fun clearError() {
        liveRecitationRepository.clearError()
    }

    override fun onCleared() {
        super.onCleared()
        liveRecitationRepository.release()
        referenceAudioPlayer.stop()
    }
}
