package com.skillquest.core

import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.Difficulty
import com.skillquest.core.domain.ControlledAppStatus
import com.skillquest.core.domain.CosmeticCategory
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EmergencyLockScope
import com.skillquest.core.domain.EnforcementHealth
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.MasteryStatus
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.domain.PolicyScheduleWindow
import com.skillquest.core.domain.TransactionDirection
import com.skillquest.core.platform.JvmDatabaseFactory
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.CompiledDevicePolicy
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.EnforcementAck
import com.skillquest.core.ports.HardwareSecretPort
import com.skillquest.core.ports.RemoteHttpClientPort
import com.skillquest.core.ports.SessionUnlockLease
import com.skillquest.db.SkillQuestDatabase
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.time.Duration.Companion.minutes

private class Phase23TestClock(
    var now: Instant = Instant.parse("2026-12-14T15:00:00Z"), // Monday 15:00 UTC
    var monoMs: Long = 10_000_000L
) : ClockPort {
    override fun nowUtc(): Instant = now
    override fun monotonicMillis(): Long = monoMs
    override fun bootId(): String = "phase23-boot"
}

private class Phase23TestSecret : HardwareSecretPort {
    override fun getDevicePepper(): ByteArray = "phase23-hw-secret-pepper-256bit".encodeToByteArray()
}

private class ConfigurableTestDeviceAdapter(
    private val clock: ClockPort,
    var shouldFailUnlock: Boolean = false
) : DeviceControlAdapter {
    override val platform: PlatformType = PlatformType.ANDROID
    override val mechanism: EnforcementMechanism = EnforcementMechanism.ANDROID_DEVICE_OWNER

    var emergencyLocked = false
    val unlockedSessions = mutableListOf<String>()
    val revokedSessions = mutableListOf<String>()

    override suspend fun getDeviceStatus(activeChildId: String?): EnforcementHealth = EnforcementHealth(
        platform = platform,
        mechanism = mechanism,
        status = EnforcementStatus.ACTIVE,
        missingPermissions = emptyList(),
        hardwareVerified = true, // Explicitly enabled ONLY in this PlayControl state-machine test!
        activeChildId = activeChildId,
        checkedAtUtc = clock.nowUtc().toString()
    )

    override suspend fun syncPolicies(policy: CompiledDevicePolicy): EnforcementAck =
        EnforcementAck(true, EnforcementStatus.ACTIVE, "Synced")

    override suspend fun applyRestrictions(policy: CompiledDevicePolicy): EnforcementAck =
        EnforcementAck(true, EnforcementStatus.ACTIVE, "Restricted")

    override suspend fun authorizeSession(lease: SessionUnlockLease): EnforcementAck {
        if (shouldFailUnlock) {
            return EnforcementAck(false, EnforcementStatus.DEGRADED, "Simulated OS unlock rejection")
        }
        unlockedSessions += lease.sessionId
        return EnforcementAck(true, EnforcementStatus.ACTIVE, "Unlocked")
    }

    override suspend fun revokeSession(sessionId: String): EnforcementAck {
        revokedSessions += sessionId
        return EnforcementAck(true, EnforcementStatus.ACTIVE, "Revoked")
    }

    override suspend fun emergencyLock(): EnforcementAck {
        emergencyLocked = true
        return EnforcementAck(true, EnforcementStatus.ACTIVE, "Emergency Locked")
    }
}

class Phase2And3Test {

    private fun createAuthority(
        clock: Phase23TestClock = Phase23TestClock(),
        adapter: ConfigurableTestDeviceAdapter = ConfigurableTestDeviceAdapter(clock)
    ): Pair<LocalAuthority, ConfigurableTestDeviceAdapter> {
        val db = SkillQuestDatabase(JvmDatabaseFactory.createDriver())
        val auth = LocalAuthority(
            db = db,
            clock = clock,
            ids = RandomUuidGenerator(),
            hardwareSecretPort = Phase23TestSecret(),
            deviceAdapter = adapter,
            pinPbkdf2Iterations = 10_000
        )
        val packFile = findRepoFile("content/packs/starter-v1/pack.json")
        assertNotNull(packFile)
        auth.contentInstaller.installBundledPackJson(packFile.readText(Charsets.UTF_8)).getOrThrow()
        return auth to adapter
    }

    @Test
    fun selfPacedCourses_viewingAloneNeverCompletes_requiresPracticeAndFinalAssessmentForCertificate() = runTest {
        val (authority, _) = createAuthority()
        val family = authority.family.setupFamily("Course Family", "UTC", "Elena", "123456").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("123456").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Sam", 2014, AgeGroup.CHAMPION_10_13, "6").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        // All 10 courses (2 per age group) are installed across ages; Champion sees Introduction to Coding
        val allCourses = authority.courses.listCoursesForChild(childCtx, includeAllAges = true)
        assertEquals(10, allCourses.size)

        val codingCourse = authority.courses.listCoursesForChild(childCtx).single { it.slug == "intro-to-coding" }
        val lessons = authority.courses.listLessonsForCourse(childCtx, codingCourse.courseId)
        assertEquals(4, lessons.size)

        // 1. Viewing content alone MUST NOT complete lessons or award tokens
        authority.courses.markLessonContentViewed(childCtx, lessons[0].lessonId).getOrThrow()
        val afterView = authority.courses.listLessonsForCourse(childCtx, codingCourse.courseId)
        assertFalse(afterView[0].isCompleted)
        assertEquals(0L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)

        // 2. Attempting final assessment before completing all lessons MUST fail
        val prematureAssessment = authority.courses.submitCourseAssessment(
            childCtx,
            codingCourse.courseId,
            mapOf(
                "ic-a-1" to "16",
                "ic-a-2" to "true",
                "ic-a-3" to "13",
                "ic-a-4" to "It runs 4 times (1, 2, 3, 4)"
            )
        )
        assertIs<DomainResult.Failure>(prematureAssessment)
        assertIs<DomainError.Conflict>(prematureAssessment.error)

        // 3. Complete Lessons 1..4 via 3-question practice -> +5 * 4 = 20 tokens
        val l1Res = authority.courses.submitLessonPractice(
            childCtx,
            lessons[0].lessonId,
            mapOf("ic-l1-1" to "5", "ic-l1-2" to "16", "ic-l1-3" to "true")
        ).getOrThrow()
        assertTrue(l1Res.completed)
        assertEquals(5L, l1Res.tokensAwarded)

        val l2Res = authority.courses.submitLessonPractice(
            childCtx,
            lessons[1].lessonId,
            mapOf(
                "ic-l2-1" to "10",
                "ic-l2-2" to "10",
                "ic-l2-3" to "To repeat steps cleanly without duplicating code"
            )
        ).getOrThrow()
        assertTrue(l2Res.completed)
        assertEquals(5L, l2Res.tokensAwarded)

        val l3Res = authority.courses.submitLessonPractice(
            childCtx,
            lessons[2].lessonId,
            mapOf("ic-l3-1" to "Unlock", "ic-l3-2" to "false", "ic-l3-3" to "true")
        ).getOrThrow()
        assertTrue(l3Res.completed)
        assertEquals(5L, l3Res.tokensAwarded)

        val l4Res = authority.courses.submitLessonPractice(
            childCtx,
            lessons[3].lessonId,
            mapOf(
                "ic-l4-1" to "14",
                "ic-l4-2" to "6 times (off-by-one bug!)",
                "ic-l4-3" to "Trace the variable values step by step on a small test input"
            )
        ).getOrThrow()
        assertTrue(l4Res.completed)
        assertEquals(5L, l4Res.tokensAwarded)

        // 4. Pass 4-question final course assessment -> +10 assessment + 10 bonus = +20 tokens & certificate!
        val finalAnswers = mapOf(
            "ic-a-1" to "16",
            "ic-a-2" to "true",
            "ic-a-3" to "13",
            "ic-a-4" to "It runs 4 times (1, 2, 3, 4)"
        )
        val finalRes = authority.courses.submitCourseAssessment(childCtx, codingCourse.courseId, finalAnswers).getOrThrow()
        assertTrue(finalRes.passed)
        assertNotNull(finalRes.certificateCode)
        assertEquals(20L, finalRes.tokensAwarded)
        assertEquals(40L, finalRes.newAvailableTokens)

        // 5. Re-submitting final assessment is idempotent (no duplicate tokens)
        val replay = authority.courses.submitCourseAssessment(childCtx, codingCourse.courseId, finalAnswers).getOrThrow()
        assertEquals(finalRes.certificateCode, replay.certificateCode)
        assertEquals(40L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
    }

    @Test
    fun fullMasteryEngine_requiresStandardAndRetentionAssessments_andLogsMasteryEvents() = runTest {
        val (authority, _) = createAuthority()
        val family = authority.family.setupFamily("Mastery Family", "UTC", "Alex", "654321").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("654321").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        val multGame = authority.games.listGamesForChild(childCtx, worldSlug = "math-kingdom")
            .single { it.slug == "multiplication-challenge" }
        val skillId = multGame.primarySkillId

        // 1. Play and pass game -> challenge type 'GAME' recorded, status = ASSESSMENT_READY (NOT MASTERED!)
        val sess = authority.games.startGame(childCtx, multGame.gameId).getOrThrow()
        sess.questions.forEach { q ->
            val ans = authority.db.skillQuestQueries.selectQuestionById(q.questionId).executeAsOne().answer_json
            authority.games.submitAnswer(childCtx, sess.sessionId, q.position, ans).getOrThrow()
        }
        val gameRes = authority.games.completeGame(childCtx, sess.sessionId).getOrThrow()
        assertEquals(MasteryStatus.ASSESSMENT_READY, gameRes.updatedSkillStatus)

        // 2. Pass STANDARD assessment (90%) -> still needs RETENTION pass!
        val stdRes = authority.skills.submitFormalSkillAssessment(family.id, child.id, skillId, "STANDARD", 90.0).getOrThrow()
        assertTrue(stdRes.passed)
        assertEquals(MasteryStatus.ASSESSMENT_READY, stdRes.newMasteryStatus)
        assertEquals(0L, stdRes.tokensAwarded)

        // 3. Pass RETENTION assessment (85%) -> all gates met (GAME + ASSESSMENT + REVISION, >=80%) -> MASTERED (+15 tokens)!
        val retRes = authority.skills.submitFormalSkillAssessment(family.id, child.id, skillId, "RETENTION", 85.0).getOrThrow()
        assertTrue(retRes.passed)
        assertEquals(MasteryStatus.MASTERED, retRes.newMasteryStatus)
        assertEquals(15L, retRes.tokensAwarded)

        val events = authority.db.skillQuestQueries.selectSkillMasteryEventsByChild(family.id, child.id).executeAsList()
        assertTrue(events.any { it.event == "MASTERED" })

        // 4. Generate Weekly Parent Summary Notification
        val weeklySummary = authority.notifications.generateWeeklyParentSummary(parentCtx).getOrThrow()
        assertTrue(weeklySummary.body.contains("1 skills mastered"))
    }

    @Test
    fun contentPackVersioningAndRollback_restoresPreviousPackWithoutRebuild() = runTest {
        val (authority, _) = createAuthority()
        val family = authority.family.setupFamily("CMS Family", "UTC", "Pat", "112233").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("112233").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Mia", 2021, AgeGroup.EXPLORER_4_6, "K").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        // Install a newer v5 pack alongside v4 with updated instructions & versionNumber
        val v4Json = findRepoFile("content/packs/starter-v1/pack.json")!!.readText(Charsets.UTF_8)
        val v5Json = v4Json
            .replace("\"version\": 4,", "\"version\": 5,")
            .replace("\"versionNumber\": 1,", "\"versionNumber\": 2,")
            .replace("\"Pick the treasure chest with the matching number!\"", "\"v5 Deluxe Instructions: Pick the chest!\"")
        authority.contentInstaller.installBundledPackJson(v5Json).getOrThrow()

        assertEquals(2, authority.contentInstaller.listInstalledPacks().size)
        val v4Game = authority.games.listGamesForChild(childCtx).first { it.slug == "number-quest" }
        assertEquals(2, v4Game.versionNumber)
        assertEquals("v5 Deluxe Instructions: Pick the chest!", v4Game.instructions)

        // Rollback to v4 -> restores v1 game_version immediately without rebuild!
        val rolledBack = authority.contentInstaller.rollbackPack("starter-worlds-pack").getOrThrow()
        assertEquals(4, rolledBack.version)
        assertEquals("ACTIVE", rolledBack.status)
        val restoredGame = authority.games.listGamesForChild(childCtx).first { it.slug == "number-quest" }
        assertEquals(1, restoredGame.versionNumber)
        assertEquals("Pick the treasure chest with the matching number!", restoredGame.instructions)
    }

    @Test
    fun playControlRedemptionStateMachine_enforcesSchedulesLimitsTierAdjustAutoRefundAndEmergencyLock() = runTest {
        val clock = Phase23TestClock(now = Instant.parse("2026-12-14T12:00:00Z")) // Monday 12:00 UTC
        val (authority, adapter) = createAuthority(clock)
        val family = authority.family.setupFamily("PlayControl Family", "UTC", "Morgan", "998877").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("998877").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2018, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()

        authority.rewards.seedDefaultRewardsCatalogForChild(parentCtx, child.id).getOrThrow()
        authority.tokens.adjustTokensByParent(parentCtx, child.id, TransactionDirection.CREDIT, 500L, "Seed balance", "op-seed-500").getOrThrow()

        // Configure daily limit = 45m, weekly = 120m, and Monday (dayOfWeek = 1) schedule 14:00..18:00
        authority.playControl.updateParentalPolicy(
            parentContext = parentCtx,
            childId = child.id,
            lockByDefault = true,
            requireApproval = true,
            minSessionMinutes = 10,
            maxSessionMinutes = 60,
            maxDailyMinutes = 45,
            maxWeeklyMinutes = 120
        ).getOrThrow()
        authority.playControl.setGamingSchedules(
            parentCtx,
            child.id,
            listOf(PolicyScheduleWindow(dayOfWeek = 1, startLocal = "14:00", endLocal = "18:00"))
        ).getOrThrow()

        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()
        val roblox30 = authority.rewards.listRewardsForChild(childCtx).first { it.title.contains("Roblox") && it.durationMinutes == 30L }
        val roblox10 = authority.rewards.listRewardsForChild(childCtx).first { it.title.contains("Roblox") && it.durationMinutes == 10L }

        // 1. Outside schedule (test at 12:00 UTC before 14:00..18:00 window, then advance forward to 15:00 UTC)
        clock.now = Instant.parse("2026-12-14T12:00:00Z")
        val outside = authority.rewards.requestRewardRedemption(childCtx, roblox30.rewardId, roblox30.priceTierId, "op-out-1")
        assertIs<DomainResult.Failure>(outside)
        assertIs<DomainError.OutsideSchedule>(outside.error)

        // Advance forward inside schedule (15:00 UTC) and re-authenticate ParentContext (5m idle timeout elapsed)
        clock.now = Instant.parse("2026-12-14T15:00:00Z")
        val freshParentCtx = authority.family.verifyParentPin("998877").getOrThrow()

        // 2. Request 30m (100t) + another 30m (100t) -> second exceeds 45m daily limit!
        val req1 = authority.rewards.requestRewardRedemption(childCtx, roblox30.rewardId, roblox30.priceTierId, "op-r1").getOrThrow()
        val overlapFail = authority.rewards.requestRewardRedemption(childCtx, roblox30.rewardId, roblox30.priceTierId, "op-r2")
        assertIs<DomainResult.Failure>(overlapFail)
        assertIs<DomainError.DailyLimitExceeded>(overlapFail.error)

        // 3. Parent approves req1 but adjusts duration down from 30m (100t) to 10m (50t) -> 50t refunded immediately!
        val approved = authority.playControl.approveAppTimeRedemption(freshParentCtx, req1.requestId, roblox10.priceTierId, "op-app-1").getOrThrow()
        assertEquals(50L, approved.tokenCost)
        assertEquals(450L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(50L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 4. Simulate OS unlock failure -> tokens auto-refunded (`FAILED_REFUNDED`)
        adapter.shouldFailUnlock = true
        val failStart = authority.playControl.startAppTimeSession(childCtx, req1.requestId, "op-start-fail")
        assertIs<DomainResult.Failure>(failStart)
        assertIs<DomainError.EnforcementFailed>(failStart.error)
        assertEquals(500L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(0L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 5. Successful start + Emergency Lock Cascade revokes active session and refunds unstarted requests
        adapter.shouldFailUnlock = false
        val req2 = authority.rewards.requestRewardRedemption(childCtx, roblox30.rewardId, roblox30.priceTierId, "op-r3").getOrThrow()
        authority.playControl.approveAppTimeRedemption(freshParentCtx, req2.requestId, null, "op-app-2").getOrThrow()
        val activeSess = authority.playControl.startAppTimeSession(childCtx, req2.requestId, "op-start-ok").getOrThrow()
        assertTrue(activeSess.sessionId in adapter.unlockedSessions)

        // Advance 10 minutes into the 30m session, then trigger Family Emergency Lock!
        clock.now += 10.minutes
        clock.monoMs += 10.minutes.inWholeMilliseconds
        val latestParentCtx = authority.family.verifyParentPin("998877").getOrThrow()
        authority.playControl.activateEmergencyLockWithCascade(latestParentCtx, EmergencyLockScope.FAMILY, null, "Bedtime!", "op-emerg-1").getOrThrow()

        assertTrue(adapter.emergencyLocked)
        assertTrue(activeSess.sessionId in adapter.revokedSessions)
        // 10m used -> 10m tier (50t) redeemed, 50t refunded -> final available = 450t, pending = 0t, redeemed = 50t
        val finalWallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(450L, finalWallet.availableBalance)
        assertEquals(0L, finalWallet.pendingBalance)
        assertEquals(50L, finalWallet.totalRedeemed)
        assertTrue(authority.tokens.verifyLedgerReconciliation(family.id, child.id).getOrThrow().isBalanced)
    }

    @Test
    fun cosmeticShopUnlocksDebitLedgerIdempotentlyAndSupportEquipToggle() = runTest {
        val (authority, _) = createAuthority()
        val family = authority.family.setupFamily("Cosmetic Family", "UTC", "Parent", "112233").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("112233").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Ashwath", 2018, AgeGroup.ADVENTURER_7_9, "3", "fox-explorer").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        // 0 tokens -> cannot unlock 15t accessory
        val denied = authority.cosmetics.unlockCosmeticItem(childCtx, "acc-star-cap")
        assertIs<DomainResult.Failure>(denied)
        assertIs<DomainError.InsufficientTokens>(denied.error)

        // Credit 50 tokens
        authority.tokens.adjustTokensByParent(parentCtx, child.id, TransactionDirection.CREDIT, 50L, "Quest earnings", "op-cos-credit").getOrThrow()

        // Unlock accessory (15t) + title badge (15t) -> auto-equipped
        val unlockedAcc = authority.cosmetics.unlockCosmeticItem(childCtx, "acc-star-cap").getOrThrow()
        assertTrue(unlockedAcc.isUnlocked)
        assertTrue(unlockedAcc.isEquipped)

        // Duplicate unlock is idempotent (must NOT double-charge!)
        authority.cosmetics.unlockCosmeticItem(childCtx, "acc-star-cap").getOrThrow()
        assertEquals(35L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)

        authority.cosmetics.unlockCosmeticItem(childCtx, "badge-quiz-whiz").getOrThrow()
        val walletAfter = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(20L, walletAfter.availableBalance)
        assertEquals(0L, walletAfter.pendingBalance)
        assertEquals(30L, walletAfter.totalRedeemed)

        // Verify exact ledger reconciliation
        val recon = authority.tokens.verifyLedgerReconciliation(family.id, child.id).getOrThrow()
        assertTrue(recon.isBalanced)

        // Verify equipped state & unequip toggle
        val equipped = authority.cosmetics.getEquippedCosmetics(family.id, child.id)
        assertEquals("acc-star-cap", equipped.accessoryId)
        assertEquals("badge-quiz-whiz", equipped.titleBadgeId)

        val afterUnequip = authority.cosmetics.unequipCosmeticCategory(childCtx, CosmeticCategory.ACCESSORY).getOrThrow()
        assertEquals(null, afterUnequip.accessoryId)
        assertEquals("badge-quiz-whiz", afterUnequip.titleBadgeId)

        // Re-equip owned item for free
        val reEquipped = authority.cosmetics.equipCosmeticItem(childCtx, "acc-star-cap").getOrThrow()
        assertEquals("acc-star-cap", reEquipped.accessoryId)
        assertEquals(20L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
    }

    @Test
    fun mascotProgressionEvolvesAcrossLifetimeTokenStagesAndNeverDropsWhenSpending() = runTest {
        val (authority, _) = createAuthority()
        val family = authority.family.setupFamily("Mascot Family", "UTC", "Parent", "445566").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("445566").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Maya", 2017, AgeGroup.ADVENTURER_7_9, "4", "astro-nova").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        // Starter (Stage 0) at 0 lifetime tokens -> needs 50 tokens to evolve to Stage 1
        val stage0 = authority.cosmetics.getMascotProgression(family.id, child.id).getOrThrow()
        assertEquals(0, stage0.stageNumber)
        assertEquals("Astro Nova", stage0.speciesName)
        assertEquals(50L, stage0.nextStageTokens)
        assertEquals(50L, stage0.tokensRemainingForNextStage)
        assertEquals(50L, stage0.stages[0].minTokens)

        // Earn 350 lifetime tokens -> Stage 3 (threshold 350, next 650)
        authority.tokens.adjustTokensByParent(parentCtx, child.id, TransactionDirection.CREDIT, 350L, "Milestone", "mascot-op-1").getOrThrow()
        val stage3 = authority.cosmetics.getMascotProgression(family.id, child.id).getOrThrow()
        assertEquals(3, stage3.stageNumber)
        assertEquals(650L, stage3.nextStageTokens)
        assertEquals(300L, stage3.tokensRemainingForNextStage)
        assertEquals(3, stage3.stages.count { it.isUnlocked })
        assertTrue(stage3.stages[2].isCurrent)

        // Spend tokens on a cosmetic item -> lifetime tokens stay 350, so mascot stage MUST NOT drop!
        authority.cosmetics.unlockCosmeticItem(childCtx, "acc-royal-crown").getOrThrow()
        val afterSpend = authority.cosmetics.getMascotProgression(family.id, child.id).getOrThrow()
        assertEquals(3, afterSpend.stageNumber)
        assertEquals(350L, afterSpend.currentTokens)

        // Earn 650 more (1,000 lifetime tokens) -> Stage 5 Max Evolution
        authority.tokens.adjustTokensByParent(parentCtx, child.id, TransactionDirection.CREDIT, 650L, "Legend", "mascot-op-2").getOrThrow()
        val stage5 = authority.cosmetics.getMascotProgression(family.id, child.id).getOrThrow()
        assertEquals(5, stage5.stageNumber)
        assertEquals(null, stage5.nextStageTokens)
        assertEquals(1.0, stage5.stageProgressFraction)
    }

    @Test
    fun tokenProgressionAndCrossCategoryWorldBalance_enforcesWorldGateDailyBonusSoftBrakeAndExplorerMission() = runTest {
        val clock = Phase23TestClock()
        val (authority, _) = createAuthority(clock = clock)
        val family = authority.family.setupFamily("Explorer Family", "UTC", "Parent", "223344").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("223344").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Aarav", 2017, AgeGroup.ADVENTURER_7_9, "3").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        suspend fun playAndPass(worldSlug: String): com.skillquest.core.domain.GameCompletionResultView {
            val game = authority.games.listGamesForChild(childCtx, worldSlug = worldSlug).first()
            val sess = authority.games.startGame(childCtx, game.gameId).getOrThrow()
            sess.questions.forEach { q ->
                val ans = authority.db.skillQuestQueries.selectQuestionById(q.questionId).executeAsOne().answer_json
                authority.games.submitAnswer(childCtx, sess.sessionId, q.position, ans).getOrThrow()
            }
            clock.monoMs += 15_000L
            clock.now = kotlinx.datetime.Instant.fromEpochMilliseconds(clock.now.toEpochMilliseconds() + 5_000L)
            return authority.games.completeGame(childCtx, sess.sessionId).getOrThrow()
        }

        // 1. Fresh World Daily Bonus (+2 tokens on first Math pass today)
        val math1 = playAndPass("math-kingdom")
        assertEquals(2L, math1.dailyBonusTokens)
        assertFalse(math1.wasSoftBraked)

        // 2. Passes #2 and #3 in Math -> regular tokens (no bonus, not yet soft-braked)
        val math2 = playAndPass("math-kingdom")
        assertEquals(0L, math2.dailyBonusTokens)
        assertFalse(math2.wasSoftBraked)
        val math3 = playAndPass("math-kingdom")
        assertEquals(0L, math3.dailyBonusTokens)
        assertFalse(math3.wasSoftBraked)

        // 3. Pass #4 in a row in Math today -> Soft Brake kicks in (1 token!)
        val math4 = playAndPass("math-kingdom")
        assertTrue(math4.wasSoftBraked)
        assertEquals(1L, math4.tokensAwarded)

        // 4. Credit tokens to 55 -> STILL Starter (Lv.0) because only 1/3 worlds explored!
        authority.tokens.adjustTokensByParent(parentCtx, child.id, TransactionDirection.CREDIT, 40L, "Bonus", "gate-bonus-1").getOrThrow()
        val blockedOverview = authority.skills.getChildProgressOverview(family.id, child.id).getOrThrow()
        assertEquals(0L, blockedOverview.gameLevel)
        assertTrue(blockedOverview.lifetimeEarnedTokens >= 50L)
        assertEquals(1, blockedOverview.completedWorldsForNextLevel)
        assertNotNull(blockedOverview.levelUpBlockerNote)

        // 5. Pass 1 quest in Word Explorer -> Fresh World Bonus (+2) AND resets Math soft brake!
        val word1 = playAndPass("word-explorer")
        assertEquals(2L, word1.dailyBonusTokens)
        assertFalse(word1.wasSoftBraked)
        val mathCatalogAfterSwitch = authority.games.listGamesForChild(childCtx, worldSlug = "math-kingdom").first()
        assertFalse(mathCatalogAfterSwitch.isSoftBraked)

        // 6. Pass 1 quest in Science Galaxy -> 3rd world explored -> LEVELS UP TO Lv.1 AND completes Daily World Explorer Mission (+15t)!
        val sci1 = playAndPass("science-galaxy")
        assertTrue(sci1.leveledUp)
        assertEquals(1L, sci1.newGameLevel)

        val missions = authority.missions.listDailyMissions(childCtx)
        val explorerMission = missions.first { it.slug.startsWith("daily-world-explorer-") }
        assertTrue(explorerMission.canClaim)
        assertEquals(15L, explorerMission.rewardTokens)
        val claimTx = authority.missions.claimMissionReward(childCtx, explorerMission.missionId, explorerMission.periodKey).getOrThrow()
        assertEquals(15L, claimTx.amount)

        // 7. Parent Mode can configure required worlds per level (3, 4, or 5)
        assertEquals(4, authority.family.setRequiredWorldsPerLevel(parentCtx, child.id, 4).getOrThrow())
        assertEquals(4, authority.family.getRequiredWorldsPerLevel(family.id, child.id))
    }

    @Test
    fun interactiveMiniGames_awardTokensWithDailyBonusCountTowardWorldGateAndAreIdempotent() = runTest {
        val clock = Phase23TestClock()
        val (authority, _) = createAuthority(clock = clock)
        val family = authority.family.setupFamily("Arcade Family", "UTC", "Parent", "556677").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("556677").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Zoe", 2016, AgeGroup.PIONEER_10_11, "5").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        // Complete Clocky Time Finder (Math, Medium -> 6 base + 2 fresh world daily bonus = 8 tokens!)
        val res1 = authority.games.completeInteractiveChallenge(
            childContext = childCtx,
            challengeId = "clocky-time-finder",
            challengeTitle = "Clocky's Time Finder",
            worldSlug = "math-kingdom",
            difficulty = Difficulty.MEDIUM,
            roundsTotal = 4,
            roundsCorrect = 4,
            durationSeconds = 42L,
            sessionNonce = "nonce-1"
        ).getOrThrow()
        assertTrue(res1.passed)
        assertEquals(8L, res1.tokensAwarded)
        assertEquals(2L, res1.dailyBonusTokens)

        // Repeat with same nonce -> 100% idempotent, never double credits!
        val res1Repeat = authority.games.completeInteractiveChallenge(
            childContext = childCtx,
            challengeId = "clocky-time-finder",
            challengeTitle = "Clocky's Time Finder",
            worldSlug = "math-kingdom",
            difficulty = Difficulty.MEDIUM,
            roundsTotal = 4,
            roundsCorrect = 4,
            durationSeconds = 42L,
            sessionNonce = "nonce-1"
        ).getOrThrow()
        assertEquals(res1.newAvailableTokens, res1Repeat.newAvailableTokens)

        // Complete Path Coder (Logic) + Flip & Match (Science) -> 3 distinct worlds explored!
        authority.games.completeInteractiveChallenge(
            childCtx, "path-coder", "Path Coder", "logic-universe", Difficulty.HARD, 3, 3, 55L, "nonce-2"
        ).getOrThrow()
        authority.games.completeInteractiveChallenge(
            childCtx, "flip-match", "Flip & Match Pairs", "science-galaxy", Difficulty.EASY, 6, 6, 38L, "nonce-3"
        ).getOrThrow()

        val overview = authority.skills.getChildProgressOverview(family.id, child.id).getOrThrow()
        assertEquals(3, overview.completedWorldsForNextLevel)
        assertEquals(8L + 11L + 6L, overview.lifetimeEarnedTokens)
    }

    @Test
    fun dailyStreaksCoursesForAllAgesAndChildEditArchiveWorkCleanly() = runTest {
        val clock = Phase23TestClock(now = Instant.parse("2026-12-14T15:00:00Z"))
        val (authority, _) = createAuthority(clock = clock)
        val family = authority.family.setupFamily("Streak Family", "UTC", "Parent", "778899").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("778899").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Riya", 2019, AgeGroup.BUILDER_6_7, "1").getOrThrow()
        val childCtx = authority.family.selectChildProfile(family.id, child.id).getOrThrow()

        // Every active age group has at least 2 self-paced courses & 16 achievements exist!
        assertEquals(2, authority.courses.listCoursesForChild(childCtx).size)
        assertEquals(16, authority.missions.listAchievements(family.id, child.id).size)

        // Complete 1 interactive challenge on 3 consecutive calendar days -> streakDays == 3 & unlocks 3-Day Learning Flame!
        repeat(3) { dayIdx ->
            clock.now = Instant.parse("2026-12-${14 + dayIdx}T15:00:00Z")
            clock.monoMs += 60_000L
            authority.games.completeInteractiveChallenge(
                childCtx, "clocky-time-finder", "Clocky's Time Finder", "math-kingdom",
                Difficulty.EASY, 4, 4, 30L, "streak-day-$dayIdx"
            ).getOrThrow()
        }
        val prog = authority.skills.getChildProgressOverview(family.id, child.id).getOrThrow()
        assertEquals(3L, prog.streakDays)
        assertTrue(authority.missions.listAchievements(family.id, child.id).any { it.slug == "streak-3-days" && it.isUnlocked })

        // Re-authenticate ParentContext (3 days elapsed in test clock!) then edit & archive child profiles
        val freshParent = authority.family.verifyParentPin("778899").getOrThrow()
        val updated = authority.family.updateChildProfileByParent(freshParent, child.id, "Riya M", AgeGroup.ADVENTURER_7_9, "3").getOrThrow()
        assertEquals("Riya M", updated.displayName)
        assertEquals(AgeGroup.ADVENTURER_7_9, updated.ageGroup)

        val tempChild = authority.family.createChild(freshParent, "TempKid", 2016, AgeGroup.PIONEER_10_11, "5").getOrThrow()
        assertEquals(2, authority.family.listChildren(family.id).size)
        authority.family.archiveChildProfileByParent(freshParent, tempChild.id).getOrThrow()
        assertEquals(1, authority.family.listChildren(family.id).size)
    }

    @Test
    fun githubContentRefreshDownloadsManifestPacksAndAddsNextFourLevelsForChildStanding() = runTest {
        val manifestFile = findRepoFile("content/manifest.json")
        val pack47File = findRepoFile("content/packs/expansion-levels-4-7/pack.json")
        val pack811File = findRepoFile("content/packs/expansion-levels-8-11/pack.json")
        val starterFile = findRepoFile("content/packs/starter-v1/pack.json")
        assertNotNull(manifestFile)
        assertNotNull(pack47File)
        assertNotNull(pack811File)
        assertNotNull(starterFile)

        val responses = mapOf(
            "https://raw.githubusercontent.com/modadugu/AshwathGame/main/content/manifest.json" to manifestFile.readText(Charsets.UTF_8),
            "https://raw.githubusercontent.com/modadugu/AshwathGame/main/content/packs/starter-v1/pack.json" to starterFile.readText(Charsets.UTF_8),
            "https://raw.githubusercontent.com/modadugu/AshwathGame/main/content/packs/expansion-levels-4-7/pack.json" to pack47File.readText(Charsets.UTF_8),
            "https://raw.githubusercontent.com/modadugu/AshwathGame/main/content/packs/expansion-levels-8-11/pack.json" to pack811File.readText(Charsets.UTF_8)
        )
        val fakeGitHub = object : RemoteHttpClientPort {
            override val isEnabled: Boolean = true
            override suspend fun getJson(path: String, headers: Map<String, String>): DomainResult<String> =
                responses[path]?.let { DomainResult.Success(it) }
                    ?: DomainResult.Failure(DomainError.NotFound("404 $path"))
            override suspend fun postJson(path: String, bodyJson: String, headers: Map<String, String>): DomainResult<String> =
                DomainResult.Failure(DomainError.Forbidden("POST disabled"))
        }

        val clock = Phase23TestClock()
        val driver = JvmDatabaseFactory.createDriver()
        val db = SkillQuestDatabase(driver)
        val authority = LocalAuthority(
            db = db,
            clock = clock,
            ids = RandomUuidGenerator(),
            hardwareSecretPort = Phase23TestSecret(),
            deviceAdapter = ConfigurableTestDeviceAdapter(clock),
            remoteHttp = fakeGitHub,
            pinPbkdf2Iterations = 10_000
        )
        authority.contentInstaller.installBundledPackJson(starterFile.readText(Charsets.UTF_8)).getOrThrow()

        val family = authority.family.setupFamily("Sync Family", "UTC", "Parent", "123456").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("123456").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Ashwath", 2018, AgeGroup.ADVENTURER_7_9, "3").getOrThrow()

        // Verify all 5 worlds (including Brain Teasers) & new age groups (BUILDER_6_7, PIONEER_10_11) work cleanly
        assertEquals(5, authority.games.listWorlds().size)
        assertTrue(authority.games.listWorlds().any { it.slug == "brain-teaser-arena" })
        val builderChild = authority.family.createChild(parentCtx, "Nia", 2019, AgeGroup.BUILDER_6_7, "1").getOrThrow()
        val builderCtx = authority.family.selectChildProfile(family.id, builderChild.id).getOrThrow()
        assertTrue(authority.games.listGamesForChild(builderCtx, worldSlug = "brain-teaser-arena").isNotEmpty())

        // Child stands at Lv.3 -> Refresh should pull Levels 4-7 from GitHub (NOT 8-11 yet!)
        authority.db.skillQuestQueries.updateChildGameXpAndLevel(
            gameXp = 250L,
            gameLevel = 3L,
            updatedAt = "2026-12-14T15:05:00Z",
            familyId = family.id,
            childId = child.id
        )
        val refresh1 = authority.contentSync.refreshFromGitHubAndExpandLevels(parentCtx).getOrThrow()
        assertTrue(refresh1.githubReachable)
        assertTrue(refresh1.installedPackKeys.any { it.startsWith("expansion-levels-4-7@") })
        assertFalse(refresh1.installedPackKeys.any { it.startsWith("expansion-levels-8-11@") })
        assertEquals(80, refresh1.newChallengesAdded)
        assertEquals(150 + 80, refresh1.totalChallengesNow)
        assertTrue(refresh1.adaptiveLevelsAdded.isEmpty())

        // Child advances to Lv.9 -> Next 4 levels are 10..13 -> pulls expansion-levels-8-11 from GitHub + auto-adds adaptive Levels 12 & 13!
        authority.db.skillQuestQueries.updateChildGameXpAndLevel(
            gameXp = 850L,
            gameLevel = 9L,
            updatedAt = "2026-12-14T15:10:00Z",
            familyId = family.id,
            childId = child.id
        )
        val refresh2 = authority.contentSync.refreshFromGitHubAndExpandLevels(parentCtx).getOrThrow()
        assertTrue(refresh2.githubReachable)
        assertTrue(refresh2.installedPackKeys.any { it.startsWith("expansion-levels-8-11@") })
        assertEquals(listOf(12, 13), refresh2.adaptiveLevelsAdded)
        // 80 games from expansion-levels-8-11 + 10 adaptive games (5 worlds x 2 levels 12 & 13 for ADVENTURER_7_9)
        assertEquals(90, refresh2.newChallengesAdded)

        val horizons = authority.contentSync.getChildrenLevelHorizons(family.id)
        assertEquals(13, horizons.first { it.childId == child.id }.highestInstalledLevel)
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
