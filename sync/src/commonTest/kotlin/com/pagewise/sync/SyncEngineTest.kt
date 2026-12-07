package com.pagewise.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncEngineTest {

    private fun engine(
        outbox: OutboxStore = InMemoryOutboxStore(),
        transport: SyncTransport = object : SyncTransport {
            override suspend fun upload(operation: SyncOperation) = UploadOutcome.Acked
            override suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String) =
                emptyList<RemoteChange>()
        },
        hasSession: Boolean = true,
    ): SyncEngine {
        val uploader = OutboxUploader(outbox, transport)
        val downloader = ChangeDownloader(
            transport, InMemoryCursorStore(),
            object : RemoteChangeApplier { override suspend fun apply(c: List<RemoteChange>) {} },
            "dev-1", { "token" },
        )
        return SyncEngine(uploader, downloader, outbox, { hasSession }, CoroutineScope(kotlinx.coroutines.Dispatchers.Default))
    }

    private fun op(id: String) = SyncOperation(
        operationId = id, entityType = "note", entityId = id,
        kind = SyncOperation.Kind.UPSERT, payloadJson = """{"id":"$id"}""",
        revision = 1, createdAt = Instant.fromEpochSeconds(1),
    )

    @Test
    fun signedOutIsDisabled() = runTest {
        assertEquals(SyncState.DISABLED, engine(hasSession = false).syncNow().state)
    }

    @Test
    fun cleanSyncIsSynced() = runTest {
        val s = engine().syncNow()
        assertEquals(SyncState.SYNCED, s.state)
        assertEquals(0, s.pendingCount)
    }

    @Test
    fun uploadedChangesEndSynced() = runTest {
        val outbox = InMemoryOutboxStore()
        outbox.record(op("1"))
        val s = engine(outbox).syncNow()
        assertEquals(SyncState.SYNCED, s.state)
    }

    @Test
    fun transientFailureLeavesPendingState() = runTest {
        val outbox = InMemoryOutboxStore()
        outbox.record(op("1"))
        val transport = object : SyncTransport {
            override suspend fun upload(operation: SyncOperation) = UploadOutcome.Transient("network: down")
            override suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String) =
                emptyList<RemoteChange>()
        }
        val s = engine(outbox, transport).syncNow()
        assertEquals(SyncState.PENDING, s.state)
        assertEquals(1, s.pendingCount)
    }

    @Test
    fun rejectedChangesShowFailed() = runTest {
        val outbox = InMemoryOutboxStore()
        outbox.record(op("1"))
        val transport = object : SyncTransport {
            override suspend fun upload(operation: SyncOperation) = UploadOutcome.Rejected("HTTP 400")
            override suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String) =
                emptyList<RemoteChange>()
        }
        val s = engine(outbox, transport).syncNow()
        assertEquals(SyncState.FAILED, s.state)
    }

    @Test
    fun downloadNetworkFailureIsOffline() = runTest {
        val transport = object : SyncTransport {
            override suspend fun upload(operation: SyncOperation) = UploadOutcome.Acked
            override suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String): List<RemoteChange> {
                throw SyncDownloadException("network: unreachable")
            }
        }
        val s = engine(transport = transport).syncNow()
        assertEquals(SyncState.OFFLINE, s.state)
    }
}
