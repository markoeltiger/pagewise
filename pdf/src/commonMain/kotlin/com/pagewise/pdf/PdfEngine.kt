package com.pagewise.pdf

import com.pagewise.core.model.PageRect

sealed interface PdfSource {
    data class LocalFile(val path: String) : PdfSource
}

data class PdfPageSize(val width: Float, val height: Float)

data class PdfSearchResult(
    val pageIndex: Int,
    val bounds: List<PageRect>,
    val snippet: String,
)

data class PdfOutlineItem(val title: String, val pageIndex: Int, val depth: Int)

/**
 * Common PDF contract (TDD section 7, ADR-0004). Pages render to PNG bytes so all
 * platforms can decode them in UI code. Adapters: desktop = PDFBox, android =
 * PdfRenderer, web = PDF.js (later, behind the PW-011 gate).
 */
interface PdfDocument {
    val pageCount: Int
    suspend fun pageSize(pageIndex: Int): PdfPageSize
    suspend fun renderPagePng(pageIndex: Int, scale: Float): ByteArray
    suspend fun extractText(pageIndex: Int): String
    suspend fun outline(): List<PdfOutlineItem>
    fun close()
}

interface PdfEngine {
    suspend fun open(source: PdfSource): PdfDocument
}

expect fun platformPdfEngine(): PdfEngine
