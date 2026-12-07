package com.pagewise.sync

import com.pagewise.sync.auth.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun op(id: String, kind: SyncOperation.Kind = SyncOperation.Kind.UPSERT) = SyncOperation(
    operationId = id,
    entityType = "annotation",
    entityId = "ann-$id",
    kind = kind,
    payloadJson = """{"id":"ann-$id","book_id":"b1","page_index":3,"type":"HIGHLIGHT","color":"yellow"}""",
    revision = 1,
    createdAt = Instant.fromEpochSeconds(1000),
)

class OutboxUploaderTest {

    private class FakeTransport(var outcome: (SyncOperation) -> UploadOutcome) : SyncTransport {
        val uploaded = mutableListOf<SyncOperation>()
        override suspend fun upload(operation: SyncOperation): UploadOutcome {
            uploaded += operation
            return outcome(operation)
        }
        override suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String) = emptyList<RemoteChange>()
    }

    @Test
    fun ackedOperationsAreRemoved() = runTest {
        val store = InMemoryOutboxStore()
        store.record(op("1"))
        store.record(op("2"))
        val report = OutboxUploader(store, FakeTransport { UploadOutcome.Acked }).syncOnce()
        assertEquals(2, report.uploaded)
        assertEquals(0, store.pending(Instant.DISTANT_FUTURE).size)
    }

    @Test
    fun transientFailuresRetryWithBackoff() = runTest {
        val store = InMemoryOutboxStore()
        store.record(op("1"))
        var now = Instant.fromEpochSeconds(2000)
        val uploader = OutboxUploader(store, FakeTransport { UploadOutcome.Transient("boom") }) { now }
        val report = uploader.syncOnce()
        assertEquals(0, report.uploaded)
        assertEquals(1, report.stillPending)
        // Backed off: not due at the same instant, due later.
        assertEquals(0, store.pending(now).size)
        now = Instant.fromEpochSeconds(2002)
        assertEquals(1, store.pending(now).size)
        val (attempts, _) = store.attemptsOf("1")
        assertEquals(1, attempts)
    }

    @Test
    fun rejectedOperationsAreParked() = runTest {
        val store = InMemoryOutboxStore()
        store.record(op("1"))
        val report = OutboxUploader(store, FakeTransport { UploadOutcome.Rejected("bad") }).syncOnce()
        assertEquals(1, report.failedPermanently)
        assertEquals(0, report.stillPending)
        // A second pass must not retry the parked operation.
        val transport = FakeTransport { UploadOutcome.Acked }
        val second = OutboxUploader(store, transport).syncOnce()
        assertEquals(0, transport.uploaded.size)
        assertEquals(1, second.failedPermanently)
    }

    @Test
    fun boundedRetryStopsAtMaxAttempts() = runTest {
        val store = InMemoryOutboxStore()
        store.record(op("1"))
        var now = Instant.fromEpochSeconds(0)
        val uploader = OutboxUploader(
            store, FakeTransport { UploadOutcome.Transient("x") },
            maxAttempts = 3,
        ) { now }
        repeat(3) {
            uploader.syncOnce()
            now = Instant.fromEpochSeconds(now.epochSeconds + 1000)
        }
        val (attempts, _) = store.attemptsOf("1")
        assertEquals(3, attempts)
        // Fourth pass: parked, not uploaded again.
        val transport = FakeTransport { UploadOutcome.Acked }
        OutboxUploader(store, transport, maxAttempts = 3) { now }.syncOnce()
        assertEquals(0, transport.uploaded.size)
    }

    @Test
    fun duplicateOperationIdsAreRecordedOnce() = runTest {
        val store = InMemoryOutboxStore()
        store.record(op("1"))
        store.record(op("1"))
        assertEquals(1, store.pending(Instant.DISTANT_FUTURE).size)
    }
}
