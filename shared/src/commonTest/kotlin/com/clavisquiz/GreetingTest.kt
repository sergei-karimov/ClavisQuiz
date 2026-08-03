package com.clavisquiz

import kotlin.test.Test
import kotlin.test.assertEquals

class GreetingTest {
    @Test
    fun greetingReturnsExpectedText() {
        assertEquals("ClavisQuiz shared module", greeting())
    }
}
