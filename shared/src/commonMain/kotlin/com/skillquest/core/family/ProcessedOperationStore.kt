package com.skillquest.core.family

import com.skillquest.core.crypto.CryptoPrimitives
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.ports.ClockPort
import com.skillquest.db.SkillQuestDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Persists UI/client operationId mutations in `processed_operations` (DATABASE_SCHEMA.md §3.7).
 * - Exact replay (same operationId + same payload SHA-256) returns the cached serialized response.
 * - Mismatched replay (same operationId + different payload SHA-256) returns DomainError.Conflict.
 */
class ProcessedOperationStore(
    private val db: SkillQuestDatabase,
    private val clock: ClockPort
) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val opMutex = Mutex()

    suspend fun <T> executeIdempotent(
        familyId: String,
        operationId: String,
        actor: String,
        operationType: String,
        canonicalPayload: String,
        serializer: KSerializer<T>,
        block: suspend () -> DomainResult<T>
    ): DomainResult<T> {
        if (operationId.isBlank()) {
            return DomainResult.Failure(DomainError.Validation("operationId", "operationId is required"))
        }
        val payloadHash = CryptoPrimitives.sha256Hex("$operationType|$canonicalPayload")

        return opMutex.withLock {
            val existing = db.skillQuestQueries.selectProcessedOperation(
                familyId = familyId,
                operationId = operationId
            ).executeAsOneOrNull()

            if (existing != null) {
                return@withLock if (existing.payload_sha256 == payloadHash && existing.operation_type == operationType) {
                    val cached = json.decodeFromString(serializer, existing.response_json)
                    DomainResult.Success(cached)
                } else {
                    DomainResult.Failure(
                        DomainError.Conflict(
                            "operationId '$operationId' was already used with different arguments"
                        )
                    )
                }
            }

            when (val result = block()) {
                is DomainResult.Failure -> result
                is DomainResult.Success -> {
                    val encoded = json.encodeToString(serializer, result.value)
                    db.skillQuestQueries.insertProcessedOperation(
                        operationId = operationId,
                        familyId = familyId,
                        actor = actor,
                        operationType = operationType,
                        payloadSha256 = payloadHash,
                        responseJson = encoded,
                        createdAt = clock.nowUtc().toString()
                    )
                    result
                }
            }
        }
    }
}
