package com.skillquest.core.authority

import com.skillquest.core.content.ContentPackInstaller
import com.skillquest.core.content.ContentPackValidator
import com.skillquest.core.content.GitHubContentSyncEngine
import com.skillquest.core.courses.CourseEngine
import com.skillquest.core.crypto.ParentPinHasher
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EnforcementHealth
import com.skillquest.core.family.FamilyControlEngine
import com.skillquest.core.family.ProcessedOperationStore
import com.skillquest.core.games.GameSessionEngine
import com.skillquest.core.missions.MissionAndAchievementEngine
import com.skillquest.core.notifications.NotificationEngine
import com.skillquest.core.playcontrol.PlayControlEngine
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.DisabledMvpRemoteHttpClient
import com.skillquest.core.ports.HardwareSecretPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.ports.RemoteHttpClientPort
import com.skillquest.core.rewards.CosmeticAndMascotEngine
import com.skillquest.core.rewards.RewardsAndRedemptionEngine
import com.skillquest.core.skills.SkillProgressionEngine
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase

/**
 * The single domain seam between native UIs (SwiftUI / Jetpack Compose) and business rules
 * (ARCHITECTURE.md §6 & ADR-005).
 */
interface Authority {
    val family: FamilyControlEngine
    val tokens: TokenLedgerEngine
    val skills: SkillProgressionEngine
    val courses: CourseEngine
    val missions: MissionAndAchievementEngine
    val games: GameSessionEngine
    val rewards: RewardsAndRedemptionEngine
    val cosmetics: CosmeticAndMascotEngine
    val playControl: PlayControlEngine
    val notifications: NotificationEngine
    val contentValidator: ContentPackValidator
    val contentInstaller: ContentPackInstaller
    val contentSync: GitHubContentSyncEngine
    val deviceAdapter: DeviceControlAdapter
    val remoteHttp: RemoteHttpClientPort

    suspend fun reconcilePendingSessions(): DomainResult<Int>
    suspend fun getDeviceEnforcementHealth(): EnforcementHealth
}

class LocalAuthority(
    val db: SkillQuestDatabase,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort,
    hardwareSecretPort: HardwareSecretPort,
    override val deviceAdapter: DeviceControlAdapter,
    override val remoteHttp: RemoteHttpClientPort = DisabledMvpRemoteHttpClient(),
    pinPbkdf2Iterations: Int = 310_000
) : Authority {

    val processedOperations = ProcessedOperationStore(db = db, clock = clock)
    private val pinHasher = ParentPinHasher(
        hardwareSecretPort = hardwareSecretPort,
        iterations = pinPbkdf2Iterations
    )

    override val tokens = TokenLedgerEngine(
        db = db,
        clock = clock,
        ids = ids
    )

    override val family = FamilyControlEngine(
        db = db,
        clock = clock,
        ids = ids,
        pinHasher = pinHasher,
        deviceAdapter = deviceAdapter,
        opStore = processedOperations
    )

    override val skills = SkillProgressionEngine(
        db = db,
        tokens = tokens,
        clock = clock,
        ids = ids
    )

    override val courses = CourseEngine(
        db = db,
        tokens = tokens,
        clock = clock,
        ids = ids
    )

    override val playControl = PlayControlEngine(
        db = db,
        familyEngine = family,
        tokens = tokens,
        deviceAdapter = deviceAdapter,
        opStore = processedOperations,
        clock = clock,
        ids = ids
    )

    override val notifications = NotificationEngine(
        db = db,
        clock = clock,
        ids = ids
    )

    override val missions = MissionAndAchievementEngine(
        db = db,
        tokens = tokens,
        clock = clock,
        ids = ids
    )

    override val games = GameSessionEngine(
        db = db,
        familyEngine = family,
        skillEngine = skills,
        missionEngine = missions,
        tokens = tokens,
        clock = clock,
        ids = ids
    )

    override val rewards = RewardsAndRedemptionEngine(
        db = db,
        familyEngine = family,
        tokens = tokens,
        deviceAdapter = deviceAdapter,
        opStore = processedOperations,
        clock = clock,
        ids = ids,
        playControl = playControl
    )

    override val cosmetics = CosmeticAndMascotEngine(
        db = db,
        tokens = tokens,
        clock = clock,
        ids = ids
    )

    override val contentValidator = ContentPackValidator()

    override val contentInstaller = ContentPackInstaller(
        db = db,
        validator = contentValidator,
        clock = clock,
        ids = ids
    )

    override val contentSync = GitHubContentSyncEngine(
        db = db,
        installer = contentInstaller,
        remoteHttp = remoteHttp,
        clock = clock,
        ids = ids
    )

    override suspend fun reconcilePendingSessions(): DomainResult<Int> {
        val currentFamily = family.getConfiguredFamily() ?: return DomainResult.Success(0)
        val now = clock.nowUtc()
        val nowStr = now.toString()
        val overdueSessions = db.skillQuestQueries.selectOverdueActiveSessions(
            familyId = currentFamily.id,
            nowUtc = nowStr
        ).executeAsList()

        var settledCount = 0
        for (session in overdueSessions) {
            val request = db.skillQuestQueries.selectRedemptionRequestById(
                familyId = currentFamily.id,
                requestId = session.redemption_request_id
            ).executeAsOneOrNull() ?: continue

            val tiers = db.skillQuestQueries.selectPriceTiersByReward(
                familyId = currentFamily.id,
                rewardId = request.reward_id
            ).executeAsList().map {
                com.skillquest.core.domain.PriceTierSpec(
                    durationMinutes = it.duration_minutes ?: session.authorized_minutes,
                    tokenCost = it.token_cost
                )
            }

            val settlement = tokens.calculateRevocationSettlement(
                minutesUsed = session.minutes_used,
                reservedTokens = request.token_cost,
                configuredTiers = tiers
            )

            if (settlement.tokensToRedeem > 0L) {
                tokens.postRedeemFromPending(
                    familyId = currentFamily.id,
                    childId = session.child_id,
                    amount = settlement.tokensToRedeem,
                    redemptionRequestId = request.id,
                    actor = "SYSTEM",
                    idempotencyKey = DeterministicLedgerKeys.redeemRedemption(request.id),
                    note = "Reconciled after session end/crash"
                )
            }
            if (settlement.tokensToRefund > 0L) {
                tokens.postRefundFromPending(
                    familyId = currentFamily.id,
                    childId = session.child_id,
                    amount = settlement.tokensToRefund,
                    redemptionRequestId = request.id,
                    actor = "SYSTEM",
                    idempotencyKey = DeterministicLedgerKeys.refundRedemption(request.id, "CRASH_SETTLE"),
                    note = "Partial/full refund on crash reconciliation"
                )
            }

            db.transaction {
                db.skillQuestQueries.markRedemptionSessionReconciled(
                    endedAt = nowStr,
                    updatedAt = nowStr,
                    familyId = currentFamily.id,
                    sessionId = session.id
                )
                db.skillQuestQueries.updateRedemptionRequestStatus(
                    status = "COMPLETED",
                    updatedAt = nowStr,
                    familyId = currentFamily.id,
                    requestId = request.id
                )
                db.skillQuestQueries.insertEnforcementEvent(
                    id = ids.newUuid(),
                    familyId = currentFamily.id,
                    redemptionSessionId = session.id,
                    event = "RECONCILED_AFTER_CRASH",
                    source = "APP",
                    detailJson = """{"redeemed":${settlement.tokensToRedeem},"refunded":${settlement.tokensToRefund}}""",
                    occurredAt = nowStr,
                    importedAt = nowStr
                )
            }
            settledCount++
        }

        return DomainResult.Success(settledCount)
    }

    override suspend fun getDeviceEnforcementHealth(): EnforcementHealth {
        val state = db.skillQuestQueries.selectEnforcementState().executeAsOneOrNull()
        return deviceAdapter.getDeviceStatus(activeChildId = state?.active_child_id)
    }
}
