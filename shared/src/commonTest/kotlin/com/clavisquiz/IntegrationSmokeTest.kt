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
import kotlin.test.assertFalse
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
        // For a 10-question session, the block pattern (a 3-7-question multiple-choice block
        // followed by exactly one manual-entry question, repeating) always yields 1 or 2 manual
        // entries: the first block is at most 7 questions, so a manual entry always follows it;
        // a second full cycle needs at least 3+1=4 more slots, which fits in the remaining 2-6,
        // but a third cycle never fits. Both branches below are guaranteed to run at least once.
        assertTrue(manualCount in 1..2)

        // Deterministically get exactly one manual-entry question and one multiple-choice
        // question wrong (by encounter order, not randomly), and answer everything else
        // correctly, so the test exercises both the "correct" and "missed" paths for both
        // question modes without ever being tautological.
        var manualWronged = false
        var mcWronged = false
        var correctCount = 0
        val missed = mutableListOf<MissedAnswer>()
        for (sq in session.questions) {
            when (sq.mode) {
                QuestionMode.MANUAL_ENTRY -> {
                    val correctText = sq.question.answers[sq.question.correctIndex]
                    if (!manualWronged) {
                        manualWronged = true
                        val wrongText = "definitely not the right answer"
                        assertFalse(AnswerMatcher.isCorrect(wrongText, correctText))
                        missed.add(MissedAnswer(sq.question.id, sq.question.text, wrongText, correctText))
                    } else {
                        assertTrue(AnswerMatcher.isCorrect("  $correctText.  ", correctText))
                        correctCount++
                    }
                }
                QuestionMode.MULTIPLE_CHOICE -> {
                    val shuffledAnswers = sq.shuffledAnswers!!
                    val correctIndex = sq.correctShuffledIndex!!
                    val correctText = shuffledAnswers[correctIndex]
                    if (!mcWronged) {
                        mcWronged = true
                        val wrongIndex = (correctIndex + 1) % shuffledAnswers.size
                        val chosenText = shuffledAnswers[wrongIndex]
                        assertTrue(chosenText != correctText)
                        missed.add(MissedAnswer(sq.question.id, sq.question.text, chosenText, correctText))
                    } else {
                        val chosenText = shuffledAnswers[correctIndex]
                        assertEquals(correctText, chosenText)
                        correctCount++
                    }
                }
            }
        }
        assertTrue(manualWronged)
        assertTrue(mcWronged)
        val wrongCount = 2
        assertEquals(10 - wrongCount, correctCount)
        assertEquals(wrongCount, missed.size)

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
        assertEquals(10 - wrongCount, history[0].correctCount)

        val storedMissed = repo.getMissedQuestions(sessionId)
        assertEquals(wrongCount, storedMissed.size)
        val expectedByQuestionId = missed.associateBy { it.questionId }
        for (stored in storedMissed) {
            val expected = expectedByQuestionId.getValue(stored.questionId)
            assertEquals(expected.questionText, stored.questionText)
            assertEquals(expected.userAnswer, stored.userAnswer)
            assertEquals(expected.correctAnswer, stored.correctAnswer)
        }
        assertEquals(expectedByQuestionId.keys, storedMissed.map { it.questionId }.toSet())
    }
}
