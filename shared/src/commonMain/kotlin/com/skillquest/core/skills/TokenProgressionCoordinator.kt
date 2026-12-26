package com.skillquest.core.skills

import com.skillquest.core.domain.WorldExplorerStatusView
import com.skillquest.core.ports.ClockPort
import com.skillquest.db.Child_progression_rules
import com.skillquest.db.SkillQuestDatabase
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

data class DailyWorldSnapshot(
    val localDateKey: String,
    val passedTodayByWorldSlug: Map<String, Int>,
    val distinctWorldsPassedToday: Set<String>,
    val trailingSameWorldSlug: String?,
    val trailingSameWorldStreak: Int
)

data class QuestTokenRewardBreakdown(
    val baseTokens: Long,
    val effectiveTokens: Long,
    val dailyBonusTokens: Long,
    val isSoftBraked: Boolean,
    val statusNote: String?
)

data class LevelSyncResult(
    val adventureLevel: Long,
    val leveledUp: Boolean,
    val lifetimeEarnedTokens: Long
)

data class TokenProgressSnapshot(
    val adventureLevel: Long,
    val lifetimeEarnedTokens: Long,
    val tokensPerLevel: Long,
    val tokensIntoCurrentLevel: Long,
    val tokensRemainingForNextLevel: Long,
    val requiredWorldsForNextLevel: Int,
    val completedWorldsForNextLevel: Int,
    val worldExplorerStatuses: List<WorldExplorerStatusView>,
    val levelUpBlockerNote: String?
)

/**
 * Single source of truth for Token-Based Adventure Progression & Cross-Category World Balance:
 * - Progression uses lifetime earned tokens (`wallets.total_earned`) so spending tokens never drops levels.
 * - Starts at Starter (Level 0, 0 tokens) and levels up every 50 lifetime tokens when the multi-world
 *   explorer gate is met (default 3 distinct worlds per level, configurable 3..5 in Parent Mode).
 * - Daily Fresh-World Bonus: +2 tokens on the first passed quest in any world today.
 * - Same-Category Soft Brake: after 3 consecutive passed quests in the same world today, additional
 *   consecutive passes in that world award 1 token until the child passes a quest in another world.
 */
class TokenProgressionCoordinator(
    private val db: SkillQuestDatabase,
    private val clock: ClockPort
) {
    companion object {
        const val TOKENS_PER_LEVEL = 50L
        const val FRESH_WORLD_DAILY_BONUS = 2L
        const val CONSECUTIVE_SAME_WORLD_BRAKE_LIMIT = 3
        const val SOFT_BRAKE_REWARD_TOKENS = 1L
        const val DEFAULT_REQUIRED_WORLDS_PER_LEVEL = 3
        const val MIN_REQUIRED_WORLDS = 1
        const val MAX_REQUIRED_WORLDS = 5
        const val DAILY_WORLD_EXPLORER_TARGET = 3
        const val DAILY_WORLD_EXPLORER_REWARD_TOKENS = 15L
        private const val EPOCH_START_UTC = "1970-01-01T00:00:00Z"
    }

    private fun familyTimeZone(familyId: String): TimeZone {
        val tzId = db.skillQuestQueries.selectFamilyById(familyId).executeAsOneOrNull()?.timezone ?: "UTC"
        return runCatching { TimeZone.of(tzId) }.getOrElse { TimeZone.UTC }
    }

    fun ensureProgressionRule(familyId: String, childId: String): Child_progression_rules {
        val existing = db.skillQuestQueries.selectChildProgressionRule(familyId, childId).executeAsOneOrNull()
        if (existing != null) return existing

        val totalEarned = db.skillQuestQueries.selectWalletByChild(familyId, childId).executeAsOneOrNull()?.total_earned ?: 0L
        val initialLevel = (totalEarned / TOKENS_PER_LEVEL).coerceAtLeast(0L)
        val nowStr = clock.nowUtc().toString()
        val levelStartedAt = if (initialLevel > 0L) nowStr else EPOCH_START_UTC

        db.skillQuestQueries.upsertChildProgressionRule(
            familyId = familyId,
            childId = childId,
            adventureLevel = initialLevel,
            requiredWorldsPerLevel = DEFAULT_REQUIRED_WORLDS_PER_LEVEL.toLong(),
            levelStartedAt = levelStartedAt,
            updatedAt = nowStr
        )
        return db.skillQuestQueries.selectChildProgressionRule(familyId, childId).executeAsOne()
    }

    fun getRequiredWorldsPerLevel(familyId: String, childId: String): Int {
        return ensureProgressionRule(familyId, childId).required_worlds_per_level.toInt()
    }

    fun setRequiredWorldsPerLevel(familyId: String, childId: String, requiredWorlds: Int): Int {
        val clamped = requiredWorlds.coerceIn(MIN_REQUIRED_WORLDS, MAX_REQUIRED_WORLDS)
        val rule = ensureProgressionRule(familyId, childId)
        val nowStr = clock.nowUtc().toString()
        db.skillQuestQueries.upsertChildProgressionRule(
            familyId = familyId,
            childId = childId,
            adventureLevel = rule.adventure_level,
            requiredWorldsPerLevel = clamped.toLong(),
            levelStartedAt = rule.level_started_at,
            updatedAt = nowStr
        )
        evaluateAndSyncLevelUp(familyId, childId)
        return clamped
    }

    fun getDailyWorldSnapshot(familyId: String, childId: String): DailyWorldSnapshot {
        val tz = familyTimeZone(familyId)
        val today = clock.nowUtc().toLocalDateTime(tz).date
        val allPassed = db.skillQuestQueries.selectAllPassedWorldEventsByChild(familyId, childId).executeAsList()
        val todayEvents = allPassed.filter { ev ->
            runCatching { Instant.parse(ev.passed_at).toLocalDateTime(tz).date == today }.getOrDefault(false)
        }

        val counts = mutableMapOf<String, Int>()
        for (ev in todayEvents) {
            counts[ev.world_slug] = (counts[ev.world_slug] ?: 0) + 1
        }

        val lastSlug = todayEvents.lastOrNull()?.world_slug
        var trailingStreak = 0
        if (lastSlug != null) {
            for (i in todayEvents.indices.reversed()) {
                if (todayEvents[i].world_slug == lastSlug) {
                    trailingStreak++
                } else {
                    break
                }
            }
        }

        return DailyWorldSnapshot(
            localDateKey = today.toString(),
            passedTodayByWorldSlug = counts,
            distinctWorldsPassedToday = counts.keys,
            trailingSameWorldSlug = lastSlug,
            trailingSameWorldStreak = trailingStreak
        )
    }

    /**
     * Computes consecutive active learning days (ending today, or yesterday if today hasn't been
     * played yet) in the family's local timezone and syncs `child_profiles.streak_days`.
     */
    fun computeAndSyncDailyStreakDays(familyId: String, childId: String): Long {
        val tz = familyTimeZone(familyId)
        val today = clock.nowUtc().toLocalDateTime(tz).date
        val activeDates = db.skillQuestQueries.selectAllPassedWorldEventsByChild(familyId, childId)
            .executeAsList()
            .mapNotNull { ev -> runCatching { Instant.parse(ev.passed_at).toLocalDateTime(tz).date }.getOrNull() }
            .toSet()

        if (activeDates.isEmpty()) return 0L

        val yesterday = today.minus(1, DateTimeUnit.DAY)
        var cursor = when {
            today in activeDates -> today
            yesterday in activeDates -> yesterday
            else -> return 0L
        }
        var streak = 0L
        while (cursor in activeDates) {
            streak++
            cursor = cursor.minus(1, DateTimeUnit.DAY)
        }

        db.skillQuestQueries.updateChildStreakDays(
            streakDays = streak,
            updatedAt = clock.nowUtc().toString(),
            familyId = familyId,
            childId = childId
        )
        return streak
    }

    fun computeQuestTokenReward(
        baseTokens: Long,
        worldSlug: String,
        snapshot: DailyWorldSnapshot
    ): QuestTokenRewardBreakdown {
        if (baseTokens <= 0L) {
            return QuestTokenRewardBreakdown(
                baseTokens = 0L,
                effectiveTokens = 0L,
                dailyBonusTokens = 0L,
                isSoftBraked = false,
                statusNote = null
            )
        }
        val passedTodayInWorld = snapshot.passedTodayByWorldSlug[worldSlug] ?: 0
        return when {
            passedTodayInWorld == 0 -> QuestTokenRewardBreakdown(
                baseTokens = baseTokens,
                effectiveTokens = baseTokens + FRESH_WORLD_DAILY_BONUS,
                dailyBonusTokens = FRESH_WORLD_DAILY_BONUS,
                isSoftBraked = false,
                statusNote = "🔥 +$FRESH_WORLD_DAILY_BONUS Daily Bonus"
            )
            snapshot.trailingSameWorldSlug == worldSlug && snapshot.trailingSameWorldStreak >= CONSECUTIVE_SAME_WORLD_BRAKE_LIMIT -> QuestTokenRewardBreakdown(
                baseTokens = baseTokens,
                effectiveTokens = minOf(baseTokens, SOFT_BRAKE_REWARD_TOKENS),
                dailyBonusTokens = 0L,
                isSoftBraked = true,
                statusNote = "Try another world for full tokens (1 🪙 while resting)"
            )
            else -> QuestTokenRewardBreakdown(
                baseTokens = baseTokens,
                effectiveTokens = baseTokens,
                dailyBonusTokens = 0L,
                isSoftBraked = false,
                statusNote = null
            )
        }
    }

    private fun activeWorldsForChild(familyId: String, childId: String) = run {
        val allowedSubjects = db.skillQuestQueries.selectAllowedSubjectIdsByChild(familyId, childId)
            .executeAsList()
            .toSet()
        val allWorlds = db.skillQuestQueries.selectAllWorlds().executeAsList()
        if (allowedSubjects.isEmpty()) allWorlds else allWorlds.filter { it.subject_id in allowedSubjects }
    }

    fun evaluateAndSyncLevelUp(familyId: String, childId: String): LevelSyncResult {
        val rule = ensureProgressionRule(familyId, childId)
        val lifetimeTokens = db.skillQuestQueries.selectWalletByChild(familyId, childId).executeAsOneOrNull()?.total_earned ?: 0L
        val allowedWorlds = activeWorldsForChild(familyId, childId)
        val allowedSlugs = allowedWorlds.map { it.slug }.toSet()
        val effectiveRequired = minOf(rule.required_worlds_per_level.toInt(), maxOf(1, allowedWorlds.size))

        val passedSince = db.skillQuestQueries.selectPassedWorldEventsByChildSince(
            familyId = familyId,
            childId = childId,
            sinceUtc = rule.level_started_at
        ).executeAsList()
        val completedSlugs = passedSince.map { it.world_slug }.filter { it in allowedSlugs }.toSet()

        val nextLevelTarget = (rule.adventure_level + 1L) * TOKENS_PER_LEVEL
        val now = clock.nowUtc()
        val nowStr = now.toString()

        return if (lifetimeTokens >= nextLevelTarget && completedSlugs.size >= effectiveRequired) {
            val newLevel = rule.adventure_level + 1L
            val nextStartStr = Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 1L).toString()
            db.skillQuestQueries.upsertChildProgressionRule(
                familyId = familyId,
                childId = childId,
                adventureLevel = newLevel,
                requiredWorldsPerLevel = rule.required_worlds_per_level,
                levelStartedAt = nextStartStr,
                updatedAt = nowStr
            )
            db.skillQuestQueries.updateChildGameXpAndLevel(
                gameXp = 0L,
                gameLevel = maxOf(1L, newLevel),
                updatedAt = nowStr,
                familyId = familyId,
                childId = childId
            )
            LevelSyncResult(
                adventureLevel = newLevel,
                leveledUp = true,
                lifetimeEarnedTokens = lifetimeTokens
            )
        } else {
            LevelSyncResult(
                adventureLevel = rule.adventure_level,
                leveledUp = false,
                lifetimeEarnedTokens = lifetimeTokens
            )
        }
    }

    fun computeProgressSnapshot(familyId: String, childId: String): TokenProgressSnapshot {
        val sync = evaluateAndSyncLevelUp(familyId, childId)
        val rule = ensureProgressionRule(familyId, childId)
        val allowedWorlds = activeWorldsForChild(familyId, childId)
        val allowedSlugs = allowedWorlds.map { it.slug }.toSet()
        val effectiveRequired = minOf(rule.required_worlds_per_level.toInt(), maxOf(1, allowedWorlds.size))
        val daily = getDailyWorldSnapshot(familyId, childId)

        val passedSince = db.skillQuestQueries.selectPassedWorldEventsByChildSince(
            familyId = familyId,
            childId = childId,
            sinceUtc = rule.level_started_at
        ).executeAsList()
        val completedSlugs = passedSince.map { it.world_slug }.filter { it in allowedSlugs }.toSet()

        val worldStatuses = allowedWorlds.map { w ->
            val passedToday = daily.passedTodayByWorldSlug[w.slug] ?: 0
            val softBraked = daily.trailingSameWorldSlug == w.slug &&
                daily.trailingSameWorldStreak >= CONSECUTIVE_SAME_WORLD_BRAKE_LIMIT
            WorldExplorerStatusView(
                worldId = w.id,
                worldSlug = w.slug,
                worldName = w.name,
                completedForCurrentLevel = w.slug in completedSlugs,
                passedTodayCount = passedToday,
                hasFreshDailyBonus = passedToday == 0,
                isSoftBraked = softBraked
            )
        }

        val level = sync.adventureLevel
        val lifetime = sync.lifetimeEarnedTokens
        val currentFloor = level * TOKENS_PER_LEVEL
        val nextFloor = (level + 1L) * TOKENS_PER_LEVEL
        val tokensIntoLevel = (lifetime - currentFloor).coerceIn(0L, TOKENS_PER_LEVEL)
        val tokensRemaining = (nextFloor - lifetime).coerceAtLeast(0L)
        val worldsRemaining = (effectiveRequired - completedSlugs.size).coerceAtLeast(0)

        val blockerNote = if (tokensRemaining == 0L && worldsRemaining > 0) {
            "Tokens ready! Pass 1 quest in $worldsRemaining more world${if (worldsRemaining == 1) "" else "s"} to unlock Lv.${level + 1}!"
        } else {
            null
        }

        return TokenProgressSnapshot(
            adventureLevel = level,
            lifetimeEarnedTokens = lifetime,
            tokensPerLevel = TOKENS_PER_LEVEL,
            tokensIntoCurrentLevel = tokensIntoLevel,
            tokensRemainingForNextLevel = tokensRemaining,
            requiredWorldsForNextLevel = effectiveRequired,
            completedWorldsForNextLevel = completedSlugs.size,
            worldExplorerStatuses = worldStatuses,
            levelUpBlockerNote = blockerNote
        )
    }
}

