package com.pagewise.pdf

/**
 * Web PDF support lands with PDF.js behind the PW-011 gate; until then the engine
 * exists so the reader compiles for wasmJs and fails loudly if ever invoked.
 */
private object UnsupportedPdfDocument : PdfDocument {
    override val pageCount: Int get() = unsupported()
    override suspend fun pageSize(pageIndex: Int): PdfPageSize = unsupported()
    override suspend fun renderPagePng(pageIndex: Int, scale: Float): ByteArray = unsupported()
    override suspend fun extractText(pageIndex: Int): String = unsupported()
    override suspend fun textSpans(pageIndex: Int): List<PdfTextSpan> = unsupported()
    override suspend fun outline(): List<PdfOutlineItem> = unsupported()
    override fun close() {}

    private fun unsupported(): Nothing =
        throw UnsupportedOperationException("PDF rendering on web is not implemented yet (PW-011).")
}

private object WasmPdfEngine : PdfEngine {
    override suspend fun open(source: PdfSource): PdfDocument = UnsupportedPdfDocument
}

actual fun platformPdfEngine(): PdfEngine = WasmPdfEngine
