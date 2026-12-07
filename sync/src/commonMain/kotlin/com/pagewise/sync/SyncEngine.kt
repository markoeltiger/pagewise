package com.pagewise.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.Instant

enum class SyncState { DISABLED, SYNCED, SYNCING, PENDING, OFFLINE, FAILED }

/** User-visible synchronization status (PW-039). */
data class SyncStatus(
    val state: SyncState,
    val pendingCount: Int = 0,
    val lastError: String? = null,
    val lastSyncedAt: Instant? = null,
)

/**
 * Orchestrates upload + download and exposes the visible sync status
 * (PW-039, TDD section 10 retry strategy: visible status, manual retry).
 * Until the user signs in, the engine reports DISABLED.
 */
class SyncEngine(
    private val uploader: OutboxUploader,
    private val downloader: ChangeDownloader,
    private val outbox: OutboxStore,
    private val hasSession: suspend () -> Boolean,
    private val scope: CoroutineScope,
    private val now: () -> Instant = { Clock.System.now() },
) {
    private val _status = MutableStateFlow(SyncStatus(SyncState.DISABLED))
    val status: StateFlow<SyncStatus> = _status

    /** Manual retry action from the status UI. */
    fun retry() {
        scope.launch { syncNow() }
    }

    /**
     * Gives operations parked by an older build (attempts exhausted) one fresh try.
     * Called once per launch; a still-failing op parks again after a single attempt.
     */
    suspend fun retryParked(maxAttempts: Int = 5) {
        runCatching {
            for (op in outbox.pending(Instant.DISTANT_FUTURE)) {
                val (attempts, _) = outbox.attemptsOf(op.operationId)
                if (attempts >= maxAttempts) outbox.markAttempt(op.operationId, 0, null, null)
            }
        }
    }

    suspend fun syncNow(): SyncStatus {
        if (!hasSession()) {
            return SyncStatus(SyncState.DISABLED).also { _status.value = it }
        }
        _status.value = _status.value.copy(state = SyncState.SYNCING, lastError = null)
        val result = runCatching {
            val up = uploader.syncOnce()
            downloader.syncAll()
            up
        }
        val pending = outbox.pending(Instant.DISTANT_FUTURE).size
        val status = result.fold(
            onSuccess = { up ->
                when {
                    up.failedPermanently > 0 -> SyncStatus(
                        SyncState.FAILED, pending,
                        "${up.failedPermanently} change(s) could not be uploaded", now(),
                    )
                    pending > 0 -> SyncStatus(SyncState.PENDING, pending, null, now())
                    else -> SyncStatus(SyncState.SYNCED, 0, null, now())
                }
            },
            onFailure = { e ->
                val offline = e.message?.contains("network", ignoreCase = true) == true
                SyncStatus(
                    if (offline) SyncState.OFFLINE else SyncState.FAILED,
                    pending, e.message ?: "sync failed", _status.value.lastSyncedAt,
                )
            },
        )
        _status.value = status
        return status
    }
}
