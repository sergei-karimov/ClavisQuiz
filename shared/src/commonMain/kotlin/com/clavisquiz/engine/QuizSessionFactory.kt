package com.clavisquiz.engine

import com.clavisquiz.model.Question
import com.clavisquiz.model.QuestionMode
import com.clavisquiz.model.QuizSession
import com.clavisquiz.model.SessionQuestion
import kotlin.random.Random

object QuizSessionFactory {
    const val MIN_MANUAL_ENTRY = 3
    const val MAX_MANUAL_ENTRY = 7

    fun create(deck: List<Question>, sessionLength: Int, random: Random = Random.Default): QuizSession {
        require(deck.isNotEmpty()) { "Deck must not be empty" }
        val length = sessionLength.coerceAtMost(deck.size)
        val sampled = deck.shuffled(random).take(length)

        val manualCount = random.nextInt(MIN_MANUAL_ENTRY, MAX_MANUAL_ENTRY + 1).coerceAtMost(length)
        val manualIndices = sampled.indices.shuffled(random).take(manualCount).toSet()

        val sessionQuestions = sampled.mapIndexed { index, question ->
            if (index in manualIndices) {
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
}
