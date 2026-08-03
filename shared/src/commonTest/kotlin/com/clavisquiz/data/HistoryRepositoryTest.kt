package com.clavisquiz.data

import kotlin.test.Test
import kotlin.test.assertEquals

class HistoryRepositoryTest {
    private fun newRepository() = HistoryRepository(DatabaseDriverFactory(":memory:"))

    @Test
    fun recordsSessionAndMissedQuestions() {
        val repo = newRepository()
        val result = SessionResult(
            completedAt = 1_700_000_000_000,
            totalQuestions = 10,
            correctCount = 8,
            missed = listOf(
                MissedAnswer("term_001", "ubiquitous?", "rare", "present everywhere"),
                MissedAnswer("term_002", "arbitrary?", "random", "based on random choice"),
            ),
        )

        val sessionId = repo.recordSession(result)

        val history = repo.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(10, history[0].totalQuestions)
        assertEquals(8, history[0].correctCount)

        val missed = repo.getMissedQuestions(sessionId)
        assertEquals(2, missed.size)
        assertEquals("term_001", missed[0].questionId)
    }

    @Test
    fun historyOrderedNewestFirst() {
        val repo = newRepository()
        repo.recordSession(SessionResult(1_000, 10, 5, emptyList()))
        repo.recordSession(SessionResult(2_000, 10, 7, emptyList()))

        val history = repo.getSessionHistory()
        assertEquals(2_000, history[0].completedAt)
        assertEquals(1_000, history[1].completedAt)
    }
}
