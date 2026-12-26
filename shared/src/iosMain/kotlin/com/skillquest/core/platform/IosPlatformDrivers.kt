package com.skillquest.core.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration
import co.touchlab.sqliter.JournalMode
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.CryptoPrimitives
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EnforcementHealth
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.CompiledDevicePolicy
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.EnforcementAck
import com.skillquest.core.ports.HardwareSecretPort
import com.skillquest.core.ports.RemoteHttpClientPort
import com.skillquest.core.ports.SessionUnlockLease
import com.skillquest.core.ports.SystemClockPort
import com.skillquest.core.ports.UnverifiedDeviceControlAdapter
import com.skillquest.db.SkillQuestDatabase
import kotlin.coroutines.resume
import kotlin.random.Random
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue

/**
 * iOS NativeSqliteDriver opening `skillquest.db` inside Application Support sandbox
 * with foreign_keys=ON, WAL mode, and busy_timeout=5000ms.
 */
object IosDatabaseFactory {
    const val DB_NAME = "skillquest.db"

    fun createDriver(): SqlDriver {
        val driver = NativeSqliteDriver(
            schema = SkillQuestDatabase.Schema,
            name = DB_NAME,
            onConfiguration = { config: DatabaseConfiguration ->
                config.copy(
                    journalMode = JournalMode.WAL,
                    extendedConfig = config.extendedConfig.copy(
                        foreignKeyConstraints = true,
                        busyTimeout = 5000
                    )
                )
            }
        )
        SchemaUpgradeHelper.ensureUpToDate(driver)
        return driver
    }
}

/**
 * Per-device secret pepper stored in app-private storage (Keychain upgrade target for production builds).
 */
class IosDeviceSecretPort : HardwareSecretPort {
    private val key = "com.skillquest.playcontrol.pin_pepper_v1"

    override fun getDevicePepper(): ByteArray {
        val defaults = NSUserDefaults.standardUserDefaults
        val existing = defaults.stringForKey(key)
        if (existing != null && existing.length >= 64) {
            return CryptoPrimitives.fromHex(existing)
        }
        val bytes = Random.Default.nextBytes(32)
        defaults.setObject(CryptoPrimitives.toHex(bytes), forKey = key)
        return bytes
    }
}

/**
 * HTTPS-only GitHub content pack fetcher for Parent-triggered Refresh Levels & Challenges.
 * Restricted strictly to `raw.githubusercontent.com` and `api.github.com`.
 */
class IosGitHubHttpClient : RemoteHttpClientPort {
    override val isEnabled: Boolean = true

    override suspend fun getJson(path: String, headers: Map<String, String>): DomainResult<String> {
        val url = NSURL.URLWithString(path)
            ?: return DomainResult.Failure(DomainError.Validation("url", "Invalid URL: $path"))
        val host = url.host?.lowercase() ?: ""
        if (url.scheme?.lowercase() != "https" || (host != "raw.githubusercontent.com" && host != "api.github.com")) {
            return DomainResult.Failure(DomainError.Forbidden("Only HTTPS GitHub content URLs are allowed (got $path)"))
        }

        val request = NSMutableURLRequest.requestWithURL(
            URL = url,
            cachePolicy = NSURLRequestReloadIgnoringLocalCacheData,
            timeoutInterval = 15.0
        )
        request.setValue("SkillQuestIOS/1.0", forHTTPHeaderField = "User-Agent")
        headers.forEach { (k, v) -> request.setValue(v, forHTTPHeaderField = k) }

        return suspendCancellableCoroutine { cont ->
            val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
                if (!cont.isActive) return@dataTaskWithRequest
                if (error != null) {
                    cont.resume(DomainResult.Failure(DomainError.Conflict("Network error: ${error.localizedDescription}")))
                    return@dataTaskWithRequest
                }
                val httpResp = response as? NSHTTPURLResponse
                val status = httpResp?.statusCode ?: 0L
                if (status !in 200L..299L) {
                    cont.resume(DomainResult.Failure(DomainError.NotFound("GitHub returned HTTP $status for $path")))
                    return@dataTaskWithRequest
                }
                val body = data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding)?.toString() }
                if (body == null) {
                    cont.resume(DomainResult.Failure(DomainError.Conflict("Empty or non-UTF8 response from $path")))
                } else {
                    cont.resume(DomainResult.Success(body))
                }
            }
            cont.invokeOnCancellation { task.cancel() }
            task.resume()
        }
    }

    override suspend fun postJson(path: String, bodyJson: String, headers: Map<String, String>): DomainResult<String> =
        DomainResult.Failure(DomainError.Forbidden("POST requests are disabled in GitHub content client"))
}

/**
 * Synchronous bridge implemented in Swift (`AppleScreenTimePlayControlAdapter`) so Kotlin
 * `LocalAuthority` reads live `AuthorizationCenter.shared.authorizationStatus` and executes
 * real `ManagedSettingsStore` + `DeviceActivityCenter` shields on physical iPhones/iPads.
 */
interface IosScreenTimeBridge {
    fun currentStatusName(): String
    fun isHardwareVerified(): Boolean
    fun missingPermissions(): List<String>
    fun applyDefaultShields(): Boolean
    fun authorizeSession(sessionId: String, durationMinutes: Int): Boolean
    fun revokeAndRestoreAllShields(): Boolean
}

class IosBridgedDeviceControlAdapter(
    private val bridge: IosScreenTimeBridge,
    private val clock: ClockPort
) : DeviceControlAdapter {
    override val platform: PlatformType = PlatformType.IOS
    override val mechanism: EnforcementMechanism = EnforcementMechanism.IOS_SCREEN_TIME

    private fun currentStatus(): EnforcementStatus =
        runCatching { EnforcementStatus.valueOf(bridge.currentStatusName()) }
            .getOrDefault(EnforcementStatus.NOT_CONNECTED)

    override suspend fun getDeviceStatus(activeChildId: String?): EnforcementHealth =
        EnforcementHealth(
            platform = platform,
            mechanism = mechanism,
            status = currentStatus(),
            missingPermissions = bridge.missingPermissions(),
            hardwareVerified = bridge.isHardwareVerified(),
            activeChildId = activeChildId,
            checkedAtUtc = clock.nowUtc().toString()
        )

    override suspend fun syncPolicies(policy: CompiledDevicePolicy): EnforcementAck {
        val status = currentStatus()
        if (status != EnforcementStatus.ACTIVE) {
            return EnforcementAck(false, status, "Screen Time not authorized ($status)")
        }
        val ok = if (policy.lockByDefault || policy.emergencyLockActive) bridge.applyDefaultShields() else true
        return EnforcementAck(ok, status, if (ok) "Screen Time policy synced" else "Failed to sync shields")
    }

    override suspend fun applyRestrictions(policy: CompiledDevicePolicy): EnforcementAck {
        val status = currentStatus()
        if (status != EnforcementStatus.ACTIVE) {
            return EnforcementAck(false, status, "Screen Time not authorized ($status)")
        }
        val ok = bridge.applyDefaultShields()
        return EnforcementAck(ok, status, if (ok) "Lock-by-default shields applied" else "Shields not applied")
    }

    override suspend fun authorizeSession(lease: SessionUnlockLease): EnforcementAck {
        val status = currentStatus()
        if (status != EnforcementStatus.ACTIVE || !bridge.isHardwareVerified()) {
            return EnforcementAck(false, status, "Screen Time authorization required before unlocking apps")
        }
        val ok = bridge.authorizeSession(lease.sessionId, lease.authorizedMinutes.toInt())
        return EnforcementAck(
            applied = ok,
            statusAfter = status,
            detail = if (ok) "Authorized ${lease.authorizedMinutes}m play session via Screen Time" else "Could not start DeviceActivity session"
        )
    }

    override suspend fun revokeSession(sessionId: String): EnforcementAck {
        val status = currentStatus()
        val ok = bridge.revokeAndRestoreAllShields()
        return EnforcementAck(ok, status, if (ok) "Revoked session and restored Screen Time shields" else "Revoke failed")
    }

    override suspend fun emergencyLock(): EnforcementAck {
        val status = currentStatus()
        val ok = bridge.revokeAndRestoreAllShields()
        return EnforcementAck(ok, status, if (ok) "Emergency Lock applied via ManagedSettingsStore" else "Emergency Lock failed")
    }
}

object IosAuthorityFactory {
    private val uuidGen = RandomUuidGenerator()

    fun newOperationId(): String = uuidGen.newUuid()

    fun create(
        bundledPackJson: String? = null,
        pinPbkdf2Iterations: Int = 310_000,
        screenTimeBridge: IosScreenTimeBridge? = null
    ): LocalAuthority {
        val driver = IosDatabaseFactory.createDriver()
        val db = SkillQuestDatabase(driver)
        val clock: ClockPort = SystemClockPort(
            bootIdentifier = "ios-boot",
            monotonicProvider = { (NSProcessInfo.processInfo.systemUptime * 1000.0).toLong() }
        )
        val adapter: DeviceControlAdapter = if (screenTimeBridge != null) {
            IosBridgedDeviceControlAdapter(bridge = screenTimeBridge, clock = clock)
        } else {
            UnverifiedDeviceControlAdapter(
                platform = PlatformType.IOS,
                mechanism = EnforcementMechanism.IOS_SCREEN_TIME,
                clock = clock,
                initialStatus = EnforcementStatus.NOT_CONNECTED,
                missingPermissions = listOf("com.apple.developer.family-controls")
            )
        }
        val authority = LocalAuthority(
            db = db,
            clock = clock,
            ids = RandomUuidGenerator(),
            hardwareSecretPort = IosDeviceSecretPort(),
            deviceAdapter = adapter,
            remoteHttp = IosGitHubHttpClient(),
            pinPbkdf2Iterations = pinPbkdf2Iterations
        )
        if (!bundledPackJson.isNullOrBlank()) {
            runCatching {
                authority.contentInstaller.installBundledPackJson(bundledPackJson)
            }
        }
        return authority
    }
}
