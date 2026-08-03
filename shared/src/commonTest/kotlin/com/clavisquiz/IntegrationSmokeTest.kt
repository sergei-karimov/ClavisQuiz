package com.clavisquiz

import com.clavisquiz.data.DatabaseDriverFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionResult
import com.clavisquiz.deck.DeckParseResult
import com.clavisquiz.deck.DeckParser
import com.clavisquiz.engine.AnswerMatcher
import com.clavisquiz.engine.QuizSessionFactory
import com.clavisquiz.model.QuestionMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IntegrationSmokeTest {
    private val sampleDeckJson = """
        {
          "deck": [
            {"id": "q1", "question": "ubiquitous?", "answers": ["rare", "present everywhere", "hidden", "temporary"], "correctIndex": 1},
            {"id": "q2", "question": "arbitrary?", "answers": ["planned", "based on random choice", "urgent", "final"], "correctIndex": 1},
            {"id": "q3", "question": "candid?", "answers": ["honest", "hidden", "slow", "loud"], "correctIndex": 0},
            {"id": "q4", "question": "diligent?", "answers": ["lazy", "careful and hard-working", "angry", "shy"], "correctIndex": 1},
            {"id": "q5", "question": "eloquent?", "answers": ["fluent and persuasive", "confused", "quiet", "brief"], "correctIndex": 0},
            {"id": "q6", "question": "frugal?", "answers": ["wasteful", "careful with money", "generous", "wealthy"], "correctIndex": 1},
            {"id": "q7", "question": "gregarious?", "answers": ["sociable", "shy", "angry", "tired"], "correctIndex": 0},
            {"id": "q8", "question": "hostile?", "answers": ["friendly", "unfriendly", "neutral", "curious"], "correctIndex": 1},
            {"id": "q9", "question": "immense?", "answers": ["tiny", "huge", "average", "brief"], "correctIndex": 1},
            {"id": "q10", "question": "jubilant?", "answers": ["sad", "joyful", "tired", "angry"], "correctIndex": 1}
          ]
        }
    """.trimIndent()

    @Test
    fun fullFlowFromDeckToHistory() {
        val parsed = DeckParser.parse(sampleDeckJson)
        assertTrue(parsed is DeckParseResult.Success)
        val deck = (parsed as DeckParseResult.Success).questions
        assertEquals(10, deck.size)

        val session = QuizSessionFactory.create(deck, sessionLength = 10, random = Random(42))
        assertEquals(10, session.questions.size)
        val manualCount = session.questions.count { it.mode == QuestionMode.MANUAL_ENTRY }
        assertTrue(manualCount in 3..7)

        var correctCount = 0
        val missed = mutableListOf<MissedAnswer>()
        for (sq in session.questions) {
            val correctText = sq.question.answers[sq.question.correctIndex]
            val isCorrect = when (sq.mode) {
                QuestionMode.MULTIPLE_CHOICE -> true
                QuestionMode.MANUAL_ENTRY -> AnswerMatcher.isCorrect("  $correctText.  ", correctText)
            }
            if (isCorrect) {
                correctCount++
            } else {
                missed.add(MissedAnswer(sq.question.id, sq.question.text, "wrong answer", correctText))
            }
        }
        assertEquals(10, correctCount)

        val repo = HistoryRepository(DatabaseDriverFactory(":memory:"))
        val sessionId = repo.recordSession(
            SessionResult(
                completedAt = 1_700_000_000_000,
                totalQuestions = session.questions.size,
                correctCount = correctCount,
                missed = missed,
            )
        )

        val history = repo.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(10, history[0].correctCount)
        assertEquals(0, repo.getMissedQuestions(sessionId).size)
    }
}
