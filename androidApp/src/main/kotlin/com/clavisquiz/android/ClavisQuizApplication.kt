package com.clavisquiz.android

import android.app.Application
import com.clavisquiz.data.DatabaseDriverFactory
import com.clavisquiz.data.HistoryRepository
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
