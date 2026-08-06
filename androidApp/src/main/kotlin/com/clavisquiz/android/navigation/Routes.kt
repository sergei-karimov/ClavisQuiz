package com.clavisquiz.android.navigation

object Routes {
    const val HOME = "home"
    const val LOAD_ERROR = "loadError"
    const val HISTORY = "history"
    const val QUESTION = "question/{sessionLength}"
    const val RESULTS = "results/{sessionId}/{sessionLength}"
    const val HISTORY_DETAIL = "historyDetail/{sessionId}"

    /**
     * Sentinel sessionId used for the Results route when the just-completed session could not
     * be persisted to history (e.g. a SQLDelight write failure). In that case there is no
     * database row to look up, so the Results screen is shown from an in-memory fallback instead.
     */
    const val UNSAVED_SESSION_ID = -1L

    fun question(sessionLength: Int) = "question/$sessionLength"
    fun results(sessionId: Long, sessionLength: Int) = "results/$sessionId/$sessionLength"
    fun historyDetail(sessionId: Long) = "historyDetail/$sessionId"
}
