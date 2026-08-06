package com.clavisquiz.android.ui.results

import androidx.lifecycle.ViewModel
import com.clavisquiz.android.navigation.Routes
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionHistoryEntry
import com.clavisquiz.data.SessionResult

class ResultsViewModel(
    sessionId: Long,
    historyRepository: HistoryRepository,
    inMemoryResult: SessionResult? = null,
) : ViewModel() {
    // If the session couldn't be persisted (sessionId == UNSAVED_SESSION_ID), there is no
    // database row to look up: build the summary from the in-memory result computed by
    // QuestionViewModel instead of hitting the database at all.
    val summary: SessionHistoryEntry?
    val missed: List<MissedAnswer>

    init {
        if (sessionId == Routes.UNSAVED_SESSION_ID && inMemoryResult != null) {
            summary = SessionHistoryEntry(
                id = Routes.UNSAVED_SESSION_ID,
                completedAt = inMemoryResult.completedAt,
                totalQuestions = inMemoryResult.totalQuestions,
                correctCount = inMemoryResult.correctCount,
            )
            missed = inMemoryResult.missed
        } else {
            summary = historyRepository.getSessionHistory().find { it.id == sessionId }
            missed = historyRepository.getMissedQuestions(sessionId)
        }
    }
}
