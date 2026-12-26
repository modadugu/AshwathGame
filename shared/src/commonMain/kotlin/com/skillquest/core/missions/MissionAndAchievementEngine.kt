package com.skillquest.core.missions

import com.skillquest.core.domain.AchievementItemView
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.MissionItemView
import com.skillquest.core.domain.TokenTransactionRecord
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.skills.TokenProgressionCoordinator
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class MissionCriteriaDto(
    val targetCount: Int = 1,
    val ruleType: String = "GAMES_PASSED"
)

@Serializable
private data class AchievementCriteriaDto(val ruleType: String, val threshold: Int)

/**
 * Daily Missions & Achievements Engine (PRD §4.2, §7.1).
 * Mission reward claiming uses deterministic ledger keys (`EARN:MISSION:<childId>:<missionId>:<periodKey>`)
 * so rewards can never be claimed twice for the same day/week period.
 */
class MissionAndAchievementEngine(
    private val db: SkillQuestDatabase,
    private val tokens: TokenLedgerEngine,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val progression = TokenProgressionCoordinator(db = db, clock = clock)

    private fun ensureWorldExplorerDailyMission(ageGroupName: String) {
        val slug = "daily-world-explorer-${ageGroupName.lowercase()}"
        val id = "mission-$slug"
        val nowStr = clock.nowUtc().toString()
        db.skillQuestQueries.upsertMission(
            id = id,
            slug = slug,
            title = "World Explorer: Pass 1 quest in ${TokenProgressionCoordinator.DAILY_WORLD_EXPLORER_TARGET} different worlds today",
            type = "DAILY",
            ageGroup = ageGroupName,
            criteriaJson = """{"targetCount":${TokenProgressionCoordinator.DAILY_WORLD_EXPLORER_TARGET},"ruleType":"DISTINCT_WORLDS_TODAY"}""",
            rewardTokens = TokenProgressionCoordinator.DAILY_WORLD_EXPLORER_REWARD_TOKENS,
            contentPackId = null,
            createdAt = nowStr,
            updatedAt = nowStr
        )
    }

    fun currentDailyPeriodKey(familyId: String): String {
        val tzId = db.skillQuestQueries.selectFamilyById(familyId).executeAsOneOrNull()?.timezone ?: "UTC"
        val tz = runCatching { TimeZone.of(tzId) }.getOrElse { TimeZone.UTC }
        val localDate = clock.nowUtc().toLocalDateTime(tz).date
        return localDate.toString() // YYYY-MM-DD
    }

    fun currentWeeklyPeriodKey(familyId: String): String {
        val tzId = db.skillQuestQueries.selectFamilyById(familyId).executeAsOneOrNull()?.timezone ?: "UTC"
        val tz = runCatching { TimeZone.of(tzId) }.getOrElse { TimeZone.UTC }
        val localDate = clock.nowUtc().toLocalDateTime(tz).date
        val daysSinceMonday = localDate.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal
        val monday = localDate.minus(daysSinceMonday, DateTimeUnit.DAY)
        return "WEEK-${monday}" // Canonical Monday-anchored week key
    }

    internal fun recordPassedGameMissionsInTx(
        familyId: String,
        childId: String,
        ageGroupName: String
    ) {
        ensureWorldExplorerDailyMission(ageGroupName)
        val dailyKey = currentDailyPeriodKey(familyId)
        val weeklyKey = currentWeeklyPeriodKey(familyId)
        val nowStr = clock.nowUtc().toString()
        val distinctWorldsToday = progression.getDailyWorldSnapshot(familyId, childId).distinctWorldsPassedToday.size
        val missions = db.skillQuestQueries.selectMissionsByAgeGroup(ageGroupName).executeAsList()
            .filter { it.type == "DAILY" || it.type == "WEEKLY" }

        for (mission in missions) {
            val periodKey = if (mission.type == "WEEKLY") weeklyKey else dailyKey
            val criteria = runCatching {
                json.decodeFromString(MissionCriteriaDto.serializer(), mission.criteria_json)
            }.getOrDefault(MissionCriteriaDto())
            val target = criteria.targetCount.coerceAtLeast(1)

            val existing = db.skillQuestQueries.selectSingleChildMissionProgress(
                familyId = familyId,
                childId = childId,
                missionId = mission.id,
                periodKey = periodKey
            ).executeAsOneOrNull()

            if (existing?.status == "CLAIMED") continue

            val nextProgress = if (criteria.ruleType == "DISTINCT_WORLDS_TODAY") {
                distinctWorldsToday.coerceAtMost(target)
            } else {
                ((existing?.progress ?: 0L).toInt() + 1).coerceAtMost(target)
            }
            val reached = nextProgress >= target
            val nextStatus = if (reached) "COMPLETED" else "IN_PROGRESS"

            db.skillQuestQueries.upsertChildMissionProgress(
                id = existing?.id ?: ids.newUuid(),
                familyId = familyId,
                childId = childId,
                missionId = mission.id,
                periodKey = periodKey,
                progress = nextProgress.toLong(),
                target = target.toLong(),
                status = nextStatus,
                completedAt = if (reached) nowStr else null,
                claimedAt = existing?.claimed_at,
                createdAt = existing?.created_at ?: nowStr,
                updatedAt = nowStr
            )
        }
    }

    internal fun evaluateAchievementsInTx(
        familyId: String,
        childId: String,
        latestAccuracyPct: Double
    ): List<String> {
        val nowStr = clock.nowUtc().toString()
        val alreadyEarnedIds = db.skillQuestQueries.selectChildAchievements(familyId = familyId, childId = childId)
            .executeAsList()
            .map { it.achievement_id }
            .toSet()

        val gamesPassed = db.skillQuestQueries.countPassedGamesByChild(familyId = familyId, childId = childId).executeAsOne()
        val distinctWorlds = db.skillQuestQueries.countDistinctPassedWorldsByChild(familyId = familyId, childId = childId).executeAsOne()
        val walletEarned = db.skillQuestQueries.selectWalletByChild(familyId = familyId, childId = childId)
            .executeAsOneOrNull()?.total_earned ?: 0L
        val streakDays = progression.computeAndSyncDailyStreakDays(familyId = familyId, childId = childId)

        val newlyUnlockedTitles = mutableListOf<String>()
        for (ach in db.skillQuestQueries.selectAllAchievements().executeAsList()) {
            if (ach.id in alreadyEarnedIds) continue
            val crit = runCatching {
                json.decodeFromString(AchievementCriteriaDto.serializer(), ach.criteria_json)
            }.getOrNull() ?: continue

            val qualifies = when (crit.ruleType) {
                "GAMES_PASSED" -> gamesPassed >= crit.threshold
                "PERFECT_ACCURACY" -> latestAccuracyPct >= crit.threshold.toDouble()
                "DISTINCT_WORLDS" -> distinctWorlds >= crit.threshold
                "TOKENS_EARNED" -> walletEarned >= crit.threshold
                "STREAK_DAYS" -> streakDays >= crit.threshold
                else -> false
            }
            if (qualifies) {
                db.skillQuestQueries.insertChildAchievementIfAbsent(
                    id = ids.newUuid(),
                    familyId = familyId,
                    childId = childId,
                    achievementId = ach.id,
                    earnedAt = nowStr
                )
                newlyUnlockedTitles += ach.title
            }
        }
        return newlyUnlockedTitles
    }

    fun listDailyMissions(childContext: ChildContext): List<MissionItemView> {
        ensureWorldExplorerDailyMission(childContext.ageGroup.name)
        val dailyKey = currentDailyPeriodKey(childContext.familyId)
        val weeklyKey = currentWeeklyPeriodKey(childContext.familyId)
        val missions = db.skillQuestQueries.selectMissionsByAgeGroup(childContext.ageGroup.name).executeAsList()
        val dailyProgress = db.skillQuestQueries.selectChildMissionProgressByPeriod(
            familyId = childContext.familyId,
            childId = childContext.childId,
            periodKey = dailyKey
        ).executeAsList().associateBy { it.mission_id }
        val weeklyProgress = db.skillQuestQueries.selectChildMissionProgressByPeriod(
            familyId = childContext.familyId,
            childId = childContext.childId,
            periodKey = weeklyKey
        ).executeAsList().associateBy { it.mission_id }

        return missions.map { m ->
            val isWeekly = m.type == "WEEKLY"
            val periodKey = if (isWeekly) weeklyKey else dailyKey
            val prog = if (isWeekly) weeklyProgress[m.id] else dailyProgress[m.id]
            val target = runCatching {
                json.decodeFromString(MissionCriteriaDto.serializer(), m.criteria_json).targetCount
            }.getOrDefault(1)
            val status = prog?.status ?: "IN_PROGRESS"
            MissionItemView(
                missionId = m.id,
                slug = m.slug,
                title = m.title,
                type = m.type,
                periodKey = periodKey,
                progress = (prog?.progress ?: 0L).toInt(),
                target = target,
                rewardTokens = m.reward_tokens,
                status = status,
                canClaim = status == "COMPLETED"
            )
        }
    }

    suspend fun claimMissionReward(
        childContext: ChildContext,
        missionId: String,
        periodKey: String = currentDailyPeriodKey(childContext.familyId)
    ): DomainResult<TokenTransactionRecord> {
        val mission = db.skillQuestQueries.selectMissionById(missionId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Mission $missionId not found"))

        val prog = db.skillQuestQueries.selectSingleChildMissionProgress(
            familyId = childContext.familyId,
            childId = childContext.childId,
            missionId = missionId,
            periodKey = periodKey
        ).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.Conflict("Mission has not been completed yet"))

        if (prog.status != "COMPLETED" && prog.status != "CLAIMED") {
            return DomainResult.Failure(DomainError.Conflict("Mission progress (${prog.progress}/${prog.target}) is incomplete"))
        }

        val txResult = tokens.postSystemEarn(
            familyId = childContext.familyId,
            childId = childContext.childId,
            amount = mission.reward_tokens,
            sourceActivity = "DAILY_MISSION",
            sourceEntityId = mission.id,
            idempotencyKey = DeterministicLedgerKeys.earnMission(childContext.childId, mission.id, periodKey),
            note = "Claimed mission: ${mission.title}"
        )

        if (txResult is DomainResult.Success && prog.status != "CLAIMED") {
            val nowStr = clock.nowUtc().toString()
            db.skillQuestQueries.upsertChildMissionProgress(
                id = prog.id,
                familyId = childContext.familyId,
                childId = childContext.childId,
                missionId = missionId,
                periodKey = periodKey,
                progress = prog.progress,
                target = prog.target,
                status = "CLAIMED",
                completedAt = prog.completed_at ?: nowStr,
                claimedAt = nowStr,
                createdAt = prog.created_at,
                updatedAt = nowStr
            )
            progression.evaluateAndSyncLevelUp(childContext.familyId, childContext.childId)
        }
        return txResult
    }

    fun listAchievements(familyId: String, childId: String): List<AchievementItemView> {
        val earnedByAchId = db.skillQuestQueries.selectChildAchievements(familyId = familyId, childId = childId)
            .executeAsList()
            .associateBy { it.achievement_id }

        return db.skillQuestQueries.selectAllAchievements().executeAsList().map { ach ->
            val earned = earnedByAchId[ach.id]
            AchievementItemView(
                achievementId = ach.id,
                slug = ach.slug,
                title = ach.title,
                description = ach.description,
                category = ach.category,
                isUnlocked = earned != null,
                earnedAt = earned?.earned_at
            )
        }
    }
}
