package com.pagewise.core.export

import com.pagewise.core.model.Annotation
import com.pagewise.core.model.Book
import com.pagewise.core.model.Bookmark
import com.pagewise.core.model.Collection
import com.pagewise.core.model.Note
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Portable export of a user's library (PW-041). Documents themselves are never
 * modified or embedded: each book carries its file reference (on web and synced
 * devices, the SHA-256 of the original PDF) so the originals stay with the user.
 * Format is documented in docs/EXPORT.md.
 */
@Serializable
data class LibraryExport(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: String,
    val books: List<Book>,
    val collections: List<ExportedCollection>,
    val notes: List<Note>,
    val annotations: List<Annotation>,
    val bookmarks: List<Bookmark>,
) {
    companion object {
        const val FORMAT = "pagewise-library-export"
        const val VERSION = 1
    }
}

@Serializable
data class ExportedCollection(val collection: Collection, val bookIds: List<String>)

object LibraryExporter {
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    fun toJson(export: LibraryExport): String = json.encodeToString(LibraryExport.serializer(), export)

    fun parse(text: String): LibraryExport = json.decodeFromString(LibraryExport.serializer(), text)
}
