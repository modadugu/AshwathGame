package com.skillquest.core.domain

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
enum class AgeGroup {
    EXPLORER_4_6,
    BUILDER_6_7,
    ADVENTURER_7_9,
    PIONEER_10_11,
    CHAMPION_10_13
}

@Serializable
enum class ProficiencyLevel {
    BEGINNER,
    DEVELOPING,
    PROFICIENT,
    ADVANCED
}

@Serializable
enum class PlatformType {
    IOS,
    ANDROID
}

@Serializable
enum class EnforcementMechanism {
    IOS_SCREEN_TIME,
    ANDROID_STANDARD,
    ANDROID_DEVICE_OWNER
}

@Serializable
enum class EnforcementStatus {
    NOT_SUPPORTED,
    NOT_CONNECTED,
    PERMISSIONS_MISSING,
    ACTIVE,
    DEGRADED
}

@Serializable
enum class ControlledAppStatus {
    APPROVED_FOR_REWARDS,
    ALWAYS_RESTRICTED,
    ALWAYS_ALLOWED
}

@Serializable
enum class TransactionType {
    EARN,
    RESERVE,
    REDEEM,
    REFUND,
    ADMIN_ADJUSTMENT,
    EXPIRE
}

@Serializable
enum class TransactionDirection {
    CREDIT,
    DEBIT,
    MOVE
}

@Serializable
enum class EmergencyLockScope {
    FAMILY,
    CHILD
}

@Serializable
enum class TemplateId {
    QUIZ_ADVENTURE,
    VISUAL_BUILDER,
    SPELLING_READING,
    LOGIC_PUZZLE
}

@Serializable
enum class Difficulty {
    EASY,
    MEDIUM,
    HARD,
    EXPERT
}

/**
 * Type-safe Child session context. Cannot be passed to parent-only use cases.
 */
data class ChildContext(
    val familyId: String,
    val childId: String,
    val ageGroup: AgeGroup
)

/**
 * Type-safe Parent Mode session context. Issued strictly by verifyParentPin()
 * and automatically invalidated after 5 minutes of inactivity.
 */
class ParentContext internal constructor(
    val familyId: String,
    val parentId: String,
    val issuedAt: Instant,
    val expiresAt: Instant
) {
    fun isExpired(now: Instant): Boolean = now >= expiresAt
}

sealed class DomainError(open val message: String) {
    data class NotFound(override val message: String) : DomainError(message)
    data class Forbidden(override val message: String) : DomainError(message)
    data class Validation(val field: String, override val message: String) : DomainError(message)
    data class InsufficientTokens(val available: Long, val required: Long) :
        DomainError("Insufficient tokens: available=$available, required=$required")
    data class DailyLimitExceeded(val remainingMinutes: Long, val requestedMinutes: Long) :
        DomainError("Daily limit exceeded: remaining=${remainingMinutes}m, requested=${requestedMinutes}m")
    data class WeeklyLimitExceeded(val remainingMinutes: Long, val requestedMinutes: Long) :
        DomainError("Weekly limit exceeded: remaining=${remainingMinutes}m, requested=${requestedMinutes}m")
    data class OutsideSchedule(override val message: String) : DomainError(message)
    data class EmergencyLockActive(override val message: String) : DomainError(message)
    data class EnforcementNotConnected(val status: EnforcementStatus) :
        DomainError("Device enforcement is not active ($status)")
    data class EnforcementFailed(override val message: String) : DomainError(message)
    data class ClockTamperSuspected(override val message: String) : DomainError(message)
    data class PinLocked(val lockedUntil: Instant) :
        DomainError("Parent PIN is locked until $lockedUntil")
    data class InvalidPin(val remainingAttempts: Int) :
        DomainError("Incorrect PIN ($remainingAttempts attempts remaining before lockout)")
    data class ParentSessionExpired(override val message: String = "Parent session expired after inactivity") :
        DomainError(message)
    data class Conflict(override val message: String) : DomainError(message)
}

class DomainException(val error: DomainError) : Exception(error.message)

sealed class DomainResult<out T> {
    data class Success<T>(val value: T) : DomainResult<T>()
    data class Failure(val error: DomainError) : DomainResult<Nothing>()

    fun getOrThrow(): T = when (this) {
        is Success -> value
        is Failure -> throw DomainException(error)
    }
}

@Serializable
data class FamilySummary(
    val id: String,
    val displayName: String,
    val timezone: String,
    val consentStatus: String
)

@Serializable
data class ChildSummary(
    val id: String,
    val familyId: String,
    val displayName: String,
    val birthYear: Int,
    val ageGroup: AgeGroup,
    val gradeLevel: String,
    val avatarPresetId: String,
    val audioInstructionsEnabled: Boolean,
    val gameXp: Long,
    val gameLevel: Long,
    val streakDays: Long,
    val weeklyGoalMinutes: Long
)

@Serializable
data class SubjectProficiencyInput(
    val subjectId: String,
    val level: ProficiencyLevel
)

@Serializable
data class ParentalPolicySummary(
    val id: String,
    val familyId: String,
    val childId: String,
    val lockByDefault: Boolean,
    val requireApproval: Boolean,
    val minSessionMinutes: Long,
    val maxSessionMinutes: Long,
    val maxDailyMinutes: Long,
    val maxWeeklyMinutes: Long,
    val grantWindowMinutes: Long,
    val policyVersion: Long
)

@Serializable
data class WalletSummary(
    val id: String,
    val familyId: String,
    val childId: String,
    val availableBalance: Long,
    val pendingBalance: Long,
    val totalEarned: Long,
    val totalRedeemed: Long,
    val version: Long,
    val lastTransactionAt: String?
)

@Serializable
data class TokenTransactionRecord(
    val id: String,
    val familyId: String,
    val childId: String,
    val walletId: String,
    val type: TransactionType,
    val direction: TransactionDirection,
    val sourceActivity: String,
    val sourceEntityId: String?,
    val amount: Long,
    val availableAfter: Long,
    val pendingAfter: Long,
    val idempotencyKey: String,
    val redemptionRequestId: String?,
    val actor: String,
    val note: String?,
    val createdAt: String
)

@Serializable
data class LedgerReconciliationReport(
    val childId: String,
    val isBalanced: Boolean,
    val walletAvailable: Long,
    val computedAvailable: Long,
    val walletPending: Long,
    val computedPending: Long,
    val transactionCount: Int
)

@Serializable
data class RevocationSettlement(
    val tokensToRedeem: Long,
    val tokensToRefund: Long,
    val appliedTierMinutes: Long?
)

@Serializable
data class PriceTierSpec(
    val durationMinutes: Long,
    val tokenCost: Long
)

@Serializable
data class EnforcementHealth(
    val platform: PlatformType,
    val mechanism: EnforcementMechanism,
    val status: EnforcementStatus,
    val missingPermissions: List<String>,
    val hardwareVerified: Boolean,
    val activeChildId: String?,
    val checkedAtUtc: String
)

@Serializable
data class EmergencyLockRecord(
    val id: String,
    val familyId: String,
    val scope: EmergencyLockScope,
    val childId: String?,
    val reason: String?,
    val activatedByParentId: String,
    val activatedAt: String
)

@Serializable
data class AuditLogEntry(
    val id: String,
    val familyId: String,
    val actor: String,
    val action: String,
    val resourceType: String,
    val resourceId: String,
    val beforeJson: String?,
    val afterJson: String?,
    val createdAt: String
)

@Serializable
data class EarnRatesConfig(
    val learningMission: Long = 10,
    val courseLesson: Long = 10,
    val courseAssessment: Long = 20,
    val homework: Long = 15,
    val skillMastery: Long = 30,
    val weeklyMission: Long = 40,
    val revisionChallenge: Long = 10
)

@Serializable
data class MasteryWeightsConfig(
    val accuracyWeightPct: Int = 50,
    val independentCompletionWeightPct: Int = 20,
    val retentionAssessmentWeightPct: Int = 20,
    val consistencyWeightPct: Int = 10
)

@Serializable
data class MasteryGatesConfig(
    val minAssessmentScorePct: Double = 80.0,
    val minDistinctChallengeTypes: Int = 2,
    val requireRetentionPass: Boolean = 1 == 1
)

@Serializable
data class PlatformCapsConfig(
    val maxGameRewardTokens: Long = 50,
    val maxMissionRewardTokens: Long = 100
)
