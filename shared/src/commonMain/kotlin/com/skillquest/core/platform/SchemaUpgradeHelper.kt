package com.skillquest.core.platform

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver

/**
 * Idempotent runtime schema upgrade helper for pre-existing on-device SQLite databases
 * (iPad, Simulator, Android) so additive tables and expanded `AgeGroup` CHECK constraints
 * (`BUILDER_6_7`, `PIONEER_10_11`) upgrade cleanly with zero data loss.
 */
object SchemaUpgradeHelper {

    fun ensureUpToDate(driver: SqlDriver) {
        // 1. Additive tables
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS child_allowed_difficulties (
                    family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                    child_id TEXT NOT NULL REFERENCES children(id) ON DELETE CASCADE,
                    difficulty TEXT NOT NULL CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD', 'EXPERT')),
                    created_at TEXT NOT NULL,
                    PRIMARY KEY (child_id, difficulty)
                )
            """.trimIndent(),
            parameters = 0
        )
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS child_cosmetic_unlocks (
                    family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                    child_id TEXT NOT NULL REFERENCES children(id) ON DELETE CASCADE,
                    item_id TEXT NOT NULL,
                    category TEXT NOT NULL CHECK (category IN ('ACCESSORY', 'TITLE_BADGE', 'CARD_THEME')),
                    unlocked_at TEXT NOT NULL,
                    PRIMARY KEY (child_id, item_id)
                )
            """.trimIndent(),
            parameters = 0
        )
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS child_equipped_cosmetics (
                    family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                    child_id TEXT NOT NULL REFERENCES children(id) ON DELETE CASCADE,
                    category TEXT NOT NULL CHECK (category IN ('ACCESSORY', 'TITLE_BADGE', 'CARD_THEME')),
                    item_id TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    PRIMARY KEY (child_id, category)
                )
            """.trimIndent(),
            parameters = 0
        )
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS child_progression_rules (
                    family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                    child_id TEXT NOT NULL PRIMARY KEY REFERENCES children(id) ON DELETE CASCADE,
                    adventure_level INTEGER NOT NULL DEFAULT 0 CHECK (adventure_level >= 0),
                    required_worlds_per_level INTEGER NOT NULL DEFAULT 3 CHECK (required_worlds_per_level >= 1 AND required_worlds_per_level <= 5),
                    level_started_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                )
            """.trimIndent(),
            parameters = 0
        )

        // 2. Check each of the 5 age_group-constrained tables individually and upgrade in place if needed.
        val ageCheck = "('EXPLORER_4_6', 'BUILDER_6_7', 'ADVENTURER_7_9', 'PIONEER_10_11', 'CHAMPION_10_13')"
        val upgrades = listOf(
            Triple(
                "children",
                """
                    CREATE TABLE children__v2 (
                        id TEXT NOT NULL PRIMARY KEY,
                        family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                        display_name TEXT NOT NULL,
                        birth_year INTEGER NOT NULL CHECK (birth_year >= 2005 AND birth_year <= 2100),
                        age_group TEXT NOT NULL CHECK (age_group IN $ageCheck),
                        grade_level TEXT NOT NULL,
                        status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ARCHIVED')),
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """.trimIndent(),
                listOf("CREATE INDEX IF NOT EXISTS idx_children_family_status ON children(family_id, status)")
            ),
            Triple(
                "skills",
                """
                    CREATE TABLE skills__v2 (
                        id TEXT NOT NULL PRIMARY KEY,
                        subject_id TEXT NOT NULL REFERENCES subjects(id) ON DELETE RESTRICT,
                        world_id TEXT NOT NULL REFERENCES worlds(id) ON DELETE RESTRICT,
                        slug TEXT NOT NULL UNIQUE,
                        name TEXT NOT NULL,
                        age_group TEXT NOT NULL CHECK (age_group IN $ageCheck),
                        prerequisite_skill_id TEXT REFERENCES skills(id) ON DELETE SET NULL,
                        sort_order INTEGER NOT NULL,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """.trimIndent(),
                emptyList()
            ),
            Triple(
                "games",
                """
                    CREATE TABLE games__v2 (
                        id TEXT NOT NULL PRIMARY KEY,
                        slug TEXT NOT NULL UNIQUE,
                        world_id TEXT NOT NULL REFERENCES worlds(id) ON DELETE RESTRICT,
                        primary_skill_id TEXT NOT NULL REFERENCES skills(id) ON DELETE RESTRICT,
                        title TEXT NOT NULL,
                        age_group TEXT NOT NULL CHECK (age_group IN $ageCheck),
                        template_id TEXT NOT NULL CHECK (template_id IN ('QUIZ_ADVENTURE', 'VISUAL_BUILDER', 'SPELLING_READING', 'LOGIC_PUZZLE')),
                        active_version_id TEXT,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """.trimIndent(),
                emptyList()
            ),
            Triple(
                "courses",
                """
                    CREATE TABLE courses__v2 (
                        id TEXT NOT NULL PRIMARY KEY,
                        slug TEXT NOT NULL UNIQUE,
                        title TEXT NOT NULL,
                        description TEXT NOT NULL,
                        age_group TEXT NOT NULL CHECK (age_group IN $ageCheck),
                        subject_id TEXT NOT NULL REFERENCES subjects(id) ON DELETE RESTRICT,
                        objectives_json TEXT NOT NULL,
                        cover_asset_id TEXT,
                        min_assessment_score REAL NOT NULL DEFAULT 80.0,
                        completion_bonus_tokens INTEGER NOT NULL DEFAULT 0 CHECK (completion_bonus_tokens >= 0),
                        content_pack_id TEXT NOT NULL REFERENCES content_packs(id) ON DELETE RESTRICT,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """.trimIndent(),
                emptyList()
            ),
            Triple(
                "missions",
                """
                    CREATE TABLE missions__v2 (
                        id TEXT NOT NULL PRIMARY KEY,
                        slug TEXT NOT NULL UNIQUE,
                        title TEXT NOT NULL,
                        type TEXT NOT NULL CHECK (type IN ('DAILY', 'WEEKLY', 'SEASONAL', 'PARENT_ASSIGNED')),
                        age_group TEXT NOT NULL CHECK (age_group IN $ageCheck),
                        criteria_json TEXT NOT NULL,
                        reward_tokens INTEGER NOT NULL CHECK (reward_tokens >= 0),
                        starts_at TEXT,
                        ends_at TEXT,
                        content_pack_id TEXT REFERENCES content_packs(id) ON DELETE RESTRICT,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """.trimIndent(),
                emptyList()
            )
        )

        val pending = upgrades.filter { (tableName, _, _) ->
            val ddl = driver.executeQuery(
                identifier = null,
                sql = "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = '$tableName'",
                mapper = { cursor ->
                    val sqlText = if (cursor.next().value) cursor.getString(0) else null
                    QueryResult.Value(sqlText)
                },
                parameters = 0
            ).value
            ddl != null && !ddl.contains("BUILDER_6_7")
        }

        if (pending.isEmpty()) return

        driver.execute(null, "PRAGMA foreign_keys = OFF;", 0)
        try {
            for ((tableName, createSql, indexSqls) in pending) {
                rebuildTable(driver, tableName, createSql, indexSqls)
            }
        } finally {
            driver.execute(null, "PRAGMA foreign_keys = ON;", 0)
        }
    }

    private fun rebuildTable(
        driver: SqlDriver,
        tableName: String,
        createSql: String,
        indexSqls: List<String>
    ) {
        val tempName = "${tableName}__v2"
        driver.execute(null, "DROP TABLE IF EXISTS $tempName;", 0)
        driver.execute(null, createSql, 0)
        driver.execute(null, "INSERT INTO $tempName SELECT * FROM $tableName;", 0)
        driver.execute(null, "DROP TABLE $tableName;", 0)
        driver.execute(null, "ALTER TABLE $tempName RENAME TO $tableName;", 0)
        indexSqls.forEach { idx -> driver.execute(null, idx, 0) }
    }
}
