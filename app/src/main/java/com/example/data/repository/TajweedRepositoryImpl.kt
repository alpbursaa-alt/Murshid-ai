package com.example.data.repository

import com.example.data.local.dao.ProgressDao
import com.example.data.local.entity.TajweedProgressEntity
import com.example.domain.model.TajweedTopic
import com.example.domain.repository.TajweedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TajweedRepositoryImpl(
    private val progressDao: ProgressDao
) : TajweedRepository {

    override fun observeTopics(): Flow<List<TajweedTopic>> =
        progressDao.observeTajweedProgress().map { rows ->
            val progressMap = rows.associateBy { it.topicId }
            TajweedCurriculumDataSource.allTopics.map { topic ->
                val progress = progressMap[topic.id]
                topic.copy(
                    isCompleted = progress?.isCompleted ?: false,
                    lastStudiedAtMillis = progress?.lastStudiedAtMillis,
                    quizBestScore = progress?.quizBestScore ?: 0,
                    quizTotalQuestions = progress?.quizTotalQuestions ?: 0,
                    repetitionsCompleted = progress?.repetitionsCompleted ?: 0
                )
            }
        }

    override fun observeTopic(topicId: String): Flow<TajweedTopic?> =
        observeTopics().map { list -> list.firstOrNull { it.id == topicId } }

    override suspend fun setTopicCompleted(topicId: String, completed: Boolean) =
        withContext(Dispatchers.IO) {
            val existing = progressDao.getTajweedProgressById(topicId)
            progressDao.upsertTajweedProgress(
                TajweedProgressEntity(
                    topicId = topicId,
                    isCompleted = completed,
                    lastStudiedAtMillis = System.currentTimeMillis(),
                    quizBestScore = existing?.quizBestScore ?: 0,
                    quizTotalQuestions = existing?.quizTotalQuestions ?: 0,
                    repetitionsCompleted = existing?.repetitionsCompleted ?: 0
                )
            )
        }

    override suspend fun recordQuizScore(topicId: String, score: Int, totalQuestions: Int) =
        withContext(Dispatchers.IO) {
            val existing = progressDao.getTajweedProgressById(topicId)
            val best = maxOf(existing?.quizBestScore ?: 0, score)
            val passed = totalQuestions > 0 && score >= ((totalQuestions + 1) / 2)
            progressDao.upsertTajweedProgress(
                TajweedProgressEntity(
                    topicId = topicId,
                    isCompleted = (existing?.isCompleted == true) || passed,
                    lastStudiedAtMillis = System.currentTimeMillis(),
                    quizBestScore = best,
                    quizTotalQuestions = totalQuestions,
                    repetitionsCompleted = existing?.repetitionsCompleted ?: 0
                )
            )
        }

    override suspend fun incrementRepetitionCount(topicId: String) =
        withContext(Dispatchers.IO) {
            val existing = progressDao.getTajweedProgressById(topicId)
            progressDao.upsertTajweedProgress(
                TajweedProgressEntity(
                    topicId = topicId,
                    isCompleted = existing?.isCompleted ?: false,
                    lastStudiedAtMillis = System.currentTimeMillis(),
                    quizBestScore = existing?.quizBestScore ?: 0,
                    quizTotalQuestions = existing?.quizTotalQuestions ?: 0,
                    repetitionsCompleted = (existing?.repetitionsCompleted ?: 0) + 1
                )
            )
        }
}
