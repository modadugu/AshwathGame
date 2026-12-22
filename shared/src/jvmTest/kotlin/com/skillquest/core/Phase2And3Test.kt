package com.skillquest.core

import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.ControlledAppStatus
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

        // All 5 courses are installed across ages; Champion sees Introduction to Coding
        val allCourses = authority.courses.listCoursesForChild(childCtx, includeAllAges = true)
        assertEquals(5, allCourses.size)

        val codingCourse = authority.courses.listCoursesForChild(childCtx).single { it.slug == "intro-to-coding" }
        val lessons = authority.courses.listLessonsForCourse(childCtx, codingCourse.courseId)
        assertEquals(2, lessons.size)

        // 1. Viewing content alone MUST NOT complete lessons or award tokens
        authority.courses.markLessonContentViewed(childCtx, lessons[0].lessonId).getOrThrow()
        val afterView = authority.courses.listLessonsForCourse(childCtx, codingCourse.courseId)
        assertFalse(afterView[0].isCompleted)
        assertEquals(0L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)

        // 2. Attempting final assessment before completing all lessons MUST fail
        val prematureAssessment = authority.courses.submitCourseAssessment(
            childCtx,
            codingCourse.courseId,
            mapOf("ic-a-1" to "16")
        )
        assertIs<DomainResult.Failure>(prematureAssessment)
        assertIs<DomainError.Conflict>(prematureAssessment.error)

        // 3. Complete Lesson 1 & Lesson 2 via practice -> +10 +10 = 20 tokens
        val l1Res = authority.courses.submitLessonPractice(childCtx, lessons[0].lessonId, mapOf("ic-l1-1" to "5")).getOrThrow()
        assertTrue(l1Res.completed)
        assertEquals(10L, l1Res.tokensAwarded)

        val l2Res = authority.courses.submitLessonPractice(childCtx, lessons[1].lessonId, mapOf("ic-l2-1" to "10")).getOrThrow()
        assertTrue(l2Res.completed)
        assertEquals(10L, l2Res.tokensAwarded)

        // 4. Pass final course assessment -> +20 assessment + 15 bonus = +35 tokens & certificate!
        val finalRes = authority.courses.submitCourseAssessment(childCtx, codingCourse.courseId, mapOf("ic-a-1" to "16")).getOrThrow()
        assertTrue(finalRes.passed)
        assertNotNull(finalRes.certificateCode)
        assertEquals(35L, finalRes.tokensAwarded)
        assertEquals(55L, finalRes.newAvailableTokens)

        // 5. Re-submitting final assessment is idempotent (no duplicate tokens)
        val replay = authority.courses.submitCourseAssessment(childCtx, codingCourse.courseId, mapOf("ic-a-1" to "16")).getOrThrow()
        assertEquals(finalRes.certificateCode, replay.certificateCode)
        assertEquals(55L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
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
        authority.games.submitAnswer(childCtx, sess.sessionId, 0, "42").getOrThrow()
        authority.games.submitAnswer(childCtx, sess.sessionId, 1, "72").getOrThrow()
        authority.games.submitAnswer(childCtx, sess.sessionId, 2, "56").getOrThrow()
        val gameRes = authority.games.completeGame(childCtx, sess.sessionId).getOrThrow()
        assertEquals(MasteryStatus.ASSESSMENT_READY, gameRes.updatedSkillStatus)

        // 2. Pass STANDARD assessment (90%) -> still needs RETENTION pass!
        val stdRes = authority.skills.submitFormalSkillAssessment(family.id, child.id, skillId, "STANDARD", 90.0).getOrThrow()
        assertTrue(stdRes.passed)
        assertEquals(MasteryStatus.ASSESSMENT_READY, stdRes.newMasteryStatus)
        assertEquals(0L, stdRes.tokensAwarded)

        // 3. Pass RETENTION assessment (85%) -> all gates met (GAME + ASSESSMENT + REVISION, >=80%) -> MASTERED (+30 tokens)!
        val retRes = authority.skills.submitFormalSkillAssessment(family.id, child.id, skillId, "RETENTION", 85.0).getOrThrow()
        assertTrue(retRes.passed)
        assertEquals(MasteryStatus.MASTERED, retRes.newMasteryStatus)
        assertEquals(30L, retRes.tokensAwarded)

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

        // Install a newer v4 pack alongside v3 with updated instructions & versionNumber
        val v3Json = findRepoFile("content/packs/starter-v1/pack.json")!!.readText(Charsets.UTF_8)
        val v4Json = v3Json
            .replace("\"version\": 3,", "\"version\": 4,")
            .replace("\"versionNumber\": 1,", "\"versionNumber\": 2,")
            .replace("\"Pick the treasure chest with the matching number!\"", "\"v4 Deluxe Instructions: Pick the chest!\"")
        authority.contentInstaller.installBundledPackJson(v4Json).getOrThrow()

        assertEquals(2, authority.contentInstaller.listInstalledPacks().size)
        val v4Game = authority.games.listGamesForChild(childCtx).first { it.slug == "number-quest" }
        assertEquals(2, v4Game.versionNumber)
        assertEquals("v4 Deluxe Instructions: Pick the chest!", v4Game.instructions)

        // Rollback to v3 -> restores v1 game_version immediately without rebuild!
        val rolledBack = authority.contentInstaller.rollbackPack("starter-worlds-pack").getOrThrow()
        assertEquals(3, rolledBack.version)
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
        authority.tokens.adjustTokensByParent(parentCtx, child.id, TransactionDirection.CREDIT, 200L, "Seed balance", "op-seed-200").getOrThrow()

        // Configure daily limit = 45m, weekly = 120m, and Monday (dayOfWeek = 1) schedule 14:00..18:00
        authority.playControl.updateParentalPolicy(
            parentContext = parentCtx,
            childId = child.id,
            lockByDefault = true,
            requireApproval = true,
            minSessionMinutes = 15,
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
        val roblox15 = authority.rewards.listRewardsForChild(childCtx).first { it.title.contains("Roblox") && it.durationMinutes == 15L }

        // 1. Outside schedule (test at 12:00 UTC before 14:00..18:00 window, then advance forward to 15:00 UTC)
        clock.now = Instant.parse("2026-12-14T12:00:00Z")
        val outside = authority.rewards.requestRewardRedemption(childCtx, roblox30.rewardId, roblox30.priceTierId, "op-out-1")
        assertIs<DomainResult.Failure>(outside)
        assertIs<DomainError.OutsideSchedule>(outside.error)

        // Advance forward inside schedule (15:00 UTC) and re-authenticate ParentContext (5m idle timeout elapsed)
        clock.now = Instant.parse("2026-12-14T15:00:00Z")
        val freshParentCtx = authority.family.verifyParentPin("998877").getOrThrow()

        // 2. Request 30m (35t) + another 30m (35t) -> second exceeds 45m daily limit!
        val req1 = authority.rewards.requestRewardRedemption(childCtx, roblox30.rewardId, roblox30.priceTierId, "op-r1").getOrThrow()
        val overlapFail = authority.rewards.requestRewardRedemption(childCtx, roblox30.rewardId, roblox30.priceTierId, "op-r2")
        assertIs<DomainResult.Failure>(overlapFail)
        assertIs<DomainError.DailyLimitExceeded>(overlapFail.error)

        // 3. Parent approves req1 but adjusts duration down from 30m (35t) to 15m (20t) -> 15t refunded immediately!
        val approved = authority.playControl.approveAppTimeRedemption(freshParentCtx, req1.requestId, roblox15.priceTierId, "op-app-1").getOrThrow()
        assertEquals(20L, approved.tokenCost)
        assertEquals(180L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
        assertEquals(20L, authority.tokens.getWallet(family.id, child.id).getOrThrow().pendingBalance)

        // 4. Simulate OS unlock failure -> tokens auto-refunded (`FAILED_REFUNDED`)
        adapter.shouldFailUnlock = true
        val failStart = authority.playControl.startAppTimeSession(childCtx, req1.requestId, "op-start-fail")
        assertIs<DomainResult.Failure>(failStart)
        assertIs<DomainError.EnforcementFailed>(failStart.error)
        assertEquals(200L, authority.tokens.getWallet(family.id, child.id).getOrThrow().availableBalance)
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
        // 10m used -> 15m tier (20t) redeemed, 15t refunded -> final available = 180t, pending = 0t, redeemed = 20t
        val finalWallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(180L, finalWallet.availableBalance)
        assertEquals(0L, finalWallet.pendingBalance)
        assertEquals(20L, finalWallet.totalRedeemed)
        assertTrue(authority.tokens.verifyLedgerReconciliation(family.id, child.id).getOrThrow().isBalanced)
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
