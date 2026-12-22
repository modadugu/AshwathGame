package com.skillquest.core.crypto

import com.skillquest.core.ports.IdGeneratorPort
import kotlin.random.Random

/**
 * Multiplatform RFC 4122 UUID v4 generator.
 */
class RandomUuidGenerator : IdGeneratorPort {
    override fun newUuid(): String {
        val bytes = Random.Default.nextBytes(16)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte() // version 4
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte() // variant RFC 4122
        val hex = CryptoPrimitives.toHex(bytes)
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }
}
