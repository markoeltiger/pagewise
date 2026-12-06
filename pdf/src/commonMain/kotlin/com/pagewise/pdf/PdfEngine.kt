package com.pagewise.pdf

import com.pagewise.core.model.PageRect

sealed interface PdfSource {
    data class LocalFile(val path: String) : PdfSource
    data class Bytes(val bytes: ByteArray, val displayName: String) : PdfSource
}

interface PdfPage {
    val pageIndex: Int
    val width: Float
    val height: Float
}

data class PdfSearchResult(
    val pageIndex: Int,
    val bounds: List<PageRect>,
    val snippet: String,
)

interface PdfDocument {
    val pageCount: Int
    suspend fun renderPage(pageIndex: Int, scale: Float): PdfPage
    suspend fun extractText(pageIndex: Int): String
    suspend fun search(query: String): List<PdfSearchResult>
}

/**
 * Common PDF contract (TDD section 7, ADR-0004). Platform adapters:
 *  - Android: PdfRenderer
 *  - Desktop: PDFBox or native PDFKit adapter
 *  - Web: PDF.js
 * Rendering must support caching, cancellation, incremental page loading and memory
 * limits. The engine preserves original documents; annotation persistence is Pagewise's.
 */
interface PdfEngine {
    suspend fun open(source: PdfSource): PdfDocument
}
