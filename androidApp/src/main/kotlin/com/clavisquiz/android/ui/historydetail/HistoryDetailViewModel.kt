package com.clavisquiz.android.ui.historydetail

import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.MissedAnswer
import com.clavisquiz.data.SessionHistoryEntry

class HistoryDetailViewModel(
    sessionId: Long,
    historyRepository: HistoryRepository,
) : ViewModel() {
    val summary: SessionHistoryEntry? = historyRepository.getSessionHistory().find { it.id == sessionId }
    val missed: List<MissedAnswer> = historyRepository.getMissedQuestions(sessionId)
}
