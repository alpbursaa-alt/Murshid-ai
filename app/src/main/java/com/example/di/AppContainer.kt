package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.engine.AndroidMicrophoneMonitor
import com.example.data.engine.AndroidReferenceAudioPlayer
import com.example.data.engine.AndroidStreamingAudioRecorder
import com.example.data.engine.FastConformerModelManager
import com.example.data.engine.FastConformerOnnxEngine
import com.example.data.engine.LocalTeacherGuidanceEngine
import com.example.data.engine.PlannedQuranAiTeacher
import com.example.data.engine.RoomReferenceRecitationProvider
import com.example.data.engine.WhisperModelManager
import com.example.data.engine.WhisperOnnxEngine
import com.example.data.importer.JsonQuranDatasetImporter
import com.example.data.local.MurshidDatabase
import com.example.data.local.MurshidDatabaseMigrations
import com.example.data.remote.AlQuranApiService
import com.example.data.repository.LearningProgressRepositoryImpl
import com.example.data.repository.LiveRecitationRepositoryImpl
import com.example.data.repository.MemorizationRepositoryImpl
import com.example.data.repository.QuranRepositoryImpl
import com.example.data.repository.SettingsRepositoryImpl
import com.example.data.repository.TajweedRepositoryImpl
import com.example.domain.engine.AudioAnalysisEngine
import com.example.domain.engine.QuranAiTeacher
import com.example.domain.engine.ReferenceAudioPlayer
import com.example.domain.engine.ReferenceRecitationProvider
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.repository.LearningProgressRepository
import com.example.domain.repository.LiveRecitationRepository
import com.example.domain.repository.MemorizationRepository
import com.example.domain.repository.QuranRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.repository.TajweedRepository
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: MurshidDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            MurshidDatabase::class.java,
            "murshid_ai.db"
        )
            .addMigrations(
                MurshidDatabaseMigrations.MIGRATION_1_2,
                MurshidDatabaseMigrations.MIGRATION_2_3,
                MurshidDatabaseMigrations.MIGRATION_3_4
            )
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder().build()
    }

    val alQuranApiService: AlQuranApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.alquran.cloud/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AlQuranApiService::class.java)
    }

    val quranDatasetImporter: JsonQuranDatasetImporter by lazy {
        JsonQuranDatasetImporter(appContext, database, moshi)
    }

    val quranRepository: QuranRepository by lazy {
        QuranRepositoryImpl(database.quranDao(), alQuranApiService, quranDatasetImporter)
    }

    val spacedRepetitionEngine: SpacedRepetitionEngine by lazy {
        SpacedRepetitionEngine()
    }

    val memorizationRepository: MemorizationRepository by lazy {
        MemorizationRepositoryImpl(database.memorizationDao(), spacedRepetitionEngine)
    }

    val learningProgressRepository: LearningProgressRepository by lazy {
        LearningProgressRepositoryImpl(database.progressDao(), database.memorizationDao())
    }

    val tajweedRepository: TajweedRepository by lazy {
        TajweedRepositoryImpl(database.progressDao())
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(appContext)
    }

    val audioAnalysisEngine: AudioAnalysisEngine by lazy {
        AndroidMicrophoneMonitor(appContext)
    }

    val quranAiTeacher: QuranAiTeacher by lazy {
        PlannedQuranAiTeacher()
    }

    val referenceAudioPlayer: ReferenceAudioPlayer by lazy {
        AndroidReferenceAudioPlayer()
    }

    val referenceRecitationProvider: ReferenceRecitationProvider by lazy {
        RoomReferenceRecitationProvider(database.quranDao(), settingsRepository)
    }

    val whisperModelManager: WhisperModelManager by lazy {
        WhisperModelManager(appContext)
    }

    val whisperOnnxEngine: WhisperOnnxEngine by lazy {
        WhisperOnnxEngine(whisperModelManager)
    }

    val fastConformerModelManager: FastConformerModelManager by lazy {
        FastConformerModelManager(appContext)
    }

    val fastConformerOnnxEngine: FastConformerOnnxEngine by lazy {
        FastConformerOnnxEngine(fastConformerModelManager)
    }

    val streamingAudioRecorder: AndroidStreamingAudioRecorder by lazy {
        AndroidStreamingAudioRecorder(appContext)
    }

    val liveRecitationRepository: LiveRecitationRepository by lazy {
        LiveRecitationRepositoryImpl(
            quranRepository = quranRepository,
            learningProgressRepository = learningProgressRepository,
            audioRecorder = streamingAudioRecorder,
            whisperModelManager = whisperModelManager,
            whisperOnnxEngine = whisperOnnxEngine,
            referenceRecitationProvider = referenceRecitationProvider,
            guidanceEngine = LocalTeacherGuidanceEngine(),
            fastConformerModelManager = fastConformerModelManager,
            fastConformerOnnxEngine = fastConformerOnnxEngine
        )
    }
}
