package com.example.data.remote

import retrofit2.http.GET
import retrofit2.http.Path

interface AlQuranApiService {
    @GET("v1/surah")
    suspend fun getSurahList(): SurahListResponseDto

    /**
     * Fetches authentic Uthmani script Arabic text, Türkiye Diyanet Vakfı (per-ayah, non-merged)
     * Turkish translation, and Mishary Alafasy ayah-by-ayah reference recitation audio in a single call.
     */
    @GET("v1/surah/{surahNumber}/editions/quran-uthmani,tr.vakfi,ar.alafasy")
    suspend fun getSurahWithEditions(
        @Path("surahNumber") surahNumber: Int
    ): SurahEditionsResponseDto
}
