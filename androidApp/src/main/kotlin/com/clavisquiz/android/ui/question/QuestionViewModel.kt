package com.clavisquiz.android.ui.question

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.clavisquiz.android.navigation.Routes
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionResult
import com.clavisquiz.engine.AnswerMatcher
import com.clavisquiz.engine.QuizSessionFactory
import com.clavisquiz.model.Question
import com.clavisquiz.model.SessionQuestion

sealed class AnswerFeedback {
    data object None : AnswerFeedback()
    data class Shown(val wasCorrect: Boolean, val correctAnswerText: String) : AnswerFeedback()
}

class QuestionViewModel(
    deck: List<Question>,
    sessionLength: Int,
    private val historyRepository: HistoryRepository,
) : ViewModel() {
    private val session = QuizSessionFactory.create(deck, sessionLength)
    private val missed = mutableListOf<MissedAnswer>()
    private var correctCount = 0

    var currentIndex by mutableStateOf(0)
        private set

    var feedback by mutableStateOf<AnswerFeedback>(AnswerFeedback.None)
        private set

    var completedSessionId by mutableStateOf<Long?>(null)
        private set

    /**
     * Populated only when persisting the finished session to history fails. Holds the score and
     * missed-question data computed in-memory so Results can still be shown without a database
     * row to read back. Paired with [completedSessionId] == [Routes.UNSAVED_SESSION_ID].
     */
    var inMemoryFallback by mutableStateOf<SessionResult?>(null)
        private set

    val totalQuestions: Int = session.questions.size

    val currentQuestion: SessionQuestion
        get() = session.questions[currentIndex]

    fun submitMultipleChoice(selectedIndex: Int) {
        if (feedback != AnswerFeedback.None) return
        val question = currentQuestion
        val shuffledAnswers = question.shuffledAnswers!!
        val correctShuffledIndex = question.correctShuffledIndex!!
        val correctText = shuffledAnswers[correctShuffledIndex]
        val wasCorrect = selectedIndex == correctShuffledIndex
        recordAnswer(wasCorrect, correctText, userAnswer = shuffledAnswers[selectedIndex])
    }

    fun submitManualEntry(text: String) {
        if (feedback != AnswerFeedback.None) return
        val question = currentQuestion
        val correctText = question.question.answers[question.question.correctIndex]
        val wasCorrect = AnswerMatcher.isCorrect(text, correctText)
        recordAnswer(wasCorrect, correctText, userAnswer = text)
    }

    private fun recordAnswer(wasCorrect: Boolean, correctText: String, userAnswer: String) {
        val question = currentQuestion
        if (wasCorrect) {
            correctCount++
        } else {
            missed.add(
                MissedAnswer(
                    questionId = question.question.id,
                    questionText = question.question.text,
                    userAnswer = userAnswer,
                    correctAnswer = correctText,
                )
            )
        }
        feedback = AnswerFeedback.Shown(wasCorrect, correctText)
    }

    fun advance() {
        feedback = AnswerFeedback.None
        if (currentIndex < session.questions.lastIndex) {
            currentIndex++
        } else {
            val result = SessionResult(
                completedAt = System.currentTimeMillis(),
                totalQuestions = totalQuestions,
                correctCount = correctCount,
                missed = missed,
            )
            completedSessionId = try {
                historyRepository.recordSession(result)
            } catch (e: Exception) {
                // Persistence failures must not crash the app: the session still completes and
                // shows Results from the in-memory result; the failure is logged and swallowed.
                Log.e("QuestionViewModel", "Failed to record session", e)
                inMemoryFallback = result
                Routes.UNSAVED_SESSION_ID
            }
        }
    }
}
