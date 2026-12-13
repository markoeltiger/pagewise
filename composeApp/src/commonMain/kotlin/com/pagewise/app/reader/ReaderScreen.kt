package com.pagewise.app.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.app.decodeImageBitmap
import com.pagewise.app.deviceId
import com.pagewise.app.newId
import com.pagewise.app.pageRenderScaleCap
import com.pagewise.app.theme.*
import com.pagewise.app.ui.AppIcons
import com.pagewise.core.geometry.PageGeometry
import com.pagewise.core.geometry.PagePoint
import com.pagewise.core.model.Annotation
import com.pagewise.core.model.AnnotationType
import com.pagewise.core.model.Book
import com.pagewise.core.model.Bookmark
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.repository.AnnotationRepository
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.BookmarkRepository
import com.pagewise.core.repository.ReadingProgressRepository
import com.pagewise.sync.BookFileFetcher
import com.pagewise.pdf.PdfDocument
import com.pagewise.pdf.PdfOutlineItem
import com.pagewise.pdf.PdfSource
import com.pagewise.pdf.PdfTextSpan
import com.pagewise.pdf.platformPdfEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.time.Clock
import org.koin.compose.koinInject

/**
 * Reader (PW-019/020 groundwork) matched to Mark's reference: dark toolbar with the
 * page counter pill, breadcrumb, optional contents sidebar, page jump list, and
 * per-device progress save/restore (ADR-0006).
 */
@Composable
fun ReaderScreen(
    bookId: String,
    chromeHidden: Boolean = false,
    onShowChrome: () -> Unit = {},
    onClose: () -> Unit,
) {
    val books = koinInject<BookRepository>()
    val progress = koinInject<ReadingProgressRepository>()
    val annotationsRepo = koinInject<AnnotationRepository>()
    val bookmarkRepo = koinInject<BookmarkRepository>()
    val fileFetcher = koinInject<BookFileFetcher>()
    val scope = rememberCoroutineScope()
    val annotations by annotationsRepo.observeAnnotations(bookId).collectAsState(initial = emptyList())
    val bookmarks by bookmarkRepo.observeBookmarks(bookId).collectAsState(initial = emptyList())

    var book by remember { mutableStateOf<Book?>(null) }
    var doc by remember { mutableStateOf<PdfDocument?>(null) }
    var outline by remember { mutableStateOf<List<PdfOutlineItem>>(emptyList()) }
    var load by remember(bookId) { mutableStateOf<ReaderLoad>(ReaderLoad.Opening) }
    var attempt by remember(bookId) { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val pages = remember { mutableStateMapOf<Int, ImageBitmap>() }
    val spans = remember { mutableStateMapOf<Int, List<PdfTextSpan>>() }
    var zoom by remember { mutableStateOf(1f) }
    var restored by remember { mutableStateOf(false) }
    var commentTarget by remember { mutableStateOf<Annotation?>(null) }
    // How wide the page is actually drawn, in device pixels, at zoom 1 (PW-062).
    var viewportWidthPx by remember(bookId) { mutableStateOf(0f) }
    // The text selection waiting for a colour (PW-060). Null means nothing is selected.
    var selection by remember(bookId) { mutableStateOf<ReaderSelection?>(null) }

    LaunchedEffect(bookId, attempt) {
        load = ReaderLoad.Opening
        try {
            val found = books.getBook(bookId)
            if (found == null) {
                load = ReaderLoad.NotFound
                return@LaunchedEffect
            }
            book = found
            // The record of a book reaches this device before the PDF does. Until the
            // file lands, the honest state is "downloading", not "missing" (PW-058).
            if (!fileFetcher.isLocal(found.id)) {
                load = ReaderLoad.Downloading
                val arrived = withTimeoutOrNull(BOOK_FILE_TIMEOUT_MS) {
                    fileFetcher.ensureLocal(found.id)
                } ?: false
                if (!arrived) {
                    load = ReaderLoad.DownloadFailed
                    return@LaunchedEffect
                }
                load = ReaderLoad.Opening
            }
            // The download writes the local path onto the book row, so re-read it.
            val b = books.getBook(bookId) ?: found
            book = b
            val opened = withContext(Dispatchers.Default) {
                platformPdfEngine().open(PdfSource.LocalFile(b.fileId))
            }
            doc = opened
            outline = runCatching { opened.outline() }.getOrDefault(emptyList())
            val saved = progress.getLatestProgress(bookId)
            // A book imported without a page count learns it the first time it is opened,
            // so the library can show progress as "page N of M" (PW-061).
            if (b.totalPages != opened.pageCount) {
                runCatching { books.updateBook(b.copy(totalPages = opened.pageCount)) }
            }
            // Mark restored BEFORE scrolling: scrollToItem suspends until the list is
            // composed, and the list only renders once restored is true.
            restored = true
            if (saved != null) {
                zoom = saved.zoomScale.coerceIn(0.5f, 3f)
                listState.scrollToItem(saved.pageIndex.coerceIn(0, opened.pageCount - 1))
            }
        } catch (t: Throwable) {
            load = ReaderLoad.OpenFailed(t.message ?: "Could not open this book")
        }
    }
    DisposableEffect(bookId) { onDispose { runCatching { doc?.close() } } }

    val d = doc
    if (load !is ReaderLoad.Opening) {
        ReaderLoadPanel(
            load = load,
            onRetry = { attempt += 1 },
            onClose = onClose,
        )
        return
    }
    if (d == null || book == null || !restored) {
        Box(Modifier.fillMaxSize().background(Ivory), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = TerracottaBright)
        }
        return
    }

    val currentPage = remember {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, d.pageCount - 1) }
    }

    // Save per-device progress when the visible page or zoom changes.
    LaunchedEffect(currentPage.value, zoom) {
        if (!restored) return@LaunchedEffect
        progress.saveProgress(
            ReadingProgress(
                bookId = bookId, deviceId = deviceId(), pageIndex = currentPage.value,
                scrollOffset = 0f, zoomScale = zoom, updatedAt = Clock.System.now(),
            )
        )
    }

    // Zoom is applied to the layout immediately, so the existing bitmap stretches while
    // the gesture is live. Re-rendering waits for the zoom to settle (PW-062): rendering
    // on every frame is what makes pinching stutter.
    var settledZoom by remember(bookId) { mutableStateOf(zoom) }
    LaunchedEffect(zoom) {
        delay(ZOOM_SETTLE_MS)
        if (settledZoom != zoom) {
            settledZoom = zoom
            pages.clear()
        }
    }

    LaunchedEffect(currentPage.value, d, settledZoom, viewportWidthPx) {
        // Render at the scale the display actually needs: one bitmap pixel per screen
        // pixel at this zoom, with a little headroom. The cap comes from how much memory
        // this device can spare for page bitmaps, not from a constant, so a phone that
        // can hold a sharp page gets one and a small heap falls back to a smaller render
        // instead of being killed (PW-062).
        val pageSizePt = runCatching { d.pageSize(currentPage.value) }.getOrNull()
        val renderScale = renderScaleFor(
            displayWidthPx = viewportWidthPx * settledZoom,
            pageWidthPt = pageSizePt?.width ?: 612f,
            cap = pageRenderScaleCap(),
        )
        for (page in (currentPage.value - 1)..(currentPage.value + 2)) {
            if (page !in 0 until d.pageCount) continue
            if (!pages.containsKey(page)) {
                val png = withContext(Dispatchers.Default) { d.renderPagePng(page, renderScale) }
                pages[page] = decodeImageBitmap(png)
            }
            if (!spans.containsKey(page)) {
                spans[page] = try {
                    withContext(Dispatchers.Default) { d.textSpans(page) }
                } catch (cancelled: CancellationException) {
                    // The effect restarts whenever the visible page or the window changes,
                    // and a cancelled load is not an empty text layer: caching an empty one
                    // left that page unable to select anything for the rest of the session
                    // (PW-063).
                    throw cancelled
                } catch (failed: Throwable) {
                    println("Pagewise: textSpans(page $page) failed: ${failed.message}")
                    emptyList()
                }
            }
        }
        // Evict far-away pages so large documents don't grow memory without bound
        // (PW-024). A sharp render at high zoom is a big bitmap, so keep fewer pages
        // alive then; the text layer is small and stays wider.
        val keepRadius = if (renderScale > SHARP_RENDER_THRESHOLD) 1 else 2
        val keep = (currentPage.value - keepRadius)..(currentPage.value + keepRadius)
        pages.keys.filter { it !in keep }.forEach { pages.remove(it) }
        spans.keys.filter { it !in keep }.forEach { spans.remove(it) }
    }

    fun toggleHighlight(span: PdfTextSpan, page: Int) {
        val existing = annotations.firstOrNull { a ->
            a.pageIndex == page && a.selectedText == span.text
        }
        if (existing != null) {
            commentTarget = existing
            return
        }
        scope.launch {
            run {
                val now = Clock.System.now()
                annotationsRepo.create(
                    Annotation(
                        id = newId("hl"), bookId = bookId, pageIndex = page,
                        type = AnnotationType.HIGHLIGHT, selectedText = span.text,
                        color = HighlightColors.first(), note = null,
                        bounds = listOf(PageGeometry.normalize(span.bounds)),
                        createdAt = now, updatedAt = now,
                    )
                )
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Ivory)) {
        if (!chromeHidden) {
            ReaderToolbar(
            title = book!!.title,
            page = currentPage.value,
            total = d.pageCount,
            bookmarked = bookmarks.any { it.pageIndex == currentPage.value },
            zoom = zoom,
            onZoom = { factor -> zoom = (zoom * factor).coerceIn(0.5f, 3f) },
            onToggleBookmark = {
                val page = currentPage.value
                val existing = bookmarks.firstOrNull { it.pageIndex == page }
                scope.launch {
                    if (existing != null) {
                        bookmarkRepo.delete(existing.id)
                    } else {
                        bookmarkRepo.add(
                            Bookmark(
                                id = newId("bm"), bookId = bookId, pageIndex = page,
                                label = null, createdAt = Clock.System.now(),
                            )
                        )
                    }
                }
            },
            onClose = onClose,
            )
        }
        Row(Modifier.fillMaxSize()) {
            if (outline.isNotEmpty()) {
                ContentsSidebar(outline, currentPage.value) { page ->
                    scope.launch { listState.scrollToItem(page.coerceIn(0, d.pageCount - 1)) }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val measuredWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
                LaunchedEffect(measuredWidthPx) { viewportWidthPx = measuredWidthPx }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    // Scrolling still runs continuously, but a fling settles on a page edge,
                    // so the page you are looking at is the page the counter names (PW-064).
                    flingBehavior = rememberSnapFlingBehavior(listState),
                ) {
                    items(d.pageCount) { page ->
                        val image = pages[page]
                        if (image != null) {
                            // Select to highlight (PW-026, extended in PW-060): a long press
                            // starts a band, dragging extends it, and releasing keeps the
                            // selection so the reader can pick a colour. Two handles on the
                            // band let the ends be nudged by a line before saving.
                            var selectionStart by remember(page) { mutableStateOf<PagePoint?>(null) }
                            var selectionEnd by remember(page) { mutableStateOf<PagePoint?>(null) }
                            var resizeEdge by remember(page) { mutableStateOf<ResizeEdge?>(null) }
                            // The page's laid-out size, so the selection handles can be placed as
                            // real nodes instead of only painted (PW-063).
                            var pageSize by remember(page) { mutableStateOf(IntSize.Zero) }
                            Box(
                                // One page per screen even when the page is short: the page
                                // is centred in a row as tall as the window, so scrolling moves
                                // from page to page and the counter matches the screen
                                // (PW-064). A page taller than the window still scrolls.
                                Modifier.fillMaxWidth().heightIn(min = maxHeight),
                                contentAlignment = Alignment.Center,
                            ) {
                            BoxWithConstraints(
                                Modifier.fillMaxWidth()
                                    .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            ) {
                                val pageWidth = maxWidth * zoom
                            Box(
                                Modifier.width(pageWidth).padding(vertical = 8.dp)
                                    .aspectRatio(image.width.toFloat() / image.height.toFloat())
                                    .onSizeChanged { pageSize = it }
                                    // Exposes how much text is selected, which is what the
                                    // emulator test reads back after dragging a handle (PW-063).
                                    .semantics {
                                        val current = selection
                                        if (current != null && current.page == page) {
                                            contentDescription = "Selected ${current.lines.size} lines"
                                        }
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        // Persisted highlights, painted over the page bitmap.
                                        for (a in annotations) {
                                            if (a.pageIndex != page) continue
                                            val tint = parseHighlightColor(a.color).copy(alpha = 0.4f)
                                            for (b in a.bounds) {
                                                // Stored page space -> this canvas, so zoom and
                                                // window size cannot move a highlight (PW-027).
                                                val r = PageGeometry.toScreen(b, size.width, size.height)
                                                drawRect(
                                                    color = tint,
                                                    topLeft = androidx.compose.ui.geometry.Offset(r.left, r.top),
                                                    size = androidx.compose.ui.geometry.Size(r.width, r.height),
                                                )
                                            }
                                        }
                                        // The band being dragged right now, before it is saved.
                                        val from = selectionStart
                                        val to = selectionEnd
                                        if (from != null && to != null) {
                                            val lines = spans[page].orEmpty()
                                            for (i in PageGeometry.selectBand(lines.map { it.bounds }, from, to)) {
                                                val r = PageGeometry.toScreen(lines[i].bounds, size.width, size.height)
                                                drawRect(
                                                    color = Terracotta.copy(alpha = 0.25f),
                                                    topLeft = androidx.compose.ui.geometry.Offset(r.left, r.top),
                                                    size = androidx.compose.ui.geometry.Size(r.width, r.height),
                                                )
                                            }
                                        }
                                        // A finished selection: the band plus a handle at each end.
                                        val sel = selection
                                        if (sel != null && sel.page == page) {
                                            val lines = spans[page].orEmpty()
                                            for (i in sel.lines) {
                                                if (i !in lines.indices) continue
                                                val r = PageGeometry.toScreen(lines[i].bounds, size.width, size.height)
                                                drawRect(
                                                    color = Terracotta.copy(alpha = 0.3f),
                                                    topLeft = androidx.compose.ui.geometry.Offset(r.left, r.top),
                                                    size = androidx.compose.ui.geometry.Size(r.width, r.height),
                                                )
                                            }
                                            val (topHandle, bottomHandle) = selectionHandles(lines, sel.lines, size.width, size.height)
                                            drawCircle(Terracotta, radius = 7.dp.toPx(), center = topHandle)
                                            drawCircle(Terracotta, radius = 7.dp.toPx(), center = bottomHandle)
                                        }
                                    }
                                    .pointerInput(page) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { pos ->
                                                val w = size.width.toFloat()
                                                val h = size.height.toFloat()
                                                val lines = spans[page].orEmpty()
                                                val current = selection?.takeIf { it.page == page && it.lines.isNotEmpty() }
                                                val grab = 30f * density
                                                val nearHandle = current?.let {
                                                    val (top, bottom) = selectionHandles(lines, it.lines, w, h)
                                                    when {
                                                        (pos - top).getDistance() <= grab -> ResizeEdge.Top
                                                        (pos - bottom).getDistance() <= grab -> ResizeEdge.Bottom
                                                        else -> null
                                                    }
                                                }
                                                if (nearHandle != null) {
                                                    resizeEdge = nearHandle
                                                } else {
                                                    resizeEdge = null
                                                    selection = null
                                                    val start = PageGeometry.toPage(pos.x, pos.y, w, h)
                                                    selectionStart = start
                                                    selectionEnd = start
                                                }
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val w = size.width.toFloat()
                                                val h = size.height.toFloat()
                                                val p = PageGeometry.toPage(change.position.x, change.position.y, w, h)
                                                when (resizeEdge) {
                                                    ResizeEdge.Top ->
                                                        selection = selection?.let { sel ->
                                                            if (sel.page != page) sel else sel.copy(from = p)
                                                        }
                                                    ResizeEdge.Bottom ->
                                                        selection = selection?.let { sel ->
                                                            if (sel.page != page) sel else sel.copy(to = p)
                                                        }
                                                    null -> selectionEnd = p
                                                }
                                            },
                                            onDragEnd = {
                                                if (resizeEdge != null) {
                                                    resizeEdge = null
                                                    selection = selection?.let { sel ->
                                                        if (sel.page != page) sel else sel.copy(
                                                            lines = PageGeometry.selectBand(
                                                                spans[page].orEmpty().map { it.bounds }, sel.from, sel.to,
                                                            ),
                                                        )
                                                    }
                                                } else {
                                                    val from = selectionStart
                                                    val to = selectionEnd
                                                    selectionStart = null
                                                    selectionEnd = null
                                                    if (from != null && to != null) {
                                                        val picked = PageGeometry.selectBand(
                                                            spans[page].orEmpty().map { it.bounds }, from, to,
                                                        )
                                                        if (picked.isNotEmpty()) {
                                                            selection = ReaderSelection(page, from, to, picked)
                                                        }
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                selectionStart = null
                                                selectionEnd = null
                                                resizeEdge = null
                                            },
                                        )
                                    }
                                    .pointerInput(page) {
                                        detectTapGestures { pos ->
                                            val point = PageGeometry.toPage(pos.x, pos.y, size.width.toFloat(), size.height.toFloat())
                                            val hit = spans[page].orEmpty().firstOrNull {
                                                PageGeometry.hitTest(point, listOf(it.bounds))
                                            }
                                            if (hit != null) {
                                                toggleHighlight(hit, page)
                                            } else if (chromeHidden) {
                                                // Reading full screen: a tap on the page brings
                                                // the controls back (PW-059).
                                                onShowChrome()
                                            }
                                        }
                                    },
                            ) {
                                Image(
                                    bitmap = image, contentDescription = "Page ${page + 1}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds,
                                )
                                // The handles are painted on the page, but they also need to be
                                // reachable: a screen reader has to be able to say where a
                                // selection starts and ends, and the emulator test drags one of
                                // these (PW-063). These markers sit exactly on the painted dots
                                // and take no touches of their own.
                                val marked = selection
                                if (marked != null && marked.page == page && pageSize != IntSize.Zero) {
                                    val (topHandle, bottomHandle) = selectionHandles(
                                        spans[page].orEmpty(), marked.lines,
                                        pageSize.width.toFloat(), pageSize.height.toFloat(),
                                    )
                                    SelectionHandleMarker(topHandle, "Selection start handle")
                                    SelectionHandleMarker(bottomHandle, "Selection end handle")
                                }
                            }
                            }
                            }
                        } else {
                            Box(
                                Modifier.fillMaxWidth().height(800.dp).padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(4.dp)).background(Ink.copy(alpha = 0.06f)),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator(color = TerracottaBright) }
                        }
                    }
                }
                PageJumpList(
                    current = currentPage.value, total = d.pageCount,
                    bookmarkedPages = bookmarks.map { it.pageIndex }.toSet(),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                ) { page -> scope.launch { listState.scrollToItem(page) } }
                // A finished selection asks for a colour instead of guessing one.
                selection?.let { sel ->
                    HighlightBar(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.lg),
                        onColor = { hex ->
                            val lines = spans[sel.page].orEmpty()
                            val picked = sel.lines.filter { it in lines.indices }
                            if (picked.isNotEmpty()) {
                                val now = Clock.System.now()
                                val annotation = Annotation(
                                    id = newId("hl"), bookId = bookId, pageIndex = sel.page,
                                    type = AnnotationType.HIGHLIGHT,
                                    selectedText = picked.map { lines[it].text }.joinToString(" "),
                                    color = hex, note = null,
                                    bounds = picked.map { PageGeometry.normalize(lines[it].bounds) },
                                    createdAt = now, updatedAt = now,
                                )
                                scope.launch { annotationsRepo.create(annotation) }
                            }
                            selection = null
                        },
                        onNote = {
                            val lines = spans[sel.page].orEmpty()
                            val picked = sel.lines.filter { it in lines.indices }
                            if (picked.isNotEmpty()) {
                                val now = Clock.System.now()
                                val annotation = Annotation(
                                    id = newId("hl"), bookId = bookId, pageIndex = sel.page,
                                    type = AnnotationType.HIGHLIGHT,
                                    selectedText = picked.map { lines[it].text }.joinToString(" "),
                                    color = HighlightColors.first(), note = null,
                                    bounds = picked.map { PageGeometry.normalize(lines[it].bounds) },
                                    createdAt = now, updatedAt = now,
                                )
                                scope.launch {
                                    annotationsRepo.create(annotation)
                                    commentTarget = annotation
                                }
                            }
                            selection = null
                        },
                        onCancel = { selection = null },
                    )
                }
            }
        }
    }

    commentTarget?.let { target ->
        HighlightCommentDialog(
            annotation = target,
            onDismiss = { commentTarget = null },
            onSave = { comment, color ->
                scope.launch {
                    annotationsRepo.update(
                        target.copy(note = comment.ifBlank { null }, color = color, updatedAt = Clock.System.now())
                    )
                    commentTarget = null
                }
            },
            onRemove = {
                scope.launch {
                    annotationsRepo.delete(target.id)
                    commentTarget = null
                }
            },
        )
    }
}

/** Add or edit the comment and color attached to a highlight (PW-026/028). */
@Composable
private fun HighlightCommentDialog(
    annotation: Annotation,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onRemove: () -> Unit,
) {
    var comment by remember(annotation.id) { mutableStateOf(annotation.note ?: "") }
    var color by remember(annotation.id) { mutableStateOf(annotation.color) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Highlight", style = androidx.compose.material3.MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(
                    annotation.selectedText ?: "",
                    color = InkSecondary, fontSize = 13.sp, maxLines = 3,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (hex in HighlightColors) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape)
                                .background(parseHighlightColor(hex))
                                .border(
                                    width = if (color == hex) 2.dp else 1.dp,
                                    color = if (color == hex) Ink else Ink.copy(alpha = 0.25f),
                                    shape = CircleShape,
                                )
                                .semantics {
                                    contentDescription = highlightColorName(hex)
                                    selected = color == hex
                                }
                                .clickable(role = Role.RadioButton) { color = hex },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                com.pagewise.app.theme.AppTextField(
                    value = comment, onValueChange = { comment = it },
                    placeholder = "Add a comment...", singleLine = false,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Remove highlight", color = Terracotta, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button) { onRemove() }.padding(vertical = 8.dp),
                )
            }
        },
        confirmButton = {
            com.pagewise.app.theme.AppPrimaryButton(text = "Save", onClick = { onSave(comment.trim(), color) })
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        },
    )
}

/** Highlight palette (PW-026): warm tones that sit on the ivory page. */
private val HighlightColors = listOf("#E8A33D", "#C4552D", "#7A9E7E", "#5B8DB8")

private fun highlightColorName(hex: String): String = when (hex) {
    "#E8A33D" -> "Amber"
    "#C4552D" -> "Rust"
    "#7A9E7E" -> "Sage"
    "#5B8DB8" -> "Slate"
    else -> "Highlight colour"
}

private fun parseHighlightColor(hex: String): Color = runCatching {
    val rgb = hex.removePrefix("#").toInt(16)
    // Color(Int) takes ARGB. (The ULong overload is a packed value with an
    // embedded color space id, which blew up as IndexOutOfBounds on web.)
    Color(
        red = ((rgb shr 16) and 0xFF) / 255f,
        green = ((rgb shr 8) and 0xFF) / 255f,
        blue = (rgb and 0xFF) / 255f,
    )
}.getOrDefault(MutedGold)

@Composable
private fun ReaderToolbar(
    title: String,
    page: Int,
    total: Int,
    bookmarked: Boolean,
    zoom: Float,
    onZoom: (Float) -> Unit,
    onToggleBookmark: () -> Unit,
    onClose: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp).background(RailDark)) {
        // The toolbar shares a phone with the app's rail, so it has about 348dp to work
        // with, and every control at once does not fit. What gives way, in order: the book
        // title first (the library already says what you are reading), then the zoom buttons
        // on a very narrow window, where pinching still zooms. The page counter never gives
        // way: it used to be laid out past the right edge and vanish (PW-063).
        val showTitle = maxWidth >= 420.dp
        val showZoom = maxWidth >= 300.dp
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.semantics { contentDescription = "Back to library" },
            ) {
                Text("←", color = OnDark, fontSize = 18.sp)
            }
            if (showTitle) {
                Text(
                    "My library / $title", color = OnDarkSecondary, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (showZoom) {
                IconButton(
                    onClick = { onZoom(0.8f) },
                    modifier = Modifier.semantics { contentDescription = "Zoom out" },
                ) {
                    Text("−", color = OnDarkSecondary, fontSize = 18.sp)
                }
                Text("${(zoom * 100).toInt()}%", color = OnDarkSecondary, fontSize = 11.sp)
                IconButton(
                    onClick = { onZoom(1.25f) },
                    modifier = Modifier.semantics { contentDescription = "Zoom in" },
                ) {
                    Text("+", color = OnDarkSecondary, fontSize = 16.sp)
                }
            }
            IconButton(onClick = onToggleBookmark) {
                Icon(
                    AppIcons.Star, contentDescription = "Bookmark page",
                    // TerracottaBright keeps a marked page visible on the dark toolbar (5.3:1).
                    tint = if (bookmarked) TerracottaBright else OnDarkSecondary,
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(16.dp))
                    .background(RailDark)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text("${page + 1} / $total", color = TerracottaBright, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ContentsSidebar(outline: List<PdfOutlineItem>, currentPage: Int, onJump: (Int) -> Unit) {
    Column(
        Modifier.width(220.dp).fillMaxHeight().background(RailDark).padding(14.dp),
    ) {
        Text("Contents", color = OnDark, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        LazyColumn {
            items(outline.size) { i ->
                val item = outline[i]
                val active = item.pageIndex <= currentPage &&
                    (i == outline.lastIndex || outline[i + 1].pageIndex > currentPage)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onJump(item.pageIndex) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        item.title,
                        color = if (active) TerracottaBright else OnDark,
                        fontSize = 13.sp, maxLines = 1,
                        modifier = Modifier.weight(1f).padding(start = (item.depth * 10).dp),
                    )
                    Text("${item.pageIndex + 1}", color = OnDarkSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun PageJumpList(
    current: Int,
    total: Int,
    bookmarkedPages: Set<Int>,
    modifier: Modifier = Modifier,
    onJump: (Int) -> Unit,
) {
    val window = ((current - 3)..(current + 3)).filter { it in 0 until total }
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(CarouselDark).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        window.forEach { page ->
            val active = page == current
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (active) TerracottaBright else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.Button) { onJump(page) }
                    .padding(horizontal = 14.dp, vertical = 5.dp),
            ) {
                Text(
                    "${page + 1}",
                    color = if (page in bookmarkedPages) MutedGold else OnDark,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

/** How long a book file may take to arrive from storage before we offer a retry. */
private const val BOOK_FILE_TIMEOUT_MS = 180_000L

/** A text selection on one page, waiting for a colour (PW-060). */
private data class ReaderSelection(
    val page: Int,
    val from: PagePoint,
    val to: PagePoint,
    val lines: List<Int>,
)

/** A selection handle that can be found by a screen reader, drawn by the page itself. */
@Composable
private fun SelectionHandleMarker(center: Offset, label: String) {
    val radius = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    Box(
        Modifier
            .offset {
                IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt())
            }
            .size(28.dp)
            .semantics { contentDescription = label },
    )
}

/** Which end of a finished selection a drag is moving. */
private enum class ResizeEdge { Top, Bottom }

/** Screen positions of the two selection handles: top-left of the first line, bottom-right of the last. */
private fun selectionHandles(
    lines: List<PdfTextSpan>,
    picked: List<Int>,
    canvasWidth: Float,
    canvasHeight: Float,
): Pair<Offset, Offset> {
    val first = lines.getOrNull(picked.firstOrNull() ?: return Offset.Zero to Offset.Zero) ?: return Offset.Zero to Offset.Zero
    val last = lines.getOrNull(picked.lastOrNull() ?: return Offset.Zero to Offset.Zero) ?: first
    val a = PageGeometry.toScreen(first.bounds, canvasWidth, canvasHeight)
    val b = PageGeometry.toScreen(last.bounds, canvasWidth, canvasHeight)
    return Offset(a.left, a.top) to Offset(b.right, b.bottom)
}

/**
 * The colour bar that appears once text is selected: pick a highlight colour,
 * add a note with the highlight, or cancel. It reuses the existing annotation
 * model, palette and sync, so a highlight made here behaves like any other.
 */
@Composable
private fun HighlightBar(
    modifier: Modifier = Modifier,
    onColor: (String) -> Unit,
    onNote: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier.clip(RoundedCornerShape(24.dp)).background(CarouselDark)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HighlightColors.forEach { hex ->
            Box(
                Modifier.padding(horizontal = 6.dp).size(28.dp)
                    .clip(CircleShape).background(parseHighlightColor(hex))
                    .clickable(role = Role.Button) { onColor(hex) }
                    .semantics { contentDescription = "Highlight ${highlightColorName(hex)}" },
            )
        }
        Text(
            "Note",
            color = OnDark, fontSize = 13.sp,
            modifier = Modifier.clickable(role = Role.Button, onClick = onNote)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Text(
            "Cancel",
            color = OnDarkSecondary, fontSize = 13.sp,
            modifier = Modifier.clickable(role = Role.Button, onClick = onCancel)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/**
 * What the reader is doing before it can draw a page (PW-058). Only [NotFound]
 * means the book does not exist; everything else is a state the user can wait
 * out or retry.
 */
internal sealed interface ReaderLoad {
    /** Opening the file, or waiting on the download to finish writing it. */
    data object Opening : ReaderLoad

    /** The record is here, the PDF is still arriving from storage. */
    data object Downloading : ReaderLoad

    /** The download did not finish: no connection, or the file is not in storage. */
    data object DownloadFailed : ReaderLoad

    /** No such book in the library. */
    data object NotFound : ReaderLoad

    /** The bytes are here but the PDF could not be parsed. */
    data class OpenFailed(val message: String) : ReaderLoad
}

/**
 * Full-screen state for the reader while a book is not drawable yet. A download
 * in progress says so, and the book opens by itself the moment the file lands
 * because the loader is still waiting on it.
 */
@Composable
private fun ReaderLoadPanel(load: ReaderLoad, onRetry: () -> Unit, onClose: () -> Unit) {
    val (title, detail) = when (load) {
        ReaderLoad.Opening -> "Opening" to null
        ReaderLoad.Downloading ->
            "Downloading this book" to
                "It is in your library but the file has not finished arriving on this device. " +
                "It will open by itself as soon as it lands."
        ReaderLoad.DownloadFailed ->
            "Could not download this book" to
                "The file did not arrive. Check your connection and try again."
        ReaderLoad.NotFound -> "This book is not in your library" to null
        is ReaderLoad.OpenFailed -> "Could not open this book" to load.message
    }
    Box(Modifier.fillMaxSize().background(Ivory), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 360.dp).padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (load is ReaderLoad.Opening || load is ReaderLoad.Downloading) {
                CircularProgressIndicator(color = TerracottaBright)
                Spacer(Modifier.height(Spacing.lg))
            }
            Text(
                title,
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                color = Ink,
            )
            if (detail != null) {
                Spacer(Modifier.height(Spacing.sm))
                Text(detail, color = InkSecondary, fontSize = 14.sp)
            }
            val retryable = load is ReaderLoad.DownloadFailed || load is ReaderLoad.OpenFailed
            if (retryable) {
                Spacer(Modifier.height(Spacing.lg))
                AppPrimaryButton(text = "Try again", onClick = onRetry)
            }
            Spacer(Modifier.height(Spacing.md))
            Text(
                "Back to library",
                color = Terracotta,
                style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onClose)
                    .padding(vertical = Spacing.sm),
            )
        }
    }
}
