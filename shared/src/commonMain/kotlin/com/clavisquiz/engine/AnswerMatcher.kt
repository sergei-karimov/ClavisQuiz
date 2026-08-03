package com.clavisquiz.engine

object AnswerMatcher {
    private val edgeWhitespaceAndPunctuation =
        Regex("""^[\s.,!?;:"'—–…-]+|[\s.,!?;:"'—–…-]+$""")
    private val internalWhitespace = Regex("\\s+")

    fun normalize(text: String): String {
        val collapsed = text.trim().replace(internalWhitespace, " ")
        val stripped = collapsed.replace(edgeWhitespaceAndPunctuation, "")
        return stripped.lowercase()
    }

    fun isCorrect(userAnswer: String, correctAnswer: String): Boolean {
        val normalizedUser = normalize(userAnswer)
        if (normalizedUser.isEmpty()) return false
        return normalizedUser == normalize(correctAnswer)
    }
}
