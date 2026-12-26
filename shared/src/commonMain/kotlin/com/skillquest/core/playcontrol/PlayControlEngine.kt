package com.skillquest.core.playcontrol

import com.skillquest.core.domain.ActiveSessionView
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.ControlledAppStatus
import com.skillquest.core.domain.ControlledAppSummary
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EmergencyLockRecord
import com.skillquest.core.domain.EmergencyLockScope
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.domain.ParentalPolicySummary
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.domain.PolicyScheduleWindow
import com.skillquest.core.domain.PriceTierSpec
import com.skillquest.core.domain.RedemptionItemView
import com.skillquest.core.family.FamilyControlEngine
import com.skillquest.core.family.ProcessedOperationStore
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.CompiledDevicePolicy
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.ports.SessionUnlockLease
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes

/**
 * PlayControl Policy, Schedule, Daily/Weekly Limit, Session Lifecycle & Emergency Lock Engine
 * (PRD §8 & ARCHITECTURE.md §8).
 */
class PlayControlEngine(
    private val db: SkillQuestDatabase,
    private val familyEngine: FamilyControlEngine,
    private val tokens: TokenLedgerEngine,
    private val deviceAdapter: DeviceControlAdapter,
    private val opStore: ProcessedOperationStore,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {

    suspend fun updateParentalPolicy(
        parentContext: ParentContext,
        childId: String,
        lockByDefault: Boolean,
        requireApproval: Boolean,
        minSessionMinutes: Long,
        maxSessionMinutes: Long,
        maxDailyMinutes: Long,
        maxWeeklyMinutes: Long,
        grantWindowMinutes: Long = 120L
    ): DomainResult<ParentalPolicySummary> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        if (minSessionMinutes < 1 || maxSessionMinutes < minSessionMinutes) {
            return DomainResult.Failure(DomainError.Validation("sessionMinutes", "Invalid min/max session bounds"))
        }
        if (maxDailyMinutes < 0 || maxWeeklyMinutes < maxDailyMinutes) {
            return DomainResult.Failure(DomainError.Validation("limits", "Weekly limit must be >= daily limit"))
        }

        val nowStr = now.toString()
        db.transaction {
            db.skillQuestQueries.updateParentalPolicy(
                lockByDefault = if (lockByDefault) 1L else 0L,
                requireApproval = if (requireApproval) 1L else 0L,
                minSessionMinutes = minSessionMinutes,
                maxSessionMinutes = maxSessionMinutes,
                maxDailyMinutes = maxDailyMinutes,
                maxWeeklyMinutes = maxWeeklyMinutes,
                grantWindowMinutes = grantWindowMinutes,
                updatedAt = nowStr,
                familyId = parentContext.familyId,
                childId = childId
            )
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                actor = "PARENT:${parentContext.parentId}",
                action = "POLICY_UPDATED",
                resourceType = "PARENTAL_POLICY",
                resourceId = childId,
                beforeJson = null,
                afterJson = """{"lockByDefault":$lockByDefault,"requireApproval":$requireApproval,"maxDaily":$maxDailyMinutes,"maxWeekly":$maxWeeklyMinutes}""",
                createdAt = nowStr
            )
        }

        syncCompiledPolicyToDevice(parentContext.familyId, childId)
        return familyEngine.getParentalPolicy(parentContext.familyId, childId)
    }

    suspend fun setGamingSchedules(
        parentContext: ParentContext,
        childId: String,
        windows: List<PolicyScheduleWindow>
    ): DomainResult<List<PolicyScheduleWindow>> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        for (w in windows) {
            if (w.dayOfWeek !in 0..6) {
                return DomainResult.Failure(DomainError.Validation("dayOfWeek", "dayOfWeek must be 0..6"))
            }
            if (w.startLocal >= w.endLocal) {
                return DomainResult.Failure(DomainError.Validation("window", "startLocal must be before endLocal"))
            }
        }

        val policy = db.skillQuestQueries.selectParentalPolicyByChild(parentContext.familyId, childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Policy not found for child $childId"))

        val nowStr = now.toString()
        db.transaction {
            db.skillQuestQueries.deleteSchedulesForPolicy(parentContext.familyId, policy.id)
            for (w in windows) {
                db.skillQuestQueries.insertGamingSchedule(
                    id = ids.newUuid(),
                    familyId = parentContext.familyId,
                    policyId = policy.id,
                    dayOfWeek = w.dayOfWeek.toLong(),
                    startLocal = w.startLocal,
                    endLocal = w.endLocal,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            }
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                actor = "PARENT:${parentContext.parentId}",
                action = "SCHEDULES_UPDATED",
                resourceType = "PARENTAL_POLICY",
                resourceId = policy.id,
                beforeJson = null,
                afterJson = """{"windowCount":${windows.size}}""",
                createdAt = nowStr
            )
        }

        syncCompiledPolicyToDevice(parentContext.familyId, childId)
        return DomainResult.Success(windows)
    }

    fun listSchedulesForChild(familyId: String, childId: String): List<PolicyScheduleWindow> {
        val policy = db.skillQuestQueries.selectParentalPolicyByChild(familyId, childId).executeAsOneOrNull()
            ?: return emptyList()
        return db.skillQuestQueries.selectSchedulesByPolicy(familyId, policy.id).executeAsList().map {
            PolicyScheduleWindow(dayOfWeek = it.day_of_week.toInt(), startLocal = it.start_local, endLocal = it.end_local)
        }
    }

    fun listControlledApps(familyId: String, childId: String): List<ControlledAppSummary> =
        db.skillQuestQueries.selectControlledApplicationsByChild(familyId, childId).executeAsList().map { app ->
            val domains = db.skillQuestQueries.selectControlledAppDomainsByApp(familyId, app.id)
                .executeAsList().mapNotNull { it.domain }
            ControlledAppSummary(
                id = app.id,
                catalogKey = app.catalog_key,
                displayName = app.display_name,
                platform = PlatformType.valueOf(app.platform),
                androidPackageName = app.platform_identifier,
                webDomains = domains,
                status = ControlledAppStatus.valueOf(app.status)
            )
        }

    fun addWebDomainForApp(parentContext: ParentContext, controlledAppId: String, domain: String): DomainResult<Unit> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val normalized = domain.trim().lowercase()
        if (normalized.isBlank() || !normalized.contains('.')) {
            return DomainResult.Failure(DomainError.Validation("domain", "Valid domain name is required"))
        }
        db.skillQuestQueries.insertControlledAppDomain(
            id = ids.newUuid(),
            familyId = parentContext.familyId,
            controlledAppId = controlledAppId,
            domain = normalized,
            iosWebTokenBlob = null,
            iosWebTokenSha256 = null,
            createdAt = clock.nowUtc().toString()
        )
        return DomainResult.Success(Unit)
    }

    fun validateScheduleAndLimits(
        familyId: String,
        childId: String,
        requestedMinutes: Long
    ): DomainResult<Unit> {
        val policy = db.skillQuestQueries.selectParentalPolicyByChild(familyId, childId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Parental policy missing"))

        if (requestedMinutes < policy.min_session_minutes || requestedMinutes > policy.max_session_minutes) {
            return DomainResult.Failure(
                DomainError.Validation(
                    "durationMinutes",
                    "Duration ${requestedMinutes}m must be between ${policy.min_session_minutes}m and ${policy.max_session_minutes}m"
                )
            )
        }

        // Schedule check in family IANA timezone
        val tzId = db.skillQuestQueries.selectFamilyById(familyId).executeAsOneOrNull()?.timezone ?: "UTC"
        val tz = runCatching { TimeZone.of(tzId) }.getOrElse { TimeZone.UTC }
        val localNow = clock.nowUtc().toLocalDateTime(tz)
        val dayIndex = (localNow.dayOfWeek.ordinal + 1) % 7 // Sunday = 0, Monday = 1 ... Saturday = 6
        val hh = localNow.hour.toString().padStart(2, '0')
        val mm = localNow.minute.toString().padStart(2, '0')
        val timeLocal = "$hh:$mm"

        val schedules = db.skillQuestQueries.selectSchedulesByPolicy(familyId, policy.id).executeAsList()
        // If parent has configured explicit schedule windows, enforce them strictly;
        // if no schedule windows are configured yet, allow redemptions at any time of day.
        if (schedules.isNotEmpty() && schedules.none { it.day_of_week.toInt() == dayIndex && timeLocal >= it.start_local && timeLocal <= it.end_local }) {
            return DomainResult.Failure(
                DomainError.OutsideSchedule("Gaming is outside the parent-configured schedule ($timeLocal)")
            )
        }

        // Daily & Weekly limit check including all in-flight (PENDING_APPROVAL, APPROVED, ACTIVE) minutes
        val todayLocal = localNow.date.toString()
        val daysSinceMonday = localNow.date.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal
        val mondayLocal = localNow.date.minus(daysSinceMonday, DateTimeUnit.DAY)
        val sundayLocal = mondayLocal.plus(6, DateTimeUnit.DAY)

        val usedToday = db.skillQuestQueries.selectDailyUsageSumForDate(familyId, childId, todayLocal).executeAsOne()
        val usedWeek = db.skillQuestQueries.selectUsageSumForDateRange(
            familyId,
            childId,
            mondayLocal.toString(),
            sundayLocal.toString()
        ).executeAsOne()
        val inFlight = db.skillQuestQueries.selectInFlightRedemptionMinutesByChild(familyId, childId).executeAsOne()

        val remainingDaily = policy.max_daily_minutes - (usedToday + inFlight)
        if (requestedMinutes > remainingDaily) {
            return DomainResult.Failure(DomainError.DailyLimitExceeded(remainingDaily.coerceAtLeast(0), requestedMinutes))
        }

        val remainingWeekly = policy.max_weekly_minutes - (usedWeek + inFlight)
        if (requestedMinutes > remainingWeekly) {
            return DomainResult.Failure(DomainError.WeeklyLimitExceeded(remainingWeekly.coerceAtLeast(0), requestedMinutes))
        }

        return DomainResult.Success(Unit)
    }

    suspend fun approveAppTimeRedemption(
        parentContext: ParentContext,
        requestId: String,
        overrideTierId: String? = null,
        operationId: String
    ): DomainResult<RedemptionItemView> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val req = db.skillQuestQueries.selectRedemptionRequestById(parentContext.familyId, requestId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Redemption request not found"))
        val reward = db.skillQuestQueries.selectRewardById(parentContext.familyId, req.reward_id).executeAsOne()
        if (reward.type != "APP_TIME") {
            return DomainResult.Failure(DomainError.Validation("rewardType", "Use approveAndFulfillCustomRedemption for custom rewards"))
        }

        return opStore.executeIdempotent(
            familyId = parentContext.familyId,
            operationId = operationId,
            actor = "PARENT:${parentContext.parentId}",
            operationType = "APPROVE_APP_TIME",
            canonicalPayload = "$requestId|${overrideTierId.orEmpty()}",
            serializer = RedemptionItemView.serializer()
        ) {
            if (req.status != "PENDING_APPROVAL") {
                return@executeIdempotent DomainResult.Failure(DomainError.Conflict("Request is already ${req.status}"))
            }

            val targetTier = if (overrideTierId != null && overrideTierId != req.price_tier_id) {
                val t = db.skillQuestQueries.selectPriceTierById(parentContext.familyId, overrideTierId).executeAsOneOrNull()
                    ?: return@executeIdempotent DomainResult.Failure(DomainError.NotFound("Override price tier not found"))
                if (t.reward_id != reward.id) {
                    return@executeIdempotent DomainResult.Failure(DomainError.Validation("overrideTierId", "Tier belongs to different reward"))
                }
                t
            } else {
                db.skillQuestQueries.selectPriceTierById(parentContext.familyId, req.price_tier_id).executeAsOne()
            }

            val approvedMinutes = targetTier.duration_minutes ?: req.requested_minutes ?: 15L
            val deltaTokens = targetTier.token_cost - req.token_cost
            if (deltaTokens > 0L) {
                when (val extraRes = tokens.postReserve(
                    familyId = parentContext.familyId,
                    childId = req.child_id,
                    amount = deltaTokens,
                    redemptionRequestId = req.id,
                    idempotencyKey = "${DeterministicLedgerKeys.reserveRedemption(req.id)}:ADJ:$overrideTierId"
                )) {
                    is DomainResult.Failure -> return@executeIdempotent extraRes
                    is DomainResult.Success -> Unit
                }
            } else if (deltaTokens < 0L) {
                when (val refRes = tokens.postRefundFromPending(
                    familyId = parentContext.familyId,
                    childId = req.child_id,
                    amount = -deltaTokens,
                    redemptionRequestId = req.id,
                    actor = "PARENT:${parentContext.parentId}",
                    idempotencyKey = "${DeterministicLedgerKeys.refundRedemption(req.id, "TIER_DOWN")}:$overrideTierId",
                    note = "Parent adjusted duration to ${approvedMinutes}m"
                )) {
                    is DomainResult.Failure -> return@executeIdempotent refRes
                    is DomainResult.Success -> Unit
                }
            }

            val policy = db.skillQuestQueries.selectParentalPolicyByChild(parentContext.familyId, req.child_id).executeAsOne()
            val grantExpiry = (clock.nowUtc() + policy.grant_window_minutes.toInt().minutes).toString()
            val nowStr = clock.nowUtc().toString()

            db.transaction {
                db.skillQuestQueries.approveRedemptionRequest(
                    priceTierId = targetTier.id,
                    tokenCost = targetTier.token_cost,
                    approvedMinutes = approvedMinutes,
                    reviewedByParentId = parentContext.parentId,
                    reviewedAt = nowStr,
                    grantExpiresAt = grantExpiry,
                    updatedAt = nowStr,
                    familyId = parentContext.familyId,
                    requestId = req.id
                )
                db.skillQuestQueries.insertAuditLog(
                    id = ids.newUuid(),
                    familyId = parentContext.familyId,
                    actor = "PARENT:${parentContext.parentId}",
                    action = "REDEMPTION_APP_TIME_APPROVED",
                    resourceType = "REDEMPTION_REQUEST",
                    resourceId = req.id,
                    beforeJson = """{"minutes":${req.requested_minutes},"tokens":${req.token_cost}}""",
                    afterJson = """{"minutes":$approvedMinutes,"tokens":${targetTier.token_cost}}""",
                    createdAt = nowStr
                )
            }

            DomainResult.Success(
                RedemptionItemView(
                    requestId = req.id,
                    childId = req.child_id,
                    childName = null,
                    rewardTitle = "${reward.title} (${approvedMinutes} min)",
                    rewardType = reward.type,
                    tokenCost = targetTier.token_cost,
                    status = "APPROVED",
                    rejectionReason = null,
                    createdAt = req.created_at
                )
            )
        }
    }

    /**
     * Child taps Start on an `APPROVED` grant on the target device (ARCHITECTURE.md §8.2).
     * Tokens are ONLY kept reserved/redeemed if `deviceAdapter.authorizeSession` confirms the OS unlock!
     * If the OS unlock fails, tokens are automatically refunded (`FAILED_REFUNDED`).
     */
    suspend fun startAppTimeSession(
        childContext: ChildContext,
        requestId: String,
        operationId: String
    ): DomainResult<ActiveSessionView> {
        if (familyEngine.isEmergencyLockActiveForChild(childContext.familyId, childContext.childId)) {
            return DomainResult.Failure(DomainError.EmergencyLockActive("Emergency lock is active"))
        }

        val req = db.skillQuestQueries.selectRedemptionRequestById(childContext.familyId, requestId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Redemption request not found"))
        if (req.child_id != childContext.childId) {
            return DomainResult.Failure(DomainError.Forbidden("Request belongs to another child"))
        }

        val reward = db.skillQuestQueries.selectRewardById(childContext.familyId, req.reward_id).executeAsOne()
        val appId = reward.controlled_app_id
            ?: return DomainResult.Failure(DomainError.Validation("reward", "Not an app-time reward"))
        val app = db.skillQuestQueries.selectControlledApplicationById(childContext.familyId, appId).executeAsOne()

        return opStore.executeIdempotent(
            familyId = childContext.familyId,
            operationId = operationId,
            actor = "CHILD:${childContext.childId}",
            operationType = "START_APP_SESSION",
            canonicalPayload = "${childContext.childId}|$requestId",
            serializer = ActiveSessionView.serializer()
        ) {
            if (req.status != "APPROVED") {
                return@executeIdempotent DomainResult.Failure(
                    DomainError.Conflict("Cannot start session when request status is ${req.status}")
                )
            }

            val now = clock.nowUtc()
            val nowStr = now.toString()
            val grantExp = req.grant_expires_at?.let { kotlinx.datetime.Instant.parse(it) }
            if (grantExp != null && now > grantExp) {
                tokens.postRefundFromPending(
                    familyId = childContext.familyId,
                    childId = childContext.childId,
                    amount = req.token_cost,
                    redemptionRequestId = req.id,
                    actor = "SYSTEM",
                    idempotencyKey = DeterministicLedgerKeys.refundRedemption(req.id, "GRANT_EXPIRED"),
                    note = "Approved grant window expired before start"
                )
                db.skillQuestQueries.updateRedemptionRequestStatus("CANCELLED", nowStr, childContext.familyId, req.id)
                return@executeIdempotent DomainResult.Failure(DomainError.Conflict("Approved grant window expired; tokens refunded"))
            }

            val minutes = req.approved_minutes ?: req.requested_minutes ?: 15L
            val sessionId = ids.newUuid()
            val monoStart = clock.monotonicMillis()
            val scheduledEnd = now + minutes.toInt().minutes

            val ack = deviceAdapter.authorizeSession(
                SessionUnlockLease(
                    sessionId = sessionId,
                    childId = childContext.childId,
                    controlledAppId = app.id,
                    androidPackage = app.platform_identifier,
                    iosTokenBlob = app.ios_token_blob,
                    authorizedMinutes = minutes,
                    startedMonotonicMs = monoStart,
                    scheduledEndUtc = scheduledEnd
                )
            )

            if (!ack.applied) {
                tokens.postRefundFromPending(
                    familyId = childContext.familyId,
                    childId = childContext.childId,
                    amount = req.token_cost,
                    redemptionRequestId = req.id,
                    actor = "SYSTEM",
                    idempotencyKey = DeterministicLedgerKeys.refundRedemption(req.id, "ENFORCEMENT_FAIL"),
                    note = "OS unlock failed: ${ack.detail}"
                )
                db.transaction {
                    db.skillQuestQueries.updateRedemptionRequestStatus("FAILED_REFUNDED", nowStr, childContext.familyId, req.id)
                    db.skillQuestQueries.insertEnforcementEvent(
                        id = ids.newUuid(),
                        familyId = childContext.familyId,
                        redemptionSessionId = null,
                        event = "ENFORCEMENT_FAILED",
                        source = "APP",
                        detailJson = """{"reason":"${ack.detail}"}""",
                        occurredAt = nowStr,
                        importedAt = nowStr
                    )
                }
                return@executeIdempotent DomainResult.Failure(DomainError.EnforcementFailed(ack.detail))
            }

            db.transaction {
                db.skillQuestQueries.updateRedemptionRequestStatus("ACTIVE", nowStr, childContext.familyId, req.id)
                db.skillQuestQueries.insertRedemptionSession(
                    id = sessionId,
                    familyId = childContext.familyId,
                    childId = childContext.childId,
                    redemptionRequestId = req.id,
                    controlledAppId = app.id,
                    authorizedMinutes = minutes,
                    startedAt = nowStr,
                    startedMonotonicMs = monoStart,
                    scheduledEndAt = scheduledEnd.toString(),
                    minutesUsed = 0L,
                    status = "ACTIVE",
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
                db.skillQuestQueries.insertEnforcementEvent(
                    id = ids.newUuid(),
                    familyId = childContext.familyId,
                    redemptionSessionId = sessionId,
                    event = "UNLOCK_APPLIED",
                    source = "APP",
                    detailJson = """{"app":"${app.display_name}","minutes":$minutes}""",
                    occurredAt = nowStr,
                    importedAt = nowStr
                )
            }

            val childRow = db.skillQuestQueries.selectChildById(childContext.familyId, childContext.childId).executeAsOne()
            DomainResult.Success(
                ActiveSessionView(
                    sessionId = sessionId,
                    childId = childContext.childId,
                    childName = childRow.display_name,
                    appName = app.display_name,
                    authorizedMinutes = minutes,
                    startedAt = nowStr,
                    scheduledEndAt = scheduledEnd.toString()
                )
            )
        }
    }

    /**
     * Revokes an active session mid-flight (Parent Revoke or Emergency Lock), restores OS restrictions,
     * settles tokens using tiered ADR-007 math, and records actual daily usage.
     */
    suspend fun revokeActiveSession(
        parentContext: ParentContext,
        sessionId: String,
        operationId: String,
        endReason: String = "PARENT_REVOKED"
    ): DomainResult<Unit> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val session = db.skillQuestQueries.selectRedemptionSessionById(parentContext.familyId, sessionId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Session not found"))
        if (session.status != "ACTIVE") {
            return DomainResult.Success(Unit)
        }

        val req = db.skillQuestQueries.selectRedemptionRequestById(parentContext.familyId, session.redemption_request_id).executeAsOne()
        val tiers = db.skillQuestQueries.selectPriceTiersByReward(parentContext.familyId, req.reward_id).executeAsList()
            .map { PriceTierSpec(durationMinutes = it.duration_minutes ?: session.authorized_minutes, tokenCost = it.token_cost) }

        val elapsedMinutes = ((clock.monotonicMillis() - session.started_monotonic_ms) / 60_000L)
            .coerceIn(0L, session.authorized_minutes)

        deviceAdapter.revokeSession(sessionId)

        val settlement = tokens.calculateRevocationSettlement(
            minutesUsed = elapsedMinutes,
            reservedTokens = req.token_cost,
            configuredTiers = tiers
        )

        if (settlement.tokensToRedeem > 0L) {
            tokens.postRedeemFromPending(
                familyId = parentContext.familyId,
                childId = session.child_id,
                amount = settlement.tokensToRedeem,
                redemptionRequestId = req.id,
                actor = "PARENT:${parentContext.parentId}",
                idempotencyKey = DeterministicLedgerKeys.redeemRedemption(req.id),
                note = "$endReason after ${elapsedMinutes}m"
            )
        }
        if (settlement.tokensToRefund > 0L) {
            tokens.postRefundFromPending(
                familyId = parentContext.familyId,
                childId = session.child_id,
                amount = settlement.tokensToRefund,
                redemptionRequestId = req.id,
                actor = "PARENT:${parentContext.parentId}",
                idempotencyKey = DeterministicLedgerKeys.refundRedemption(req.id, endReason),
                note = "Partial refund on $endReason"
            )
        }

        val nowStr = now.toString()
        val tzId = db.skillQuestQueries.selectFamilyById(parentContext.familyId).executeAsOneOrNull()?.timezone ?: "UTC"
        val tz = runCatching { TimeZone.of(tzId) }.getOrElse { TimeZone.UTC }
        val todayLocal = now.toLocalDateTime(tz).date.toString()

        db.transaction {
            db.skillQuestQueries.completeOrRevokeRedemptionSession(
                endedAt = nowStr,
                minutesUsed = elapsedMinutes,
                endReason = endReason,
                status = "REVOKED",
                updatedAt = nowStr,
                familyId = parentContext.familyId,
                sessionId = session.id
            )
            db.skillQuestQueries.updateRedemptionRequestStatus("REVOKED", nowStr, parentContext.familyId, req.id)
            db.skillQuestQueries.upsertDailyUsageRecord(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                childId = session.child_id,
                controlledAppId = session.controlled_app_id,
                usageDateLocal = todayLocal,
                minutesUsed = elapsedMinutes,
                sessionsCount = 1L,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            db.skillQuestQueries.insertEnforcementEvent(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                redemptionSessionId = session.id,
                event = "RELOCK_APPLIED",
                source = "APP",
                detailJson = """{"reason":"$endReason","minutesUsed":$elapsedMinutes}""",
                occurredAt = nowStr,
                importedAt = nowStr
            )
        }
        return DomainResult.Success(Unit)
    }

    /**
     * Full Emergency Lock Cascade (PRD §8.6):
     * 1. Activates Emergency Lock in `emergency_locks` & triggers `deviceAdapter.emergencyLock()`.
     * 2. Revokes all active sessions (settling used tiers).
     * 3. Cancels & refunds all unstarted `PENDING_APPROVAL` / `APPROVED` requests.
     */
    suspend fun activateEmergencyLockWithCascade(
        parentContext: ParentContext,
        scope: EmergencyLockScope,
        childId: String?,
        reason: String?,
        operationId: String
    ): DomainResult<EmergencyLockRecord> {
        val lockRes = familyEngine.activateEmergencyLock(parentContext, scope, childId, reason, operationId)
        if (lockRes is DomainResult.Failure) return lockRes

        val activeSessions = db.skillQuestQueries.selectActiveRedemptionSessionsByFamily(parentContext.familyId).executeAsList()
            .filter { scope == EmergencyLockScope.FAMILY || it.child_id == childId }

        for (s in activeSessions) {
            revokeActiveSession(parentContext, s.id, "${operationId}_rev_${s.id}", "EMERGENCY_LOCK")
        }

        val unstarted = if (scope == EmergencyLockScope.FAMILY) {
            db.skillQuestQueries.selectUnstartedApprovedOrPendingByFamily(parentContext.familyId).executeAsList()
        } else {
            db.skillQuestQueries.selectUnstartedApprovedOrPendingByChild(parentContext.familyId, childId!!).executeAsList()
        }

        val nowStr = clock.nowUtc().toString()
        for (req in unstarted) {
            tokens.postRefundFromPending(
                familyId = parentContext.familyId,
                childId = req.child_id,
                amount = req.token_cost,
                redemptionRequestId = req.id,
                actor = "PARENT:${parentContext.parentId}",
                idempotencyKey = DeterministicLedgerKeys.refundRedemption(req.id, "EMERG_CANCEL"),
                note = "Cancelled by Emergency Lock"
            )
            db.skillQuestQueries.updateRedemptionRequestStatus("CANCELLED", nowStr, parentContext.familyId, req.id)
        }

        return lockRes
    }

    fun listActiveSessions(familyId: String): List<ActiveSessionView> =
        db.skillQuestQueries.selectActiveRedemptionSessionsByFamily(familyId).executeAsList().map {
            ActiveSessionView(
                sessionId = it.id,
                childId = it.child_id,
                childName = it.child_name,
                appName = it.app_name,
                authorizedMinutes = it.authorized_minutes,
                startedAt = it.started_at,
                scheduledEndAt = it.scheduled_end_at
            )
        }

    suspend fun syncCompiledPolicyToDevice(familyId: String, childId: String) {
        val policy = db.skillQuestQueries.selectParentalPolicyByChild(familyId, childId).executeAsOneOrNull() ?: return
        val apps = db.skillQuestQueries.selectControlledApplicationsByChild(familyId, childId).executeAsList()
            .filter { it.status != ControlledAppStatus.ALWAYS_ALLOWED.name }
        val domains = apps.flatMap { app ->
            db.skillQuestQueries.selectControlledAppDomainsByApp(familyId, app.id).executeAsList().mapNotNull { it.domain }
        }.distinct()

        deviceAdapter.syncPolicies(
            CompiledDevicePolicy(
                familyId = familyId,
                activeChildId = childId,
                policyVersion = policy.policy_version,
                lockByDefault = policy.lock_by_default == 1L,
                emergencyLockActive = familyEngine.isEmergencyLockActiveForChild(familyId, childId),
                restrictedAndroidPackages = apps.mapNotNull { it.platform_identifier },
                restrictedIosTokenBlobs = apps.mapNotNull { it.ios_token_blob },
                restrictedWebDomains = domains
            )
        )
    }
}
