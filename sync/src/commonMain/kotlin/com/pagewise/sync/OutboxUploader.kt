package com.pagewise.sync

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class OutboxSyncReport(
    val uploaded: Int,
    val failedPermanently: Int,
    val stillPending: Int,
)

/**
 * Drains the local outbox (PW-036): reads pending operations, uploads each
 * with its unique operation ID, removes acknowledged ones, and applies
 * bounded exponential backoff to transient failures (TDD section 10,
 * retry strategy). Rejected (4xx) operations are parked, not retried.
 */
class OutboxUploader(
    private val store: OutboxStore,
    private val transport: SyncTransport,
    private val maxAttempts: Int = 5,
    private val baseBackoff: Duration = 2.seconds,
    private val now: () -> Instant = { Clock.System.now() },
) {
    suspend fun syncOnce(): OutboxSyncReport {
        val pending = store.pending(now())
        var uploaded = 0
        var failedPermanently = 0
        var stillPending = 0
        for (op in pending) {
            val (attempts, _) = store.attemptsOf(op.operationId)
            if (attempts >= maxAttempts) {
                failedPermanently++
                continue
            }
            when (val outcome = transport.upload(op)) {
                UploadOutcome.Acked -> {
                    store.remove(listOf(op.operationId))
                    uploaded++
                }
                is UploadOutcome.Rejected -> {
                    // Park: record the attempt at maxAttempts so it stops retrying.
                    store.markAttempt(op.operationId, maxAttempts, null, outcome.reason)
                    failedPermanently++
                }
                is UploadOutcome.Transient -> {
                    val next = now() + baseBackoff * (1 shl attempts).toDouble()
                    store.markAttempt(op.operationId, attempts + 1, next, outcome.reason)
                    stillPending++
                }
            }
        }
        // Still pending = everything left in the store that is not parked at maxAttempts.
        val remaining = store.pending(Instant.DISTANT_FUTURE).size - failedPermanently
        return OutboxSyncReport(uploaded, failedPermanently, remaining)
    }
}
