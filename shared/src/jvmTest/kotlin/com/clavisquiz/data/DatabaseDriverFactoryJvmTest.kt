package com.clavisquiz.data

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * JVM-only regression test for the file-backed database schema-versioning fix.
 *
 * This lives in jvmTest (rather than commonTest) because it needs a real file path on
 * disk to reopen a database across two separate driver/repository instances -- exactly
 * the scenario that crashed before the fix (Schema.create() ran unconditionally on every
 * open, so a second open of the same file threw "table sessionHistory already exists").
 * commonTest has no portable way to create a temp file across all KMP targets, and this
 * finding is specifically about the jvmMain actual, so a JVM-only test is the natural fit.
 */
class DatabaseDriverFactoryJvmTest {
    private lateinit var dbFile: File

    @BeforeTest
    fun setUp() {
        dbFile = File.createTempFile("clavisquiz-regression-", ".db")
        // JdbcSqliteDriver refuses to work with a pre-existing empty file's journal state
        // in some edge cases; deleting immediately after creation gives us a fresh path
        // that SQLite can create from scratch, while still guaranteeing uniqueness.
        dbFile.delete()
    }

    @AfterTest
    fun tearDown() {
        dbFile.delete()
    }

    @Test
    fun secondOpenOfSameFileBackedDatabaseDoesNotCrashAndCanReadFirstOpensData() {
        val path = dbFile.absolutePath

        // First open: create the schema and write a row.
        val firstRepo = HistoryRepository(DatabaseDriverFactory(path))
        val sessionId = firstRepo.recordSession(
            SessionResult(
                completedAt = 1_700_000_000_000,
                totalQuestions = 10,
                correctCount = 7,
                missed = listOf(
                    MissedAnswer("term_001", "ubiquitous?", "rare", "present everywhere"),
                ),
            )
        )

        // Second open of the SAME file-backed database path. Before the fix, this called
        // ClavisQuizDatabase.Schema.create() unconditionally and crashed with
        // "SQLiteException: table sessionHistory already exists".
        val secondRepo = HistoryRepository(DatabaseDriverFactory(path))

        val history = secondRepo.getSessionHistory()
        assertEquals(1, history.size)
        assertEquals(10, history[0].totalQuestions)
        assertEquals(7, history[0].correctCount)

        val missed = secondRepo.getMissedQuestions(sessionId)
        assertEquals(1, missed.size)
        assertEquals("term_001", missed[0].questionId)
        assertEquals("present everywhere", missed[0].correctAnswer)
    }
}
