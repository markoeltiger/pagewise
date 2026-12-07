package com.pagewise.pdf

import com.pagewise.core.model.PageRect
import kotlin.io.encoding.Base64
import kotlin.js.JsAny
import kotlin.js.JsNumber
import kotlin.js.Promise
import kotlin.js.toInt
import kotlinx.coroutines.await
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// Flat globals defined in composeApp/src/wasmJsMain/resources/pagewise-pdf.js (PDF.js bridge, PW-021).
private external fun pwPdfOpen(hash: String): Promise<JsNumber?>
private external fun pwPdfPageSize(hash: String, page: Int): Promise<JsAny?>
private external fun pwPdfRender(hash: String, page: Int, scale: Double): Promise<JsAny?>
private external fun pwPdfText(hash: String, page: Int): Promise<JsAny?>
private external fun pwPdfSpans(hash: String, page: Int): Promise<JsAny?>
private external fun pwPdfOutline(hash: String): Promise<JsAny?>
private external fun pwPdfClose(hash: String)

private val json = Json { ignoreUnknownKeys = true }

private suspend fun Promise<JsAny?>.str(): String = (await() as? kotlin.js.JsString)?.toString() ?: ""

/** Web PDF adapter over PDF.js (PW-021). The PDF bytes live in IndexedDB keyed by SHA-256 (fileId). */
private class PdfJsDocument(private val hash: String, override val pageCount: Int) : PdfDocument {
    override suspend fun pageSize(pageIndex: Int): PdfPageSize {
        val o = json.parseToJsonElement(pwPdfPageSize(hash, pageIndex).str()).jsonObject
        return PdfPageSize(o["width"]!!.jsonPrimitive.float, o["height"]!!.jsonPrimitive.float)
    }

    override suspend fun renderPagePng(pageIndex: Int, scale: Float): ByteArray {
        val url = pwPdfRender(hash, pageIndex, scale.toDouble()).str()
        return Base64.decode(url.substringAfter("base64,"))
    }

    override suspend fun extractText(pageIndex: Int): String = pwPdfText(hash, pageIndex).str()

    override suspend fun textSpans(pageIndex: Int): List<PdfTextSpan> {
        val arr = json.parseToJsonElement(pwPdfSpans(hash, pageIndex).str()).jsonArray
        return arr.map {
            val o = it.jsonObject
            PdfTextSpan(
                o["text"]!!.jsonPrimitive.content,
                PageRect(
                    left = o["left"]!!.jsonPrimitive.float, top = o["top"]!!.jsonPrimitive.float,
                    right = o["right"]!!.jsonPrimitive.float, bottom = o["bottom"]!!.jsonPrimitive.float,
                ),
            )
        }
    }

    override suspend fun outline(): List<PdfOutlineItem> {
        val arr: JsonArray = json.parseToJsonElement(pwPdfOutline(hash).str()).jsonArray
        return arr.map {
            val o: JsonObject = it.jsonObject
            PdfOutlineItem(o["title"]!!.jsonPrimitive.content, o["pageIndex"]!!.jsonPrimitive.int, o["depth"]!!.jsonPrimitive.int)
        }
    }

    override fun close() = pwPdfClose(hash)
}

private object WasmPdfEngine : PdfEngine {
    override suspend fun open(source: PdfSource): PdfDocument {
        val hash = (source as PdfSource.LocalFile).path
        val pages = pwPdfOpen(hash).await()?.toInt() ?: -1
        if (pages < 0) error("Could not open PDF (missing or unreadable)")
        return PdfJsDocument(hash, pages)
    }
}

actual fun platformPdfEngine(): PdfEngine = WasmPdfEngine
