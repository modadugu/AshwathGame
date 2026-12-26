package com.skillquest.core

import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.ControlledAppStatus
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EmergencyLockScope
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.domain.PriceTierSpec
import com.skillquest.core.domain.ProficiencyLevel
import com.skillquest.core.domain.SubjectProficiencyInput
import com.skillquest.core.domain.TransactionDirection
import com.skillquest.core.domain.TransactionType
import com.skillquest.core.platform.JvmDatabaseFactory
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.HardwareSecretPort
import com.skillquest.core.ports.UnverifiedDeviceControlAdapter
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.db.SkillQuestDatabase
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private class MutableTestClock(
    var currentUtc: Instant = Instant.parse("2026-12-12T18:00:00Z"),
    var currentMonotonicMs: Long = 1_000_000L,
    var currentBootId: String = "boot-test-1"
) : ClockPort {
    override fun nowUtc(): Instant = currentUtc
    override fun monotonicMillis(): Long = currentMonotonicMs
    override fun bootId(): String = currentBootId

    fun advance(duration: Duration) {
        currentUtc += duration
        currentMonotonicMs += duration.inWholeMilliseconds
    }
}

private class FixedHardwareSecret(private val secret: String = "hw-keystore-256bit-test-pepper-v1") : HardwareSecretPort {
    override fun getDevicePepper(): ByteArray = secret.encodeToByteArray()
}

class Phase0BFoundationTest {

    private fun createTestAuthority(
        clock: MutableTestClock = MutableTestClock(),
        secret: HardwareSecretPort = FixedHardwareSecret(),
         existingDb: SkillQuestDatabase? = null
    ): Pair<LocalAuthority, SkillQuestDatabase> {
        val db = existingDb ?: SkillQuestDatabase(JvmDatabaseFactory.createDriver())
        val adapter = UnverifiedDeviceControlAdapter(
            platform = PlatformType.ANDROID,
            mechanism = EnforcementMechanism.ANDROID_STANDARD,
            clock = clock,
            initialStatus = EnforcementStatus.NOT_CONNECTED,
            missingPermissions = listOf("PACKAGE_USAGE_STATS", "SYSTEM_ALERT_WINDOW")
        )
        // Use 12,000 iterations in fast unit tests while verifying full PBKDF2-HMAC-SHA256 + HW pepper math
        val authority = LocalAuthority(
            db = db,
            clock = clock,
            ids = RandomUuidGenerator(),
            hardwareSecretPort = secret,
            deviceAdapter = adapter,
            pinPbkdf2Iterations = 12_000
        )
        return authority to db
    }

    @Test
    fun duplicateEarnIdempotency_concurrentCoroutinesAwardOnce() = runTest {
        val (authority, _) = createTestAuthority()
        val family = authority.family.setupFamily("Quest Family", "America/New_York", "Alex", "482910").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("482910").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Maya", 2019, AgeGroup.ADVENTURER_7_9, "2").getOrThrow()

        val key = DeterministicLedgerKeys.earnGameSession("session-abc-123")
        val results = (1..15).map {
            async {
                authority.tokens.postSystemEarn(
                    familyId = family.id,
                    childId = child.id,
                    amount = 10L,
                    sourceActivity = "GAME_COMPLETE",
                    sourceEntityId = "session-abc-123",
                    idempotencyKey = key
                )
            }
        }.awaitAll()

        assertTrue(results.all { it is DomainResult.Success })
        val wallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(10L, wallet.availableBalance)
        assertEquals(10L, wallet.totalEarned)

        val txs = authority.tokens.listTransactions(family.id, child.id).getOrThrow()
        assertEquals(1, txs.size)
    }

    @Test
    fun concurrentReservations_preventNegativeBalanceAndDoubleSpend() = runTest {
        val (authority, _) = createTestAuthority()
        val family = authority.family.setupFamily("Quest Family", "America/New_York", "Alex", "482910").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("482910").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Leo", 2016, AgeGroup.CHAMPION_10_13, "5").getOrThrow()

        authority.tokens.postSystemEarn(
            familyId = family.id,
            childId = child.id,
            amount = 40L,
            sourceActivity = "WEEKLY_MISSION",
            sourceEntityId = "wm-1",
            idempotencyKey = "EARN:WM:1"
        ).getOrThrow()

        // Create 8 distinct redemption request rows so FK constraints pass, then race 8 x 35-token reservations!
        val nowStr = "2026-12-12T18:00:00Z"
        authority.db.skillQuestQueries.insertReward(
            id = "rew-1",
            familyId = family.id,
            childId = child.id,
            type = "CUSTOM_FAMILY_REWARD",
            title = "Board Game Night",
            controlledAppId = null,
            createdAt = nowStr,
            updatedAt = nowStr
        )
        authority.db.skillQuestQueries.insertRewardPriceTier(
            id = "tier-1",
            familyId = family.id,
            rewardId = "rew-1",
            durationMinutes = null,
            tokenCost = 35L,
            createdAt = nowStr,
            updatedAt = nowStr
        )
        val reqIds = (1..8).map { idx ->
            val reqId = "req-$idx"
            authority.db.skillQuestQueries.insertRedemptionRequest(
                id = reqId,
                familyId = family.id,
                childId = child.id,
                rewardId = "rew-1",
                priceTierId = "tier-1",
                tokenCost = 35L,
                requestedMinutes = null,
                approvedMinutes = null,
                status = "PENDING_APPROVAL",
                requiresApproval = 1L,
                grantExpiresAt = null,
                idempotencyKey = "REQ_IDEMP_$idx",
                createdAt = nowStr,
                updatedAt = nowStr
            )
            reqId
        }

        val outcomes = reqIds.map { reqId ->
            async {
                authority.tokens.postReserve(
                    familyId = family.id,
                    childId = child.id,
                    amount = 35L,
                    redemptionRequestId = reqId
                )
            }
        }.awaitAll()

        val successes = outcomes.filterIsInstance<DomainResult.Success<*>>()
        val insufficientFailures = outcomes.filterIsInstance<DomainResult.Failure>()
            .filter { it.error is DomainError.InsufficientTokens }

        assertEquals(1, successes.size)
        assertEquals(7, insufficientFailures.size)

        val wallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(5L, wallet.availableBalance)
        assertEquals(35L, wallet.pendingBalance)
    }

    @Test
    fun ledgerTransactionAtomicity_rollsBackCompletelyOnMidTransactionFault() = runTest {
        val (authority, _) = createTestAuthority()
        val family = authority.family.setupFamily("Quest Family", "UTC", "Sam", "123456").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("123456").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Mia", 2020, AgeGroup.EXPLORER_4_6, "K").getOrThrow()

        val auditBefore = authority.family.listAuditLogs(parentCtx).getOrThrow().size

        runCatching {
            authority.tokens.postTransactionWithFaultInjectionForTest(
                familyId = family.id,
                childId = child.id,
                type = TransactionType.EARN,
                direction = TransactionDirection.CREDIT,
                amount = 25L,
                sourceActivity = "FAULT_TEST",
                idempotencyKey = "EARN:FAULT:1",
                faultHook = { throw IllegalStateException("Simulated disk/crash fault after ledger insert") }
            )
        }

        val wallet = authority.tokens.getWallet(family.id, child.id).getOrThrow()
        assertEquals(0L, wallet.availableBalance)
        assertEquals(0L, wallet.version)
        assertEquals(0, authority.tokens.listTransactions(family.id, child.id).getOrThrow().size)
        assertEquals(auditBefore, authority.family.listAuditLogs(parentCtx).getOrThrow().size)
    }

    @Test
    fun randomized1000LedgerOperations_preserveReconciliationInvariants() = runTest {
        val (authority, _) = createTestAuthority()
        val family = authority.family.setupFamily("Invariant Family", "UTC", "Pat", "654321").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("654321").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Noah", 2017, AgeGroup.ADVENTURER_7_9, "3").getOrThrow()

        val rng = Random(42)
        for (step in 1..1000) {
            val w = authority.tokens.getWallet(family.id, child.id).getOrThrow()
            val amt = rng.nextLong(1L, 25L)
            when (rng.nextInt(5)) {
                0 -> authority.tokens.postSystemEarn(
                    familyId = family.id,
                    childId = child.id,
                    amount = amt,
                    sourceActivity = "SIM_EARN",
                    sourceEntityId = "e-$step",
                    idempotencyKey = "SIM:EARN:$step"
                )
                1 -> if (w.availableBalance >= amt) {
                    authority.tokens.postReserve(
                        familyId = family.id,
                        childId = child.id,
                        amount = amt,
                        redemptionRequestId = null.let { "" }.takeIf { false } ?: run {
                            // Use non-FK null redemption via parent adjustment or insert dummy request
                            createDummyRequest(authority, family.id, child.id, "req-sim-$step", amt)
                        },
                        idempotencyKey = "SIM:RES:$step"
                    )
                }
                2 -> if (w.pendingBalance >= amt) {
                    val reqId = createDummyRequest(authority, family.id, child.id, "req-red-$step", amt)
                    authority.tokens.postRedeemFromPending(
                        familyId = family.id,
                        childId = child.id,
                        amount = amt,
                        redemptionRequestId = reqId,
                        actor = "SYSTEM",
                        idempotencyKey = "SIM:REDEEM:$step"
                    )
                }
                3 -> if (w.pendingBalance >= amt) {
                    val reqId = createDummyRequest(authority, family.id, child.id, "req-ref-$step", amt)
                    authority.tokens.postRefundFromPending(
                        familyId = family.id,
                        childId = child.id,
                        amount = amt,
                        redemptionRequestId = reqId,
                        actor = "SYSTEM",
                        idempotencyKey = "SIM:REFUND:$step"
                    )
                }
                4 -> {
                    val dir = if (rng.nextBoolean() || w.availableBalance < amt) {
                        TransactionDirection.CREDIT
                    } else {
                        TransactionDirection.DEBIT
                    }
                    authority.tokens.adjustTokensByParent(
                        parentContext = parentCtx,
                        childId = child.id,
                        direction = dir,
                        amount = amt,
                        note = "Sim adjustment $step",
                        operationId = "op-adj-$step"
                    )
                }
            }

            if (step % 100 == 0) {
                val report = authority.tokens.verifyLedgerReconciliation(family.id, child.id).getOrThrow()
                assertTrue(report.isBalanced, "Ledger out of balance at step $step: $report")
            }
        }

        val finalReport = authority.tokens.verifyLedgerReconciliation(family.id, child.id).getOrThrow()
        assertTrue(finalReport.isBalanced)
        assertTrue(finalReport.transactionCount > 500)
    }

    @Test
    fun tieredRevocationSettlement_chargesCheapestCoveringTierAndRefundsRemainder() = runTest {
        val (authority, _) = createTestAuthority()
        val tiers = listOf(
            PriceTierSpec(durationMinutes = 15, tokenCost = 20),
            PriceTierSpec(durationMinutes = 30, tokenCost = 35),
            PriceTierSpec(durationMinutes = 60, tokenCost = 65)
        )

        // Reserved 60m (65 tokens), revoked at 0m, 7m, 15m, 16m, 29m, 45m (TEST_PLAN.md §2.2 #2)
        assertEquals(0L to 65L, authority.tokens.calculateRevocationSettlement(0, 65, tiers).let { it.tokensToRedeem to it.tokensToRefund })
        assertEquals(20L to 45L, authority.tokens.calculateRevocationSettlement(7, 65, tiers).let { it.tokensToRedeem to it.tokensToRefund })
        assertEquals(20L to 45L, authority.tokens.calculateRevocationSettlement(15, 65, tiers).let { it.tokensToRedeem to it.tokensToRefund })
        assertEquals(35L to 30L, authority.tokens.calculateRevocationSettlement(16, 65, tiers).let { it.tokensToRedeem to it.tokensToRefund })
        assertEquals(35L to 30L, authority.tokens.calculateRevocationSettlement(29, 65, tiers).let { it.tokensToRedeem to it.tokensToRefund })
        assertEquals(65L to 0L, authority.tokens.calculateRevocationSettlement(45, 65, tiers).let { it.tokensToRedeem to it.tokensToRefund })
    }

    @Test
    fun atomicChildCreation_initializesWalletLockByDefaultAndSeparateProficiencies_andRollsBackOnFault() = runTest {
        val (authority, db) = createTestAuthority()
        val family = authority.family.setupFamily("Atomic Family", "UTC", "Dana", "998877").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("998877").getOrThrow()

        db.skillQuestQueries.upsertSubject("subj-math", "mathematics", "Mathematics", 1, "2026-12-12T00:00:00Z", "2026-12-12T00:00:00Z")
        db.skillQuestQueries.upsertSubject("subj-read", "reading", "Reading", 2, "2026-12-12T00:00:00Z", "2026-12-12T00:00:00Z")

        val child = authority.family.createChild(
            parentContext = parentCtx,
            displayName = "Aria",
            birthYear = 2021,
            ageGroup = AgeGroup.EXPLORER_4_6,
            gradeLevel = "Pre-K",
            allowedSubjectIds = listOf("subj-math", "subj-read"),
            subjectProficiencies = listOf(
                SubjectProficiencyInput("subj-math", ProficiencyLevel.ADVANCED),
                SubjectProficiencyInput("subj-read", ProficiencyLevel.BEGINNER)
            )
        ).getOrThrow()

        assertTrue(child.audioInstructionsEnabled) // Explorer 4-6 defaults audio ON (PRD §3)
        val policy = authority.family.getParentalPolicy(family.id, child.id).getOrThrow()
        assertTrue(policy.lockByDefault)
        assertTrue(policy.requireApproval)

        val profs = db.skillQuestQueries.selectSubjectProficienciesByChild(family.id, child.id).executeAsList()
        assertEquals(2, profs.size)

        // Fault mid-creation leaves zero partial child rows
        runCatching {
            authority.family.createChild(
                parentContext = parentCtx,
                displayName = "GhostChild",
                birthYear = 2019,
                ageGroup = AgeGroup.ADVENTURER_7_9,
                gradeLevel = "1",
                afterChildInsertFaultForTest = { throw RuntimeException("Simulated fault") }
            )
        }
        assertEquals(1, authority.family.listChildren(family.id).size)
    }

    @Test
    fun parentPinSecurity_hardwarePepper_fiveStrikeLockoutSurvivesRestart_andSessionExpiry() = runTest {
        val clock = MutableTestClock()
        val secret = FixedHardwareSecret("device-secret-key-A")
        val (authority, db) = createTestAuthority(clock = clock, secret = secret)
        authority.family.setupFamily("Secure Family", "UTC", "Jordan", "739182").getOrThrow()

        // Different hardware secret (e.g., extracted skillquest.db copied off device) MUST fail PIN check!
        val (extractedDbAttackerAuthority, _) = createTestAuthority(
            clock = clock,
            secret = FixedHardwareSecret("attacker-missing-keystore-key"),
            existingDb = db
        )
        assertIs<DomainResult.Failure>(extractedDbAttackerAuthority.family.verifyParentPin("739182"))

        // Restore valid instance and test 5-strike lockout persistence across restarts
        val (freshAuthority, _) = createTestAuthority(clock = clock, secret = secret, existingDb = db)
        // Reset counter with 1 valid login first
        val validCtx = freshAuthority.family.verifyParentPin("739182").getOrThrow()

        // 5 consecutive wrong tries -> locked for 15 minutes
        repeat(4) {
            val res = freshAuthority.family.verifyParentPin("000000")
            assertIs<DomainResult.Failure>(res)
            assertIs<DomainError.InvalidPin>(res.error)
        }
        val fifth = freshAuthority.family.verifyParentPin("000000")
        assertIs<DomainResult.Failure>(fifth)
        assertIs<DomainError.PinLocked>(fifth.error)

        // Restart authority on same DB -> even the CORRECT PIN is rejected during lockout!
        val (restartedAuthority, _) = createTestAuthority(clock = clock, secret = secret, existingDb = db)
        val duringLock = restartedAuthority.family.verifyParentPin("739182")
        assertIs<DomainResult.Failure>(duringLock)
        assertIs<DomainError.PinLocked>(duringLock.error)

        // Advance 6 minutes: ParentContext issued earlier is now expired (> 5m idle)
        clock.advance(6.minutes)
        val expiredAttempt = restartedAuthority.family.createChild(validCtx, "Blocked", 2018, AgeGroup.ADVENTURER_7_9, "2")
        assertIs<DomainResult.Failure>(expiredAttempt)
        assertIs<DomainError.ParentSessionExpired>(expiredAttempt.error)

        // Advance past 15-minute PIN lockout -> valid PIN works again
        clock.advance(10.minutes)
        assertIs<DomainResult.Success<*>>(restartedAuthority.family.verifyParentPin("739182"))
    }

    @Test
    fun processedOperationsIdempotency_cachesReplayAndRejectsMutatedPayloadWithConflict() = runTest {
        val (authority, _) = createTestAuthority()
        authority.family.setupFamily("Ops Family", "UTC", "Morgan", "112233").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("112233").getOrThrow()

        val first = authority.family.activateEmergencyLock(
            parentContext = parentCtx,
            scope = EmergencyLockScope.FAMILY,
            childId = null,
            reason = "Dinner time",
            operationId = "op-lock-001"
        ).getOrThrow()

        // Exact replay returns identical cached lock ID
        val replay = authority.family.activateEmergencyLock(
            parentContext = parentCtx,
            scope = EmergencyLockScope.FAMILY,
            childId = null,
            reason = "Dinner time",
            operationId = "op-lock-001"
        ).getOrThrow()
        assertEquals(first.id, replay.id)

        // Mutated payload with same operationId -> Conflict
        val mutated = authority.family.activateEmergencyLock(
            parentContext = parentCtx,
            scope = EmergencyLockScope.FAMILY,
            childId = null,
            reason = "Different mutated reason",
            operationId = "op-lock-001"
        )
        assertIs<DomainResult.Failure>(mutated)
        assertIs<DomainError.Conflict>(mutated.error)
    }

    @Test
    fun iosOpaqueTokenPartialUniqueIndex_preventsDuplicateIosAppsDespiteNullAndroidPackage() = runTest {
        val (authority, _) = createTestAuthority()
        authority.family.setupFamily("iOS Family", "UTC", "Taylor", "445566").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("445566").getOrThrow()
        val child = authority.family.createChild(parentCtx, "Zoe", 2017, AgeGroup.ADVENTURER_7_9, "3").getOrThrow()

        val tokenRoblox = byteArrayOf(1, 2, 3, 4, 5)
        val tokenMinecraft = byteArrayOf(9, 8, 7, 6, 5)

        // Two distinct iOS opaque tokens (both have platform_identifier = NULL) succeed
        assertIs<DomainResult.Success<*>>(
            authority.family.addControlledApplication(
                parentContext = parentCtx,
                childId = child.id,
                catalogKey = "roblox",
                displayName = "Roblox",
                platform = PlatformType.IOS,
                androidPackageName = null,
                iosOpaqueTokenBlob = tokenRoblox
            )
        )
        assertIs<DomainResult.Success<*>>(
            authority.family.addControlledApplication(
                parentContext = parentCtx,
                childId = child.id,
                catalogKey = "minecraft",
                displayName = "Minecraft",
                platform = PlatformType.IOS,
                androidPackageName = null,
                iosOpaqueTokenBlob = tokenMinecraft
            )
        )

        // Re-adding the exact same iOS opaque token blob fails via partial unique index on ios_token_sha256!
        val duplicate = authority.family.addControlledApplication(
            parentContext = parentCtx,
            childId = child.id,
            catalogKey = "custom",
            displayName = "Roblox Duplicate Label",
            platform = PlatformType.IOS,
            androidPackageName = null,
            iosOpaqueTokenBlob = tokenRoblox
        )
        assertIs<DomainResult.Failure>(duplicate)
        assertIs<DomainError.Conflict>(duplicate.error)
    }

    @Test
    fun sharedDeviceMultiChildGuard_andCrashPowerLossReconciliation() = runTest {
        val clock = MutableTestClock()
        val (authority, db) = createTestAuthority(clock = clock)
        val family = authority.family.setupFamily("Shared iPad Family", "UTC", "Casey", "334455").getOrThrow()
        val parentCtx = authority.family.verifyParentPin("334455").getOrThrow()
        val childA = authority.family.createChild(parentCtx, "ChildA", 2016, AgeGroup.CHAMPION_10_13, "5").getOrThrow()
        val childB = authority.family.createChild(parentCtx, "ChildB", 2019, AgeGroup.EXPLORER_4_6, "1").getOrThrow()

        // Fund Child A with 80 tokens & reserve 65 tokens for a 60-minute session
        authority.tokens.postSystemEarn(family.id, childA.id, 80L, "COURSE", "c1", "EARN:C1").getOrThrow()
        val appId = authority.family.addControlledApplication(
            parentContext = parentCtx,
            childId = childA.id,
            catalogKey = "roblox",
            displayName = "Roblox",
            platform = PlatformType.ANDROID,
            androidPackageName = "com.roblox.client",
            iosOpaqueTokenBlob = null,
            status = ControlledAppStatus.APPROVED_FOR_REWARDS
        ).getOrThrow()

        val nowStr = clock.nowUtc().toString()
        db.skillQuestQueries.insertReward("rew-rbx", family.id, childA.id, "APP_TIME", "Roblox Time", appId, nowStr, nowStr)
        db.skillQuestQueries.insertRewardPriceTier("t15", family.id, "rew-rbx", 15L, 20L, nowStr, nowStr)
        db.skillQuestQueries.insertRewardPriceTier("t30", family.id, "rew-rbx", 30L, 35L, nowStr, nowStr)
        db.skillQuestQueries.insertRewardPriceTier("t60", family.id, "rew-rbx", 60L, 65L, nowStr, nowStr)

        db.skillQuestQueries.insertRedemptionRequest(
            id = "req-active-1",
            familyId = family.id,
            childId = childA.id,
            rewardId = "rew-rbx",
            priceTierId = "t60",
            tokenCost = 65L,
            requestedMinutes = 60L,
            approvedMinutes = 60L,
            status = "ACTIVE",
            requiresApproval = 1L,
            grantExpiresAt = null,
            idempotencyKey = "IDEMP_ACTIVE_1",
            createdAt = nowStr,
            updatedAt = nowStr
        )
        authority.tokens.postReserve(family.id, childA.id, 65L, "req-active-1").getOrThrow()

        // Session started; battery dies after 12 confirmed minutes used
        db.skillQuestQueries.insertRedemptionSession(
            id = "sess-active-1",
            familyId = family.id,
            childId = childA.id,
            redemptionRequestId = "req-active-1",
            controlledAppId = appId,
            authorizedMinutes = 60L,
            startedAt = nowStr,
            startedMonotonicMs = clock.monotonicMillis(),
            scheduledEndAt = (clock.nowUtc() + 60.minutes).toString(),
            minutesUsed = 12L,
            status = "ACTIVE",
            createdAt = nowStr,
            updatedAt = nowStr
        )

        // While Child A has ACTIVE session, switching to Child B on shared device is blocked!
        val switchAttempt = authority.family.selectChildProfile(family.id, childB.id)
        assertIs<DomainResult.Failure>(switchAttempt)
        assertIs<DomainError.Conflict>(switchAttempt.error)

        // Device powers back on 2 hours later -> startup reconcilePendingSessions() settles conservatively!
        clock.advance(120.minutes)
        val settled = authority.reconcilePendingSessions().getOrThrow()
        assertEquals(1, settled)

        // 12 minutes used -> covered by 15m tier (20 tokens redeemed, 45 tokens refunded to available!)
        val walletAfter = authority.tokens.getWallet(family.id, childA.id).getOrThrow()
        assertEquals(0L, walletAfter.pendingBalance)
        assertEquals(60L, walletAfter.availableBalance) // 80 - 20 = 60
        assertEquals(20L, walletAfter.totalRedeemed)
        assertTrue(authority.tokens.verifyLedgerReconciliation(family.id, childA.id).getOrThrow().isBalanced)

        // Now Child B can switch profiles cleanly
        assertIs<DomainResult.Success<*>>(authority.family.selectChildProfile(family.id, childB.id))
    }

    @Test
    fun clockTamperAnchor_pausesOnBackwardDriftOver10Minutes_allowsMinor5MinuteDrift() = runTest {
        val clock = MutableTestClock(currentUtc = Instant.parse("2026-12-12T18:00:00Z"))
        val (authority, _) = createTestAuthority(clock = clock)
        authority.family.setupFamily("Clock Family", "UTC", "Robin", "556677").getOrThrow()

        // Minor 5-minute backward drift (e.g. NTP correction) -> allowed
        clock.currentUtc = Instant.parse("2026-12-12T17:55:00Z")
        assertIs<DomainResult.Success<*>>(authority.family.checkAndRecordClockHealth())

        // 11-minute backward rollback from high-water mark (18:00 -> 17:49) -> flagged & paused!
        clock.currentUtc = Instant.parse("2026-12-12T17:49:00Z")
        val tampered = authority.family.checkAndRecordClockHealth()
        assertIs<DomainResult.Failure>(tampered)
        assertIs<DomainError.ClockTamperSuspected>(tampered.error)
    }

    @Test
    fun schemaFamilyIsolationLint_andAppendOnlyImmutabilityCheck() {
        val sqFile = findRepoFile("shared/src/commonMain/sqldelight/com/skillquest/db/SkillQuest.sq")
        assertNotNull(sqFile, "SkillQuest.sq must exist")
        val content = sqFile.readText(Charsets.UTF_8)

        val queriesSection = content.substringAfter("-- Named Queries")
        val appendOnlyTables = listOf(
            "token_transactions",
            "audit_logs",
            "game_results",
            "skill_mastery_events",
            "course_completions",
            "enforcement_events",
            "processed_operations"
        )
        for (tbl in appendOnlyTables) {
            assertFalse(
                Regex("(?i)\\b(UPDATE|DELETE\\s+FROM)\\s+$tbl\\b").containsMatchIn(queriesSection),
                "Append-only table '$tbl' must NEVER have UPDATE or DELETE statements"
            )
        }

        // Parse each named query block and verify family-owned tables filter by family_id
        val familyOwnedTables = setOf(
            "parents", "children", "child_profiles", "child_allowed_subjects", "child_subject_proficiencies",
            "child_skill_progress", "wallets", "token_transactions", "rewards", "reward_price_tiers",
            "redemption_requests", "redemption_sessions", "parental_policies", "controlled_applications",
            "emergency_locks", "audit_logs", "processed_operations"
        )
        val blocks = queriesSection.split(Regex("(?m)^[a-zA-Z0-9_]+:\\s*$")).drop(1)
        assertTrue(blocks.isNotEmpty())
        for (sql in blocks) {
            val trimmed = sql.trim()
            val isSelectOrUpdateOrDelete = Regex("(?i)^(SELECT|UPDATE|DELETE)\\b").containsMatchIn(trimmed)
            if (isSelectOrUpdateOrDelete) {
                val touchedFamilyTable = familyOwnedTables.firstOrNull { tbl ->
                    Regex("(?i)\\b(FROM|UPDATE)\\s+$tbl\\b").containsMatchIn(trimmed)
                }
                if (touchedFamilyTable != null) {
                    assertTrue(
                        trimmed.contains("family_id", ignoreCase = true),
                        "Named query touching family-owned table '$touchedFamilyTable' is missing family_id predicate:\n$trimmed"
                    )
                }
            }
        }
    }

    @Test
    fun contentPackValidator_acceptsBundledStarterPackAndRejectsInvalidConfigs_andMvpBlocksNetwork() = runTest {
        val (authority, _) = createTestAuthority()

        // 1. No network in MVP
        assertFalse(authority.remoteHttp.isEnabled)
        assertIs<DomainResult.Failure>(authority.remoteHttp.getJson("/api/v1/games"))
        assertIs<DomainResult.Failure>(authority.remoteHttp.postJson("/api/v1/games/1/complete", "{}"))

        // 2. Validate actual bundled starter content pack on disk
        val packFile = findRepoFile("content/packs/starter-v1/pack.json")
        assertNotNull(packFile, "Bundled starter pack must exist")
        val validReport = authority.contentValidator.validateJson(packFile.readText(Charsets.UTF_8))
        assertTrue(validReport.isValid, "Starter pack failed validation: ${validReport.errors}")
        assertEquals(5, validReport.pack?.worlds?.size)
        assertEquals(150, validReport.pack?.games?.size)
        assertTrue(validReport.pack!!.games.all { it.questions.size in 12..15 })

        // 3. Reject unsupported templateVersion, excessive token reward (>50), and missing answer key
        val validPack = validReport.pack!!
        val brokenGame = validPack.games.first().copy(
            templateVersion = 99,
            rewardTokens = 500,
            questions = listOf(
                validPack.games.first().questions.first().copy(correctAnswer = "NOT_IN_OPTIONS")
            )
        )
        val invalidReport = authority.contentValidator.validatePack(validPack.copy(games = listOf(brokenGame)))
        assertFalse(invalidReport.isValid)
        assertTrue(invalidReport.errors.any { it.contains("templateVersion") })
        assertTrue(invalidReport.errors.any { it.contains("exceeds platform cap") })
        assertTrue(invalidReport.errors.any { it.contains("correctAnswer") })
    }

    private fun createDummyRequest(
        authority: LocalAuthority,
        familyId: String,
        childId: String,
        reqId: String,
        cost: Long
    ): String {
        val nowStr = "2026-12-12T18:00:00Z"
        authority.db.skillQuestQueries.insertReward(
            id = "rew-$reqId",
            familyId = familyId,
            childId = childId,
            type = "CUSTOM_FAMILY_REWARD",
            title = "Reward $reqId",
            controlledAppId = null,
            createdAt = nowStr,
            updatedAt = nowStr
        )
        authority.db.skillQuestQueries.insertRewardPriceTier(
            id = "tier-$reqId",
            familyId = familyId,
            rewardId = "rew-$reqId",
            durationMinutes = null,
            tokenCost = cost,
            createdAt = nowStr,
            updatedAt = nowStr
        )
        authority.db.skillQuestQueries.insertRedemptionRequest(
            id = reqId,
            familyId = familyId,
            childId = childId,
            rewardId = "rew-$reqId",
            priceTierId = "tier-$reqId",
            tokenCost = cost,
            requestedMinutes = null,
            approvedMinutes = null,
            status = "PENDING_APPROVAL",
            requiresApproval = 1L,
            grantExpiresAt = null,
            idempotencyKey = "IDEMP_$reqId",
            createdAt = nowStr,
            updatedAt = nowStr
        )
        return reqId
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
