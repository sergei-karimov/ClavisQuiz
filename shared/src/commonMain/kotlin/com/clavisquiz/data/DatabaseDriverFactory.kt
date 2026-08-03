package com.clavisquiz.data

import app.cash.sqldelight.db.SqlDriver

expect class DatabaseDriverFactory(databaseName: String) {
    fun createDriver(): SqlDriver
}
