package com.clavisquiz.model

data class Question(
    val id: String,
    val text: String,
    val answers: List<String>,
    val correctIndex: Int,
)
