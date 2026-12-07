package com.pagewise.sync

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ChangeDownloaderTest {

    private class FakeTransport(
        pages: List<List<RemoteChange>>,
    ) : SyncTransport {
        private val pages = pages.toMutableList()
        val requestedCursors = mutableListOf<String?>()
        override suspend fun upload(operation: SyncOperation) = UploadOutcome.Acked
        override suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String): List<RemoteChange> {
            requestedCursors += cursor
            return if (pages.isEmpty()) emptyList() else pages.removeAt(0)
        }
    }

    private fun change(id: String, updatedAt: String, deleted: Boolean = false) = RemoteChange(
        entityType = "note", entityId = id,
        payload = Json.parseToJsonElement("""{"id":"$id"}""").jsonObject,
        deleted = deleted, updatedAt = updatedAt,
    )

    @Test
    fun appliesChangesThenAdvancesCursor() = runTest {
        val applied = mutableListOf<List<RemoteChange>>()
        val cursorStore = InMemoryCursorStore()
        val transport = FakeTransport(listOf(listOf(change("n1", "t1"), change("n2", "t2"))))
        val downloader = ChangeDownloader(
            transport, cursorStore,
            object : RemoteChangeApplier { override suspend fun apply(c: List<RemoteChange>) { applied += c } },
            deviceId = "dev-1", accessToken = { "token" },
        )
        val report = downloader.syncEntity("note")
        assertEquals(2, report.applied)
        assertEquals("t2", cursorStore.load("dev-1:note")?.cursor)
        assertEquals(2, applied.flatten().size)
    }

    @Test
    fun failedApplicationDoesNotAdvanceCursor() = runTest {
        val cursorStore = InMemoryCursorStore()
        val transport = FakeTransport(listOf(listOf(change("n1", "t1"))))
        val downloader = ChangeDownloader(
            transport, cursorStore,
            object : RemoteChangeApplier {
                override suspend fun apply(c: List<RemoteChange>) { error("db down") }
            },
            deviceId = "dev-1", accessToken = { "token" },
        )
        assertFailsWith<IllegalStateException> { downloader.syncEntity("note") }
        assertEquals(null, cursorStore.load("dev-1:note"))
    }

    @Test
    fun resumesFromStoredCursor() = runTest {
        val cursorStore = InMemoryCursorStore()
        cursorStore.save(SyncCursor("dev-1:note", "t5", Instant.fromEpochSeconds(0)))
        val transport = FakeTransport(listOf(listOf(change("n6", "t6"))))
        ChangeDownloader(
            transport, cursorStore,
            object : RemoteChangeApplier { override suspend fun apply(c: List<RemoteChange>) {} },
            deviceId = "dev-1", accessToken = { "token" },
        ).syncEntity("note")
        assertEquals("t5", transport.requestedCursors.first())
    }

    @Test
    fun tombstonesReachTheApplier() = runTest {
        val applied = mutableListOf<RemoteChange>()
        val transport = FakeTransport(listOf(listOf(change("n1", "t1", deleted = true))))
        ChangeDownloader(
            transport, InMemoryCursorStore(),
            object : RemoteChangeApplier { override suspend fun apply(c: List<RemoteChange>) { applied += c } },
            deviceId = "dev-1", accessToken = { "token" },
        ).syncEntity("note")
        assertTrue(applied.single().deleted)
    }
}
