package com.skillquest.core.skills

import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.ChildProgressOverview
import com.skillquest.core.domain.Difficulty
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.GameCatalogItemView
import com.skillquest.core.domain.LearningRecommendationView
import com.skillquest.core.domain.MasteryGatesConfig
import com.skillquest.core.domain.MasteryStatus
import com.skillquest.core.domain.MasteryWeightsConfig
import com.skillquest.core.domain.SkillMasteryAssessmentResult
import com.skillquest.core.domain.SkillTreeNodeView
import com.skillquest.core.domain.TemplateId
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.days

/**
 * Centralized Skill Progression Engine (PRD §5).
 *
 * Invariant (PRD §5.4): Operates strictly independently of `child_profiles.game_level` / `game_xp`.
 * Time spent playing games or accumulating XP NEVER grants `MASTERED` status:
 * - Completing games records attempts, accuracy, independence, and the `GAME` challenge type.
 * - Weak skills (< 70% accuracy) transition to `NEEDS_REVISION` and are prioritized in recommendations.
 * - High-accuracy game performance (>= 80%) transitions to `ASSESSMENT_READY`, never skipping the
 *   required multi-challenge-type + retention assessment mastery gates (PRD §5.3).
 */
class SkillProgressionEngine(
    private val db: SkillQuestDatabase,
    private val tokens: TokenLedgerEngine,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Updates academic skill progress inside an active database transaction after a challenge completes.
     */
    internal fun recordChallengeAttemptInTx(
        familyId: String,
        childId: String,
        skillId: String,
        challengeType: String,
        correctCount: Int,
        incorrectCount: Int,
        durationSeconds: Long,
        independentNoHints: Boolean,
        passedChallenge: Boolean
    ): MasteryStatus {
        val level = db.skillQuestQueries.selectFirstSkillLevel(skillId).executeAsOneOrNull()
            ?: return MasteryStatus.NOT_STARTED

        val nowStr = clock.nowUtc().toString()
        val existing = db.skillQuestQueries.selectChildSkillProgress(
            familyId = familyId,
            childId = childId,
            skillId = skillId
        ).executeAsOneOrNull()

        if (passedChallenge) {
            db.skillQuestQueries.insertChildSkillChallengeType(
                familyId = familyId,
                childId = childId,
                skillLevelId = level.id,
                challengeType = challengeType,
                firstPassedAt = nowStr
            )
        }

        val totalQuestionsThisRun = (correctCount + incorrectCount).coerceAtLeast(1)
        val prevAttempts = existing?.total_attempts ?: 0L
        val prevCorrect = existing?.correct_answers ?: 0L
        val prevIncorrect = existing?.incorrect_answers ?: 0L
        val prevRetries = existing?.total_retries ?: 0L
        val prevAvgSec = existing?.avg_completion_seconds ?: durationSeconds

        val newAttempts = prevAttempts + 1L
        val newCorrect = prevCorrect + correctCount.toLong()
        val newIncorrect = prevIncorrect + incorrectCount.toLong()
        val newRetries = if (prevAttempts > 0L) prevRetries + 1L else 0L
        val newAvgSec = ((prevAvgSec * prevAttempts) + durationSeconds) / newAttempts

        val cumulativeTotalAnswered = (newCorrect + newIncorrect).coerceAtLeast(1L)
        val cumulativeAccuracyPct = (newCorrect.toDouble() * 100.0) / cumulativeTotalAnswered.toDouble()

        val settingsRow = db.skillQuestQueries.selectLatestPlatformSettings().executeAsOneOrNull()
        val weights = settingsRow?.let {
            runCatching { json.decodeFromString(MasteryWeightsConfig.serializer(), it.mastery_weights_json) }.getOrNull()
        } ?: MasteryWeightsConfig()
        val gates = settingsRow?.let {
            runCatching { json.decodeFromString(MasteryGatesConfig.serializer(), it.mastery_gates_json) }.getOrNull()
        } ?: MasteryGatesConfig()

        val distinctTypes = db.skillQuestQueries.selectDistinctChallengeTypesForLevel(
            familyId = familyId,
            childId = childId,
            skillLevelId = level.id
        ).executeAsList()

        val independenceScore = if (independentNoHints) 100.0 else 50.0
        val retentionScore = if (existing?.latest_assessment_score != null && existing.retention_due_at == null) 100.0 else 0.0
        val runAccuracyPct = (correctCount.toDouble() * 100.0) / totalQuestionsThisRun.toDouble()
        val consistencyScore = (100.0 - kotlin.math.abs(cumulativeAccuracyPct - runAccuracyPct)).coerceIn(0.0, 100.0)

        val weightedMasteryScore = (
            (cumulativeAccuracyPct * weights.accuracyWeightPct) +
                (independenceScore * weights.independentCompletionWeightPct) +
                (retentionScore * weights.retentionAssessmentWeightPct) +
                (consistencyScore * weights.consistencyWeightPct)
            ) / 100.0

        // Strict Mastery Gates (PRD §5.3 & §5.4): playing games alone CANNOT reach MASTERED
        // without passing an assessment (>= 80%), >= 2 distinct challenge types, and retention pass!
        val assessmentScore = existing?.latest_assessment_score ?: 0.0
        val hasRetentionPass = !gates.requireRetentionPass || ("REVISION" in distinctTypes)
        val meetsAllMasteryGates =
            assessmentScore >= gates.minAssessmentScorePct &&
                distinctTypes.size >= gates.minDistinctChallengeTypes &&
                hasRetentionPass

        val nextStatus = when {
            existing?.mastery_status == MasteryStatus.MASTERED.name -> MasteryStatus.MASTERED
            meetsAllMasteryGates -> MasteryStatus.MASTERED
            cumulativeAccuracyPct < 70.0 -> MasteryStatus.NEEDS_REVISION
            cumulativeAccuracyPct >= 80.0 && passedChallenge -> MasteryStatus.ASSESSMENT_READY
            else -> MasteryStatus.IN_PROGRESS
        }

        db.skillQuestQueries.upsertChildSkillProgress(
            id = existing?.id ?: ids.newUuid(),
            familyId = familyId,
            childId = childId,
            skillId = skillId,
            currentLevelId = level.id,
            totalAttempts = newAttempts,
            correctAnswers = newCorrect,
            incorrectAnswers = newIncorrect,
            totalRetries = newRetries,
            avgCompletionSeconds = newAvgSec,
            latestAssessmentScore = existing?.latest_assessment_score,
            retentionDueAt = existing?.retention_due_at,
            masteryScore = ((weightedMasteryScore * 100.0).roundToInt() / 100.0),
            masteryStatus = nextStatus.name,
            createdAt = existing?.created_at ?: nowStr,
            updatedAt = nowStr
        )

        return nextStatus
    }

    fun getSkillTreeForChild(familyId: String, childId: String): DomainResult<List<SkillTreeNodeView>> {
        val child = db.skillQuestQueries.selectChildById(familyId = familyId, childId = childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Child $childId not found"))

        val skillsForAge = db.skillQuestQueries.selectSkillsByAgeGroup(child.age_group).executeAsList()
        val progressBySkillId = db.skillQuestQueries.selectAllChildSkillProgress(
            familyId = familyId,
            childId = childId
        ).executeAsList().associateBy { it.skill_id }

        val nodes = skillsForAge.map { sk ->
            val firstLevel = db.skillQuestQueries.selectFirstSkillLevel(sk.id).executeAsOneOrNull()
            val prog = progressBySkillId[sk.id]
            val totalAns = ((prog?.correct_answers ?: 0L) + (prog?.incorrect_answers ?: 0L))
            val acc = if (totalAns > 0L) {
                (((prog?.correct_answers ?: 0L).toDouble() * 1000.0 / totalAns.toDouble()).roundToInt()) / 10.0
            } else {
                0.0
            }
            val levelId = prog?.current_level_id ?: firstLevel?.id
            val challengeTypes = if (levelId != null) {
                db.skillQuestQueries.selectDistinctChallengeTypesForLevel(
                    familyId = familyId,
                    childId = childId,
                    skillLevelId = levelId
                ).executeAsList()
            } else {
                emptyList()
            }

            SkillTreeNodeView(
                skillId = sk.id,
                skillSlug = sk.slug,
                skillName = sk.name,
                subjectName = sk.subject_name,
                worldSlug = sk.world_slug,
                worldName = sk.world_name,
                currentLevelNumber = (prog?.level_number ?: firstLevel?.level_number ?: 1L).toInt(),
                currentLevelTitle = prog?.level_title ?: firstLevel?.title ?: "Level 1",
                totalAttempts = prog?.total_attempts ?: 0L,
                correctAnswers = prog?.correct_answers ?: 0L,
                incorrectAnswers = prog?.incorrect_answers ?: 0L,
                accuracyPct = acc,
                distinctChallengeTypesCompleted = challengeTypes,
                masteryScore = prog?.mastery_score ?: 0.0,
                masteryStatus = prog?.mastery_status?.let { MasteryStatus.valueOf(it) } ?: MasteryStatus.NOT_STARTED
            )
        }
        return DomainResult.Success(nodes)
    }

    fun getChildProgressOverview(familyId: String, childId: String): DomainResult<ChildProgressOverview> {
        val child = db.skillQuestQueries.selectChildById(familyId = familyId, childId = childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Child $childId not found"))

        val nodes = when (val tree = getSkillTreeForChild(familyId, childId)) {
            is DomainResult.Success -> tree.value
            is DomainResult.Failure -> return tree
        }

        val passedGames = db.skillQuestQueries.countPassedGamesByChild(familyId = familyId, childId = childId)
            .executeAsOne()

        val progression = TokenProgressionCoordinator(db = db, clock = clock)
        val snap = progression.computeProgressSnapshot(familyId = familyId, childId = childId)
        val streakDays = progression.computeAndSyncDailyStreakDays(familyId = familyId, childId = childId)
        val nextSkill = nodes.firstOrNull {
            it.masteryStatus == MasteryStatus.NEEDS_REVISION ||
                it.masteryStatus == MasteryStatus.IN_PROGRESS ||
                it.masteryStatus == MasteryStatus.NOT_STARTED
        }?.skillName

        return DomainResult.Success(
            ChildProgressOverview(
                childId = childId,
                gameLevel = snap.adventureLevel,
                gameXp = snap.lifetimeEarnedTokens,
                xpForNextGameLevel = snap.tokensRemainingForNextLevel,
                lifetimeEarnedTokens = snap.lifetimeEarnedTokens,
                tokensPerLevel = snap.tokensPerLevel,
                tokensIntoCurrentLevel = snap.tokensIntoCurrentLevel,
                tokensRemainingForNextLevel = snap.tokensRemainingForNextLevel,
                requiredWorldsForNextLevel = snap.requiredWorldsForNextLevel,
                completedWorldsForNextLevel = snap.completedWorldsForNextLevel,
                worldExplorerStatuses = snap.worldExplorerStatuses,
                levelUpBlockerNote = snap.levelUpBlockerNote,
                streakDays = streakDays,
                totalGamesPassed = passedGames,
                skillNodes = nodes,
                skillsInProgressCount = nodes.count { it.masteryStatus == MasteryStatus.IN_PROGRESS },
                skillsNeedingRevisionCount = nodes.count { it.masteryStatus == MasteryStatus.NEEDS_REVISION },
                skillsAssessmentReadyCount = nodes.count { it.masteryStatus == MasteryStatus.ASSESSMENT_READY },
                skillsMasteredCount = nodes.count { it.masteryStatus == MasteryStatus.MASTERED },
                nextUnlockableSkillName = nextSkill
            )
        )
    }

    /**
     * Adaptive Recommendations (PRD §5.5):
     * 1. Priority 1: Weak skills (`NEEDS_REVISION`, accuracy < 70%) for targeted revision.
     * 2. Priority 2: `IN_PROGRESS` skills building towards 80% assessment readiness.
     * 3. Priority 3: Fresh `NOT_STARTED` skills in the child's age segment.
     */
    fun getAdaptiveRecommendations(
        familyId: String,
        childId: String,
        availableGames: List<GameCatalogItemView>
    ): DomainResult<List<LearningRecommendationView>> {
        val nodes = when (val tree = getSkillTreeForChild(familyId, childId)) {
            is DomainResult.Success -> tree.value
            is DomainResult.Failure -> return tree
        }
        val nodeBySkillId = nodes.associateBy { it.skillId }

        val ranked = availableGames.mapNotNull { game ->
            val node = nodeBySkillId[game.primarySkillId] ?: return@mapNotNull null
            when (node.masteryStatus) {
                MasteryStatus.NEEDS_REVISION -> LearningRecommendationView(
                    game = game,
                    reason = "Revision recommended (${node.accuracyPct}% accuracy in ${node.skillName})",
                    priorityRank = 1
                )
                MasteryStatus.IN_PROGRESS -> LearningRecommendationView(
                    game = game,
                    reason = "Continue building ${node.skillName} (${node.accuracyPct}% accuracy)",
                    priorityRank = 2
                )
                MasteryStatus.NOT_STARTED -> LearningRecommendationView(
                    game = game,
                    reason = "Start new skill: ${node.skillName}",
                    priorityRank = 3
                )
                MasteryStatus.ASSESSMENT_READY -> LearningRecommendationView(
                    game = game,
                    reason = "Practice while Assessment Ready in ${node.skillName}",
                    priorityRank = 4
                )
                MasteryStatus.MASTERED -> null
            }
        }.sortedWith(compareBy<LearningRecommendationView> { it.priorityRank }.thenBy { it.game.worldName })

        return DomainResult.Success(ranked.take(4))
    }

    /**
     * Full Phase 2 Mastery & Retention Assessment Engine (PRD §5.3 & §5.5):
     * Evaluates `STANDARD` or `RETENTION` assessments, writes `assessment_attempts` and
     * `skill_mastery_events`, enforces all configurable gates (>=80% assessment, >=2 distinct
     * challenge types, and retention pass), awards 30 mastery tokens once upon reaching `MASTERED`,
     * and blocks advancement when unmet.
     */
    suspend fun submitFormalSkillAssessment(
        familyId: String,
        childId: String,
        skillId: String,
        assessmentType: String,
        scorePct: Double,
        independentNoHints: Boolean = true
    ): DomainResult<SkillMasteryAssessmentResult> {
        if (assessmentType != "STANDARD" && assessmentType != "RETENTION") {
            return DomainResult.Failure(DomainError.Validation("assessmentType", "Must be STANDARD or RETENTION"))
        }
        val level = db.skillQuestQueries.selectFirstSkillLevel(skillId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Skill level not found for skill $skillId"))
        val assessment = db.skillQuestQueries.selectAssessmentsBySkillLevel(level.id).executeAsList()
            .firstOrNull { it.type == assessmentType }
            ?: return DomainResult.Failure(DomainError.NotFound("No $assessmentType assessment configured for skill $skillId"))

        val settingsRow = db.skillQuestQueries.selectLatestPlatformSettings().executeAsOneOrNull()
        val settingsVersion = settingsRow?.version ?: 1L
        val weights = settingsRow?.let {
            runCatching { json.decodeFromString(MasteryWeightsConfig.serializer(), it.mastery_weights_json) }.getOrNull()
        } ?: MasteryWeightsConfig()
        val gates = settingsRow?.let {
            runCatching { json.decodeFromString(MasteryGatesConfig.serializer(), it.mastery_gates_json) }.getOrNull()
        } ?: MasteryGatesConfig()

        val passed = scorePct >= maxOf(assessment.passing_score, gates.minAssessmentScorePct)
        val now = clock.nowUtc()
        val nowStr = now.toString()

        val existing = db.skillQuestQueries.selectChildSkillProgress(familyId, childId, skillId).executeAsOneOrNull()
        val challengeType = if (assessmentType == "RETENTION") "REVISION" else "ASSESSMENT"

        var newMasteryStatus = MasteryStatus.IN_PROGRESS
        var newMasteryScore = 0.0
        var shouldAwardMasteryTokens = false

        db.transaction {
            db.skillQuestQueries.insertAssessmentAttempt(
                id = ids.newUuid(),
                familyId = familyId,
                childId = childId,
                assessmentId = assessment.id,
                startedAt = nowStr,
                submittedAt = nowStr,
                scorePct = scorePct,
                passed = if (passed) 1L else 0L,
                independent = if (independentNoHints) 1L else 0L,
                retryCount = 0L,
                answersJson = "{}",
                createdAt = nowStr
            )

            if (passed) {
                db.skillQuestQueries.insertChildSkillChallengeType(
                    familyId = familyId,
                    childId = childId,
                    skillLevelId = level.id,
                    challengeType = challengeType,
                    firstPassedAt = nowStr
                )
            }

            val distinctTypes = db.skillQuestQueries.selectDistinctChallengeTypesForLevel(familyId, childId, level.id)
                .executeAsList()

            val prevAcc = if (existing != null && (existing.correct_answers + existing.incorrect_answers) > 0L) {
                (existing.correct_answers.toDouble() * 100.0) / (existing.correct_answers + existing.incorrect_answers).toDouble()
            } else {
                scorePct
            }

            val bestAssessmentScore = maxOf(existing?.latest_assessment_score ?: 0.0, scorePct)
            val retentionPassed = ("REVISION" in distinctTypes)
            val retentionScore = if (retentionPassed) scorePct else 0.0
            val independenceScore = if (independentNoHints) 100.0 else 50.0
            val consistencyScore = (100.0 - kotlin.math.abs(prevAcc - scorePct)).coerceIn(0.0, 100.0)

            newMasteryScore = (
                (prevAcc * weights.accuracyWeightPct) +
                    (independenceScore * weights.independentCompletionWeightPct) +
                    (retentionScore * weights.retentionAssessmentWeightPct) +
                    (consistencyScore * weights.consistencyWeightPct)
                ) / 100.0
            newMasteryScore = ((newMasteryScore * 100.0).roundToInt() / 100.0)

            val meetsAllGates =
                bestAssessmentScore >= gates.minAssessmentScorePct &&
                    distinctTypes.size >= gates.minDistinctChallengeTypes &&
                    (!gates.requireRetentionPass || retentionPassed)

            newMasteryStatus = when {
                existing?.mastery_status == MasteryStatus.MASTERED.name -> MasteryStatus.MASTERED
                meetsAllGates -> MasteryStatus.MASTERED
                !passed -> MasteryStatus.NEEDS_REVISION
                else -> MasteryStatus.ASSESSMENT_READY
            }

            val retentionDue = if (assessmentType == "STANDARD" && passed && !retentionPassed) {
                (now + 3.days).toString()
            } else {
                null
            }

            if (existing == null) {
                db.skillQuestQueries.upsertChildSkillProgress(
                    id = ids.newUuid(),
                    familyId = familyId,
                    childId = childId,
                    skillId = skillId,
                    currentLevelId = level.id,
                    totalAttempts = 1L,
                    correctAnswers = if (passed) 1L else 0L,
                    incorrectAnswers = if (passed) 0L else 1L,
                    totalRetries = 0L,
                    avgCompletionSeconds = 60L,
                    latestAssessmentScore = bestAssessmentScore,
                    retentionDueAt = retentionDue,
                    masteryScore = newMasteryScore,
                    masteryStatus = newMasteryStatus.name,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            } else {
                db.skillQuestQueries.updateChildSkillProgressAssessment(
                    latestAssessmentScore = bestAssessmentScore,
                    retentionDueAt = retentionDue,
                    masteryScore = newMasteryScore,
                    masteryStatus = newMasteryStatus.name,
                    updatedAt = nowStr,
                    familyId = familyId,
                    childId = childId,
                    skillId = skillId
                )
            }

            val eventType = when {
                newMasteryStatus == MasteryStatus.MASTERED && existing?.mastery_status != MasteryStatus.MASTERED.name -> {
                    shouldAwardMasteryTokens = true
                    "MASTERED"
                }
                assessmentType == "RETENTION" && passed -> "RETENTION_PASSED"
                assessmentType == "RETENTION" && !passed -> "RETENTION_FAILED"
                else -> null
            }

            if (eventType != null) {
                db.skillQuestQueries.insertSkillMasteryEvent(
                    id = ids.newUuid(),
                    familyId = familyId,
                    childId = childId,
                    skillLevelId = level.id,
                    event = eventType,
                    scoreBreakdownJson = """{"accuracy":$prevAcc,"assessment":$bestAssessmentScore,"masteryScore":$newMasteryScore}""",
                    settingsVersion = settingsVersion,
                    createdAt = nowStr
                )
            }
        }

        var awarded = 0L
        if (shouldAwardMasteryTokens && level.mastery_reward_tokens > 0L) {
            val res = tokens.postSystemEarn(
                familyId = familyId,
                childId = childId,
                amount = level.mastery_reward_tokens,
                sourceActivity = "SKILL_MASTERY",
                sourceEntityId = level.id,
                idempotencyKey = DeterministicLedgerKeys.earnMastery(childId, level.id),
                note = "Mastered skill level: ${level.title}"
            )
            if (res is DomainResult.Success) {
                awarded = level.mastery_reward_tokens
            }
        }

        return DomainResult.Success(
            SkillMasteryAssessmentResult(
                skillId = skillId,
                assessmentType = assessmentType,
                scorePct = scorePct,
                passed = passed,
                newMasteryScore = newMasteryScore,
                newMasteryStatus = newMasteryStatus,
                tokensAwarded = awarded
            )
        )
    }

    /**
     * Advancement Guard (PRD §5.5): returns true only if prerequisite skill (if any) is `MASTERED`.
     */
    fun canUnlockDependentSkill(familyId: String, childId: String, skillId: String): Boolean {
        val skill = db.skillQuestQueries.selectSkillById(skillId).executeAsOneOrNull() ?: return false
        val prereqId = skill.prerequisite_skill_id ?: return true
        val prog = db.skillQuestQueries.selectChildSkillProgress(familyId, childId, prereqId).executeAsOneOrNull()
        return prog?.mastery_status == MasteryStatus.MASTERED.name
    }
}
