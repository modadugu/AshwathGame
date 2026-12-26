package com.skillquest.core.tokens

import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainException
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.LedgerReconciliationReport
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.domain.PriceTierSpec
import com.skillquest.core.domain.RevocationSettlement
import com.skillquest.core.domain.TokenTransactionRecord
import com.skillquest.core.domain.TransactionDirection
import com.skillquest.core.domain.TransactionType
import com.skillquest.core.domain.WalletSummary
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.db.SkillQuestDatabase
import com.skillquest.db.Token_transactions
import com.skillquest.db.Wallets
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Deterministic idempotency key builders (DATABASE_SCHEMA.md §4).
 * Prevents duplicate earning or redemption across double-taps, retries, and restarts.
 */
object DeterministicLedgerKeys {
    fun earnGameSession(sessionId: String): String = "EARN:GAME_SESSION:$sessionId"
    fun earnLesson(childId: String, lessonId: String): String = "EARN:LESSON:$childId:$lessonId"
    fun earnCourseAssessment(enrollmentId: String): String = "EARN:COURSE_ASSESSMENT:$enrollmentId"
    fun earnMastery(childId: String, skillLevelId: String): String = "EARN:MASTERY:$childId:$skillLevelId"
    fun earnMission(childId: String, missionId: String, periodKey: String): String = "EARN:MISSION:$childId:$missionId:$periodKey"
    fun reserveRedemption(requestId: String): String = "RESERVE:$requestId"
    fun redeemRedemption(requestId: String): String = "REDEEM:$requestId"
    fun refundRedemption(requestId: String, step: String = "FINAL"): String = "REFUND:$requestId:$step"
    fun parentAdjustment(operationId: String): String = "ADJUST:$operationId"
    fun reserveCosmetic(childId: String, itemId: String): String = "RESERVE:COSMETIC:$childId:$itemId"
    fun redeemCosmetic(childId: String, itemId: String): String = "REDEEM:COSMETIC:$childId:$itemId"
}

/**
 * Append-only, transactional Token Ledger Engine (PRD §7 & DATABASE_SCHEMA.md §4).
 *
 * All balance changes execute atomically inside a single SQLDelight SQLite transaction
 * serialized by a single-writer mutex + optimistic wallet version check + DB CHECK constraints.
 * Every ledger entry records an accompanying audit_logs entry in the exact same transaction.
 */
class TokenLedgerEngine(
    private val db: SkillQuestDatabase,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    private val writeMutex = Mutex()

    suspend fun getWallet(familyId: String, childId: String): DomainResult<WalletSummary> {
        val row = db.skillQuestQueries.selectWalletByChild(familyId = familyId, childId = childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Wallet not found for child $childId"))
        return DomainResult.Success(row.toSummary())
    }

    suspend fun listTransactions(
        familyId: String,
        childId: String,
        limit: Long = 50,
        offset: Long = 0
    ): DomainResult<List<TokenTransactionRecord>> {
        val safeLimit = limit.coerceIn(1, 100)
        val rows = db.skillQuestQueries.selectTransactionsByChild(
            familyId = familyId,
            childId = childId,
            limit = safeLimit,
            offset = offset.coerceAtLeast(0)
        ).executeAsList()
        return DomainResult.Success(rows.map { it.toRecord() })
    }

    /**
     * System-internal EARN posting. Never exposed directly with caller-supplied amounts to Child UI!
     */
    internal suspend fun postSystemEarn(
        familyId: String,
        childId: String,
        amount: Long,
        sourceActivity: String,
        sourceEntityId: String,
        idempotencyKey: String,
        note: String? = null
    ): DomainResult<TokenTransactionRecord> = postTransactionInternal(
        familyId = familyId,
        childId = childId,
        type = TransactionType.EARN,
        direction = TransactionDirection.CREDIT,
        amount = amount,
        sourceActivity = sourceActivity,
        sourceEntityId = sourceEntityId,
        idempotencyKey = idempotencyKey,
        redemptionRequestId = null,
        actor = "SYSTEM",
        note = note
    )

    internal suspend fun postReserve(
        familyId: String,
        childId: String,
        amount: Long,
        redemptionRequestId: String,
        idempotencyKey: String = DeterministicLedgerKeys.reserveRedemption(redemptionRequestId)
    ): DomainResult<TokenTransactionRecord> = postTransactionInternal(
        familyId = familyId,
        childId = childId,
        type = TransactionType.RESERVE,
        direction = TransactionDirection.MOVE,
        amount = amount,
        sourceActivity = "REDEMPTION_RESERVE",
        sourceEntityId = redemptionRequestId,
        idempotencyKey = idempotencyKey,
        redemptionRequestId = redemptionRequestId,
        actor = "CHILD:$childId",
        note = null
    )

    internal suspend fun postRedeemFromPending(
        familyId: String,
        childId: String,
        amount: Long,
        redemptionRequestId: String,
        actor: String,
        idempotencyKey: String = DeterministicLedgerKeys.redeemRedemption(redemptionRequestId),
        note: String? = null
    ): DomainResult<TokenTransactionRecord> = postTransactionInternal(
        familyId = familyId,
        childId = childId,
        type = TransactionType.REDEEM,
        direction = TransactionDirection.DEBIT,
        amount = amount,
        sourceActivity = "REDEMPTION_SETTLE",
        sourceEntityId = redemptionRequestId,
        idempotencyKey = idempotencyKey,
        redemptionRequestId = redemptionRequestId,
        actor = actor,
        note = note
    )

    internal suspend fun postRefundFromPending(
        familyId: String,
        childId: String,
        amount: Long,
        redemptionRequestId: String,
        actor: String,
        idempotencyKey: String = DeterministicLedgerKeys.refundRedemption(redemptionRequestId),
        note: String? = null
    ): DomainResult<TokenTransactionRecord> = postTransactionInternal(
        familyId = familyId,
        childId = childId,
        type = TransactionType.REFUND,
        direction = TransactionDirection.MOVE,
        amount = amount,
        sourceActivity = "REDEMPTION_REFUND",
        sourceEntityId = redemptionRequestId,
        idempotencyKey = idempotencyKey,
        redemptionRequestId = redemptionRequestId,
        actor = actor,
        note = note
    )

    /**
     * Instant in-app cosmetic unlock spend using the standard two-step RESERVE -> REDEEM
     * ledger lifecycle with deterministic idempotency keys so ledger reconciliation
     * remains 100% exact and retries can never double-charge.
     */
    internal suspend fun postInstantCosmeticSpend(
        familyId: String,
        childId: String,
        amount: Long,
        itemId: String,
        itemTitle: String
    ): DomainResult<TokenTransactionRecord> {
        val reserveRes = postTransactionInternal(
            familyId = familyId,
            childId = childId,
            type = TransactionType.RESERVE,
            direction = TransactionDirection.MOVE,
            amount = amount,
            sourceActivity = "COSMETIC_UNLOCK",
            sourceEntityId = itemId,
            idempotencyKey = DeterministicLedgerKeys.reserveCosmetic(childId, itemId),
            redemptionRequestId = null,
            actor = "CHILD:$childId",
            note = "Unlock $itemTitle"
        )
        if (reserveRes is DomainResult.Failure) return reserveRes

        return postTransactionInternal(
            familyId = familyId,
            childId = childId,
            type = TransactionType.REDEEM,
            direction = TransactionDirection.DEBIT,
            amount = amount,
            sourceActivity = "COSMETIC_UNLOCK",
            sourceEntityId = itemId,
            idempotencyKey = DeterministicLedgerKeys.redeemCosmetic(childId, itemId),
            redemptionRequestId = null,
            actor = "CHILD:$childId",
            note = "Unlocked $itemTitle"
        )
    }

    /**
     * Parent-authorized adjustment (bonus or correction). Requires active, non-expired ParentContext.
     */
    suspend fun adjustTokensByParent(
        parentContext: ParentContext,
        childId: String,
        direction: TransactionDirection,
        amount: Long,
        note: String,
        operationId: String
    ): DomainResult<TokenTransactionRecord> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        if (direction != TransactionDirection.CREDIT && direction != TransactionDirection.DEBIT) {
            return DomainResult.Failure(DomainError.Validation("direction", "Parent adjustment must be CREDIT or DEBIT"))
        }
        if (note.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("note", "Parent adjustment requires an audit note"))
        }
        return postTransactionInternal(
            familyId = parentContext.familyId,
            childId = childId,
            type = TransactionType.ADMIN_ADJUSTMENT,
            direction = direction,
            amount = amount,
            sourceActivity = "PARENT_ADJUSTMENT",
            sourceEntityId = operationId,
            idempotencyKey = DeterministicLedgerKeys.parentAdjustment(operationId),
            redemptionRequestId = null,
            actor = "PARENT:${parentContext.parentId}",
            note = note.trim()
        )
    }

    /**
     * Computes tiered revocation settlement (ADR-007):
     * Charges the cheapest configured tier whose duration >= minutesUsed (capped at reservedTokens),
     * and refunds the remainder. If minutesUsed <= 0, refunds 100%.
     */
    fun calculateRevocationSettlement(
        minutesUsed: Long,
        reservedTokens: Long,
        configuredTiers: List<PriceTierSpec>
    ): RevocationSettlement {
        require(reservedTokens >= 0) { "reservedTokens must be non-negative" }
        if (minutesUsed <= 0L || reservedTokens == 0L) {
            return RevocationSettlement(tokensToRedeem = 0L, tokensToRefund = reservedTokens, appliedTierMinutes = null)
        }
        val coveringTier = configuredTiers
            .filter { it.durationMinutes >= minutesUsed }
            .minByOrNull { it.tokenCost }

        val charge = if (coveringTier != null) {
            minOf(coveringTier.tokenCost, reservedTokens)
        } else {
            reservedTokens
        }
        return RevocationSettlement(
            tokensToRedeem = charge,
            tokensToRefund = reservedTokens - charge,
            appliedTierMinutes = coveringTier?.durationMinutes
        )
    }

    /**
     * Reconciles materialized wallet balances against the entire immutable token_transactions history
     * (DATABASE_SCHEMA.md §4 reconciliation equations).
     */
    suspend fun verifyLedgerReconciliation(familyId: String, childId: String): DomainResult<LedgerReconciliationReport> {
        val wallet = db.skillQuestQueries.selectWalletByChild(familyId = familyId, childId = childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Wallet not found for child $childId"))

        val txs = db.skillQuestQueries.selectAllTransactionsByChild(familyId = familyId, childId = childId)
            .executeAsList()

        var computedAvailable = 0L
        var computedPending = 0L

        for (tx in txs) {
            val amt = tx.amount
            when (tx.type) {
                TransactionType.EARN.name -> computedAvailable += amt
                TransactionType.RESERVE.name -> {
                    computedAvailable -= amt
                    computedPending += amt
                }
                TransactionType.REDEEM.name -> {
                    computedPending -= amt
                }
                TransactionType.REFUND.name -> {
                    computedPending -= amt
                    computedAvailable += amt
                }
                TransactionType.ADMIN_ADJUSTMENT.name -> {
                    when (tx.direction) {
                        TransactionDirection.CREDIT.name -> computedAvailable += amt
                        TransactionDirection.DEBIT.name -> computedAvailable -= amt
                    }
                }
                TransactionType.EXPIRE.name -> computedAvailable -= amt
            }
        }

        val balanced = (wallet.available_balance == computedAvailable) &&
            (wallet.pending_balance == computedPending) &&
            wallet.available_balance >= 0 &&
            wallet.pending_balance >= 0

        return DomainResult.Success(
            LedgerReconciliationReport(
                childId = childId,
                isBalanced = balanced,
                walletAvailable = wallet.available_balance,
                computedAvailable = computedAvailable,
                walletPending = wallet.pending_balance,
                computedPending = computedPending,
                transactionCount = txs.size
            )
        )
    }

    private suspend fun postTransactionInternal(
        familyId: String,
        childId: String,
        type: TransactionType,
        direction: TransactionDirection,
        amount: Long,
        sourceActivity: String,
        sourceEntityId: String?,
        idempotencyKey: String,
        redemptionRequestId: String?,
        actor: String,
        note: String?,
        afterLedgerInsertHookForTesting: (() -> Unit)? = null
    ): DomainResult<TokenTransactionRecord> {
        if (amount <= 0L) {
            return DomainResult.Failure(DomainError.Validation("amount", "Transaction amount must be strictly positive"))
        }
        if (idempotencyKey.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("idempotencyKey", "idempotencyKey is required"))
        }

        return writeMutex.withLock {
            try {
                val record = executeInImmediateTransaction(
                    familyId = familyId,
                    childId = childId,
                    type = type,
                    direction = direction,
                    amount = amount,
                    sourceActivity = sourceActivity,
                    sourceEntityId = sourceEntityId,
                    idempotencyKey = idempotencyKey,
                    redemptionRequestId = redemptionRequestId,
                    actor = actor,
                    note = note,
                    afterLedgerInsertHook = afterLedgerInsertHookForTesting
                )
                DomainResult.Success(record)
            } catch (e: DomainException) {
                DomainResult.Failure(e.error)
            }
        }
    }

    /**
     * Exposed as internal exclusively so atomicity/rollback tests (TEST_PLAN.md §2.1 #4)
     * can inject a fault mid-transaction and prove zero partial state persists.
     */
    internal suspend fun postTransactionWithFaultInjectionForTest(
        familyId: String,
        childId: String,
        type: TransactionType,
        direction: TransactionDirection,
        amount: Long,
        sourceActivity: String,
        idempotencyKey: String,
        faultHook: () -> Unit
    ): DomainResult<TokenTransactionRecord> = postTransactionInternal(
        familyId = familyId,
        childId = childId,
        type = type,
        direction = direction,
        amount = amount,
        sourceActivity = sourceActivity,
        sourceEntityId = null,
        idempotencyKey = idempotencyKey,
        redemptionRequestId = null,
        actor = "SYSTEM",
        note = "fault-injection-test",
        afterLedgerInsertHookForTesting = faultHook
    )

    private fun executeInImmediateTransaction(
        familyId: String,
        childId: String,
        type: TransactionType,
        direction: TransactionDirection,
        amount: Long,
        sourceActivity: String,
        sourceEntityId: String?,
        idempotencyKey: String,
        redemptionRequestId: String?,
        actor: String,
        note: String?,
        afterLedgerInsertHook: (() -> Unit)?
    ): TokenTransactionRecord = db.transactionWithResult {
        // 1. Check idempotency key first inside transaction
        val existing = db.skillQuestQueries.selectTransactionByIdempotencyKey(
            familyId = familyId,
            idempotencyKey = idempotencyKey
        ).executeAsOneOrNull()
        if (existing != null) {
            return@transactionWithResult existing.toRecord()
        }

        // 2. Load wallet scoped strictly by familyId + childId
        val wallet = db.skillQuestQueries.selectWalletByChild(
            familyId = familyId,
            childId = childId
        ).executeAsOneOrNull()
            ?: throw DomainException(DomainError.NotFound("Wallet not found for child $childId in family $familyId"))

        var newAvailable = wallet.available_balance
        var newPending = wallet.pending_balance
        var newEarned = wallet.total_earned
        var newRedeemed = wallet.total_redeemed

        when (type) {
            TransactionType.EARN -> {
                newAvailable += amount
                newEarned += amount
            }
            TransactionType.RESERVE -> {
                if (newAvailable < amount) {
                    throw DomainException(DomainError.InsufficientTokens(available = newAvailable, required = amount))
                }
                newAvailable -= amount
                newPending += amount
            }
            TransactionType.REDEEM -> {
                if (newPending < amount) {
                    throw DomainException(DomainError.Conflict("Cannot redeem $amount tokens; only $newPending pending"))
                }
                newPending -= amount
                newRedeemed += amount
            }
            TransactionType.REFUND -> {
                if (newPending < amount) {
                    throw DomainException(DomainError.Conflict("Cannot refund $amount tokens; only $newPending pending"))
                }
                newPending -= amount
                newAvailable += amount
            }
            TransactionType.ADMIN_ADJUSTMENT -> {
                when (direction) {
                    TransactionDirection.CREDIT -> {
                        newAvailable += amount
                        newEarned += amount
                    }
                    TransactionDirection.DEBIT -> {
                        if (newAvailable < amount) {
                            throw DomainException(DomainError.InsufficientTokens(available = newAvailable, required = amount))
                        }
                        newAvailable -= amount
                    }
                    TransactionDirection.MOVE -> {
                        throw DomainException(DomainError.Validation("direction", "ADMIN_ADJUSTMENT cannot use MOVE"))
                    }
                }
            }
            TransactionType.EXPIRE -> {
                if (newAvailable < amount) {
                    throw DomainException(DomainError.InsufficientTokens(available = newAvailable, required = amount))
                }
                newAvailable -= amount
            }
        }

        val nowStr = clock.nowUtc().toString()
        val txId = ids.newUuid()

        // 3. Insert immutable ledger row
        db.skillQuestQueries.insertTokenTransaction(
            id = txId,
            familyId = familyId,
            childId = childId,
            walletId = wallet.id,
            type = type.name,
            direction = direction.name,
            sourceActivity = sourceActivity,
            sourceEntityId = sourceEntityId,
            amount = amount,
            availableAfter = newAvailable,
            pendingAfter = newPending,
            idempotencyKey = idempotencyKey,
            redemptionRequestId = redemptionRequestId,
            actor = actor,
            note = note,
            createdAt = nowStr
        )

        afterLedgerInsertHook?.invoke()

        // 4. Update materialized wallet with optimistic version check
        db.skillQuestQueries.updateWalletBalancesOptimistic(
            availableBalance = newAvailable,
            pendingBalance = newPending,
            totalEarned = newEarned,
            totalRedeemed = newRedeemed,
            lastTransactionAt = nowStr,
            updatedAt = nowStr,
            familyId = familyId,
            walletId = wallet.id,
            expectedVersion = wallet.version
        )
        val updatedRows = db.skillQuestQueries.changesCount().executeAsOne()
        if (updatedRows != 1L) {
            throw DomainException(DomainError.Conflict("Concurrent wallet version conflict on wallet ${wallet.id}"))
        }

        // 5. Append immutable audit log entry
        db.skillQuestQueries.insertAuditLog(
            id = ids.newUuid(),
            familyId = familyId,
            actor = actor,
            action = "TOKEN_${type.name}",
            resourceType = "WALLET",
            resourceId = wallet.id,
            beforeJson = """{"available":${wallet.available_balance},"pending":${wallet.pending_balance}}""",
            afterJson = """{"available":$newAvailable,"pending":$newPending,"txId":"$txId","amount":$amount}""",
            createdAt = nowStr
        )

        TokenTransactionRecord(
            id = txId,
            familyId = familyId,
            childId = childId,
            walletId = wallet.id,
            type = type,
            direction = direction,
            sourceActivity = sourceActivity,
            sourceEntityId = sourceEntityId,
            amount = amount,
            availableAfter = newAvailable,
            pendingAfter = newPending,
            idempotencyKey = idempotencyKey,
            redemptionRequestId = redemptionRequestId,
            actor = actor,
            note = note,
            createdAt = nowStr
        )
    }
}

private fun Wallets.toSummary(): WalletSummary = WalletSummary(
    id = id,
    familyId = family_id,
    childId = child_id,
    availableBalance = available_balance,
    pendingBalance = pending_balance,
    totalEarned = total_earned,
    totalRedeemed = total_redeemed,
    version = version,
    lastTransactionAt = last_transaction_at
)

private fun Token_transactions.toRecord(): TokenTransactionRecord = TokenTransactionRecord(
    id = id,
    familyId = family_id,
    childId = child_id,
    walletId = wallet_id,
    type = TransactionType.valueOf(type),
    direction = TransactionDirection.valueOf(direction),
    sourceActivity = source_activity,
    sourceEntityId = source_entity_id,
    amount = amount,
    availableAfter = available_after,
    pendingAfter = pending_after,
    idempotencyKey = idempotency_key,
    redemptionRequestId = redemption_request_id,
    actor = actor,
    note = note,
    createdAt = created_at
)
