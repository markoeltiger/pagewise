package com.pagewise.sync

import com.pagewise.sync.ConflictResolver.DeviceProgress
import com.pagewise.sync.ConflictResolver.NoteResolution
import com.pagewise.sync.ConflictResolver.NoteVersion
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ConflictResolverTest {

    private fun note(rev: Long, content: String) = NoteVersion("n1", content, rev, "t$rev")

    @Test
    fun newerRemoteRevisionApplies() = runTest {
        val r = ConflictResolver.resolveNote(note(1, "old"), note(2, "new"))
        assertEquals("new", (r as NoteResolution.ApplyRemote).note.content)
    }

    @Test
    fun aheadLocalRevisionIsKeptForUpload() = runTest {
        val r = ConflictResolver.resolveNote(note(3, "mine"), note(2, "theirs"))
        assertIs<NoteResolution.KeepLocal>(r)
    }

    @Test
    fun sameContentIsNoOp() = runTest {
        assertIs<NoteResolution.NoOp>(ConflictResolver.resolveNote(note(1, "same"), note(1, "same")))
    }

    @Test
    fun sameRevisionDifferentContentIsConflictAndNothingIsDiscarded() = runTest {
        val r = ConflictResolver.resolveNote(note(1, "mine"), note(1, "theirs"))
        val c = assertIs<NoteResolution.Conflict>(r)
        assertEquals("mine", c.local.content)
        assertEquals("theirs", c.remote.content)
    }

    @Test
    fun perDeviceProgressNeverOverwritesOtherDevices() = runTest {
        val local = listOf(DeviceProgress("b1", "phone", 10, 0f, "t2"))
        val remote = listOf(
            DeviceProgress("b1", "desktop", 42, 0f, "t3"),
            DeviceProgress("b1", "phone", 8, 0f, "t1"),
        )
        val merged = ConflictResolver.mergeProgress(local, remote)
        assertEquals(2, merged.size)
        // The phone's newer local record wins over the stale remote one.
        assertEquals(10, merged.first { it.deviceId == "phone" }.pageIndex)
        assertEquals(42, merged.first { it.deviceId == "desktop" }.pageIndex)
        // Latest position is the desktop's newer record.
        assertEquals("desktop", ConflictResolver.latestPosition(merged)?.deviceId)
    }

    @Test
    fun highlightsMergeByIdKeepingNewer() = runTest {
        data class H(val id: String, val color: String, val updatedAt: String)
        val merged = ConflictResolver.mergeById(
            listOf(H("h1", "yellow", "t1"), H("h2", "pink", "t2")),
            listOf(H("h1", "green", "t3"), H("h3", "blue", "t1")),
            id = { it.id }, updatedAt = { it.updatedAt },
        )
        assertEquals(3, merged.size)
        assertEquals("green", merged.first { it.id == "h1" }.color)
    }

    @Test
    fun membershipMergesAddsAndHonorsRemoves() = runTest {
        val merged = ConflictResolver.mergeMembership(
            localAdds = setOf("c1" to "b1", "c1" to "b2"),
            remoteAdds = setOf("c1" to "b3"),
            removes = setOf("c1" to "b2"),
        )
        assertEquals(setOf("c1" to "b1", "c1" to "b3"), merged)
    }
}
