package com.clavisquiz.deck

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeckParserTest {
    @Test
    fun validDeckParsesSuccessfully() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "ubiquitous?", "answers": ["rare", "present everywhere", "hidden", "temporary"], "correctIndex": 1}
            ]}
        """.trimIndent()

        val result = DeckParser.parse(json)

        assertTrue(result is DeckParseResult.Success)
        val questions = (result as DeckParseResult.Success).questions
        assertEquals(1, questions.size)
        assertEquals("q1", questions[0].id)
        assertEquals(1, questions[0].correctIndex)
    }

    @Test
    fun malformedJsonFails() {
        val result = DeckParser.parse("not json")
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun emptyDeckFails() {
        val result = DeckParser.parse("""{"deck": []}""")
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun wrongAnswerCountFails() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "text?", "answers": ["a", "b", "c"], "correctIndex": 0}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun correctIndexOutOfRangeFails() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "text?", "answers": ["a", "b", "c", "d"], "correctIndex": 4}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun blankAnswerFails() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "text?", "answers": ["a", "  ", "c", "d"], "correctIndex": 0}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun blankIdFails() {
        val json = """
            {"deck": [
                {"id": "  ", "question": "text?", "answers": ["a", "b", "c", "d"], "correctIndex": 0}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }

    @Test
    fun blankQuestionTextFails() {
        val json = """
            {"deck": [
                {"id": "q1", "question": "  ", "answers": ["a", "b", "c", "d"], "correctIndex": 0}
            ]}
        """.trimIndent()
        val result = DeckParser.parse(json)
        assertTrue(result is DeckParseResult.Failure)
    }
}
