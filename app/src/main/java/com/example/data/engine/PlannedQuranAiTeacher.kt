package com.example.data.engine

import com.example.domain.engine.QuranAiTeacher
import com.example.domain.engine.TeacherCapabilityStatus
import com.example.domain.engine.TeacherExplanationRequest
import com.example.domain.engine.TeacherExplanationResult

/**
 * Explicit placeholder implementation adhering to project integrity rules:
 * Never invents fake AI recitation errors, scores, or Tajweed assessments.
 */
class PlannedQuranAiTeacher : QuranAiTeacher {
    override val status: TeacherCapabilityStatus = TeacherCapabilityStatus.Planned(
        messageTr = "Yapay zeka hoca açıklamaları planlanan aşamadadır. Doğrulanmış bir kıraat ve tecvid analiz motoru bağlandığında aktif edilecektir."
    )

    override suspend fun requestExplanation(request: TeacherExplanationRequest): TeacherExplanationResult {
        return TeacherExplanationResult.PlannedNotice(
            titleTr = "Planlanan Özellik — AI Hoca Değerlendirmesi",
            explanationTr = "Seçili ayet (${request.surahNumber}. sure, ${request.ayahNumber}. ayet) için gerçek ve doğrulanmış bir yapay zeka tecvid/mahreç motoru henüz bağlı değildir. Yanıltıcı geri bildirim vermemek adına sahte hata raporu üretilmez. Referans tilaveti dinleyebilir ve Tecvid Akademisi derslerinden faydalanabilirsiniz."
        )
    }
}
