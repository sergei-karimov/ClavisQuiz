package com.clavisquiz.android.ui.history

import androidx.lifecycle.ViewModel
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionHistoryEntry

class HistoryViewModel(historyRepository: HistoryRepository) : ViewModel() {
    val sessions: List<SessionHistoryEntry> = historyRepository.getSessionHistory()
}
