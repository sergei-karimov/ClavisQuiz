package com.clavisquiz.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.clavisquiz.db.ClavisQuizDatabase

actual class DatabaseDriverFactory(private val databaseName: String) {
    actual fun createDriver(): SqlDriver =
        JdbcSqliteDriver("jdbc:sqlite:$databaseName", java.util.Properties(), ClavisQuizDatabase.Schema)
}
