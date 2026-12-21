package com.example.domain.repository

import com.example.domain.model.TajweedTopic
import kotlinx.coroutines.flow.Flow

interface TajweedRepository {
    fun observeTopics(): Flow<List<TajweedTopic>>
    fun observeTopic(topicId: String): Flow<TajweedTopic?>
    suspend fun setTopicCompleted(topicId: String, completed: Boolean)
    suspend fun recordQuizScore(topicId: String, score: Int, totalQuestions: Int)
    suspend fun incrementRepetitionCount(topicId: String)
}
