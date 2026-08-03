package com.clavisquiz.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.clavisquiz.db.ClavisQuizDatabase

actual class DatabaseDriverFactory actual constructor(private val databaseName: String) {
    actual fun createDriver(): SqlDriver {
        val driver: SqlDriver = JdbcSqliteDriver("jdbc:sqlite:$databaseName")
        ClavisQuizDatabase.Schema.create(driver)
        return driver
    }
}
