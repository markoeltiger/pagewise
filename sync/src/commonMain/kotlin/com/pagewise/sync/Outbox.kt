package com.pagewise.sync

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

/**
 * One recorded user operation awaiting upload (TDD section 10, ADR-0002/0006).
 * operationId is the idempotency key: duplicate uploads must not create
 * duplicate records.
 */
@Serializable
data class SyncOperation(
    val operationId: String,
    val entityType: String,
    val entityId: String,
    val kind: Kind,
    val payloadJson: String,
    val revision: Long,
    val createdAt: Instant,
) {
    enum class Kind { UPSERT, DELETE } // DELETE processes server-side as a tombstone
}

/** Server cursor persisted only after downloaded changes are applied transactionally. */
@Serializable
data class SyncCursor(
    val deviceId: String,
    val cursor: String,
    val updatedAt: Instant,
)

/**
 * Conflict policies are per entity (ADR-0006):
 *  - reading progress: keep per-device positions, compute latest separately
 *  - highlights and collection membership: merge independent records
 *  - notes: revision-based optimistic concurrency, never silently discard
 *  - metadata: version checks with explicit resolution
 */
enum class ConflictPolicy { MERGE, REVISION_CHECK, PER_DEVICE, EXPLICIT }
