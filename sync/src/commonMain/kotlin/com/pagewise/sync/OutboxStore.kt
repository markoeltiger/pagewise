package com.pagewise.sync

import kotlinx.datetime.Instant

/**
 * Local pending-operation store (PW-036). Implementations must record each
 * operation in the same transaction as the local database write that
 * produced it (TDD section 10, "Local write").
 */
interface OutboxStore {
    suspend fun record(operation: SyncOperation)
    suspend fun pending(now: Instant): List<SyncOperation>
    suspend fun remove(operationIds: List<String>)
    /** Mark a failed attempt; the operation stays pending until maxAttempts. */
    suspend fun markAttempt(operationId: String, attempts: Int, nextAttemptAt: Instant?, lastError: String?)
    suspend fun attemptsOf(operationId: String): Pair<Int, Instant?> // attempts, nextAttemptAt
}

/** In-memory store for tests and early wiring; DB adapters replace it. */
class InMemoryOutboxStore : OutboxStore {
    private val ops = LinkedHashMap<String, SyncOperation>()
    private val attempts = HashMap<String, Pair<Int, Instant?>>()
    private val errors = HashMap<String, String?>()

    override suspend fun record(operation: SyncOperation) {
        if (!ops.containsKey(operation.operationId)) ops[operation.operationId] = operation
    }

    override suspend fun pending(now: Instant): List<SyncOperation> = ops.values.filter { op ->
        val next = attempts[op.operationId]?.second
        next == null || next <= now
    }.sortedBy { it.createdAt }

    override suspend fun remove(operationIds: List<String>) {
        operationIds.forEach {
            ops.remove(it)
            attempts.remove(it)
            errors.remove(it)
        }
    }

    override suspend fun markAttempt(operationId: String, attempts: Int, nextAttemptAt: Instant?, lastError: String?) {
        this.attempts[operationId] = attempts to nextAttemptAt
        this.errors[operationId] = lastError
    }

    override suspend fun attemptsOf(operationId: String): Pair<Int, Instant?> =
        attempts[operationId] ?: (0 to null)
}
