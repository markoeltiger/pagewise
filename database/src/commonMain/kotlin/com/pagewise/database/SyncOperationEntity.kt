package com.pagewise.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Pending sync outbox operation, persisted so queued changes survive restarts (PW-036). */
@Entity(tableName = "sync_operations")
data class SyncOperationEntity(
    @PrimaryKey val operationId: String,
    val entityType: String,
    val entityId: String,
    val kind: String, // UPSERT or DELETE
    val payloadJson: String,
    val revision: Long,
    val createdAtEpochMs: Long,
    val attempts: Int = 0,
    val nextAttemptAtEpochMs: Long? = null,
    val lastError: String? = null,
)
