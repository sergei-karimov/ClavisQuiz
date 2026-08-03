package com.clavisquiz.data

import com.clavisquiz.db.ClavisQuizDatabase

data class MissedAnswer(
    val questionId: String,
    val questionText: String,
    val userAnswer: String,
    val correctAnswer: String,
)

data class SessionResult(
    val completedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
    val missed: List<MissedAnswer>,
)

data class SessionHistoryEntry(
    val id: Long,
    val completedAt: Long,
    val totalQuestions: Int,
    val correctCount: Int,
)

class HistoryRepository(driverFactory: DatabaseDriverFactory) {
    private val database = ClavisQuizDatabase(driverFactory.createDriver())
    private val queries = database.clavisQuizQueries

    fun recordSession(result: SessionResult): Long {
        var sessionId = 0L
        queries.transaction {
            queries.insertSession(result.completedAt, result.totalQuestions.toLong(), result.correctCount.toLong())
            sessionId = queries.lastInsertRowId().executeAsOne()
            result.missed.forEach { missed ->
                queries.insertMissedQuestion(
                    sessionId,
                    missed.questionId,
                    missed.questionText,
                    missed.userAnswer,
                    missed.correctAnswer,
                )
            }
        }
        return sessionId
    }

    fun getSessionHistory(): List<SessionHistoryEntry> {
        return queries.selectAllSessions().executeAsList().map {
            SessionHistoryEntry(it.id, it.completedAt, it.totalQuestions.toInt(), it.correctCount.toInt())
        }
    }

    fun getMissedQuestions(sessionId: Long): List<MissedAnswer> {
        return queries.selectMissedQuestionsForSession(sessionId).executeAsList().map {
            MissedAnswer(it.questionId, it.questionText, it.userAnswer, it.correctAnswer)
        }
    }
}
