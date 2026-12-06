package com.pagewise.core

import com.pagewise.core.model.PageRect
import com.pagewise.core.model.ReadingStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DomainModelsTest {
    @Test
    fun readingStatusValuesAreStable() {
        // The sync payload and Supabase check constraint depend on these names.
        assertEquals(
            listOf("UNREAD", "READING", "FINISHED", "ARCHIVED"),
            ReadingStatus.entries.map { it.name },
        )
    }

    @Test
    fun pageRectIsPageSpaceNotScreenSpace() {
        val rect = PageRect(left = 0.1f, top = 0.2f, right = 0.5f, bottom = 0.3f)
        assertTrue(rect.left in 0f..1f && rect.right in 0f..1f)
        assertTrue(rect.left < rect.right && rect.top < rect.bottom)
    }
}
