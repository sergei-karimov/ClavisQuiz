package com.clavisquiz.model

enum class QuestionMode { MULTIPLE_CHOICE, MANUAL_ENTRY }

data class SessionQuestion(
    val question: Question,
    val mode: QuestionMode,
    val shuffledAnswers: List<String>? = null,
    val correctShuffledIndex: Int? = null,
)
