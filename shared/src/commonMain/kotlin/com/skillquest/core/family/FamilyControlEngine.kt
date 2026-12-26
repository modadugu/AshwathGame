package com.skillquest.core.family

import com.skillquest.core.crypto.CryptoPrimitives
import com.skillquest.core.crypto.ParentPinHasher
import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.AuditLogEntry
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.ChildSummary
import com.skillquest.core.domain.ControlledAppStatus
import com.skillquest.core.domain.Difficulty
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainException
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EarnRatesConfig
import com.skillquest.core.domain.EmergencyLockRecord
import com.skillquest.core.domain.EmergencyLockScope
import com.skillquest.core.domain.FamilySummary
import com.skillquest.core.domain.MasteryGatesConfig
import com.skillquest.core.domain.MasteryWeightsConfig
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.domain.ParentalPolicySummary
import com.skillquest.core.domain.PlatformCapsConfig
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.domain.SubjectProficiencyInput
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.skills.TokenProgressionCoordinator
import com.skillquest.db.SkillQuestDatabase
import kotlinx.datetime.Instant
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.minutes

/**
 * Family, Parent PIN, Child Profile, Lock-by-Default Policy, Shared-Device Profile Guard,
 * Clock-Tamper Anchor, and Emergency Lock Engine (ARCHITECTURE.md §8, §9 & SECURITY.md §0.2).
 */
class FamilyControlEngine(
    private val db: SkillQuestDatabase,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort,
    private val pinHasher: ParentPinHasher,
    private val deviceAdapter: DeviceControlAdapter,
    private val opStore: ProcessedOperationStore
) {
    private val json = Json { encodeDefaults = true }

    companion object {
        const val MAX_PIN_ATTEMPTS = 5
        val PIN_LOCKOUT_DURATION = 15.minutes
        val PARENT_SESSION_IDLE_TIMEOUT = 5.minutes
        val CLOCK_TAMPER_THRESHOLD = 10.minutes
    }

    fun getConfiguredFamily(): FamilySummary? {
        val row = db.skillQuestQueries.selectAllFamilies().executeAsList().firstOrNull() ?: return null
        return FamilySummary(
            id = row.id,
            displayName = row.display_name,
            timezone = row.timezone,
            consentStatus = row.consent_status
        )
    }

    /**
     * First-run family setup: creates the single on-device family, primary parent (with hardware-peppered PIN),
     * versioned platform_settings, initial clock_anchor, and honest enforcement_state in one transaction.
     */
    suspend fun setupFamily(
        familyName: String,
        timezone: String,
        parentDisplayName: String,
        parentPin: String
    ): DomainResult<FamilySummary> {
        if (familyName.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("familyName", "Family display name is required"))
        }
        if (timezone.isBlank() || !timezone.contains('/') && timezone != "UTC") {
            return DomainResult.Failure(DomainError.Validation("timezone", "Valid IANA timezone (e.g. America/New_York or UTC) is required"))
        }
        if (parentDisplayName.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("parentDisplayName", "Parent name is required"))
        }
        if (!pinHasher.isValidPinFormat(parentPin)) {
            return DomainResult.Failure(DomainError.Validation("parentPin", "Parent PIN must be 6 to 12 digits"))
        }
        if (db.skillQuestQueries.selectAllFamilies().executeAsList().isNotEmpty()) {
            return DomainResult.Failure(DomainError.Conflict("A family is already configured on this device"))
        }

        val pinHash = pinHasher.hashPin(parentPin)
        val health = deviceAdapter.getDeviceStatus(activeChildId = null)
        val now = clock.nowUtc()
        val nowStr = now.toString()
        val familyId = ids.newUuid()
        val parentId = ids.newUuid()

        db.transaction {
            db.skillQuestQueries.insertFamily(
                id = familyId,
                displayName = familyName.trim(),
                timezone = timezone.trim(),
                consentStatus = "NOT_REQUIRED_LOCAL",
                createdAt = nowStr,
                updatedAt = nowStr
            )
            db.skillQuestQueries.insertParent(
                id = parentId,
                familyId = familyId,
                displayName = parentDisplayName.trim(),
                pinHash = pinHash,
                isPrimary = 1L,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            if (db.skillQuestQueries.selectLatestPlatformSettings().executeAsOneOrNull() == null) {
                db.skillQuestQueries.insertPlatformSettings(
                    id = ids.newUuid(),
                    version = 1L,
                    earnRatesJson = json.encodeToString(EarnRatesConfig()),
                    masteryWeightsJson = json.encodeToString(MasteryWeightsConfig()),
                    masteryGatesJson = json.encodeToString(MasteryGatesConfig()),
                    platformCapsJson = json.encodeToString(PlatformCapsConfig()),
                    effectiveAt = nowStr
                )
            }
            db.skillQuestQueries.upsertClockAnchor(
                wallHighWaterMark = nowStr,
                lastMonotonicMs = clock.monotonicMillis(),
                bootId = clock.bootId(),
                tamperFlag = 0L,
                updatedAt = nowStr
            )
            db.skillQuestQueries.upsertEnforcementState(
                id = "device-singleton",
                platform = health.platform.name,
                mechanism = health.mechanism.name,
                activeChildId = null,
                status = health.status.name,
                missingPermissionsJson = json.encodeToString(health.missingPermissions),
                hardwareVerified = if (health.hardwareVerified) 1L else 0L,
                lastHealthCheckAt = nowStr,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = familyId,
                actor = "PARENT:$parentId",
                action = "FAMILY_SETUP",
                resourceType = "FAMILY",
                resourceId = familyId,
                beforeJson = null,
                afterJson = """{"familyName":"${familyName.trim()}","timezone":"${timezone.trim()}"}""",
                createdAt = nowStr
            )
        }

        return DomainResult.Success(
            FamilySummary(
                id = familyId,
                displayName = familyName.trim(),
                timezone = timezone.trim(),
                consentStatus = "NOT_REQUIRED_LOCAL"
            )
        )
    }

    /**
     * Verifies Parent PIN with persisted 5-attempt / 15-minute lockout and returns a 5-minute ParentContext.
     */
    fun verifyParentPin(pin: String): DomainResult<ParentContext> {
        val family = getConfiguredFamily()
            ?: return DomainResult.Failure(DomainError.NotFound("No family configured on this device"))
        val parent = db.skillQuestQueries.selectPrimaryParentByFamily(family.id).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Primary parent record missing"))

        val now = clock.nowUtc()
        val nowStr = now.toString()

        val lockedUntilStr = parent.pin_locked_until
        if (lockedUntilStr != null) {
            val lockedUntil = Instant.parse(lockedUntilStr)
            if (now < lockedUntil) {
                return DomainResult.Failure(DomainError.PinLocked(lockedUntil))
            }
        }

        val matches = pinHasher.verifyPin(pin, parent.pin_hash)
        if (!matches) {
            val nextFailures = parent.pin_failed_attempts.toInt() + 1
            return if (nextFailures >= MAX_PIN_ATTEMPTS) {
                val lockUntil = now + PIN_LOCKOUT_DURATION
                db.transaction {
                    db.skillQuestQueries.updateParentPinAttempts(
                        failedAttempts = nextFailures.toLong(),
                        lockedUntil = lockUntil.toString(),
                        updatedAt = nowStr,
                        familyId = family.id,
                        parentId = parent.id
                    )
                    db.skillQuestQueries.insertAuditLog(
                        id = ids.newUuid(),
                        familyId = family.id,
                        actor = "SYSTEM",
                        action = "PARENT_PIN_LOCKOUT",
                        resourceType = "PARENT",
                        resourceId = parent.id,
                        beforeJson = null,
                        afterJson = """{"failedAttempts":$nextFailures,"lockedUntil":"$lockUntil"}""",
                        createdAt = nowStr
                    )
                }
                DomainResult.Failure(DomainError.PinLocked(lockUntil))
            } else {
                db.skillQuestQueries.updateParentPinAttempts(
                    failedAttempts = nextFailures.toLong(),
                    lockedUntil = null,
                    updatedAt = nowStr,
                    familyId = family.id,
                    parentId = parent.id
                )
                DomainResult.Failure(DomainError.InvalidPin(remainingAttempts = MAX_PIN_ATTEMPTS - nextFailures))
            }
        }

        // Reset failure counters on valid PIN
        if (parent.pin_failed_attempts > 0L || parent.pin_locked_until != null) {
            db.skillQuestQueries.updateParentPinAttempts(
                failedAttempts = 0L,
                lockedUntil = null,
                updatedAt = nowStr,
                familyId = family.id,
                parentId = parent.id
            )
        }

        return DomainResult.Success(
            ParentContext(
                familyId = family.id,
                parentId = parent.id,
                issuedAt = now,
                expiresAt = now + PARENT_SESSION_IDLE_TIMEOUT
            )
        )
    }

    fun changeParentPin(parentContext: ParentContext, currentPin: String, newPin: String): DomainResult<Unit> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        if (!pinHasher.isValidPinFormat(newPin)) {
            return DomainResult.Failure(DomainError.Validation("newPin", "New PIN must be 6 to 12 digits"))
        }
        val parent = db.skillQuestQueries.selectParentById(
            familyId = parentContext.familyId,
            parentId = parentContext.parentId
        ).executeAsOneOrNull() ?: return DomainResult.Failure(DomainError.NotFound("Parent not found"))

        if (!pinHasher.verifyPin(currentPin, parent.pin_hash)) {
            return DomainResult.Failure(DomainError.Forbidden("Current PIN verification failed"))
        }

        val newHash = pinHasher.hashPin(newPin)
        val nowStr = now.toString()
        db.transaction {
            db.skillQuestQueries.updateParentPinHash(
                pinHash = newHash,
                updatedAt = nowStr,
                familyId = parentContext.familyId,
                parentId = parentContext.parentId
            )
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                actor = "PARENT:${parentContext.parentId}",
                action = "PARENT_PIN_CHANGED",
                resourceType = "PARENT",
                resourceId = parentContext.parentId,
                beforeJson = null,
                afterJson = """{"pinChanged":true}""",
                createdAt = nowStr
            )
        }
        return DomainResult.Success(Unit)
    }

    /**
     * Atomically creates a child, child_profile (with separate game_level=1, game_xp=0),
     * independent wallet (balance=0), strict lock-by-default parental_policy, allowed subjects,
     * and separate per-subject proficiencies in ONE SQLite transaction (PRD §3, §7.2, §8.3).
     */
    fun createChild(
        parentContext: ParentContext,
        displayName: String,
        birthYear: Int,
        ageGroup: AgeGroup,
        gradeLevel: String,
        avatarPresetId: String = "fox-explorer",
        allowedSubjectIds: List<String> = emptyList(),
        subjectProficiencies: List<SubjectProficiencyInput> = emptyList(),
        afterChildInsertFaultForTest: (() -> Unit)? = null
    ): DomainResult<ChildSummary> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        if (displayName.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("displayName", "Child nickname is required"))
        }
        if (birthYear !in 2005..2100) {
            return DomainResult.Failure(DomainError.Validation("birthYear", "Birth year out of valid range"))
        }
        if (gradeLevel.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("gradeLevel", "Grade level is required"))
        }

        val nowStr = now.toString()
        val childId = ids.newUuid()
        val profileId = ids.newUuid()
        val walletId = ids.newUuid()
        val policyId = ids.newUuid()
        val audioDefault = if (ageGroup == AgeGroup.EXPLORER_4_6 || ageGroup == AgeGroup.BUILDER_6_7) 1L else 0L

        return try {
            db.transactionWithResult {
                db.skillQuestQueries.insertChild(
                    id = childId,
                    familyId = parentContext.familyId,
                    displayName = displayName.trim(),
                    birthYear = birthYear.toLong(),
                    ageGroup = ageGroup.name,
                    gradeLevel = gradeLevel.trim(),
                    createdAt = nowStr,
                    updatedAt = nowStr
                )

                afterChildInsertFaultForTest?.invoke()

                db.skillQuestQueries.insertChildProfile(
                    id = profileId,
                    familyId = parentContext.familyId,
                    childId = childId,
                    avatarPresetId = avatarPresetId,
                    audioEnabled = audioDefault,
                    weeklyGoalMinutes = 60L,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )

                db.skillQuestQueries.insertWallet(
                    id = walletId,
                    familyId = parentContext.familyId,
                    childId = childId,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )

                // Strict Lock-by-Default & Parent Approval Required (PRD §8.3)
                db.skillQuestQueries.insertParentalPolicy(
                    id = policyId,
                    familyId = parentContext.familyId,
                    childId = childId,
                    lockByDefault = 1L,
                    requireApproval = 1L,
                    minSessionMinutes = 10L,
                    maxSessionMinutes = 60L,
                    maxDailyMinutes = 60L,
                    maxWeeklyMinutes = 300L,
                    grantWindowMinutes = 120L,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )

                for (subjId in allowedSubjectIds.distinct()) {
                    db.skillQuestQueries.insertChildAllowedSubject(
                        familyId = parentContext.familyId,
                        childId = childId,
                        subjectId = subjId,
                        createdAt = nowStr
                    )
                }

                for (prof in subjectProficiencies) {
                    db.skillQuestQueries.upsertChildSubjectProficiency(
                        id = ids.newUuid(),
                        familyId = parentContext.familyId,
                        childId = childId,
                        subjectId = prof.subjectId,
                        level = prof.level.name,
                        setBy = "PARENT",
                        createdAt = nowStr,
                        updatedAt = nowStr
                    )
                }

                db.skillQuestQueries.insertAuditLog(
                    id = ids.newUuid(),
                    familyId = parentContext.familyId,
                    actor = "PARENT:${parentContext.parentId}",
                    action = "CHILD_CREATED",
                    resourceType = "CHILD",
                    resourceId = childId,
                    beforeJson = null,
                    afterJson = """{"displayName":"${displayName.trim()}","ageGroup":"${ageGroup.name}","lockByDefault":true}""",
                    createdAt = nowStr
                )

                db.skillQuestQueries.upsertChildProgressionRule(
                    familyId = parentContext.familyId,
                    childId = childId,
                    adventureLevel = 0L,
                    requiredWorldsPerLevel = TokenProgressionCoordinator.DEFAULT_REQUIRED_WORLDS_PER_LEVEL.toLong(),
                    levelStartedAt = "1970-01-01T00:00:00Z",
                    updatedAt = nowStr
                )

                DomainResult.Success(
                    ChildSummary(
                        id = childId,
                        familyId = parentContext.familyId,
                        displayName = displayName.trim(),
                        birthYear = birthYear,
                        ageGroup = ageGroup,
                        gradeLevel = gradeLevel.trim(),
                        avatarPresetId = avatarPresetId,
                        audioInstructionsEnabled = audioDefault == 1L,
                        gameXp = 0L,
                        gameLevel = 0L,
                        streakDays = 0L,
                        weeklyGoalMinutes = 60L
                    )
                )
            }
        } catch (e: DomainException) {
            DomainResult.Failure(e.error)
        }
    }

    fun listChildren(familyId: String): List<ChildSummary> {
        val progression = TokenProgressionCoordinator(db = db, clock = clock)
        return db.skillQuestQueries.selectActiveChildrenByFamily(familyId).executeAsList().map { row ->
            val rule = progression.ensureProgressionRule(row.family_id, row.id)
            val totalEarned = db.skillQuestQueries.selectWalletByChild(row.family_id, row.id)
                .executeAsOneOrNull()?.total_earned ?: 0L
            ChildSummary(
                id = row.id,
                familyId = row.family_id,
                displayName = row.display_name,
                birthYear = row.birth_year.toInt(),
                ageGroup = AgeGroup.valueOf(row.age_group),
                gradeLevel = row.grade_level,
                avatarPresetId = row.avatar_preset_id,
                audioInstructionsEnabled = row.audio_instructions_enabled == 1L,
                gameXp = totalEarned,
                gameLevel = rule.adventure_level,
                streakDays = row.streak_days,
                weeklyGoalMinutes = row.weekly_goal_minutes
            )
        }
    }

    fun getRequiredWorldsPerLevel(familyId: String, childId: String): Int {
        return TokenProgressionCoordinator(db = db, clock = clock).getRequiredWorldsPerLevel(familyId, childId)
    }

    fun setRequiredWorldsPerLevel(
        parentContext: ParentContext,
        childId: String,
        requiredWorlds: Int
    ): DomainResult<Int> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val clamped = TokenProgressionCoordinator(db = db, clock = clock)
            .setRequiredWorldsPerLevel(parentContext.familyId, childId, requiredWorlds)
        db.skillQuestQueries.insertAuditLog(
            id = ids.newUuid(),
            familyId = parentContext.familyId,
            actor = "PARENT:${parentContext.parentId}",
            action = "PROGRESSION_WORLDS_RULE_UPDATED",
            resourceType = "CHILD",
            resourceId = childId,
            beforeJson = null,
            afterJson = """{"requiredWorldsPerLevel":$clamped}""",
            createdAt = now.toString()
        )
        return DomainResult.Success(clamped)
    }

    fun updateChildProfileByParent(
        parentContext: ParentContext,
        childId: String,
        displayName: String,
        ageGroup: AgeGroup,
        gradeLevel: String
    ): DomainResult<ChildSummary> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val cleanName = displayName.trim()
        if (cleanName.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("displayName", "Child name cannot be empty"))
        }
        val cleanGrade = gradeLevel.trim().ifBlank { "1" }
        val existing = db.skillQuestQueries.selectChildById(parentContext.familyId, childId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Child profile not found"))
        val nowStr = now.toString()
        db.transaction {
            db.skillQuestQueries.updateChildInfoByParent(
                displayName = cleanName,
                ageGroup = ageGroup.name,
                gradeLevel = cleanGrade,
                updatedAt = nowStr,
                familyId = parentContext.familyId,
                childId = childId
            )
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                actor = "PARENT:${parentContext.parentId}",
                action = "CHILD_UPDATED",
                resourceType = "CHILD",
                resourceId = childId,
                beforeJson = """{"displayName":"${existing.display_name}","ageGroup":"${existing.age_group}","gradeLevel":"${existing.grade_level}"}""",
                afterJson = """{"displayName":"$cleanName","ageGroup":"${ageGroup.name}","gradeLevel":"$cleanGrade"}""",
                createdAt = nowStr
            )
        }
        val updated = listChildren(parentContext.familyId).firstOrNull { it.id == childId }
            ?: return DomainResult.Failure(DomainError.NotFound("Updated child profile not found"))
        return DomainResult.Success(updated)
    }

    fun archiveChildProfileByParent(
        parentContext: ParentContext,
        childId: String
    ): DomainResult<Unit> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val existing = db.skillQuestQueries.selectChildById(parentContext.familyId, childId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Child profile not found"))
        val nowStr = now.toString()
        db.transaction {
            db.skillQuestQueries.archiveChildByParent(
                updatedAt = nowStr,
                familyId = parentContext.familyId,
                childId = childId
            )
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                actor = "PARENT:${parentContext.parentId}",
                action = "CHILD_ARCHIVED",
                resourceType = "CHILD",
                resourceId = childId,
                beforeJson = """{"displayName":"${existing.display_name}","status":"ACTIVE"}""",
                afterJson = """{"status":"ARCHIVED"}""",
                createdAt = nowStr
            )
        }
        return DomainResult.Success(Unit)
    }

    fun getParentalPolicy(familyId: String, childId: String): DomainResult<ParentalPolicySummary> {
        val row = db.skillQuestQueries.selectParentalPolicyByChild(familyId = familyId, childId = childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Parental policy not found for child $childId"))
        return DomainResult.Success(
            ParentalPolicySummary(
                id = row.id,
                familyId = row.family_id,
                childId = row.child_id,
                lockByDefault = row.lock_by_default == 1L,
                requireApproval = row.require_approval == 1L,
                minSessionMinutes = row.min_session_minutes,
                maxSessionMinutes = row.max_session_minutes,
                maxDailyMinutes = row.max_daily_minutes,
                maxWeeklyMinutes = row.max_weekly_minutes,
                grantWindowMinutes = row.grant_window_minutes,
                policyVersion = row.policy_version
            )
        )
    }

    /**
     * Selects a child profile from the Profile Picker, enforcing the Shared-Device Multi-Child Rule:
     * If another child currently owns an ACTIVE redemption session on this shared device, switching
     * profiles is blocked with Conflict until the session ends or is revoked in Parent Mode.
     */
    suspend fun selectChildProfile(familyId: String, childId: String): DomainResult<ChildContext> {
        val child = db.skillQuestQueries.selectChildById(familyId = familyId, childId = childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Child $childId not found in family"))

        val activeRedemptionsOtherChild = db.skillQuestQueries
            .selectActiveChildrenByFamily(familyId)
            .executeAsList()
            .any { sibling ->
                sibling.id != childId &&
                    db.skillQuestQueries.selectRedemptionsByChildAndStatusIfAny(familyId, sibling.id)
            }

        if (activeRedemptionsOtherChild) {
            return DomainResult.Failure(
                DomainError.Conflict("Cannot switch child profiles while another child has an ACTIVE gaming session on this device")
            )
        }

        val health = deviceAdapter.getDeviceStatus(activeChildId = childId)
        val nowStr = clock.nowUtc().toString()
        db.skillQuestQueries.upsertEnforcementState(
            id = "device-singleton",
            platform = health.platform.name,
            mechanism = health.mechanism.name,
            activeChildId = childId,
            status = health.status.name,
            missingPermissionsJson = json.encodeToString(health.missingPermissions),
            hardwareVerified = if (health.hardwareVerified) 1L else 0L,
            lastHealthCheckAt = nowStr,
            createdAt = nowStr,
            updatedAt = nowStr
        )

        return DomainResult.Success(
            ChildContext(
                familyId = familyId,
                childId = child.id,
                ageGroup = AgeGroup.valueOf(child.age_group)
            )
        )
    }

    /**
     * Child-permitted preference update: strictly constrained to avatarPresetId and audioInstructionsEnabled.
     * Children cannot alter ageGroup, gradeLevel, balances, or policies (PRD §2.2).
     */
    fun updateChildOwnPreferences(
        childContext: ChildContext,
        avatarPresetId: String,
        audioInstructionsEnabled: Boolean
    ): DomainResult<Unit> {
        if (avatarPresetId.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("avatarPresetId", "Avatar preset is required"))
        }
        db.skillQuestQueries.updateChildProfilePreferences(
            avatarPresetId = avatarPresetId.trim(),
            audioEnabled = if (audioInstructionsEnabled) 1L else 0L,
            updatedAt = clock.nowUtc().toString(),
            familyId = childContext.familyId,
            childId = childContext.childId
        )
        return DomainResult.Success(Unit)
    }

    /**
     * Adds a controlled application for Android (verified package name) or iOS (opaque ApplicationToken blob + SHA-256).
     */
    fun addControlledApplication(
        parentContext: ParentContext,
        childId: String,
        catalogKey: String,
        displayName: String,
        platform: PlatformType,
        androidPackageName: String?,
        iosOpaqueTokenBlob: ByteArray?,
        status: ControlledAppStatus = ControlledAppStatus.APPROVED_FOR_REWARDS
    ): DomainResult<String> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val iosHash = when (platform) {
            PlatformType.ANDROID -> {
                if (androidPackageName.isNullOrBlank()) {
                    return DomainResult.Failure(DomainError.Validation("androidPackageName", "Android package identifier is required"))
                }
                null
            }
            PlatformType.IOS -> {
                if (iosOpaqueTokenBlob == null || iosOpaqueTokenBlob.isEmpty()) {
                    return DomainResult.Failure(DomainError.Validation("iosOpaqueTokenBlob", "iOS opaque ApplicationToken is required"))
                }
                CryptoPrimitives.sha256Hex(iosOpaqueTokenBlob)
            }
        }

        val id = ids.newUuid()
        val nowStr = clock.nowUtc().toString()
        return try {
            db.skillQuestQueries.insertControlledApplication(
                id = id,
                familyId = parentContext.familyId,
                childId = childId,
                catalogKey = catalogKey,
                displayName = displayName.trim(),
                platform = platform.name,
                platformIdentifier = if (platform == PlatformType.ANDROID) androidPackageName?.trim() else null,
                iosTokenBlob = if (platform == PlatformType.IOS) iosOpaqueTokenBlob else null,
                iosTokenSha256 = iosHash,
                status = status.name,
                createdAt = nowStr,
                updatedAt = nowStr
            )
            DomainResult.Success(id)
        } catch (e: Exception) {
            DomainResult.Failure(DomainError.Conflict("Controlled application is already registered for this child"))
        }
    }

    /**
     * Global or per-child Emergency Lock (PRD §8.6), persisted in single source-of-truth `emergency_locks`
     * with `operationId` deduplication and immediate audit record.
     */
    suspend fun activateEmergencyLock(
        parentContext: ParentContext,
        scope: EmergencyLockScope,
        childId: String?,
        reason: String?,
        operationId: String
    ): DomainResult<EmergencyLockRecord> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        if (scope == EmergencyLockScope.CHILD && childId.isNullOrBlank()) {
            return DomainResult.Failure(DomainError.Validation("childId", "childId is required for CHILD emergency lock"))
        }

        val payload = "${scope.name}|${childId.orEmpty()}|${reason.orEmpty()}"
        return opStore.executeIdempotent(
            familyId = parentContext.familyId,
            operationId = operationId,
            actor = "PARENT:${parentContext.parentId}",
            operationType = "ACTIVATE_EMERGENCY_LOCK",
            canonicalPayload = payload,
            serializer = EmergencyLockRecord.serializer()
        ) {
            val lockId = ids.newUuid()
            val nowStr = clock.nowUtc().toString()
            deviceAdapter.emergencyLock()

            db.transaction {
                db.skillQuestQueries.insertEmergencyLock(
                    id = lockId,
                    familyId = parentContext.familyId,
                    scope = scope.name,
                    childId = childId,
                    reason = reason,
                    activatedByParentId = parentContext.parentId,
                    activatedAt = nowStr
                )
                db.skillQuestQueries.insertAuditLog(
                    id = ids.newUuid(),
                    familyId = parentContext.familyId,
                    actor = "PARENT:${parentContext.parentId}",
                    action = "EMERGENCY_LOCK_ACTIVATED",
                    resourceType = "EMERGENCY_LOCK",
                    resourceId = lockId,
                    beforeJson = null,
                    afterJson = """{"scope":"${scope.name}","childId":"${childId.orEmpty()}"}""",
                    createdAt = nowStr
                )
            }

            DomainResult.Success(
                EmergencyLockRecord(
                    id = lockId,
                    familyId = parentContext.familyId,
                    scope = scope,
                    childId = childId,
                    reason = reason,
                    activatedByParentId = parentContext.parentId,
                    activatedAt = nowStr
                )
            )
        }
    }

    fun isEmergencyLockActiveForChild(familyId: String, childId: String): Boolean =
        db.skillQuestQueries.selectActiveEmergencyLocks(familyId).executeAsList().any { lock ->
            lock.scope == EmergencyLockScope.FAMILY.name || lock.child_id == childId
        }

    /**
     * Evaluates wall-clock high-water mark to detect backward clock tampering > 10 minutes (ARCHITECTURE.md §8.5).
     */
    fun checkAndRecordClockHealth(): DomainResult<Unit> {
        val now = clock.nowUtc()
        val nowStr = now.toString()
        val anchor = db.skillQuestQueries.selectClockAnchor().executeAsOneOrNull()
        if (anchor == null) {
            db.skillQuestQueries.upsertClockAnchor(
                wallHighWaterMark = nowStr,
                lastMonotonicMs = clock.monotonicMillis(),
                bootId = clock.bootId(),
                tamperFlag = 0L,
                updatedAt = nowStr
            )
            return DomainResult.Success(Unit)
        }

        val highWater = Instant.parse(anchor.wall_high_water_mark)
        val backwardDrift = highWater - now
        if (backwardDrift > CLOCK_TAMPER_THRESHOLD) {
            db.skillQuestQueries.upsertClockAnchor(
                wallHighWaterMark = anchor.wall_high_water_mark,
                lastMonotonicMs = clock.monotonicMillis(),
                bootId = clock.bootId(),
                tamperFlag = 1L,
                updatedAt = nowStr
            )
            return DomainResult.Failure(
                DomainError.ClockTamperSuspected(
                    "Device clock moved backward by ${backwardDrift.inWholeMinutes} minutes; rewards and redemptions are paused until Parent Mode review"
                )
            )
        }

        val nextHighWater = if (now > highWater) nowStr else anchor.wall_high_water_mark
        db.skillQuestQueries.upsertClockAnchor(
            wallHighWaterMark = nextHighWater,
            lastMonotonicMs = clock.monotonicMillis(),
            bootId = clock.bootId(),
            tamperFlag = anchor.tamper_flag,
            updatedAt = nowStr
        )
        return if (anchor.tamper_flag == 1L) {
            DomainResult.Failure(DomainError.ClockTamperSuspected("Clock tamper flag is active; acknowledge in Parent Mode"))
        } else {
            DomainResult.Success(Unit)
        }
    }

    fun getChildAllowedDifficulties(familyId: String, childId: String): List<Difficulty> {
        val rows = db.skillQuestQueries.selectAllowedDifficultiesByChild(
            familyId = familyId,
            childId = childId
        ).executeAsList()
        if (rows.isEmpty()) {
            return listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)
        }
        return rows.mapNotNull { runCatching { Difficulty.valueOf(it) }.getOrNull() }
            .distinct()
            .sortedBy { it.ordinal }
    }

    fun setChildAllowedDifficulties(
        parentContext: ParentContext,
        childId: String,
        difficulties: List<Difficulty>
    ): DomainResult<List<Difficulty>> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        db.skillQuestQueries.selectChildById(parentContext.familyId, childId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Child $childId not found"))
        val distinct = difficulties.distinct().sortedBy { it.ordinal }
        if (distinct.isEmpty()) {
            return DomainResult.Failure(
                DomainError.Validation("difficulties", "Select at least one challenge level (Easy, Medium, or Hard)")
            )
        }
        val nowStr = now.toString()
        val before = getChildAllowedDifficulties(parentContext.familyId, childId)
        db.transaction {
            db.skillQuestQueries.deleteChildAllowedDifficulties(
                familyId = parentContext.familyId,
                childId = childId
            )
            for (diff in distinct) {
                db.skillQuestQueries.insertChildAllowedDifficulty(
                    familyId = parentContext.familyId,
                    childId = childId,
                    difficulty = diff.name,
                    createdAt = nowStr
                )
            }
            db.skillQuestQueries.insertAuditLog(
                id = ids.newUuid(),
                familyId = parentContext.familyId,
                actor = "PARENT:${parentContext.parentId}",
                action = "CHILD_DIFFICULTIES_UPDATED",
                resourceType = "CHILD",
                resourceId = childId,
                beforeJson = """{"difficulties":[${before.joinToString(",") { "\"${it.name}\"" }}]}""",
                afterJson = """{"difficulties":[${distinct.joinToString(",") { "\"${it.name}\"" }}]}""",
                createdAt = nowStr
            )
        }
        return DomainResult.Success(distinct)
    }

    fun listAuditLogs(parentContext: ParentContext, limit: Long = 50, offset: Long = 0): DomainResult<List<AuditLogEntry>> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val rows = db.skillQuestQueries.selectAuditLogsByFamily(
            familyId = parentContext.familyId,
            limit = limit.coerceIn(1, 100),
            offset = offset.coerceAtLeast(0)
        ).executeAsList()
        return DomainResult.Success(
            rows.map {
                AuditLogEntry(
                    id = it.id,
                    familyId = it.family_id,
                    actor = it.actor,
                    action = it.action,
                    resourceType = it.resource_type,
                    resourceId = it.resource_id,
                    beforeJson = it.before_json,
                    afterJson = it.after_json,
                    createdAt = it.created_at
                )
            }
        )
    }
}

private fun com.skillquest.db.SkillQuestQueries.selectRedemptionsByChildAndStatusIfAny(
    familyId: String,
    childId: String
): Boolean = countActiveRedemptionsByChild(familyId = familyId, childId = childId).executeAsOne() > 0L
