package com.skillquest.core.games

import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.AnswerFeedbackView
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.Difficulty
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.GameCatalogItemView
import com.skillquest.core.domain.GameCompletionResultView
import com.skillquest.core.domain.GameHistoryItemView
import com.skillquest.core.domain.GamePromptQuestionView
import com.skillquest.core.domain.GameSessionView
import com.skillquest.core.domain.MasteryStatus
import com.skillquest.core.domain.QuestionHintView
import com.skillquest.core.domain.RevealedAnswerView
import com.skillquest.core.domain.TemplateId
import com.skillquest.core.domain.WorldView
import com.skillquest.core.family.FamilyControlEngine
import com.skillquest.core.missions.MissionAndAchievementEngine
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.skills.SkillProgressionEngine
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Configuration-Driven Game Session Engine (PRD §4.3, §5.4, §7.3, §10.4).
 *
 * Security & Domain Invariants:
 * 1. `startGame` serves questions WITHOUT `correctAnswer` to the UI layer.
 * 2. `submitAnswer` checks answers in the core and returns instant feedback + explanation.
 * 3. `completeGame` never accepts score, passed, or token amounts from the UI; it computes
 *    everything from persisted session answers, checks clock tampering, updates `game_level`/`game_xp`
 *    separately from `SkillProgressionEngine`, posts `EARN` tokens via deterministic idempotency keys,
 *    and is 100% idempotent on repeat submissions.
 */
class GameSessionEngine(
    private val db: SkillQuestDatabase,
    private val familyEngine: FamilyControlEngine,
    private val skillEngine: SkillProgressionEngine,
    private val missionEngine: MissionAndAchievementEngine,
    private val tokens: TokenLedgerEngine,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort,
    private val supportedTemplateVersions: Map<TemplateId, Set<Int>> = mapOf(
        TemplateId.QUIZ_ADVENTURE to setOf(1),
        TemplateId.VISUAL_BUILDER to setOf(1),
        TemplateId.SPELLING_READING to setOf(1),
        TemplateId.LOGIC_PUZZLE to setOf(1)
    )
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun listWorlds(): List<WorldView> =
        db.skillQuestQueries.selectAllWorlds().executeAsList().map { w ->
            WorldView(
                id = w.id,
                slug = w.slug,
                name = w.name,
                subjectId = w.subject_id,
                subjectSlug = w.subject_slug,
                subjectName = w.subject_name,
                themeKey = w.theme_key
            )
        }

    fun listGamesForChild(
        childContext: ChildContext,
        worldSlug: String? = null,
        includeOtherAgeGroups: Boolean = false
    ): List<GameCatalogItemView> {
        val allowedSubjects = db.skillQuestQueries.selectAllowedSubjectIdsByChild(
            familyId = childContext.familyId,
            childId = childContext.childId
        ).executeAsList().toSet()

        val allowedDifficulties = db.skillQuestQueries.selectAllowedDifficultiesByChild(
            familyId = childContext.familyId,
            childId = childContext.childId
        ).executeAsList().mapNotNull { runCatching { Difficulty.valueOf(it) }.getOrNull() }.toSet()

        return db.skillQuestQueries.selectActiveGamesCatalog().executeAsList().mapNotNull { row ->
            val tpl = TemplateId.valueOf(row.template_id)
            val tplVer = row.template_version.toInt()
            if (tplVer !in supportedTemplateVersions[tpl].orEmpty()) return@mapNotNull null

            val gameAge = AgeGroup.valueOf(row.game_age_group)
            if (!includeOtherAgeGroups && gameAge != childContext.ageGroup) return@mapNotNull null
            if (allowedSubjects.isNotEmpty() && row.subject_id !in allowedSubjects) return@mapNotNull null
            val difficulty = Difficulty.valueOf(row.difficulty)
            if (allowedDifficulties.isNotEmpty() && difficulty !in allowedDifficulties) return@mapNotNull null
            if (worldSlug != null && row.world_slug != worldSlug) return@mapNotNull null

            GameCatalogItemView(
                gameId = row.game_id,
                slug = row.game_slug,
                title = row.game_title,
                ageGroup = gameAge,
                templateId = tpl,
                templateVersion = tplVer,
                worldId = row.world_id,
                worldSlug = row.world_slug,
                worldName = row.world_name,
                primarySkillId = row.skill_id,
                primarySkillName = row.skill_name,
                versionId = row.version_id,
                versionNumber = row.version_number.toInt(),
                difficulty = difficulty,
                durationMinutes = row.duration_minutes.toInt(),
                rewardTokens = row.reward_tokens,
                questionCount = minOf(row.question_count.toInt(), DEFAULT_SESSION_QUESTION_COUNT),
                questionBankSize = row.question_count.toInt(),
                minimumAccuracyPct = row.minimum_accuracy,
                instructions = row.instructions_json
            )
        }.sortedWith(
            compareBy<GameCatalogItemView>(
                { it.worldSlug },
                { difficultyOrder(it.difficulty) },
                { it.title }
            )
        )
    }

    private fun difficultyOrder(difficulty: Difficulty): Int = when (difficulty) {
        Difficulty.EASY -> 1
        Difficulty.MEDIUM -> 2
        Difficulty.HARD -> 3
        Difficulty.EXPERT -> 4
    }

    companion object {
        const val DEFAULT_SESSION_QUESTION_COUNT = 4
    }

    fun startGame(childContext: ChildContext, gameId: String): DomainResult<GameSessionView> {
        when (val clockCheck = familyEngine.checkAndRecordClockHealth()) {
            is DomainResult.Failure -> return clockCheck
            is DomainResult.Success -> Unit
        }

        val game = db.skillQuestQueries.selectGameById(gameId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Game $gameId not found"))
        val activeVersionId = game.active_version_id
            ?: return DomainResult.Failure(DomainError.Conflict("Game '${game.title}' has no active published version"))
        val version = db.skillQuestQueries.selectGameVersionById(activeVersionId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Active game version missing"))

        val tpl = TemplateId.valueOf(game.template_id)
        if (version.template_version.toInt() !in supportedTemplateVersions[tpl].orEmpty()) {
            return DomainResult.Failure(DomainError.Conflict("Client does not support templateVersion=${version.template_version}"))
        }

        val allowedDifficulties = db.skillQuestQueries.selectAllowedDifficultiesByChild(
            familyId = childContext.familyId,
            childId = childContext.childId
        ).executeAsList().mapNotNull { runCatching { Difficulty.valueOf(it) }.getOrNull() }.toSet()
        val gameDifficulty = Difficulty.valueOf(version.difficulty)
        if (allowedDifficulties.isNotEmpty() && gameDifficulty !in allowedDifficulties) {
            return DomainResult.Failure(
                DomainError.Forbidden("Challenge level '${gameDifficulty.name}' is not enabled by your parent")
            )
        }

        val allQuestions = db.skillQuestQueries.selectQuestionsByGameVersion(version.id).executeAsList()
        if (allQuestions.isEmpty()) {
            return DomainResult.Failure(DomainError.Conflict("Game '${game.title}' has zero configured questions"))
        }

        // For games with a rotating question bank (> DEFAULT_SESSION_QUESTION_COUNT questions),
        // prioritize unseen / least-recently-seen questions for this child and shuffle order & options
        // so replays always feel fresh. Smaller fixed-size games keep deterministic ordering.
        val isRotatingPool = allQuestions.size > DEFAULT_SESSION_QUESTION_COUNT
        val questions = if (isRotatingPool) {
            val recentIds = db.skillQuestQueries.selectRecentQuestionIdsByChild(
                familyId = childContext.familyId,
                childId = childContext.childId
            ).executeAsList()
            val recencyRank = mutableMapOf<String, Int>()
            recentIds.forEachIndexed { idx, qId ->
                if (qId !in recencyRank) recencyRank[qId] = idx
            }
            val unseen = allQuestions.filter { it.id !in recencyRank }.shuffled(Random.Default)
            val seenOldestFirst = allQuestions
                .filter { it.id in recencyRank }
                .sortedByDescending { recencyRank[it.id] ?: Int.MAX_VALUE }
            (unseen + seenOldestFirst).take(DEFAULT_SESSION_QUESTION_COUNT).shuffled(Random.Default)
        } else {
            allQuestions
        }

        val world = db.skillQuestQueries.selectAllWorlds().executeAsList().first { it.id == game.world_id }
        val sessionId = ids.newUuid()
        val nowStr = clock.nowUtc().toString()
        val monoMs = clock.monotonicMillis()

        db.transaction {
            db.skillQuestQueries.insertGameSession(
                id = sessionId,
                familyId = childContext.familyId,
                childId = childContext.childId,
                gameVersionId = version.id,
                startedAt = nowStr,
                startedMonotonicMs = monoMs,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            questions.forEachIndexed { idx, q ->
                db.skillQuestQueries.insertGameSessionQuestion(
                    familyId = childContext.familyId,
                    sessionId = sessionId,
                    questionId = q.id,
                    position = idx.toLong()
                )
            }
        }

        val promptViews = questions.mapIndexed { idx, q ->
            val decodedOptions = json.decodeFromString(ListSerializer(String.serializer()), q.options_json)
            GamePromptQuestionView(
                position = idx,
                questionId = q.id,
                prompt = q.prompt_json,
                options = if (isRotatingPool) decodedOptions.shuffled(Random.Default) else decodedOptions
            )
        }

        return DomainResult.Success(
            GameSessionView(
                sessionId = sessionId,
                gameId = game.id,
                gameTitle = game.title,
                worldName = world.name,
                templateId = tpl,
                instructions = version.instructions_json,
                rewardTokensOnPass = version.reward_tokens,
                minimumAccuracyPct = version.minimum_accuracy,
                questions = promptViews
            )
        )
    }

    fun submitAnswer(
        childContext: ChildContext,
        sessionId: String,
        position: Int,
        selectedOption: String,
        hintsUsed: Int = 0
    ): DomainResult<AnswerFeedbackView> {
        val session = db.skillQuestQueries.selectGameSessionById(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Game session $sessionId not found"))

        if (session.child_id != childContext.childId) {
            return DomainResult.Failure(DomainError.Forbidden("Session belongs to a different child profile"))
        }
        if (session.status != "IN_PROGRESS") {
            return DomainResult.Failure(DomainError.Conflict("Game session is already ${session.status}"))
        }

        val sessionQuestion = db.skillQuestQueries.selectGameSessionQuestions(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsList().firstOrNull { it.position.toInt() == position }
            ?: return DomainResult.Failure(DomainError.Validation("position", "Invalid question position $position"))

        val question = db.skillQuestQueries.selectQuestionById(sessionQuestion.question_id).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Question definition missing"))

        val allowedOptions = json.decodeFromString(ListSerializer(String.serializer()), question.options_json)
        if (selectedOption !in allowedOptions) {
            return DomainResult.Failure(DomainError.Validation("selectedOption", "Selected option is not valid for this question"))
        }

        val isCorrect = selectedOption == question.answer_json
        db.skillQuestQueries.recordGameSessionAnswer(
            answerJson = selectedOption,
            correct = if (isCorrect) 1L else 0L,
            answeredAt = clock.nowUtc().toString(),
            hintsUsed = hintsUsed.coerceAtLeast(0).toLong(),
            familyId = childContext.familyId,
            sessionId = sessionId,
            position = position.toLong()
        )

        return DomainResult.Success(
            AnswerFeedbackView(
                sessionId = sessionId,
                position = position,
                selectedOption = selectedOption,
                isCorrect = isCorrect,
                explanation = question.explanation_json
            )
        )
    }

    /**
     * Provides a non-spoiler guided hint and eliminates one remaining wrong option
     * so children can reason through the problem and retry without revealing the answer.
     */
    fun requestHint(
        childContext: ChildContext,
        sessionId: String,
        position: Int,
        alreadyEliminatedOptions: List<String> = emptyList()
    ): DomainResult<QuestionHintView> {
        val session = db.skillQuestQueries.selectGameSessionById(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Game session $sessionId not found"))

        if (session.child_id != childContext.childId) {
            return DomainResult.Failure(DomainError.Forbidden("Session belongs to a different child profile"))
        }
        if (session.status != "IN_PROGRESS") {
            return DomainResult.Failure(DomainError.Conflict("Game session is already ${session.status}"))
        }

        val sessionQuestion = db.skillQuestQueries.selectGameSessionQuestions(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsList().firstOrNull { it.position.toInt() == position }
            ?: return DomainResult.Failure(DomainError.Validation("position", "Invalid question position $position"))

        val question = db.skillQuestQueries.selectQuestionById(sessionQuestion.question_id).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Question definition missing"))

        val allowedOptions = json.decodeFromString(ListSerializer(String.serializer()), question.options_json)
        val wrongCandidates = allowedOptions.filter { it != question.answer_json && it !in alreadyEliminatedOptions }
        val eliminated = wrongCandidates.firstOrNull()
        val newHintsCount = sessionQuestion.hints_used.toInt() + 1

        val hintText = buildNonSpoilerHint(
            explanation = question.explanation_json,
            correctAnswer = question.answer_json,
            eliminatedOption = eliminated
        )

        return DomainResult.Success(
            QuestionHintView(
                sessionId = sessionId,
                position = position,
                hintText = hintText,
                eliminatedOption = eliminated,
                hintsUsedForQuestion = newHintsCount
            )
        )
    }

    /**
     * Explicitly reveals the authoritative correct answer and explanation only when
     * the child taps "Reveal Answer", allowing them to learn and retry the question.
     */
    fun revealAnswer(
        childContext: ChildContext,
        sessionId: String,
        position: Int
    ): DomainResult<RevealedAnswerView> {
        val session = db.skillQuestQueries.selectGameSessionById(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Game session $sessionId not found"))

        if (session.child_id != childContext.childId) {
            return DomainResult.Failure(DomainError.Forbidden("Session belongs to a different child profile"))
        }
        if (session.status != "IN_PROGRESS") {
            return DomainResult.Failure(DomainError.Conflict("Game session is already ${session.status}"))
        }

        val sessionQuestion = db.skillQuestQueries.selectGameSessionQuestions(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsList().firstOrNull { it.position.toInt() == position }
            ?: return DomainResult.Failure(DomainError.Validation("position", "Invalid question position $position"))

        val question = db.skillQuestQueries.selectQuestionById(sessionQuestion.question_id).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Question definition missing"))

        return DomainResult.Success(
            RevealedAnswerView(
                sessionId = sessionId,
                position = position,
                correctAnswer = question.answer_json,
                explanation = question.explanation_json
            )
        )
    }

    private fun buildNonSpoilerHint(
        explanation: String,
        correctAnswer: String,
        eliminatedOption: String?
    ): String {
        val trimmedAnswer = correctAnswer.trim()
        val masked = if (trimmedAnswer.length >= 2) {
            explanation.replace(trimmedAnswer, "___", ignoreCase = true)
        } else {
            // Single-character answers (e.g. "A", "5", "8"): replace only whole-word occurrences
            Regex("(?i)\\b${Regex.escape(trimmedAnswer)}\\b").replace(explanation, "___")
        }
        val elimNote = eliminatedOption?.let { "Ruled out '$it'. " }.orEmpty()
        return "${elimNote}Clue: $masked"
    }

    /**
     * Completes a game session idempotently.
     * Re-calling `completeGame` on an already-completed session returns the persisted result
     * without awarding duplicate XP or duplicate tokens (PRD §7.3 & §20).
     */
    suspend fun completeGame(
        childContext: ChildContext,
        sessionId: String
    ): DomainResult<GameCompletionResultView> {
        when (val clockCheck = familyEngine.checkAndRecordClockHealth()) {
            is DomainResult.Failure -> return clockCheck
            is DomainResult.Success -> Unit
        }

        val session = db.skillQuestQueries.selectGameSessionById(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Game session $sessionId not found"))

        if (session.child_id != childContext.childId) {
            return DomainResult.Failure(DomainError.Forbidden("Session belongs to a different child profile"))
        }

        val version = db.skillQuestQueries.selectGameVersionById(session.game_version_id).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Game version missing"))
        val game = db.skillQuestQueries.selectGameById(version.game_id).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Game missing"))

        // Idempotent fast-path if already completed
        val existingResult = db.skillQuestQueries.selectGameResultBySession(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsOneOrNull()
        if (existingResult != null) {
            val childRow = db.skillQuestQueries.selectChildById(childContext.familyId, childContext.childId).executeAsOne()
            val walletRow = db.skillQuestQueries.selectWalletByChild(childContext.familyId, childContext.childId).executeAsOne()
            val skillRow = db.skillQuestQueries.selectChildSkillProgress(childContext.familyId, childContext.childId, game.primary_skill_id).executeAsOneOrNull()
            return DomainResult.Success(
                GameCompletionResultView(
                    sessionId = sessionId,
                    gameTitle = game.title,
                    totalQuestions = (existingResult.correct_count + existingResult.incorrect_count).toInt(),
                    correctCount = existingResult.correct_count.toInt(),
                    incorrectCount = existingResult.incorrect_count.toInt(),
                    accuracyPct = existingResult.accuracy_pct,
                    durationSeconds = existingResult.duration_seconds,
                    passed = existingResult.passed == 1L,
                    xpAwarded = existingResult.xp_awarded,
                    newGameLevel = childRow.game_level,
                    newGameXp = childRow.game_xp,
                    tokensAwarded = existingResult.tokens_awarded,
                    newAvailableTokens = walletRow.available_balance,
                    updatedSkillStatus = skillRow?.mastery_status?.let { MasteryStatus.valueOf(it) } ?: MasteryStatus.NOT_STARTED,
                    newlyUnlockedAchievements = emptyList()
                )
            )
        }

        val sessionQuestions = db.skillQuestQueries.selectGameSessionQuestions(
            familyId = childContext.familyId,
            sessionId = sessionId
        ).executeAsList()

        if (sessionQuestions.any { it.answered_at == null }) {
            return DomainResult.Failure(
                DomainError.Validation("answers", "All questions must be answered before completing the game")
            )
        }

        val totalQ = sessionQuestions.size
        val correctCount = sessionQuestions.count { it.correct == 1L }
        val incorrectCount = totalQ - correctCount
        val accuracyPct = ((correctCount.toDouble() * 1000.0) / totalQ.toDouble()).roundToInt() / 10.0
        val passed = accuracyPct >= version.minimum_accuracy
        val durationSec = ((clock.monotonicMillis() - session.started_monotonic_ms) / 1000L).coerceAtLeast(1L)
        val independentNoHints = sessionQuestions.all { it.hints_used == 0L }

        val xpDelta = if (passed) 35L else 10L
        val tokensToAward = if (passed) version.reward_tokens else 0L

        // 1. Award tokens first via TokenLedgerEngine if passed (idempotent deterministic key!)
        if (tokensToAward > 0L) {
            when (val earnRes = tokens.postSystemEarn(
                familyId = childContext.familyId,
                childId = childContext.childId,
                amount = tokensToAward,
                sourceActivity = "GAME_COMPLETE",
                sourceEntityId = sessionId,
                idempotencyKey = DeterministicLedgerKeys.earnGameSession(sessionId),
                note = "Passed ${game.title} ($accuracyPct%)"
            )) {
                is DomainResult.Failure -> return earnRes
                is DomainResult.Success -> Unit
            }
        }

        // 2. Finalize session, game_results, game_xp/level, decoupled SkillProgressionEngine, missions & achievements atomically
        val nowStr = clock.nowUtc().toString()
        var newGameXp = 0L
        var newGameLevel = 1L
        var updatedSkillStatus = MasteryStatus.NOT_STARTED
        var unlockedAchievements: List<String> = emptyList()

        db.transaction {
            // Double-check inside tx in case of concurrent completion call
            if (db.skillQuestQueries.selectGameResultBySession(childContext.familyId, sessionId).executeAsOneOrNull() != null) {
                return@transaction
            }

            val childRow = db.skillQuestQueries.selectChildById(childContext.familyId, childContext.childId).executeAsOne()
            newGameXp = childRow.game_xp + xpDelta
            newGameLevel = 1L + (newGameXp / 100L)

            db.skillQuestQueries.markGameSessionCompleted(
                completedAt = nowStr,
                updatedAt = nowStr,
                familyId = childContext.familyId,
                sessionId = sessionId
            )

            db.skillQuestQueries.insertGameResult(
                id = ids.newUuid(),
                familyId = childContext.familyId,
                childId = childContext.childId,
                sessionId = sessionId,
                correctCount = correctCount.toLong(),
                incorrectCount = incorrectCount.toLong(),
                accuracyPct = accuracyPct,
                durationSeconds = durationSec,
                passed = if (passed) 1L else 0L,
                xpAwarded = xpDelta,
                tokensAwarded = tokensToAward,
                createdAt = nowStr
            )

            db.skillQuestQueries.updateChildGameXpAndLevel(
                gameXp = newGameXp,
                gameLevel = newGameLevel,
                updatedAt = nowStr,
                familyId = childContext.familyId,
                childId = childContext.childId
            )

            // Independent Academic Skill Progression update (never writes game_level; game_level never writes mastery!)
            updatedSkillStatus = skillEngine.recordChallengeAttemptInTx(
                familyId = childContext.familyId,
                childId = childContext.childId,
                skillId = game.primary_skill_id,
                challengeType = "GAME",
                correctCount = correctCount,
                incorrectCount = incorrectCount,
                durationSeconds = durationSec,
                independentNoHints = independentNoHints,
                passedChallenge = passed
            )

            if (passed) {
                missionEngine.recordPassedGameMissionsInTx(
                    familyId = childContext.familyId,
                    childId = childContext.childId,
                    ageGroupName = childRow.age_group
                )
                unlockedAchievements = missionEngine.evaluateAchievementsInTx(
                    familyId = childContext.familyId,
                    childId = childContext.childId,
                    latestAccuracyPct = accuracyPct
                )
            }
        }

        val finalChild = db.skillQuestQueries.selectChildById(childContext.familyId, childContext.childId).executeAsOne()
        val finalWallet = db.skillQuestQueries.selectWalletByChild(childContext.familyId, childContext.childId).executeAsOne()
        val finalSkill = db.skillQuestQueries.selectChildSkillProgress(childContext.familyId, childContext.childId, game.primary_skill_id).executeAsOneOrNull()

        return DomainResult.Success(
            GameCompletionResultView(
                sessionId = sessionId,
                gameTitle = game.title,
                totalQuestions = totalQ,
                correctCount = correctCount,
                incorrectCount = incorrectCount,
                accuracyPct = accuracyPct,
                durationSeconds = durationSec,
                passed = passed,
                xpAwarded = xpDelta,
                newGameLevel = finalChild.game_level,
                newGameXp = finalChild.game_xp,
                tokensAwarded = tokensToAward,
                newAvailableTokens = finalWallet.available_balance,
                updatedSkillStatus = finalSkill?.mastery_status?.let { MasteryStatus.valueOf(it) } ?: updatedSkillStatus,
                newlyUnlockedAchievements = unlockedAchievements
            )
        )
    }

    fun listGameHistory(familyId: String, childId: String, limit: Long = 30, offset: Long = 0): List<GameHistoryItemView> =
        db.skillQuestQueries.selectGameHistoryByChild(
            familyId = familyId,
            childId = childId,
            limit = limit.coerceIn(1, 100),
            offset = offset.coerceAtLeast(0)
        ).executeAsList().map { r ->
            GameHistoryItemView(
                resultId = r.id,
                sessionId = r.session_id,
                gameTitle = r.game_title,
                worldName = r.world_name,
                accuracyPct = r.accuracy_pct,
                passed = r.passed == 1L,
                xpAwarded = r.xp_awarded,
                tokensAwarded = r.tokens_awarded,
                completedAt = r.created_at
            )
        }
}
