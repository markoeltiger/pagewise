package com.pagewise.sync

import kotlin.time.Clock
import kotlinx.datetime.Instant

/** Persists the per-device download cursor (PW-037). */
interface CursorStore {
    suspend fun load(deviceId: String): SyncCursor?
    suspend fun save(cursor: SyncCursor)
}

class InMemoryCursorStore : CursorStore {
    private val cursors = HashMap<String, SyncCursor>()
    override suspend fun load(deviceId: String): SyncCursor? = cursors[deviceId]
    override suspend fun save(cursor: SyncCursor) {
        cursors[cursor.deviceId] = cursor
    }
}

/**
 * Applies downloaded changes to the local database. Implementations must
 * apply each batch transactionally (TDD section 10, "Download").
 */
interface RemoteChangeApplier {
    suspend fun apply(changes: List<RemoteChange>)
}

data class DownloadReport(
    val entityType: String,
    val applied: Int,
    val newCursor: String?,
)

/**
 * Cursor-based download of remote changes (PW-037). The cursor advances
 * only after the whole batch has been applied transactionally, so an
 * interruption simply replays the same server window on the next run.
 */
class ChangeDownloader(
    private val transport: SyncTransport,
    private val cursorStore: CursorStore,
    private val applier: RemoteChangeApplier,
    private val deviceId: String,
    private val accessToken: suspend () -> String,
    private val now: () -> Instant = { Clock.System.now() },
) {
    suspend fun syncEntity(entityType: String): DownloadReport {
        // One cursor per entity type: a shared cursor let a newer annotation row hide
        // older, not-yet-downloaded book edits (#52).
        val cursorKey = "$deviceId:$entityType"
        val cursor = cursorStore.load(cursorKey)?.cursor
        val token = accessToken()
        val changes = mutableListOf<RemoteChange>()
        var after = cursor
        // Page through until a short page signals the end.
        while (true) {
            val page = transport.downloadChanges(entityType, after, token)
            if (page.isEmpty()) break
            changes += page
            val last = page.last().updatedAt
            if (last.isEmpty() || last == after) break
            after = last
            if (page.size < PAGE_SIZE) break
        }
        if (changes.isNotEmpty()) {
            applier.apply(changes) // must be transactional
            cursorStore.save(SyncCursor(cursorKey, changes.last().updatedAt, now()))
        }
        return DownloadReport(entityType, changes.size, after)
    }

    suspend fun syncAll(entityTypes: Set<String> = SyncTables.entityTypes): List<DownloadReport> =
        entityTypes.map { syncEntity(it) }

    private companion object {
        const val PAGE_SIZE = 1000
    }
}
