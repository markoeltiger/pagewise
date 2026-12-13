package com.pagewise.sync

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * PW-058: the reader must never call a book missing while its file is still
 * arriving. These cover the four states the fetcher has to tell apart.
 */
class BookFileFetcherTest {

    private fun fetcher(
        present: Boolean = false,
        remote: ByteArray? = "pdf-bytes".encodeToByteArray(),
        saveFails: Boolean = false,
        savePath: String? = "/books/abc.pdf",
        fetchThrows: Boolean = false,
    ): Triple<BookFileFetcher, MutableList<String>, MutableList<ByteArray>> {
        val saved = mutableListOf<ByteArray>()
        val calls = mutableListOf<String>()
        val fetcher = BookFileFetcher(
            localPath = { id -> calls.add("local:$id"); if (present) "/books/$id.pdf" else null },
            fetchBytes = { id ->
                calls.add("fetch:$id")
                if (fetchThrows) error("network down")
                remote
            },
            save = { id, bytes ->
                calls.add("save:$id")
                saved.add(bytes)
                if (saveFails) null else savePath
            },
        )
        return Triple(fetcher, calls, saved)
    }

    @Test
    fun alreadyLocalSkipsTheDownloadEntirely() = runTest {
        val (f, calls, saved) = fetcher(present = true)
        assertTrue(f.isLocal("abc"))
        assertTrue(f.ensureLocal("abc"))
        assertEquals(listOf("local:abc", "local:abc"), calls)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun missingFileIsDownloadedAndSaved() = runTest {
        val (f, calls, saved) = fetcher(present = false)
        assertFalse(f.isLocal("abc"))
        assertTrue(f.ensureLocal("abc"))
        assertEquals(listOf("local:abc", "local:abc", "fetch:abc", "save:abc"), calls)
        assertEquals(1, saved.size)
        assertEquals("pdf-bytes", saved.single().decodeToString())
    }

    @Test
    fun fileAbsentFromStorageReportsFailureRatherThanSuccess() = runTest {
        val (f, _, saved) = fetcher(remote = null)
        assertFalse(f.ensureLocal("abc"))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun networkFailureReportsFailureAndDoesNotThrow() = runTest {
        val (f, _, saved) = fetcher(fetchThrows = true)
        assertFalse(f.ensureLocal("abc"))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun writeFailureReportsFailure() = runTest {
        val (f, _, saved) = fetcher(saveFails = true)
        assertFalse(f.ensureLocal("abc"))
        assertEquals(1, saved.size)
    }

    @Test
    fun emptyPayloadIsTreatedAsFailure() = runTest {
        val (f, _, saved) = fetcher(remote = ByteArray(0))
        assertFalse(f.ensureLocal("abc"))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun blankSavedPathCountsAsFailure() = runTest {
        val (f, _, _) = fetcher(savePath = "   ")
        assertFalse(f.ensureLocal("abc"))
    }
}
