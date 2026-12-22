package com.skillquest.core.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.skillquest.db.SkillQuestDatabase
import java.util.Properties

object JvmDatabaseFactory {
    /**
     * Opens a real SQLite connection (in-memory or file path) with foreign_keys=ON and WAL mode.
     */
    fun createDriver(jdbcUrl: String = JdbcSqliteDriver.IN_MEMORY): SqlDriver {
        val props = Properties().apply {
            put("foreign_keys", "true")
        }
        val driver = JdbcSqliteDriver(url = jdbcUrl, properties = props)
        driver.execute(null, "PRAGMA foreign_keys = ON;", 0)
        if (jdbcUrl != JdbcSqliteDriver.IN_MEMORY) {
            driver.execute(null, "PRAGMA journal_mode = WAL;", 0)
            driver.execute(null, "PRAGMA busy_timeout = 5000;", 0)
        }
        SkillQuestDatabase.Schema.create(driver)
        return driver
    }
}
