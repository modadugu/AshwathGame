package com.skillquest.core.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.skillquest.db.SkillQuestDatabase

/**
 * iOS NativeSqliteDriver opening `skillquest.db` inside Application Support sandbox
 * with foreign_keys=ON and WAL mode (compiled on macOS / GitHub Actions macos-latest CI).
 */
object IosDatabaseFactory {
    const val DB_NAME = "skillquest.db"

    fun createDriver(): SqlDriver {
        val driver = NativeSqliteDriver(
            schema = SkillQuestDatabase.Schema,
            name = DB_NAME
        )
        driver.execute(null, "PRAGMA foreign_keys = ON;", 0)
        driver.execute(null, "PRAGMA journal_mode = WAL;", 0)
        driver.execute(null, "PRAGMA busy_timeout = 5000;", 0)
        return driver
    }
}
