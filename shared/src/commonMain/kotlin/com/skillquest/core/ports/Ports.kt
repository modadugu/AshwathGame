package com.skillquest.core.ports

import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EnforcementHealth
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.PlatformType
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

interface ClockPort {
    fun nowUtc(): Instant
    fun monotonicMillis(): Long
    fun bootId(): String
}

class SystemClockPort(
    private val bootIdentifier: String = "local-boot-1",
    private val monotonicProvider: () -> Long
) : ClockPort {
    override fun nowUtc(): Instant = Clock.System.now()
    override fun monotonicMillis(): Long = monotonicProvider()
    override fun bootId(): String = bootIdentifier
}

interface IdGeneratorPort {
    fun newUuid(): String
}

/**
 * Hardware-keystore-backed secret provider for HMAC-peppering Parent PINs.
 * On Android: backed by Android Keystore non-exportable HMAC/AES key.
 * On iOS: backed by Keychain kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly secret.
 */
interface HardwareSecretPort {
    fun getDevicePepper(): ByteArray
}

/**
 * Common Device Control Adapter contract (PRD §9.1 & DEVICE_INTEGRATION.md §2).
 * Never fakes or simulates locking: defaults to NOT_SUPPORTED / NOT_CONNECTED until
 * native OS integration passes real permission checks and hardware verification.
 */
data class EnforcementAck(
    val applied: Boolean,
    val statusAfter: EnforcementStatus,
    val detail: String
)

data class CompiledDevicePolicy(
    val familyId: String,
    val activeChildId: String?,
    val policyVersion: Long,
    val lockByDefault: Boolean,
    val emergencyLockActive: Boolean,
    val restrictedAndroidPackages: List<String>,
    val restrictedIosTokenBlobs: List<ByteArray>,
    val restrictedWebDomains: List<String>
)

data class SessionUnlockLease(
    val sessionId: String,
    val childId: String,
    val controlledAppId: String,
    val androidPackage: String?,
    val iosTokenBlob: ByteArray?,
    val authorizedMinutes: Long,
    val startedMonotonicMs: Long,
    val scheduledEndUtc: Instant
)

interface DeviceControlAdapter {
    val platform: PlatformType
    val mechanism: EnforcementMechanism
    suspend fun getDeviceStatus(activeChildId: String?): EnforcementHealth
    suspend fun syncPolicies(policy: CompiledDevicePolicy): EnforcementAck
    suspend fun applyRestrictions(policy: CompiledDevicePolicy): EnforcementAck
    suspend fun authorizeSession(lease: SessionUnlockLease): EnforcementAck
    suspend fun revokeSession(sessionId: String): EnforcementAck
    suspend fun emergencyLock(): EnforcementAck
}

/**
 * Default honest adapter for unconfigured / unverified platforms (PRD §9.6).
 * Always reports NOT_SUPPORTED or NOT_CONNECTED and refuses to pretend to unlock apps.
 */
class UnverifiedDeviceControlAdapter(
    override val platform: PlatformType,
    override val mechanism: EnforcementMechanism,
    private val clock: ClockPort,
    private val initialStatus: EnforcementStatus = EnforcementStatus.NOT_SUPPORTED,
    private val missingPermissions: List<String> = emptyList()
) : DeviceControlAdapter {

    override suspend fun getDeviceStatus(activeChildId: String?): EnforcementHealth =
        EnforcementHealth(
            platform = platform,
            mechanism = mechanism,
            status = initialStatus,
            missingPermissions = missingPermissions,
            hardwareVerified = false,
            activeChildId = activeChildId,
            checkedAtUtc = clock.nowUtc().toString()
        )

    override suspend fun syncPolicies(policy: CompiledDevicePolicy): EnforcementAck =
        EnforcementAck(applied = false, statusAfter = initialStatus, detail = "OS enforcement not active ($initialStatus)")

    override suspend fun applyRestrictions(policy: CompiledDevicePolicy): EnforcementAck =
        EnforcementAck(applied = false, statusAfter = initialStatus, detail = "OS enforcement not active ($initialStatus)")

    override suspend fun authorizeSession(lease: SessionUnlockLease): EnforcementAck =
        EnforcementAck(applied = false, statusAfter = initialStatus, detail = "Cannot authorize app session while $initialStatus")

    override suspend fun revokeSession(sessionId: String): EnforcementAck =
        EnforcementAck(applied = false, statusAfter = initialStatus, detail = "OS enforcement not active ($initialStatus)")

    override suspend fun emergencyLock(): EnforcementAck =
        EnforcementAck(applied = false, statusAfter = initialStatus, detail = "Local policy locked; OS enforcement is $initialStatus")
}

/**
 * Expandable external HTTP gateway port (ADR-005).
 * Explicitly disabled in MVP (zero network requests permitted), ready for Phase 4 RemoteAuthority & signed OTA content packs.
 */
interface RemoteHttpClientPort {
    val isEnabled: Boolean
    suspend fun getJson(path: String, headers: Map<String, String> = emptyMap()): DomainResult<String>
    suspend fun postJson(path: String, bodyJson: String, headers: Map<String, String> = emptyMap()): DomainResult<String>
}

class DisabledMvpRemoteHttpClient : RemoteHttpClientPort {
    override val isEnabled: Boolean = false

    override suspend fun getJson(path: String, headers: Map<String, String>): DomainResult<String> =
        DomainResult.Failure(DomainError.Forbidden("Network calls are disabled in on-device MVP mode (attempted GET $path)"))

    override suspend fun postJson(path: String, bodyJson: String, headers: Map<String, String>): DomainResult<String> =
        DomainResult.Failure(DomainError.Forbidden("Network calls are disabled in on-device MVP mode (attempted POST $path)"))
}
