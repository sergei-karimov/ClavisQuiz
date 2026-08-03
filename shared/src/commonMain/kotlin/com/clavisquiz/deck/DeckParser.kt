package com.clavisquiz.deck

import com.clavisquiz.model.Question
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class DeckFileDto(val deck: List<QuestionDto>)

@Serializable
private data class QuestionDto(
    val id: String,
    val question: String,
    val answers: List<String>,
    val correctIndex: Int,
)

sealed class DeckParseResult {
    data class Success(val questions: List<Question>) : DeckParseResult()
    data class Failure(val reason: String) : DeckParseResult()
}

object DeckParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(jsonText: String): DeckParseResult {
        val deckFile = try {
            json.decodeFromString(DeckFileDto.serializer(), jsonText)
        } catch (e: Exception) {
            return DeckParseResult.Failure("Invalid JSON: ${e.message}")
        }

        if (deckFile.deck.isEmpty()) {
            return DeckParseResult.Failure("Deck is empty")
        }

        val questions = mutableListOf<Question>()
        for ((index, dto) in deckFile.deck.withIndex()) {
            if (dto.id.isBlank()) {
                return DeckParseResult.Failure("Question at index $index has a blank id")
            }
            if (dto.question.isBlank()) {
                return DeckParseResult.Failure("Question '${dto.id}' has blank question text")
            }
            if (dto.answers.size != 4) {
                return DeckParseResult.Failure(
                    "Question '${dto.id}' must have exactly 4 answers, found ${dto.answers.size}"
                )
            }
            if (dto.answers.any { it.isBlank() }) {
                return DeckParseResult.Failure("Question '${dto.id}' has a blank answer")
            }
            if (dto.correctIndex !in dto.answers.indices) {
                return DeckParseResult.Failure(
                    "Question '${dto.id}' has correctIndex ${dto.correctIndex} out of range"
                )
            }
            questions.add(Question(dto.id, dto.question, dto.answers, dto.correctIndex))
        }
        return DeckParseResult.Success(questions)
    }
}
