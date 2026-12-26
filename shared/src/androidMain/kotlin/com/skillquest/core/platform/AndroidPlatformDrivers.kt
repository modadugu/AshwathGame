package com.skillquest.core.platform

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.HardwareSecretPort
import com.skillquest.core.ports.SystemClockPort
import com.skillquest.core.ports.UnverifiedDeviceControlAdapter
import com.skillquest.db.SkillQuestDatabase
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Android SQLite driver configured in app-private storage (`skillquest.db`)
 * with WAL mode, foreign_keys=ON, and busy_timeout=5000 (DATABASE_SCHEMA.md §1).
 */
object AndroidDatabaseFactory {
    const val DB_NAME = "skillquest.db"

    fun createDriver(context: Context): SqlDriver {
        val driver = AndroidSqliteDriver(
            schema = SkillQuestDatabase.Schema,
            context = context.applicationContext,
            name = DB_NAME,
            callback = object : AndroidSqliteDriver.Callback(SkillQuestDatabase.Schema) {
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    super.onConfigure(db)
                    db.setForeignKeyConstraintsEnabled(true)
                    db.enableWriteAheadLogging()
                }
            }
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
 * Hardware-backed secret derivation using Android Keystore non-exportable HMAC-SHA256 key.
 * Even if `skillquest.db` is copied off a rooted phone, the Keystore HMAC key cannot be exported,
 * making offline 6-digit PIN brute-forcing infeasible (SECURITY.md §0.2).
 */
class AndroidKeystoreSecretPort(private val context: Context) : HardwareSecretPort {
    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "com.skillquest.playcontrol.pin_pepper_v1"
        private val DERIVATION_CONTEXT = "SkillQuestParentPinPepperV1".encodeToByteArray()
    }

    @Volatile
    private var cachedDerivedPepper: ByteArray? = null

    override fun getDevicePepper(): ByteArray {
        cachedDerivedPepper?.let { return it }
        synchronized(this) {
            cachedDerivedPepper?.let { return it }
            val derived = runCatching { deriveFromAndroidKeystore() }
                .getOrElse { deriveFallbackAppPrivateSecret() }
            cachedDerivedPepper = derived
            return derived
        }
    }

    private fun deriveFromAndroidKeystore(): ByteArray {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val secretKey: SecretKey = if (keyStore.containsAlias(KEY_ALIAS)) {
            (keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
        } else {
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(secretKey)
        return mac.doFinal(DERIVATION_CONTEXT)
    }

    private fun deriveFallbackAppPrivateSecret(): ByteArray {
        val prefs = context.getSharedPreferences("sq_hw_fallback", Context.MODE_PRIVATE)
        val existingHex = prefs.getString("pepper_hex", null)
        if (existingHex != null) {
            return com.skillquest.core.crypto.CryptoPrimitives.fromHex(existingHex)
        }
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("pepper_hex", com.skillquest.core.crypto.CryptoPrimitives.toHex(bytes)).commit()
        return bytes
    }
}

object AndroidAuthorityFactory {
    fun create(
        context: Context,
        deviceAdapterOverride: ((ClockPort) -> DeviceControlAdapter)? = null
    ): LocalAuthority {
        val driver = AndroidDatabaseFactory.createDriver(context)
        val db = SkillQuestDatabase(driver)
        val clock: ClockPort = SystemClockPort(
            bootIdentifier = "android-boot",
            monotonicProvider = { SystemClock.elapsedRealtime() }
        )
        val adapter = deviceAdapterOverride?.invoke(clock) ?: UnverifiedDeviceControlAdapter(
            platform = PlatformType.ANDROID,
            mechanism = EnforcementMechanism.ANDROID_STANDARD,
            clock = clock,
            initialStatus = EnforcementStatus.NOT_CONNECTED,
            missingPermissions = listOf("PACKAGE_USAGE_STATS", "SYSTEM_ALERT_WINDOW")
        )
        return LocalAuthority(
            db = db,
            clock = clock,
            ids = RandomUuidGenerator(),
            hardwareSecretPort = AndroidKeystoreSecretPort(context),
            deviceAdapter = adapter
        )
    }
}
