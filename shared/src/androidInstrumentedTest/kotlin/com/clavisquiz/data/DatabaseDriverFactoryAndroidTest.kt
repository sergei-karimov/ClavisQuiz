package com.clavisquiz.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class DatabaseDriverFactoryAndroidTest {
    @Test
    fun recordsAndReadsBackASessionOnARealDevice() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("clavisquiz_test.db")

        val repository = HistoryRepository(DatabaseDriverFactory(context, "clavisquiz_test.db"))
        val sessionId = repository.recordSession(
            SessionResult(
                completedAt = 1_700_000_000_000,
                totalQuestions = 10,
                correctCount = 7,
                missed = listOf(
                    MissedAnswer("q1", "question text", "wrong", "right"),
                ),
            )
        )

        val history = repository.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(7, history[0].correctCount)

        val missed = repository.getMissedQuestions(sessionId)
        assertEquals(1, missed.size)
        assertEquals("q1", missed[0].questionId)

        context.deleteDatabase("clavisquiz_test.db")
    }
}
