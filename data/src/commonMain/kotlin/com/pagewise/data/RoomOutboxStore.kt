package com.pagewise.data

import com.pagewise.database.PagewiseDatabase
import com.pagewise.database.SyncOperationEntity
import com.pagewise.sync.OutboxStore
import com.pagewise.sync.SyncOperation
import kotlinx.datetime.Instant

/** Room-backed outbox store: queued sync operations survive restarts (PW-036). */
class RoomOutboxStore(private val db: PagewiseDatabase) : OutboxStore {
    private val dao get() = db.syncOperationDao()

    override suspend fun record(operation: SyncOperation) {
        dao.record(operation.toEntity(attempts = 0, nextAttemptAt = null, lastError = null))
    }

    override suspend fun pending(now: Instant): List<SyncOperation> =
        dao.pending(now.toEpochMilliseconds()).map { it.toDomain() }

    override suspend fun remove(operationIds: List<String>) = dao.delete(operationIds)

    override suspend fun markAttempt(operationId: String, attempts: Int, nextAttemptAt: Instant?, lastError: String?) {
        dao.markAttempt(operationId, attempts, nextAttemptAt?.toEpochMilliseconds(), lastError)
    }

    override suspend fun attemptsOf(operationId: String): Pair<Int, Instant?> =
        dao.get(operationId)?.let { it.attempts to it.nextAttemptAtEpochMs?.let(Instant::fromEpochMilliseconds) }
            ?: (0 to null)

    private fun SyncOperation.toEntity(attempts: Int, nextAttemptAt: Instant?, lastError: String?) =
        SyncOperationEntity(
            operationId, entityType, entityId, kind.name, payloadJson, revision,
            createdAt.toEpochMilliseconds(), attempts, nextAttemptAt?.toEpochMilliseconds(), lastError,
        )

    private fun SyncOperationEntity.toDomain() = SyncOperation(
        operationId, entityType, entityId,
        SyncOperation.Kind.valueOf(kind), payloadJson, revision,
        Instant.fromEpochMilliseconds(createdAtEpochMs),
    )
}
