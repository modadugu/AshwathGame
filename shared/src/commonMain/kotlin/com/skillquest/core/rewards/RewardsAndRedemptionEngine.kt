package com.skillquest.core.rewards

import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.MasteryStatus
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.domain.ParentOverviewMetrics
import com.skillquest.core.domain.RedemptionItemView
import com.skillquest.core.domain.RewardAvailability
import com.skillquest.core.domain.RewardStoreItemView
import com.skillquest.core.family.FamilyControlEngine
import com.skillquest.core.family.ProcessedOperationStore
import com.skillquest.core.playcontrol.PlayControlEngine
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase

/**
 * Rewards Store, Parent-Approved Custom Redemptions, and ADR-006 Enforcement Honesty Engine
 * (PRD §7.4, §8.3, §8.4, §11 & ADR-006).
 *
 * Key Invariants:
 * 1. `APP_TIME` rewards (Minecraft, Roblox, YouTube, etc.) display `NOT_CONNECTED` and refuse
 *    redemption with `DomainError.EnforcementNotConnected` whenever `deviceAdapter` is not `ACTIVE`
 *    and hardware-verified—zero fake or honor-system app unlocks (ADR-006).
 * 2. `CUSTOM_FAMILY_REWARD`s (parent-fulfilled family rewards) execute real two-phase ledger semantics:
 *    - Child Request -> `RESERVE` tokens (`PENDING_APPROVAL`)
 *    - Parent Approve & Fulfill -> `REDEEM` reserved tokens (`FULFILLED`)
 *    - Parent Reject or Child Cancel -> `REFUND` reserved tokens back to available (`REJECTED` / `CANCELLED`)
 */
class RewardsAndRedemptionEngine(
    private val db: SkillQuestDatabase,
    private val familyEngine: FamilyControlEngine,
    private val tokens: TokenLedgerEngine,
    private val deviceAdapter: DeviceControlAdapter,
    private val opStore: ProcessedOperationStore,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort,
    private val playControl: PlayControlEngine? = null
) {

    fun createCustomFamilyReward(
        parentContext: ParentContext,
        title: String,
        tokenCost: Long,
        childId: String? = null
    ): DomainResult<String> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        if (title.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("title", "Reward title is required"))
        }
        if (tokenCost <= 0L) {
            return DomainResult.Failure(DomainError.Validation("tokenCost", "Token cost must be positive"))
        }

        val rewardId = ids.newUuid()
        val tierId = ids.newUuid()
        val nowStr = clock.nowUtc().toString()

        db.transaction {
            db.skillQuestQueries.insertReward(
                id = rewardId,
                familyId = parentContext.familyId,
                childId = childId,
                type = "CUSTOM_FAMILY_REWARD",
                title = title.trim(),
                controlledAppId = null,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            db.skillQuestQueries.insertRewardPriceTier(
                id = tierId,
                familyId = parentContext.familyId,
                rewardId = rewardId,
                durationMinutes = null,
                tokenCost = tokenCost,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                actor = "PARENT:${parentContext.parentId}",
                action = "CUSTOM_REWARD_CREATED",
                resourceType = "REWARD",
                resourceId = rewardId,
                beforeJson = null,
                afterJson = """{"title":"${title.trim()}","tokenCost":$tokenCost}""",
                createdAt = nowStr
            )
        }
        return DomainResult.Success(rewardId)
    }

    /**
     * Seeds default PlayControl app-time catalog entries (`Minecraft`, `Roblox`, `Fortnite`, `YouTube`
     * with 10m/50t, 30m/100t, 60m/200t tiers) + 2 starter family rewards for a child
     * so the Rewards Store immediately demonstrates both working family rewards AND honest `NOT_CONNECTED`
     * app-time badges (ADR-006).
     */
    fun seedDefaultRewardsCatalogForChild(parentContext: ParentContext, childId: String): DomainResult<Unit> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val existingRewards = db.skillQuestQueries.selectActiveRewardsByFamily(parentContext.familyId).executeAsList()
            .filter { it.child_id == null || it.child_id == childId }
        if (existingRewards.isNotEmpty()) {
            ensureDefaultAppReward(parentContext.familyId, childId, "fortnite", "Fortnite", "com.epicgames.fortnite")
            return DomainResult.Success(Unit)
        }

        createCustomFamilyReward(parentContext, "Choose Family Movie Night", 150L, childId)
        createCustomFamilyReward(parentContext, "Pick Weekend Board Game", 100L, childId)

        val defaultApps = listOf(
            Triple("minecraft", "Minecraft", "com.mojang.minecraftpe"),
            Triple("roblox", "Roblox", "com.roblox.client"),
            Triple("fortnite", "Fortnite", "com.epicgames.fortnite"),
            Triple("youtube", "YouTube", "com.google.android.youtube")
        )
        for ((key, name, pkg) in defaultApps) {
            ensureDefaultAppReward(parentContext.familyId, childId, key, name, pkg)
        }
        return DomainResult.Success(Unit)
    }

    private fun ensureDefaultAppReward(
        familyId: String,
        childId: String,
        catalogKey: String,
        displayName: String,
        packageName: String
    ) {
        val existingForChild = db.skillQuestQueries.selectActiveRewardsByFamily(familyId).executeAsList()
            .filter { it.child_id == null || it.child_id == childId }
        val targetTitle = "$displayName Play Time"
        if (existingForChild.any { it.type == "APP_TIME" && it.title.equals(targetTitle, ignoreCase = true) }) {
            return
        }
        val nowStr = clock.nowUtc().toString()
        db.transaction {
            val appId = ids.newUuid()
            db.skillQuestQueries.insertControlledApplication(
                id = appId,
                familyId = familyId,
                childId = childId,
                catalogKey = catalogKey,
                displayName = displayName,
                platform = "ANDROID",
                platformIdentifier = packageName,
                iosTokenBlob = null,
                iosTokenSha256 = null,
                status = "APPROVED_FOR_REWARDS",
                createdAt = nowStr,
                updatedAt = nowStr
            )
            val rewardId = ids.newUuid()
            db.skillQuestQueries.insertReward(
                id = rewardId,
                familyId = familyId,
                childId = childId,
                type = "APP_TIME",
                title = targetTitle,
                controlledAppId = appId,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            // Pricing tiers: 10m = 50 tokens, 30m = 100 tokens, 60m = 200 tokens
            listOf(10L to 50L, 30L to 100L, 60L to 200L).forEach { (mins, cost) ->
                db.skillQuestQueries.insertRewardPriceTier(
                    id = ids.newUuid(),
                    familyId = familyId,
                    rewardId = rewardId,
                    durationMinutes = mins,
                    tokenCost = cost,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            }
        }
    }

    suspend fun listRewardsForChild(childContext: ChildContext): List<RewardStoreItemView> {
        val wallet = db.skillQuestQueries.selectWalletByChild(childContext.familyId, childContext.childId)
            .executeAsOneOrNull()
        val availableTokens = wallet?.available_balance ?: 0L
        val emergencyLocked = familyEngine.isEmergencyLockActiveForChild(childContext.familyId, childContext.childId)
        val health = deviceAdapter.getDeviceStatus(activeChildId = childContext.childId)
        val enforcementReady = health.status == EnforcementStatus.ACTIVE && health.hardwareVerified

        var rewards = db.skillQuestQueries.selectActiveRewardsByFamily(childContext.familyId).executeAsList()
            .filter { it.child_id == null || it.child_id == childContext.childId }

        // Backfill Fortnite automatically for existing child profiles that already have default seeded games
        val hasDefaultSeededGames = rewards.any {
            it.type == "APP_TIME" && (it.title.contains("Minecraft", ignoreCase = true) || it.title.contains("Roblox", ignoreCase = true))
        }
        if (hasDefaultSeededGames && rewards.none { it.title.contains("Fortnite", ignoreCase = true) }) {
            ensureDefaultAppReward(childContext.familyId, childContext.childId, "fortnite", "Fortnite", "com.epicgames.fortnite")
            rewards = db.skillQuestQueries.selectActiveRewardsByFamily(childContext.familyId).executeAsList()
                .filter { it.child_id == null || it.child_id == childContext.childId }
        }

        val items = mutableListOf<RewardStoreItemView>()
        val nowStr = clock.nowUtc().toString()
        for (reward in rewards) {
            var tiers = db.skillQuestQueries.selectPriceTiersByReward(
                familyId = childContext.familyId,
                rewardId = reward.id
            ).executeAsList()

            // Auto-migrate previous default App-Time price tiers (10m/100t, 30m/275t, 60m/500t) to 50t/100t/200t
            if (reward.type == "APP_TIME") {
                var migrated = false
                for (tier in tiers) {
                    val updatedCost = when {
                        tier.duration_minutes == 10L && tier.token_cost == 100L -> 50L
                        tier.duration_minutes == 30L && tier.token_cost == 275L -> 100L
                        tier.duration_minutes == 60L && tier.token_cost == 500L -> 200L
                        else -> null
                    }
                    if (updatedCost != null) {
                        db.skillQuestQueries.updateRewardPriceTierCost(
                            tokenCost = updatedCost,
                            updatedAt = nowStr,
                            familyId = childContext.familyId,
                            tierId = tier.id
                        )
                        migrated = true
                    }
                }
                if (migrated) {
                    tiers = db.skillQuestQueries.selectPriceTiersByReward(
                        familyId = childContext.familyId,
                        rewardId = reward.id
                    ).executeAsList()
                }
            }

            for (tier in tiers) {
                val (availability, note) = when {
                    emergencyLocked ->
                        RewardAvailability.EMERGENCY_LOCK to "Blocked: Parent Emergency Lock is active"
                    reward.type == "APP_TIME" && !enforcementReady ->
                        RewardAvailability.NOT_CONNECTED to "NOT CONNECTED (${health.status.name} — requires verified OS enforcement)"
                    availableTokens < tier.token_cost ->
                        RewardAvailability.INSUFFICIENT_TOKENS to "Need ${tier.token_cost - availableTokens} more tokens"
                    else ->
                        RewardAvailability.AVAILABLE to "Available to request"
                }

                val label = if (tier.duration_minutes != null) {
                    "${reward.title} (${tier.duration_minutes} min)"
                } else {
                    reward.title
                }

                items += RewardStoreItemView(
                    rewardId = reward.id,
                    priceTierId = tier.id,
                    title = label,
                    rewardType = reward.type,
                    durationMinutes = tier.duration_minutes,
                    tokenCost = tier.token_cost,
                    availability = availability,
                    availabilityNote = note
                )
            }
        }
        return items
    }

    suspend fun requestRewardRedemption(
        childContext: ChildContext,
        rewardId: String,
        priceTierId: String,
        operationId: String
    ): DomainResult<RedemptionItemView> {
        when (val clockCheck = familyEngine.checkAndRecordClockHealth()) {
            is DomainResult.Failure -> return clockCheck
            is DomainResult.Success -> Unit
        }
        if (familyEngine.isEmergencyLockActiveForChild(childContext.familyId, childContext.childId)) {
            return DomainResult.Failure(DomainError.EmergencyLockActive("Redemptions are blocked while Emergency Lock is active"))
        }

        val reward = db.skillQuestQueries.selectRewardById(childContext.familyId, rewardId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Reward not found"))
        if (reward.child_id != null && reward.child_id != childContext.childId) {
            return DomainResult.Failure(DomainError.Forbidden("Reward is not assigned to this child"))
        }

        // Enforce ADR-006 strictly in the domain core (never rely on UI button disabling alone!)
        if (reward.type == "APP_TIME") {
            val health = deviceAdapter.getDeviceStatus(activeChildId = childContext.childId)
            if (health.status != EnforcementStatus.ACTIVE || !health.hardwareVerified) {
                return DomainResult.Failure(DomainError.EnforcementNotConnected(health.status))
            }
        }

        val tier = db.skillQuestQueries.selectPriceTierById(childContext.familyId, priceTierId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Reward price tier not found"))
        if (tier.reward_id != reward.id) {
            return DomainResult.Failure(DomainError.Validation("priceTierId", "Price tier does not belong to reward"))
        }

        if (reward.type == "APP_TIME" && playControl != null) {
            val mins = tier.duration_minutes ?: 15L
            when (val limitCheck = playControl.validateScheduleAndLimits(childContext.familyId, childContext.childId, mins)) {
                is DomainResult.Failure -> return limitCheck
                is DomainResult.Success -> Unit
            }
        }

        return opStore.executeIdempotent(
            familyId = childContext.familyId,
            operationId = operationId,
            actor = "CHILD:${childContext.childId}",
            operationType = "REQUEST_REDEMPTION",
            canonicalPayload = "${childContext.childId}|$rewardId|$priceTierId",
            serializer = RedemptionItemView.serializer()
        ) {
            val policy = db.skillQuestQueries.selectParentalPolicyByChild(childContext.familyId, childContext.childId)
                .executeAsOne()
            val reqId = ids.newUuid()
            val nowStr = clock.nowUtc().toString()
            val initialStatus = if (policy.require_approval == 1L || reward.type == "CUSTOM_FAMILY_REWARD") {
                "PENDING_APPROVAL"
            } else {
                "APPROVED"
            }

            // 1. Insert PENDING_APPROVAL redemption request row
            db.skillQuestQueries.insertRedemptionRequest(
                id = reqId,
                familyId = childContext.familyId,
                childId = childContext.childId,
                rewardId = reward.id,
                priceTierId = tier.id,
                tokenCost = tier.token_cost,
                requestedMinutes = tier.duration_minutes,
                approvedMinutes = null,
                status = initialStatus,
                requiresApproval = 1L,
                grantExpiresAt = null,
                idempotencyKey = "REQ:$operationId",
                createdAt = nowStr,
                updatedAt = nowStr
            )

            // 2. Atomically RESERVE tokens from child's wallet; clean up request row if insufficient balance
            when (val reserveRes = tokens.postReserve(
                familyId = childContext.familyId,
                childId = childContext.childId,
                amount = tier.token_cost,
                redemptionRequestId = reqId
            )) {
                is DomainResult.Failure -> {
                    db.skillQuestQueries.updateRedemptionRequestStatus(
                        status = "CANCELLED",
                        updatedAt = nowStr,
                        familyId = childContext.familyId,
                        requestId = reqId
                    )
                    reserveRes
                }
                is DomainResult.Success -> {
                    DomainResult.Success(
                        RedemptionItemView(
                            requestId = reqId,
                            childId = childContext.childId,
                            childName = null,
                            rewardTitle = reward.title,
                            rewardType = reward.type,
                            tokenCost = tier.token_cost,
                            status = initialStatus,
                            rejectionReason = null,
                            createdAt = nowStr
                        )
                    )
                }
            }
        }
    }

    suspend fun cancelPendingRedemptionByChild(
        childContext: ChildContext,
        requestId: String,
        operationId: String
    ): DomainResult<RedemptionItemView> {
        val req = db.skillQuestQueries.selectRedemptionRequestById(childContext.familyId, requestId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Redemption request not found"))
        if (req.child_id != childContext.childId) {
            return DomainResult.Failure(DomainError.Forbidden("Cannot cancel another child's redemption"))
        }

        return opStore.executeIdempotent(
            familyId = childContext.familyId,
            operationId = operationId,
            actor = "CHILD:${childContext.childId}",
            operationType = "CANCEL_REDEMPTION",
            canonicalPayload = "${childContext.childId}|$requestId",
            serializer = RedemptionItemView.serializer()
        ) {
            if (req.status != "PENDING_APPROVAL") {
                return@executeIdempotent DomainResult.Failure(
                    DomainError.Conflict("Only PENDING_APPROVAL requests can be cancelled (current: ${req.status})")
                )
            }
            when (val refundRes = tokens.postRefundFromPending(
                familyId = childContext.familyId,
                childId = childContext.childId,
                amount = req.token_cost,
                redemptionRequestId = req.id,
                actor = "CHILD:${childContext.childId}",
                idempotencyKey = DeterministicLedgerKeys.refundRedemption(req.id, "CHILD_CANCEL"),
                note = "Cancelled by child before approval"
            )) {
                is DomainResult.Failure -> refundRes
                is DomainResult.Success -> {
                    val nowStr = clock.nowUtc().toString()
                    db.skillQuestQueries.updateRedemptionRequestStatus(
                        status = "CANCELLED",
                        updatedAt = nowStr,
                        familyId = childContext.familyId,
                        requestId = req.id
                    )
                    val reward = db.skillQuestQueries.selectRewardById(childContext.familyId, req.reward_id).executeAsOne()
                    DomainResult.Success(
                        RedemptionItemView(
                            requestId = req.id,
                            childId = req.child_id,
                            childName = null,
                            rewardTitle = reward.title,
                            rewardType = reward.type,
                            tokenCost = req.token_cost,
                            status = "CANCELLED",
                            rejectionReason = null,
                            createdAt = req.created_at
                        )
                    )
                }
            }
        }
    }

    suspend fun approveAndFulfillCustomRedemption(
        parentContext: ParentContext,
        requestId: String,
        operationId: String
    ): DomainResult<RedemptionItemView> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val req = db.skillQuestQueries.selectRedemptionRequestById(parentContext.familyId, requestId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Redemption request not found"))
        val reward = db.skillQuestQueries.selectRewardById(parentContext.familyId, req.reward_id).executeAsOne()

        return opStore.executeIdempotent(
            familyId = parentContext.familyId,
            operationId = operationId,
            actor = "PARENT:${parentContext.parentId}",
            operationType = "APPROVE_CUSTOM_REDEMPTION",
            canonicalPayload = requestId,
            serializer = RedemptionItemView.serializer()
        ) {
            if (req.status != "PENDING_APPROVAL") {
                return@executeIdempotent DomainResult.Failure(
                    DomainError.Conflict("Redemption request is already ${req.status}")
                )
            }
            if (reward.type != "CUSTOM_FAMILY_REWARD") {
                return@executeIdempotent DomainResult.Failure(
                    DomainError.EnforcementNotConnected(EnforcementStatus.NOT_CONNECTED)
                )
            }

            when (val redeemRes = tokens.postRedeemFromPending(
                familyId = parentContext.familyId,
                childId = req.child_id,
                amount = req.token_cost,
                redemptionRequestId = req.id,
                actor = "PARENT:${parentContext.parentId}",
                idempotencyKey = DeterministicLedgerKeys.redeemRedemption(req.id),
                note = "Parent approved & fulfilled '${reward.title}'"
            )) {
                is DomainResult.Failure -> redeemRes
                is DomainResult.Success -> {
                    val nowStr = clock.nowUtc().toString()
                    db.transaction {
                        db.skillQuestQueries.reviewRedemptionRequest(
                            status = "FULFILLED",
                            reviewedByParentId = parentContext.parentId,
                            reviewedAt = nowStr,
                            rejectionReason = null,
                            updatedAt = nowStr,
                            familyId = parentContext.familyId,
                            requestId = req.id
                        )
                        db.skillQuestQueries.insertAuditLog(
                            id = ids.newUuid(),
                            familyId = parentContext.familyId,
                            actor = "PARENT:${parentContext.parentId}",
                            action = "REDEMPTION_APPROVED_FULFILLED",
                            resourceType = "REDEMPTION_REQUEST",
                            resourceId = req.id,
                            beforeJson = """{"status":"PENDING_APPROVAL"}""",
                            afterJson = """{"status":"FULFILLED","tokenCost":${req.token_cost}}""",
                            createdAt = nowStr
                        )
                    }
                    DomainResult.Success(
                        RedemptionItemView(
                            requestId = req.id,
                            childId = req.child_id,
                            childName = null,
                            rewardTitle = reward.title,
                            rewardType = reward.type,
                            tokenCost = req.token_cost,
                            status = "FULFILLED",
                            rejectionReason = null,
                            createdAt = req.created_at
                        )
                    )
                }
            }
        }
    }

    suspend fun rejectRedemptionByParent(
        parentContext: ParentContext,
        requestId: String,
        reason: String,
        operationId: String
    ): DomainResult<RedemptionItemView> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val req = db.skillQuestQueries.selectRedemptionRequestById(parentContext.familyId, requestId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Redemption request not found"))
        val reward = db.skillQuestQueries.selectRewardById(parentContext.familyId, req.reward_id).executeAsOne()

        return opStore.executeIdempotent(
            familyId = parentContext.familyId,
            operationId = operationId,
            actor = "PARENT:${parentContext.parentId}",
            operationType = "REJECT_REDEMPTION",
            canonicalPayload = "$requestId|${reason.trim()}",
            serializer = RedemptionItemView.serializer()
        ) {
            if (req.status != "PENDING_APPROVAL") {
                return@executeIdempotent DomainResult.Failure(
                    DomainError.Conflict("Redemption request is already ${req.status}")
                )
            }

            when (val refundRes = tokens.postRefundFromPending(
                familyId = parentContext.familyId,
                childId = req.child_id,
                amount = req.token_cost,
                redemptionRequestId = req.id,
                actor = "PARENT:${parentContext.parentId}",
                idempotencyKey = DeterministicLedgerKeys.refundRedemption(req.id, "PARENT_REJECT"),
                note = "Rejected by parent: ${reason.trim()}"
            )) {
                is DomainResult.Failure -> refundRes
                is DomainResult.Success -> {
                    val nowStr = clock.nowUtc().toString()
                    val cleanReason = reason.trim().ifBlank { "Not approved right now" }
                    db.transaction {
                        db.skillQuestQueries.reviewRedemptionRequest(
                            status = "REJECTED",
                            reviewedByParentId = parentContext.parentId,
                            reviewedAt = nowStr,
                            rejectionReason = cleanReason,
                            updatedAt = nowStr,
                            familyId = parentContext.familyId,
                            requestId = req.id
                        )
                        db.skillQuestQueries.insertAuditLog(
                            id = ids.newUuid(),
                            familyId = parentContext.familyId,
                            actor = "PARENT:${parentContext.parentId}",
                            action = "REDEMPTION_REJECTED",
                            resourceType = "REDEMPTION_REQUEST",
                            resourceId = req.id,
                            beforeJson = """{"status":"PENDING_APPROVAL"}""",
                            afterJson = """{"status":"REJECTED","reason":"$cleanReason"}""",
                            createdAt = nowStr
                        )
                    }
                    DomainResult.Success(
                        RedemptionItemView(
                            requestId = req.id,
                            childId = req.child_id,
                            childName = null,
                            rewardTitle = reward.title,
                            rewardType = reward.type,
                            tokenCost = req.token_cost,
                            status = "REJECTED",
                            rejectionReason = cleanReason,
                            createdAt = req.created_at
                        )
                    )
                }
            }
        }
    }

    fun listRedemptionsForChild(familyId: String, childId: String, limit: Long = 30): List<RedemptionItemView> =
        db.skillQuestQueries.selectRedemptionsByChild(familyId, childId, limit.coerceIn(1, 100), 0)
            .executeAsList()
            .filter { it.status != "CANCELLED" || it.reviewed_at != null || true }
            .map { r ->
                RedemptionItemView(
                    requestId = r.id,
                    childId = r.child_id,
                    childName = null,
                    rewardTitle = r.reward_title,
                    rewardType = r.reward_type,
                    tokenCost = r.token_cost,
                    status = r.status,
                    rejectionReason = r.rejection_reason,
                    createdAt = r.created_at
                )
            }

    fun listPendingRedemptionsForParent(parentContext: ParentContext): DomainResult<List<RedemptionItemView>> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val rows = db.skillQuestQueries.selectPendingRedemptionsByFamily(parentContext.familyId).executeAsList()
        return DomainResult.Success(
            rows.map { r ->
                RedemptionItemView(
                    requestId = r.id,
                    childId = r.child_id,
                    childName = r.child_name,
                    rewardTitle = r.reward_title,
                    rewardType = r.reward_type,
                    tokenCost = r.token_cost,
                    status = r.status,
                    rejectionReason = r.rejection_reason,
                    createdAt = r.created_at
                )
            }
        )
    }

    suspend fun getParentOverviewMetrics(parentContext: ParentContext): DomainResult<ParentOverviewMetrics> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val children = familyEngine.listChildren(parentContext.familyId)
        var totalGamesPassed = 0L
        var totalSkillsTracked = 0
        var totalSkillsMastered = 0
        var totalEarned = 0L
        var totalRedeemed = 0L
        var totalPending = 0L

        for (c in children) {
            totalGamesPassed += db.skillQuestQueries.countPassedGamesByChild(parentContext.familyId, c.id).executeAsOne()
            val skills = db.skillQuestQueries.selectAllChildSkillProgress(parentContext.familyId, c.id).executeAsList()
            totalSkillsTracked += skills.size
            totalSkillsMastered += skills.count { it.mastery_status == MasteryStatus.MASTERED.name }
            val w = db.skillQuestQueries.selectWalletByChild(parentContext.familyId, c.id).executeAsOneOrNull()
            if (w != null) {
                totalEarned += w.total_earned
                totalRedeemed += w.total_redeemed
                totalPending += w.pending_balance
            }
        }

        val pendingApprovals = db.skillQuestQueries.selectPendingRedemptionsByFamily(parentContext.familyId)
            .executeAsList().size
        val health = deviceAdapter.getDeviceStatus(activeChildId = null)

        return DomainResult.Success(
            ParentOverviewMetrics(
                childrenCount = children.size,
                totalGamesPassed = totalGamesPassed,
                totalSkillsTracked = totalSkillsTracked,
                totalSkillsMastered = totalSkillsMastered,
                totalTokensEarned = totalEarned,
                totalTokensRedeemed = totalRedeemed,
                totalTokensPending = totalPending,
                pendingApprovalRequestsCount = pendingApprovals,
                enforcementStatus = health.status,
                hardwareVerified = health.hardwareVerified
            )
        )
    }
}
