package com.clavisquiz.engine

import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuizSessionFactoryTest {
    private fun sampleDeck(size: Int) = (1..size).map {
        Question(
            id = "q$it",
            text = "question $it",
            answers = listOf("a$it", "b$it", "c$it", "d$it"),
            correctIndex = 1,
        )
    }

    @Test
    fun sessionLengthIsCappedToDeckSize() {
        val session = QuizSessionFactory.create(sampleDeck(5), sessionLength = 20, random = Random(1))
        assertEquals(5, session.questions.size)
    }

    @Test
    fun sessionHasNoDuplicateQuestions() {
        val session = QuizSessionFactory.create(sampleDeck(15), sessionLength = 10, random = Random(2))
        val ids = session.questions.map { it.question.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun manualEntryCountIsWithinThreeToSeven() {
        repeat(20) { seed ->
            val session = QuizSessionFactory.create(sampleDeck(20), sessionLength = 10, random = Random(seed))
            val manualCount = session.questions.count { it.mode == QuestionMode.MANUAL_ENTRY }
            assertTrue(manualCount in 3..7, "manualCount was $manualCount for seed $seed")
        }
    }

    @Test
    fun multipleChoiceQuestionsHaveShuffledAnswersMappingToCorrectText() {
        val session = QuizSessionFactory.create(sampleDeck(10), sessionLength = 10, random = Random(3))
        for (sq in session.questions) {
            if (sq.mode == QuestionMode.MULTIPLE_CHOICE) {
                val shuffled = sq.shuffledAnswers!!
                val correctIndex = sq.correctShuffledIndex!!
                assertEquals(sq.question.answers[sq.question.correctIndex], shuffled[correctIndex])
            }
        }
    }

    @Test
    fun manualEntryQuestionsHaveNoShuffledAnswers() {
        val session = QuizSessionFactory.create(sampleDeck(10), sessionLength = 10, random = Random(4))
        for (sq in session.questions) {
            if (sq.mode == QuestionMode.MANUAL_ENTRY) {
                assertEquals(null, sq.shuffledAnswers)
                assertEquals(null, sq.correctShuffledIndex)
            }
        }
    }
}
