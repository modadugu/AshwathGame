package com.skillquest.core

import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.MasteryStatus
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.domain.RewardAvailability
import com.skillquest.core.domain.TemplateId
import com.skillquest.core.platform.JvmDatabaseFactory
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.HardwareSecretPort
import com.skillquest.core.ports.UnverifiedDeviceControlAdapter
import com.skillquest.db.SkillQuestDatabase
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant

private class Phase1TestClock(
    var now: Instant = Instant.parse("2026-12-14T15:00:00Z"),
    var monoMs: Long = 5_000_000L
) : ClockPort {
    override fun nowUtc(): Instant = now
    override fun monotonicMillis(): Long = monoMs
    override fun bootId(): String = "phase1-test-boot"
}

private class Phase1TestSecret : HardwareSecretPort {
    override fun getDevicePepper(): ByteArray = "phase1-hw-secret-pepper-256bit".encodeToByteArray()
}

class Phase1LearningMvpTest {

    private fun setupInstalledAuthority(clock: Phase1TestClock = Phase1TestClock()): LocalAuthority {
        val db = SkillQuestDatabase(JvmDatabaseFactory.createDriver())
        val adapter = UnverifiedDeviceControlAdapter(
            platform = PlatformType.ANDROID,
            mechanism = EnforcementMechanism.ANDROID_STANDARD,
            clock = clock,
            initialStatus = EnforcementStatus.NOT_CONNECTED,
            missingPermissions = listOf("PACKAGE_USAGE_STATS", "SYSTEM_ALERT_WINDOW")
        )
        val authority = LocalAuthority(
            db = db,
            clock = clock,
            ids = RandomUuidGenerator(),
            hardwareSecretPort = Phase1TestSecret(),
            deviceAdapter = adapter,
            pinPbkdf2Iterations = 10_000
        )
        val packFile = findRepoFile("content/packs/starter-v1/pack.json")
        assertNotNull(packFile, "content/packs/starter-v1/pack.json must exist")
        val installed = authority.contentInstaller.installBundledPackJson(packFile.readText(Charsets.UTF_8))
        assertIs<DomainResult.Success<*>>(installed)
        return authority
    }

    @Test
    fun install12GamesAcross4Worlds_andFilterByChildAgeGroupAndAllowedSubjects() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Quest Family", "America/New_York", "Elena", "246810").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("246810").getOrThrow()

        val worlds = authority.games.listWorlds()
        assertEquals(5, worlds.size)
        assertEquals(
            setOf("math-kingdom", "word-explorer", "science-galaxy", "logic-universe", "brain-teaser-arena"),
            worlds.map { it.slug }.toSet()
        )

        val explorer = authority.family.createChild(parentCtx, "Mia", 2021, AgeGroup.EXPLORER_4_6, "K").getOrThrow()
        val builder = authority.family.createChild(parentCtx, "Nia", 2019, AgeGroup.BUILDER_6_7, "1").getOrThrow()
        val adventurer = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        val pioneer = authority.family.createChild(parentCtx, "Aarav", 2016, AgeGroup.PIONEER_10_11, "5").getOrThrow()
        val champion = authority.family.createChild(parentCtx, "Sam", 2014, AgeGroup.CHAMPION_10_13, "6").getOrThrow()

        val explorerCtx = authority.family.selectChildProfile(family.id, explorer.id).getOrThrow()
        val builderCtx = authority.family.selectChildProfile(family.id, builder.id).getOrThrow()
        val adventurerCtx = authority.family.selectChildProfile(family.id, adventurer.id).getOrThrow()
        val pioneerCtx = authority.family.selectChildProfile(family.id, pioneer.id).getOrThrow()
        val championCtx = authority.family.selectChildProfile(family.id, champion.id).getOrThrow()

        val explorerGames = authority.games.listGamesForChild(explorerCtx)
        val builderGames = authority.games.listGamesForChild(builderCtx)
        val adventurerGames = authority.games.listGamesForChild(adventurerCtx)
        val pioneerGames = authority.games.listGamesForChild(pioneerCtx)
        val championGames = authority.games.listGamesForChild(championCtx)

        // 30 per age group x 5 age groups = 150 total level-specific games (2 per level x 3 levels x 5 worlds x 5 age groups)!
        assertEquals(30, explorerGames.size)
        assertEquals(30, builderGames.size)
        assertEquals(30, adventurerGames.size)
        assertEquals(30, pioneerGames.size)
        assertEquals(30, championGames.size)

        val all150 = explorerGames + builderGames + adventurerGames + pioneerGames + championGames
        assertEquals(150, all150.map { it.slug }.toSet().size)
        assertTrue(all150.all { it.questionBankSize in 12..15 })
        assertEquals(
            setOf(TemplateId.QUIZ_ADVENTURE, TemplateId.VISUAL_BUILDER, TemplateId.SPELLING_READING, TemplateId.LOGIC_PUZZLE),
            all150.map { it.templateId }.toSet()
        )

        // Allowed subjects filter: restrict a child strictly to Mathematics -> sees all 6 Math Kingdom games (2 per level)
        val mathSubjId = worlds.first { it.slug == "math-kingdom" }.subjectId
        val mathOnlyChild = authority.family.createChild(
            parentContext = parentCtx,
            displayName = "MathFocused",
            birthYear = 2018,
            ageGroup = AgeGroup.ADVENTURER_7_9,
            gradeLevel = "3",
            allowedSubjectIds = listOf(mathSubjId)
        ).getOrThrow()
        val mathCtx = authority.family.selectChildProfile(family.id, mathOnlyChild.id).getOrThrow()
        val filtered = authority.games.listGamesForChild(mathCtx)
        assertEquals(6, filtered.size)
        assertTrue(filtered.all { it.worldSlug == "math-kingdom" })
    }

    @Test
    fun endToEndGamePlaythrough_checksAnswers_awardsTokensIdempotentlyOnce_andUnlocksAchievements() = runTest {
        val clock = Phase1TestClock()
        val authority = setupInstalledAuthority(clock)
        val family = authority.family.setupFamily("Play Family", "America/New_York", "Elena", "246810").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("246810").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val multGame = authority.games.listGamesForChild(childCtx, worldSlug = "math-kingdom")
            .single { it.slug == "multiplication-challenge" }
        val session = authority.games.startGame(childCtx, multGame.gameId).getOrThrow()
        assertEquals(4, session.questions.size)

        // Submit all 4 authoritative correct answers
        session.questions.forEach { q ->
            val ans = authority.db.skillQuestQueries.selectQuestionById(q.questionId).executeAsOne().answer_json
            val fb = authority.games.submitAnswer(childCtx, session.sessionId, q.position, ans).getOrThrow()
            assertTrue(fb.isCorrect)
            assertTrue(fb.explanation.isNotBlank())
        }

        clock.monoMs += 45_000L

        // Call completeGame 6 times concurrently -> tokens & XP awarded strictly ONCE!
        val results = (1..6).map {
            async { authority.games.completeGame(childCtx, session.sessionId) }
        }.awaitAll()

        assertTrue(results.all { it is DomainResult.Success })
        val completed = results.first().getOrThrow()
        assertTrue(completed.passed)
        assertEquals(100.0, completed.accuracyPct)
        assertEquals(7L, completed.tokensAwarded) // 5 base + 2 Fresh World Daily Bonus
        assertEquals(2L, completed.dailyBonusTokens)
        assertEquals(7L, completed.newAvailableTokens)

        val wallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(7L, wallet.availableBalance)
        assertEquals(1, authority.tokens.listTransactions(family.id, child.id).getOrThrow().size)
        assertTrue(authority.tokens.verifyLedgerReconciliation(family.id, child.id).getOrThrow().isBalanced)

        // Achievements unlocked: First Quest Complete & Accuracy Ace (100%)
        val unlockedSlugs = authority.missions.listAchievements(family.id, child.id)
            .filter { it.isUnlocked }
            .map { it.slug }
            .toSet()
        assertTrue("first-quest" in unlockedSlugs)
        assertTrue("accuracy-ace" in unlockedSlugs)
    }

    @Test
    fun gameLevelAndAcademicSkillMasteryAreIndependent_playingGamesAloneNeverGrantsMastered() = runTest {
        val clock = Phase1TestClock()
        val authority = setupInstalledAuthority(clock)
        val family = authority.family.setupFamily("Mastery Family", "UTC", "Chris", "135790").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("135790").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Sam", 2014, AgeGroup.CHAMPION_10_13, "6").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val codeBreaker = authority.games.listGamesForChild(childCtx, worldSlug = "logic-universe")
            .first { it.slug == "code-breaker" }

        // Play and pass Code Breaker 10 times in ONE world -> soft brake kicks in after 3 passes,
        // and multi-world gate holds level at 0 until other worlds are explored!
        repeat(10) {
            val sess = authority.games.startGame(childCtx, codeBreaker.gameId).getOrThrow()
            sess.questions.forEach { q ->
                val ans = authority.db.skillQuestQueries.selectQuestionById(q.questionId).executeAsOne().answer_json
                authority.games.submitAnswer(childCtx, sess.sessionId, q.position, ans).getOrThrow()
            }
            clock.monoMs += 20_000L
            authority.games.completeGame(childCtx, sess.sessionId).getOrThrow()
        }

        val overview = authority.skills.getChildProgressOverview(family.id, child.id).getOrThrow()
        assertEquals(0L, overview.gameLevel) // Single-world farming cannot bypass the 3-world level-up gate
        assertEquals(1, overview.completedWorldsForNextLevel)
        assertTrue(overview.lifetimeEarnedTokens > 0L)

        // Academic skill mastery MUST NOT be MASTERED (requires >= 2 challenge types + formal assessment + retention!)
        val logicSkill = overview.skillNodes.single { it.skillSlug == "pattern-algorithms" }
        assertEquals(MasteryStatus.ASSESSMENT_READY, logicSkill.masteryStatus)
        assertEquals(0, overview.skillsMasteredCount)
    }

    @Test
    fun adaptiveRecommendations_prioritizeWeakSkillsBelow70PercentAccuracyForRevision() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Adaptive Family", "UTC", "Robin", "112244").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("112244").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val planetGame = authority.games.listGamesForChild(childCtx, worldSlug = "science-galaxy")
            .single { it.slug == "planet-discovery" }
        val sess = authority.games.startGame(childCtx, planetGame.gameId).getOrThrow()
        // Score 1/4 (25% < 70%) -> weak skill!
        sess.questions.forEachIndexed { idx, q ->
            val correct = authority.db.skillQuestQueries.selectQuestionById(q.questionId).executeAsOne().answer_json
            val choice = if (idx == 0) correct else q.options.first { it != correct }
            authority.games.submitAnswer(childCtx, sess.sessionId, q.position, choice).getOrThrow()
        }
        val completed = authority.games.completeGame(childCtx, sess.sessionId).getOrThrow()

        assertFalse(completed.passed)
        assertEquals(0L, completed.tokensAwarded) // Failed games do NOT earn tokens!
        assertEquals(MasteryStatus.NEEDS_REVISION, completed.updatedSkillStatus)

        val allGames = authority.games.listGamesForChild(childCtx)
        val recs = authority.skills.getAdaptiveRecommendations(family.id, child.id, allGames).getOrThrow()
        assertTrue(recs.isNotEmpty())
        assertEquals("science-galaxy", recs.first().game.worldSlug)
        assertEquals(planetGame.primarySkillId, recs.first().game.primarySkillId)
        assertEquals(1, recs.first().priorityRank)
        assertTrue(recs.first().reason.contains("Revision recommended"))
    }

    @Test
    fun dailyMissions_autoIncrementOnGamePass_andClaimRewardIdempotentlyOnce() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Mission Family", "UTC", "Alex", "778899").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("778899").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Mia", 2021, AgeGroup.EXPLORER_4_6, "K").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val numQuest = authority.games.listGamesForChild(childCtx, worldSlug = "math-kingdom")
            .first { it.slug == "number-quest" }
        val sess = authority.games.startGame(childCtx, numQuest.gameId).getOrThrow()
        sess.questions.forEach { q ->
            val ans = authority.db.skillQuestQueries.selectQuestionById(q.questionId).executeAsOne().answer_json
            authority.games.submitAnswer(childCtx, sess.sessionId, q.position, ans).getOrThrow()
        }
        authority.games.completeGame(childCtx, sess.sessionId).getOrThrow() // +3 game tokens

        val missions = authority.missions.listDailyMissions(childCtx)
        val singleQuestMission = missions.first { it.slug == "daily-explorer-play" }
        assertTrue(singleQuestMission.canClaim)

        // Claim mission twice -> awards +10 mission tokens strictly once!
        val claim1 = authority.missions.claimMissionReward(childCtx, singleQuestMission.missionId, singleQuestMission.periodKey).getOrThrow()
        val claim2 = authority.missions.claimMissionReward(childCtx, singleQuestMission.missionId, singleQuestMission.periodKey).getOrThrow()
        assertEquals(claim1.id, claim2.id)

        val wallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(10L, wallet.availableBalance) // 3 game + 2 Fresh World Daily Bonus + 5 mission
    }

    @Test
    fun rewardsStoreAdr006_blocksAppTimeWhenNotConnected_andExecutesCustomRewardReserveCancelRejectApproveFlow() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Rewards Family", "UTC", "Dana", "554433").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("554433").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        authority.rewards.seedDefaultRewardsCatalogForChild(parentCtx, child.id).getOrThrow()

        // Credit 200 tokens to child
        authority.tokens.adjustTokensByParent(
            parentContext = parentCtx,
            childId = child.id,
            direction = com.skillquest.core.domain.TransactionDirection.CREDIT,
            amount = 200L,
            note = "Initial balance for reward workflow test",
            operationId = "op-seed-200"
        ).getOrThrow()

        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()
        val catalog = authority.rewards.listRewardsForChild(childCtx)

        val appTimeItems = catalog.filter { it.rewardType == "APP_TIME" }
        val customItems = catalog.filter { it.rewardType == "CUSTOM_FAMILY_REWARD" }
        assertEquals(12, appTimeItems.size) // Minecraft, Roblox, Fortnite, YouTube x 3 tiers (10m, 30m, 60m)
        assertTrue(appTimeItems.any { it.title.contains("Fortnite", ignoreCase = true) })
        assertTrue(appTimeItems.all { it.availability == RewardAvailability.NOT_CONNECTED })
        assertTrue(customItems.all { it.availability == RewardAvailability.AVAILABLE })

        // Attempting to redeem an APP_TIME reward directly through the core MUST fail with EnforcementNotConnected!
        val robloxTier = appTimeItems.first()
        val blockedAppAttempt = authority.rewards.requestRewardRedemption(
            childContext = childCtx,
            rewardId = robloxTier.rewardId,
            priceTierId = robloxTier.priceTierId,
            operationId = "op-blocked-app"
        )
        assertIs<DomainResult.Failure>(blockedAppAttempt)
        assertIs<DomainError.EnforcementNotConnected>(blockedAppAttempt.error)

        // 1. Request 100-token Custom Family Reward -> available=100, pending=100
        val boardGameReward = customItems.first { it.tokenCost == 100L }
        val req1 = authority.rewards.requestRewardRedemption(
            childContext = childCtx,
            rewardId = boardGameReward.rewardId,
            priceTierId = boardGameReward.priceTierId,
            operationId = "op-custom-1"
        ).getOrThrow()
        assertEquals("PENDING_APPROVAL", req1.status)
        assertEquals(100L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(100L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 2. Child cancels -> refunded: available=200, pending=0
        authority.rewards.cancelPendingRedemptionByChild(childCtx, req1.requestId, "op-cancel-1").getOrThrow()
        assertEquals(200L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(0L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 3. Request again -> Parent Rejects -> refunded: available=200, pending=0
        val req2 = authority.rewards.requestRewardRedemption(
            childContext = childCtx,
            rewardId = boardGameReward.rewardId,
            priceTierId = boardGameReward.priceTierId,
            operationId = "op-custom-2"
        ).getOrThrow()
        authority.rewards.rejectRedemptionByParent(parentCtx, req2.requestId, "Raincheck for tomorrow", "op-reject-2").getOrThrow()
        assertEquals(200L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(0L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 4. Request third time -> Parent Approves & Fulfills -> redeemed: available=100, pending=0, totalRedeemed=100
        val req3 = authority.rewards.requestRewardRedemption(
            childContext = childCtx,
            rewardId = boardGameReward.rewardId,
            priceTierId = boardGameReward.priceTierId,
            operationId = "op-custom-3"
        ).getOrThrow()
        val approved = authority.rewards.approveAndFulfillCustomRedemption(parentCtx, req3.requestId, "op-approve-3").getOrThrow()
        assertEquals("FULFILLED", approved.status)

        val finalWallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(100L, finalWallet.availableBalance)
        assertEquals(0L, finalWallet.pendingBalance)
        assertEquals(100L, finalWallet.totalRedeemed)
        assertTrue(authority.tokens.verifyLedgerReconciliation(family.id, child.id).getOrThrow().isBalanced)
    }

    @Test
    fun crossChildSessionIsolation_childBCannotAnswerOrCompleteChildASession() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Isolation Family", "UTC", "Pat", "667788").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("667788").getOrThrow()
        val childA = authority.family.createChild(parentCtx, "ChildA", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        val childB = authority.family.createChild(parentCtx, "ChildB", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()

        val ctxA = authority.family.selectChildProfile(family.id, childA.id).getOrThrow()
        val ctxB = authority.family.selectChildProfile(family.id, childB.id).getOrThrow()

        val game = authority.games.listGamesForChild(ctxA, worldSlug = "math-kingdom")
            .single { it.slug == "multiplication-challenge" }
        val sessionA = authority.games.startGame(ctxA, game.gameId).getOrThrow()

        val answerAttemptByB = authority.games.submitAnswer(ctxB, sessionA.sessionId, 0, "42")
        assertIs<DomainResult.Failure>(answerAttemptByB)
        assertIs<DomainError.Forbidden>(answerAttemptByB.error)

        val completeAttemptByB = authority.games.completeGame(ctxB, sessionA.sessionId)
        assertIs<DomainResult.Failure>(completeAttemptByB)
        assertIs<DomainError.Forbidden>(completeAttemptByB.error)
    }

    @Test
    fun rotatingQuestionPool_servesFreshUnseenQuestionsOnReplay() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Rotation Family", "UTC", "Sam", "112233").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("112233").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Ashwath", 2018, AgeGroup.ADVENTURER_7_9, "4").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val blitz = authority.games.listGamesForChild(childCtx, worldSlug = "math-kingdom")
            .single { it.slug == "dragon-vault-math-blitz" }
        val run1 = authority.games.startGame(childCtx, blitz.gameId).getOrThrow()
        val run2 = authority.games.startGame(childCtx, blitz.gameId).getOrThrow()

        assertEquals(4, run1.questions.size)
        assertEquals(4, run2.questions.size)
        val ids1 = run1.questions.map { it.questionId }.toSet()
        val ids2 = run2.questions.map { it.questionId }.toSet()
        assertEquals(0, (ids1 intersect ids2).size, "Replay must prioritize unseen questions from the 8-question bank!")
    }

    @Test
    fun parentDifficultyFilter_restrictsVisibleAndPlayableChallengesForChild() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Difficulty Family", "UTC", "Sam", "112233").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("112233").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Ashwath", 2018, AgeGroup.ADVENTURER_7_9, "4").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        // Default: all 3 levels enabled (30 games across 5 worlds: 2 per level x 3 levels x 5 worlds)
        val allGames = authority.games.listGamesForChild(childCtx)
        assertEquals(30, allGames.size)
        val easyGame = allGames.first { it.difficulty == com.skillquest.core.domain.Difficulty.EASY }

        // Parent restricts child strictly to HARD challenges
        val updated = authority.family.setChildAllowedDifficulties(
            parentContext = parentCtx,
            childId = child.id,
            difficulties = listOf(com.skillquest.core.domain.Difficulty.HARD)
        ).getOrThrow()
        assertEquals(listOf(com.skillquest.core.domain.Difficulty.HARD), updated)

        val hardOnlyGames = authority.games.listGamesForChild(childCtx)
        assertEquals(10, hardOnlyGames.size)
        assertTrue(hardOnlyGames.all { it.difficulty == com.skillquest.core.domain.Difficulty.HARD })

        // Attempting to start an EASY game directly is blocked by core
        val blocked = authority.games.startGame(childCtx, easyGame.gameId)
        assertIs<DomainResult.Failure>(blocked)
        assertIs<DomainError.Forbidden>(blocked.error)

        // Parent enables MEDIUM + HARD -> 20 games visible (5 worlds x 4)
        authority.family.setChildAllowedDifficulties(
            parentContext = parentCtx,
            childId = child.id,
            difficulties = listOf(com.skillquest.core.domain.Difficulty.MEDIUM, com.skillquest.core.domain.Difficulty.HARD)
        ).getOrThrow()
        val medAndHard = authority.games.listGamesForChild(childCtx)
        assertEquals(20, medAndHard.size)
        assertTrue(medAndHard.none { it.difficulty == com.skillquest.core.domain.Difficulty.EASY })
    }

    @Test
    fun challengeHint_revealAnswer_andRetryFlowWorksAuthoritatively() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Hint Family", "UTC", "Sam", "112233").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("112233").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Ashwath", 2018, AgeGroup.ADVENTURER_7_9, "4").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val mult = authority.games.listGamesForChild(childCtx, worldSlug = "math-kingdom")
            .single { it.slug == "multiplication-challenge" }
        val session = authority.games.startGame(childCtx, mult.gameId).getOrThrow()
        val firstQ = session.questions.first()
        val correctAns = authority.db.skillQuestQueries.selectQuestionById(firstQ.questionId).executeAsOne().answer_json
        val wrongAns = firstQ.options.first { it != correctAns }

        // 1. Child submits wrong answer first
        val wrongFb = authority.games.submitAnswer(childCtx, session.sessionId, 0, wrongAns).getOrThrow()
        assertFalse(wrongFb.isCorrect)

        // 2. Child requests a hint -> eliminates a wrong option and masks correctAns
        val hint = authority.games.requestHint(childCtx, session.sessionId, 0, listOf(wrongAns)).getOrThrow()
        assertNotNull(hint.eliminatedOption)
        assertTrue(hint.eliminatedOption != correctAns)
        assertFalse(hint.hintText.contains(correctAns))

        // 3. Child explicitly taps Reveal Answer -> gets authoritative correct answer + explanation
        val revealed = authority.games.revealAnswer(childCtx, session.sessionId, 0).getOrThrow()
        assertEquals(correctAns, revealed.correctAnswer)
        assertTrue(revealed.explanation.isNotBlank())

        // 4. Child retries the question with the right answer -> recorded as correct with hintsUsed
        val retryFb = authority.games.submitAnswer(childCtx, session.sessionId, 0, correctAns, hintsUsed = 1).getOrThrow()
        assertTrue(retryFb.isCorrect)
    }

    private fun findRepoFile(relativePath: String): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            val candidate = File(dir, relativePath)
            if (candidate.exists()) return candidate
            dir = dir?.parentFile
        }
        return null
    }
}
