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
        assertEquals(4, worlds.size)
        assertEquals(
            setOf("math-kingdom", "word-explorer", "science-galaxy", "logic-universe"),
            worlds.map { it.slug }.toSet()
        )

        val explorer = authority.family.createChild(parentCtx, "Mia", 2021, AgeGroup.EXPLORER_4_6, "K").getOrThrow()
        val adventurer = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        val champion = authority.family.createChild(parentCtx, "Sam", 2014, AgeGroup.CHAMPION_10_13, "6").getOrThrow()

        val explorerCtx = authority.family.selectChildProfile(family.id, explorer.id).getOrThrow()
        val adventurerCtx = authority.family.selectChildProfile(family.id, adventurer.id).getOrThrow()
        val championCtx = authority.family.selectChildProfile(family.id, champion.id).getOrThrow()

        val explorerGames = authority.games.listGamesForChild(explorerCtx)
        val adventurerGames = authority.games.listGamesForChild(adventurerCtx)
        val championGames = authority.games.listGamesForChild(championCtx)

        // 6 Explorer + 5 Adventurer + 5 Champion = 16 total distinct functional games across all 4 templates!
        assertEquals(6, explorerGames.size)
        assertEquals(5, adventurerGames.size)
        assertEquals(5, championGames.size)

        val all16 = explorerGames + adventurerGames + championGames
        assertEquals(16, all16.map { it.slug }.toSet().size)
        assertEquals(
            setOf(TemplateId.QUIZ_ADVENTURE, TemplateId.VISUAL_BUILDER, TemplateId.SPELLING_READING, TemplateId.LOGIC_PUZZLE),
            all16.map { it.templateId }.toSet()
        )

        // Allowed subjects filter: restrict a child strictly to Mathematics -> sees only Math Kingdom games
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
        assertEquals(1, filtered.size)
        assertEquals("multiplication-challenge", filtered.first().slug)
    }

    @Test
    fun endToEndGamePlaythrough_checksAnswers_awardsTokensIdempotentlyOnce_andUnlocksAchievements() = runTest {
        val clock = Phase1TestClock()
        val authority = setupInstalledAuthority(clock)
        val family = authority.family.setupFamily("Play Family", "America/New_York", "Elena", "246810").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("246810").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val multGame = authority.games.listGamesForChild(childCtx, worldSlug = "math-kingdom").single()
        val session = authority.games.startGame(childCtx, multGame.gameId).getOrThrow()
        assertEquals(3, session.questions.size)

        // Submit all 3 correct answers (42, 72, 56)
        val answers = listOf("42", "72", "56")
        answers.forEachIndexed { index, ans ->
            val fb = authority.games.submitAnswer(childCtx, session.sessionId, index, ans).getOrThrow()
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
        assertEquals(10L, completed.tokensAwarded)
        assertEquals(10L, completed.newAvailableTokens)

        val wallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(10L, wallet.availableBalance)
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

        // Play and pass Code Breaker 10 times (+350 XP -> Game Level rises from 1 to 4!)
        repeat(10) {
            val sess = authority.games.startGame(childCtx, codeBreaker.gameId).getOrThrow()
            authority.games.submitAnswer(childCtx, sess.sessionId, 0, "62").getOrThrow()
            authority.games.submitAnswer(childCtx, sess.sessionId, 1, "11").getOrThrow()
            authority.games.submitAnswer(childCtx, sess.sessionId, 2, "CAVE").getOrThrow()
            clock.monoMs += 20_000L
            authority.games.completeGame(childCtx, sess.sessionId).getOrThrow()
        }

        val overview = authority.skills.getChildProgressOverview(family.id, child.id).getOrThrow()
        assertEquals(4L, overview.gameLevel) // 350 XP -> Level 4
        assertEquals(350L, overview.gameXp)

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

        val planetGame = authority.games.listGamesForChild(childCtx, worldSlug = "science-galaxy").single()
        val sess = authority.games.startGame(childCtx, planetGame.gameId).getOrThrow()
        // Score 1/3 (33.3% < 70%) -> weak skill!
        authority.games.submitAnswer(childCtx, sess.sessionId, 0, "Mars").getOrThrow()      // correct
        authority.games.submitAnswer(childCtx, sess.sessionId, 1, "Earth").getOrThrow()     // wrong
        authority.games.submitAnswer(childCtx, sess.sessionId, 2, "Mercury").getOrThrow()   // wrong
        val completed = authority.games.completeGame(childCtx, sess.sessionId).getOrThrow()

        assertFalse(completed.passed)
        assertEquals(0L, completed.tokensAwarded) // Failed games do NOT earn tokens!
        assertEquals(MasteryStatus.NEEDS_REVISION, completed.updatedSkillStatus)

        val allGames = authority.games.listGamesForChild(childCtx)
        val recs = authority.skills.getAdaptiveRecommendations(family.id, child.id, allGames).getOrThrow()
        assertTrue(recs.isNotEmpty())
        assertEquals("planet-discovery", recs.first().game.slug)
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
        authority.games.submitAnswer(childCtx, sess.sessionId, 0, "8").getOrThrow()
        authority.games.submitAnswer(childCtx, sess.sessionId, 1, "5").getOrThrow()
        authority.games.submitAnswer(childCtx, sess.sessionId, 2, "9").getOrThrow()
        authority.games.completeGame(childCtx, sess.sessionId).getOrThrow() // +10 game tokens

        val missions = authority.missions.listDailyMissions(childCtx)
        val singleQuestMission = missions.first { it.slug == "daily-explorer-play" }
        assertTrue(singleQuestMission.canClaim)

        // Claim mission twice -> awards +10 mission tokens strictly once!
        val claim1 = authority.missions.claimMissionReward(childCtx, singleQuestMission.missionId, singleQuestMission.periodKey).getOrThrow()
        val claim2 = authority.missions.claimMissionReward(childCtx, singleQuestMission.missionId, singleQuestMission.periodKey).getOrThrow()
        assertEquals(claim1.id, claim2.id)

        val wallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(20L, wallet.availableBalance) // 10 game + 10 mission
    }

    @Test
    fun rewardsStoreAdr006_blocksAppTimeWhenNotConnected_andExecutesCustomRewardReserveCancelRejectApproveFlow() = runTest {
        val authority = setupInstalledAuthority()
        val family = authority.family.setupFamily("Rewards Family", "UTC", "Dana", "554433").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("554433").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        authority.rewards.seedDefaultRewardsCatalogForChild(parentCtx, child.id).getOrThrow()

        // Credit 40 tokens to child
        authority.tokens.adjustTokensByParent(
            parentContext = parentCtx,
            childId = child.id,
            direction = com.skillquest.core.domain.TransactionDirection.CREDIT,
            amount = 40L,
            note = "Initial balance for reward workflow test",
            operationId = "op-seed-40"
        ).getOrThrow()

        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()
        val catalog = authority.rewards.listRewardsForChild(childCtx)

        val appTimeItems = catalog.filter { it.rewardType == "APP_TIME" }
        val customItems = catalog.filter { it.rewardType == "CUSTOM_FAMILY_REWARD" }
        assertEquals(9, appTimeItems.size) // Minecraft, Roblox, YouTube x 3 tiers (15m, 30m, 60m)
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

        // 1. Request 15-token Custom Family Reward -> available=25, pending=15
        val boardGameReward = customItems.first { it.tokenCost == 15L }
        val req1 = authority.rewards.requestRewardRedemption(
            childContext = childCtx,
            rewardId = boardGameReward.rewardId,
            priceTierId = boardGameReward.priceTierId,
            operationId = "op-custom-1"
        ).getOrThrow()
        assertEquals("PENDING_APPROVAL", req1.status)
        assertEquals(25L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(15L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 2. Child cancels -> refunded: available=40, pending=0
        authority.rewards.cancelPendingRedemptionByChild(childCtx, req1.requestId, "op-cancel-1").getOrThrow()
        assertEquals(40L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(0L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 3. Request again -> Parent Rejects -> refunded: available=40, pending=0
        val req2 = authority.rewards.requestRewardRedemption(
            childContext = childCtx,
            rewardId = boardGameReward.rewardId,
            priceTierId = boardGameReward.priceTierId,
            operationId = "op-custom-2"
        ).getOrThrow()
        authority.rewards.rejectRedemptionByParent(parentCtx, req2.requestId, "Raincheck for tomorrow", "op-reject-2").getOrThrow()
        assertEquals(40L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(0L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 4. Request third time -> Parent Approves & Fulfills -> redeemed: available=25, pending=0, totalRedeemed=15
        val req3 = authority.rewards.requestRewardRedemption(
            childContext = childCtx,
            rewardId = boardGameReward.rewardId,
            priceTierId = boardGameReward.priceTierId,
            operationId = "op-custom-3"
        ).getOrThrow()
        val approved = authority.rewards.approveAndFulfillCustomRedemption(parentCtx, req3.requestId, "op-approve-3").getOrThrow()
        assertEquals("FULFILLED", approved.status)

        val finalWallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(25L, finalWallet.availableBalance)
        assertEquals(0L, finalWallet.pendingBalance)
        assertEquals(15L, finalWallet.totalRedeemed)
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

        val game = authority.games.listGamesForChild(ctxA, worldSlug = "math-kingdom").single()
        val sessionA = authority.games.startGame(ctxA, game.gameId).getOrThrow()

        val answerAttemptByB = authority.games.submitAnswer(ctxB, sessionA.sessionId, 0, "42")
        assertIs<DomainResult.Failure>(answerAttemptByB)
        assertIs<DomainError.Forbidden>(answerAttemptByB.error)

        val completeAttemptByB = authority.games.completeGame(ctxB, sessionA.sessionId)
        assertIs<DomainResult.Failure>(completeAttemptByB)
        assertIs<DomainError.Forbidden>(completeAttemptByB.error)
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
