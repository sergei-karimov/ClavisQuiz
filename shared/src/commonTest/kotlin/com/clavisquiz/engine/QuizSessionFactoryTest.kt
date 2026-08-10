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

    /** Returns fixed block sizes in order (cycling) for QuizSessionFactory's block-size draws, ignoring [from]/[until]. */
    private class FixedBlockSizeRandom(private val blockSizes: List<Int>) : Random() {
        private var index = 0
        override fun nextBits(bitCount: Int): Int = Random.Default.nextBits(bitCount)
        override fun nextInt(from: Int, until: Int): Int = blockSizes[index++ % blockSizes.size]
    }

    @Test
    fun sessionAlwaysStartsWithMultipleChoice() {
        repeat(20) { seed ->
            val session = QuizSessionFactory.create(sampleDeck(20), sessionLength = 10, random = Random(seed))
            assertEquals(
                QuestionMode.MULTIPLE_CHOICE,
                session.questions.first().mode,
                "session for seed $seed started with ${session.questions.first().mode}",
            )
        }
    }

    @Test
    fun exactlyOneManualEntryFollowsEachFullBlockOfMultipleChoiceQuestions() {
        // Blocks: MC x3, manual, MC x4, manual, then only 1 slot remains -> truncated to MC x1, no manual.
        val modes = QuizSessionFactory.generateModes(length = 10, random = FixedBlockSizeRandom(listOf(3, 4)))
        assertEquals(
            listOf(
                QuestionMode.MULTIPLE_CHOICE, QuestionMode.MULTIPLE_CHOICE, QuestionMode.MULTIPLE_CHOICE,
                QuestionMode.MANUAL_ENTRY,
                QuestionMode.MULTIPLE_CHOICE, QuestionMode.MULTIPLE_CHOICE, QuestionMode.MULTIPLE_CHOICE, QuestionMode.MULTIPLE_CHOICE,
                QuestionMode.MANUAL_ENTRY,
                QuestionMode.MULTIPLE_CHOICE,
            ),
            modes,
        )
    }

    @Test
    fun finalPartialBlockIsTruncatedWithoutAddingAManualEntry() {
        // Every block wants 7 MC, but length=10: block1 = 7 MC, manual, then only 2 slots remain -> truncated to 2 MC, no second manual.
        val modes = QuizSessionFactory.generateModes(length = 10, random = FixedBlockSizeRandom(listOf(7)))
        assertEquals(10, modes.size)
        assertEquals(QuestionMode.MANUAL_ENTRY, modes[7])
        assertEquals(listOf(QuestionMode.MULTIPLE_CHOICE, QuestionMode.MULTIPLE_CHOICE), modes.subList(8, 10))
    }

    @Test
    fun everyMultipleChoiceRunBeforeAManualEntryIsThreeToSevenLong() {
        repeat(30) { seed ->
            val session = QuizSessionFactory.create(sampleDeck(30), sessionLength = 20, random = Random(seed))
            val modes = session.questions.map { it.mode }
            var runLength = 0
            for ((i, mode) in modes.withIndex()) {
                if (mode == QuestionMode.MULTIPLE_CHOICE) {
                    runLength++
                } else {
                    assertTrue(runLength in 3..7, "run before manual entry at index $i was $runLength for seed $seed")
                    runLength = 0
                }
            }
            // A trailing run (session end without a following manual entry) is a truncated block and may be shorter than 3.
            assertTrue(runLength in 0..7, "trailing run was $runLength for seed $seed")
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
