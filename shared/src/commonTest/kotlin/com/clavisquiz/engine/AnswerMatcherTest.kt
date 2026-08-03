package com.clavisquiz.engine

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnswerMatcherTest {
    @Test
    fun exactMatchIsCorrect() {
        assertTrue(AnswerMatcher.isCorrect("present everywhere", "present everywhere"))
    }

    @Test
    fun caseInsensitiveMatchIsCorrect() {
        assertTrue(AnswerMatcher.isCorrect("PRESENT EVERYWHERE", "present everywhere"))
    }

    @Test
    fun leadingAndTrailingWhitespaceIsIgnored() {
        assertTrue(AnswerMatcher.isCorrect("   present everywhere   ", "present everywhere"))
    }

    @Test
    fun trailingPunctuationIsIgnored() {
        assertTrue(AnswerMatcher.isCorrect("present everywhere.", "present everywhere"))
        assertTrue(AnswerMatcher.isCorrect("\"present everywhere\"", "present everywhere"))
    }

    @Test
    fun internalPunctuationIsPreserved() {
        assertTrue(AnswerMatcher.isCorrect("don't know", "don't know"))
        assertFalse(AnswerMatcher.isCorrect("dont know", "don't know"))
    }

    @Test
    fun allPunctuationInputNormalizesToEmptyAndDoesNotMatch() {
        assertFalse(AnswerMatcher.isCorrect("...", "present everywhere"))
    }

    @Test
    fun emptyUserAnswerNeverMatchesEvenAPunctuationOnlyCorrectAnswer() {
        assertFalse(AnswerMatcher.isCorrect("", "..."))
        assertFalse(AnswerMatcher.isCorrect("   ", "..."))
        assertFalse(AnswerMatcher.isCorrect("...", "..."))
    }

    @Test
    fun internalRepeatedWhitespaceIsCollapsed() {
        assertTrue(AnswerMatcher.isCorrect("present   everywhere", "present everywhere"))
    }

    @Test
    fun differentTextIsIncorrect() {
        assertFalse(AnswerMatcher.isCorrect("rare", "present everywhere"))
    }
}
