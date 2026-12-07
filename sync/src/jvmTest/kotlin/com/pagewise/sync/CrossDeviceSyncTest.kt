package com.pagewise.sync

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Cross-device integration test (PW-040): two devices sync through a shared
 * server, exercising outbox upload, cursor download and conflict resolution
 * together at the protocol level.
 */
class CrossDeviceSyncTest {

    /** Minimal server with PostgREST-like upsert/tombstone semantics. */
    private class FakeServer {
        data class Row(var payload: MutableMap<String, String>, var updatedAt: Long, var deleted: Boolean)

        val tables = mutableMapOf<String, MutableMap<String, Row>>()
        var clock = 0L

        fun apply(op: SyncOperation): UploadOutcome {
            val table = tables.getOrPut(op.entityType) { mutableMapOf() }
            val fields = Json.parseToJsonElement(op.payloadJson).jsonObject
                .mapValues { it.value.toString().trim('"') }
                .toMutableMap()
            val id = fields["id"] ?: return UploadOutcome.Rejected("no id")
            clock++
            when (op.kind) {
                SyncOperation.Kind.UPSERT -> {
                    val row = table[id]
                    if (row == null) table[id] = Row(fields, clock, false)
                    else {
                        row.payload.putAll(fields); row.updatedAt = clock; row.deleted = false
                    }
                }
                SyncOperation.Kind.DELETE -> {
                    table[id]?.let { it.deleted = true; it.updatedAt = clock }
                }
            }
            return UploadOutcome.Acked
        }

        fun changes(entityType: String, after: Long): List<RemoteChange> =
            tables[entityType].orEmpty()
                .filter { it.value.updatedAt > after }
                .toSortedMap(compareBy { tables[entityType]!![it]!!.updatedAt })
                .map { (id, row) ->
                    RemoteChange(
                        entityType, id,
                        Json.parseToJsonElement(row.payload.entries.joinToString(",", "{", "}") { "\"${it.key}\":\"${it.value}\"" }).jsonObject,
                        row.deleted, row.updatedAt.toString(),
                    )
                }
    }

    private class Device(val name: String, val server: FakeServer) {
        val outbox = InMemoryOutboxStore()
        val cursors = InMemoryCursorStore()
        val localNotes = mutableMapOf<String, ConflictResolver.NoteVersion>()
        val transport = object : SyncTransport {
            override suspend fun upload(operation: SyncOperation) = server.apply(operation)
            override suspend fun downloadChanges(entityType: String, cursor: String?, accessToken: String): List<RemoteChange> =
                server.changes(entityType, cursor?.toLong() ?: 0L)
        }
        val uploader = OutboxUploader(outbox, transport)
        val downloader = ChangeDownloader(
            transport, cursors,
            object : RemoteChangeApplier {
                override suspend fun apply(changes: List<RemoteChange>) {
                    for (c in changes) {
                        if (c.deleted) localNotes.remove(c.entityId)
                        else {
                            val content = c.payload["content"].toString().trim('"')
                            val rev = c.payload["revision"].toString().trim('"').toLong()
                            localNotes[c.entityId] = ConflictResolver.NoteVersion(c.entityId, content, rev, c.updatedAt)
                        }
                    }
                }
            },
            deviceId = name, accessToken = { "token" },
        )

        fun writeNote(id: String, content: String, revision: Long) {
            localNotes[id] = ConflictResolver.NoteVersion(id, content, revision, "local")
            val op = SyncOperation(
                operationId = "$name-$id-r$revision", entityType = "note", entityId = id,
                kind = SyncOperation.Kind.UPSERT,
                payloadJson = """{"id":"$id","content":"$content","revision":$revision}""",
                revision = revision, createdAt = Instant.fromEpochSeconds(server.clock),
            )
            // Local write + outbox record happen atomically (TDD section 10).
            kotlinx.coroutines.runBlocking { outbox.record(op) }
        }
    }

    @Test
    fun noteCreatedOnPhoneAppearsOnDesktop() = runTest {
        val server = FakeServer()
        val phone = Device("phone", server)
        val desktop = Device("desktop", server)

        phone.writeNote("n1", "hello from phone", 1)
        phone.uploader.syncOnce()
        val report = desktop.downloader.syncEntity("note")

        assertEquals(1, report.applied)
        assertEquals("hello from phone", desktop.localNotes["n1"]?.content)
    }

    @Test
    fun secondSyncIsIncremental() = runTest {
        val server = FakeServer()
        val a = Device("a", server)
        val b = Device("b", server)

        a.writeNote("n1", "first", 1)
        a.uploader.syncOnce()
        b.downloader.syncEntity("note")

        a.writeNote("n1", "second", 2)
        a.uploader.syncOnce()
        val report = b.downloader.syncEntity("note")

        assertEquals(1, report.applied) // only the new change, not a replay
        assertEquals("second", b.localNotes["n1"]?.content)
    }

    @Test
    fun deletePropagatesAsTombstone() = runTest {
        val server = FakeServer()
        val a = Device("a", server)
        val b = Device("b", server)

        a.writeNote("n1", "to be deleted", 1)
        a.uploader.syncOnce()
        b.downloader.syncEntity("note")
        assertTrue(b.localNotes.containsKey("n1"))

        a.outbox.record(
            SyncOperation(
                operationId = "a-n1-del", entityType = "note", entityId = "n1",
                kind = SyncOperation.Kind.DELETE, payloadJson = """{"id":"n1"}""",
                revision = 2, createdAt = Instant.fromEpochSeconds(server.clock),
            )
        )
        a.localNotes.remove("n1")
        a.uploader.syncOnce()
        b.downloader.syncEntity("note")

        assertTrue(!b.localNotes.containsKey("n1"))
    }

    @Test
    fun simultaneousEditsAtSameRevisionArePreservedAsConflict() = runTest {
        val server = FakeServer()
        val a = Device("a", server)
        val b = Device("b", server)

        a.writeNote("n1", "shared", 1)
        a.uploader.syncOnce()
        b.downloader.syncEntity("note")

        // Both devices edit at revision 2 before either syncs.
        a.writeNote("n1", "a-edit", 2)
        b.writeNote("n1", "b-edit", 2)
        a.uploader.syncOnce()
        b.downloader.syncEntity("note") // b receives a-edit at revision 2

        val resolution = ConflictResolver.resolveNote(
            ConflictResolver.NoteVersion("n1", "b-edit", 2, "local"),
            b.localNotes["n1"]!!,
        )
        val conflict = assertIs<ConflictResolver.NoteResolution.Conflict>(resolution)
        assertEquals("b-edit", conflict.local.content)
        assertEquals("a-edit", conflict.remote.content)
        // Neither edit was silently discarded.
    }

    @Test
    fun perDeviceProgressSurvivesRoundTrip() = runTest {
        val server = FakeServer()
        val phone = Device("phone", server)
        val desktop = Device("desktop", server)
        val progressApplier = mutableListOf<RemoteChange>()

        phone.outbox.record(
            SyncOperation(
                operationId = "phone-progress", entityType = "reading_progress", entityId = "b1-phone",
                kind = SyncOperation.Kind.UPSERT,
                payloadJson = """{"id":"b1-phone","book_id":"b1","device_id":"phone","page_index":10,"updated_at":"t1"}""",
                revision = 1, createdAt = Instant.fromEpochSeconds(0),
            )
        )
        desktop.outbox.record(
            SyncOperation(
                operationId = "desktop-progress", entityType = "reading_progress", entityId = "b1-desktop",
                kind = SyncOperation.Kind.UPSERT,
                payloadJson = """{"id":"b1-desktop","book_id":"b1","device_id":"desktop","page_index":42,"updated_at":"t2"}""",
                revision = 1, createdAt = Instant.fromEpochSeconds(0),
            )
        )
        phone.uploader.syncOnce()
        desktop.uploader.syncOnce()

        // A third device downloads both per-device records.
        val web = Device("web", server)
        val downloader = ChangeDownloader(
            web.transport, web.cursors,
            object : RemoteChangeApplier {
                override suspend fun apply(changes: List<RemoteChange>) { progressApplier += changes }
            },
            "web", { "token" },
        )
        downloader.syncEntity("reading_progress")

        val records = progressApplier.map {
            ConflictResolver.DeviceProgress(
                bookId = it.payload["book_id"].toString().trim('"'),
                deviceId = it.payload["device_id"].toString().trim('"'),
                pageIndex = it.payload["page_index"].toString().trim('"').toInt(),
                scrollOffset = 0f,
                updatedAt = it.payload["updated_at"].toString().trim('"'),
            )
        }
        assertEquals(2, records.size)
        assertEquals(42, ConflictResolver.latestPosition(records)?.pageIndex)
    }
}
