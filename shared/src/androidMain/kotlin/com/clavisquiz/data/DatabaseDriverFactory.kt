package com.clavisquiz.data

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.clavisquiz.db.ClavisQuizDatabase

actual class DatabaseDriverFactory(
    private val context: Context,
    private val databaseName: String,
) {
    actual fun createDriver(): SqlDriver =
        AndroidSqliteDriver(ClavisQuizDatabase.Schema, context, databaseName)
}
