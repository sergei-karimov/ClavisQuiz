package com.clavisquiz.android

import android.app.Application
import com.clavisquiz.data.DatabaseDriverFactory
import com.clavisquiz.data.HistoryRepository
import com.clavisquiz.data.SessionResult
import com.clavisquiz.deck.DeckParseResult
import com.clavisquiz.deck.DeckParser
import com.clavisquiz.model.Question

class ClavisQuizApplication : Application() {
    lateinit var historyRepository: HistoryRepository
        private set

    var deck: List<Question> = emptyList()
        private set

    var deckLoadError: String? = null
        private set

    /**
     * Single-slot transient cache for the most recently completed session's result when it
     * could not be written to history. Set by the Question route right before navigating to
     * Results with [com.clavisquiz.android.navigation.Routes.UNSAVED_SESSION_ID], and read once
     * by the Results route composable. Not persisted; lost on process death, which is acceptable
     * since it only backs a best-effort "show the score anyway" fallback.
     */
    var lastInMemoryResult: SessionResult? = null

    override fun onCreate() {
        super.onCreate()

        val deckJson = assets.open("deck.json").bufferedReader().use { it.readText() }
        when (val result = DeckParser.parse(deckJson)) {
            is DeckParseResult.Success -> deck = result.questions
            is DeckParseResult.Failure -> deckLoadError = result.reason
        }

        historyRepository = HistoryRepository(DatabaseDriverFactory(this, "clavisquiz.db"))
    }
}
