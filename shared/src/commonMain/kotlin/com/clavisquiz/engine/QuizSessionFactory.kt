package com.clavisquiz.engine

import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode
import com.clavisquiz.model.QuizSession
import com.clavisquiz.model.SessionQuestion
import kotlin.random.Random

object QuizSessionFactory {
    const val MIN_MULTIPLE_CHOICE_BLOCK = 3
    const val MAX_MULTIPLE_CHOICE_BLOCK = 7

    fun create(deck: List<Question>, sessionLength: Int, random: Random = Random.Default): QuizSession {
        require(deck.isNotEmpty()) { "Deck must not be empty" }
        val length = sessionLength.coerceAtMost(deck.size)
        val sampled = deck.shuffled(random).take(length)
        val modes = generateModes(length, random)

        val sessionQuestions = sampled.mapIndexed { index, question ->
            if (modes[index] == QuestionMode.MANUAL_ENTRY) {
                SessionQuestion(question = question, mode = QuestionMode.MANUAL_ENTRY)
            } else {
                val order = question.answers.indices.shuffled(random)
                SessionQuestion(
                    question = question,
                    mode = QuestionMode.MULTIPLE_CHOICE,
                    shuffledAnswers = order.map { question.answers[it] },
                    correctShuffledIndex = order.indexOf(question.correctIndex),
                )
            }
        }
        return QuizSession(sessionQuestions)
    }

    /**
     * Builds a repeating pattern of a random-each-time block of [MIN_MULTIPLE_CHOICE_BLOCK]..[MAX_MULTIPLE_CHOICE_BLOCK]
     * multiple-choice questions followed by exactly one manual-entry question, until [length] modes are produced.
     * If the final block would exceed the remaining slots, it is truncated to multiple-choice with no manual entry.
     */
    internal fun generateModes(length: Int, random: Random): List<QuestionMode> {
        val modes = mutableListOf<QuestionMode>()
        while (modes.size < length) {
            val blockSize = random.nextInt(MIN_MULTIPLE_CHOICE_BLOCK, MAX_MULTIPLE_CHOICE_BLOCK + 1)
            val remaining = length - modes.size
            repeat(minOf(blockSize, remaining)) { modes.add(QuestionMode.MULTIPLE_CHOICE) }
            if (modes.size < length) {
                modes.add(QuestionMode.MANUAL_ENTRY)
            }
        }
        return modes
    }
}
