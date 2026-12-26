package com.skillquest.core.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration
import co.touchlab.sqliter.JournalMode
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.CryptoPrimitives
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.HardwareSecretPort
import com.skillquest.core.ports.SystemClockPort
import com.skillquest.core.ports.UnverifiedDeviceControlAdapter
import com.skillquest.db.SkillQuestDatabase
import kotlin.random.Random
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDefaults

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
        // Ensure newer additive tables exist on pre-existing Simulator/device databases without wiping user data.
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS child_allowed_difficulties (
                    family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                    child_id TEXT NOT NULL REFERENCES children(id) ON DELETE CASCADE,
                    difficulty TEXT NOT NULL CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
                    created_at TEXT NOT NULL,
                    PRIMARY KEY (child_id, difficulty)
                )
            """.trimIndent(),
            parameters = 0
        )
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS child_cosmetic_unlocks (
                    family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                    child_id TEXT NOT NULL REFERENCES children(id) ON DELETE CASCADE,
                    item_id TEXT NOT NULL,
                    category TEXT NOT NULL CHECK (category IN ('ACCESSORY', 'TITLE_BADGE', 'CARD_THEME')),
                    unlocked_at TEXT NOT NULL,
                    PRIMARY KEY (child_id, item_id)
                )
            """.trimIndent(),
            parameters = 0
        )
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS child_equipped_cosmetics (
                    family_id TEXT NOT NULL REFERENCES families(id) ON DELETE RESTRICT,
                    child_id TEXT NOT NULL REFERENCES children(id) ON DELETE CASCADE,
                    category TEXT NOT NULL CHECK (category IN ('ACCESSORY', 'TITLE_BADGE', 'CARD_THEME')),
                    item_id TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    PRIMARY KEY (child_id, category)
                )
            """.trimIndent(),
            parameters = 0
        )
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

object IosAuthorityFactory {
    private val uuidGen = RandomUuidGenerator()

    fun newOperationId(): String = uuidGen.newUuid()

    fun create(
        bundledPackJson: String? = null,
        pinPbkdf2Iterations: Int = 310_000
    ): LocalAuthority {
        val driver = IosDatabaseFactory.createDriver()
        val db = SkillQuestDatabase(driver)
        val clock: ClockPort = SystemClockPort(
            bootIdentifier = "ios-boot",
            monotonicProvider = { (NSProcessInfo.processInfo.systemUptime * 1000.0).toLong() }
        )
        val adapter = UnverifiedDeviceControlAdapter(
            platform = PlatformType.IOS,
            mechanism = EnforcementMechanism.IOS_SCREEN_TIME,
            clock = clock,
            initialStatus = EnforcementStatus.NOT_CONNECTED,
            missingPermissions = listOf("com.apple.developer.family-controls")
        )
        val authority = LocalAuthority(
            db = db,
            clock = clock,
            ids = RandomUuidGenerator(),
            hardwareSecretPort = IosDeviceSecretPort(),
            deviceAdapter = adapter,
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
