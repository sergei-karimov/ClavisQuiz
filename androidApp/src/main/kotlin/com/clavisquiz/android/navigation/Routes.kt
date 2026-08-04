package com.clavisquiz.android.navigation

object Routes {
    const val HOME = "home"
    const val LOAD_ERROR = "loadError"
    const val HISTORY = "history"
    const val QUESTION = "question/{sessionLength}"
    const val RESULTS = "results/{sessionId}/{sessionLength}"
    const val HISTORY_DETAIL = "historyDetail/{sessionId}"

    fun question(sessionLength: Int) = "question/$sessionLength"
    fun results(sessionId: Long, sessionLength: Int) = "results/$sessionId/$sessionLength"
    fun historyDetail(sessionId: Long) = "historyDetail/$sessionId"
}
