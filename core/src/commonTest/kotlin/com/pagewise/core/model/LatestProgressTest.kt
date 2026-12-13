package com.pagewise.core.model

import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * PW-061: a book read on two devices must resume at the newest position and must
 * never be shown as unread once any device has read it.
 */
class LatestProgressTest {

    private fun p(book: String, device: String, page: Int, at: Long) = ReadingProgress(
        bookId = book,
        deviceId = device,
        pageIndex = page,
        scrollOffset = 0f,
        zoomScale = 1f,
        updatedAt = Instant.fromEpochMilliseconds(at),
    )

    @Test
    fun newestRowWinsAcrossDevices() {
        val rows = listOf(
            p("book-a", "laptop", page = 120, at = 1_000),
            p("book-a", "phone", page = 140, at = 2_000),
        )
        assertEquals(140, latestPerBook(rows)["book-a"]?.pageIndex)
    }

    @Test
    fun eachBookKeepsItsOwnLatestPosition() {
        val rows = listOf(
            p("book-a", "phone", page = 10, at = 3_000),
            p("book-b", "laptop", page = 7, at = 1_000),
            p("book-b", "phone", page = 9, at = 2_000),
        )
        val latest = latestPerBook(rows)
        assertEquals(10, latest["book-a"]?.pageIndex)
        assertEquals(9, latest["book-b"]?.pageIndex)
        assertEquals(2, latest.size)
    }

    @Test
    fun sameTimestampDoesNotLoseTheBook() {
        val rows = listOf(
            p("book-a", "laptop", page = 3, at = 5_000),
            p("book-a", "phone", page = 4, at = 5_000),
        )
        val latest = latestPerBook(rows)["book-a"]
        assertTrue(latest != null)
        assertTrue(latest.pageIndex == 3 || latest.pageIndex == 4)
    }

    @Test
    fun emptyHistoryHasNoPositions() {
        assertNull(latestPerBook(emptyList())["book-a"])
        assertTrue(latestPerBook(emptyList()).isEmpty())
    }
}
