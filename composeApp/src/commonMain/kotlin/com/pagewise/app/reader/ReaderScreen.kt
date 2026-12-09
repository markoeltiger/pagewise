package com.pagewise.app.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pagewise.app.decodeImageBitmap
import com.pagewise.app.deviceId
import com.pagewise.app.newId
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
import com.pagewise.pdf.PdfDocument
import com.pagewise.pdf.PdfOutlineItem
import com.pagewise.pdf.PdfSource
import com.pagewise.pdf.PdfTextSpan
import com.pagewise.pdf.platformPdfEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import org.koin.compose.koinInject

/**
 * Reader (PW-019/020 groundwork) matched to Mark's reference: dark toolbar with the
 * page counter pill, breadcrumb, optional contents sidebar, page jump list, and
 * per-device progress save/restore (ADR-0006).
 */
@Composable
fun ReaderScreen(bookId: String, onClose: () -> Unit) {
    val books = koinInject<BookRepository>()
    val progress = koinInject<ReadingProgressRepository>()
    val annotationsRepo = koinInject<AnnotationRepository>()
    val bookmarkRepo = koinInject<BookmarkRepository>()
    val scope = rememberCoroutineScope()
    val annotations by annotationsRepo.observeAnnotations(bookId).collectAsState(initial = emptyList())
    val bookmarks by bookmarkRepo.observeBookmarks(bookId).collectAsState(initial = emptyList())

    var book by remember { mutableStateOf<Book?>(null) }
    var doc by remember { mutableStateOf<PdfDocument?>(null) }
    var outline by remember { mutableStateOf<List<PdfOutlineItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val pages = remember { mutableStateMapOf<Int, ImageBitmap>() }
    val spans = remember { mutableStateMapOf<Int, List<PdfTextSpan>>() }
    var zoom by remember { mutableStateOf(1f) }
    var restored by remember { mutableStateOf(false) }
    var commentTarget by remember { mutableStateOf<Annotation?>(null) }

    LaunchedEffect(bookId) {
        try {
            val b = books.getBook(bookId) ?: run { error = "Book not found"; return@LaunchedEffect }
            book = b
            val opened = withContext(Dispatchers.Default) {
                platformPdfEngine().open(PdfSource.LocalFile(b.fileId))
            }
            doc = opened
            outline = runCatching { opened.outline() }.getOrDefault(emptyList())
            val saved = progress.getProgress(bookId, deviceId())
            // Mark restored BEFORE scrolling: scrollToItem suspends until the list is
            // composed, and the list only renders once restored is true.
            restored = true
            if (saved != null) {
                zoom = saved.zoomScale.coerceIn(0.5f, 3f)
                listState.scrollToItem(saved.pageIndex.coerceIn(0, opened.pageCount - 1))
            }
        } catch (t: Throwable) {
            error = t.message ?: "Could not open PDF"
        }
    }
    DisposableEffect(bookId) { onDispose { runCatching { doc?.close() } } }

    val d = doc
    if (error != null) {
        Box(Modifier.fillMaxSize().background(Ivory), contentAlignment = Alignment.Center) {
            Text(error!!, color = Ink)
        }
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

    // Re-render on zoom change; render the pages around the viewport, load their text layer.
    LaunchedEffect(zoom) { pages.clear() }
    LaunchedEffect(currentPage.value, d, zoom) {
        // Cap render scale: at 3x a page bitmap is already ~17MB, and Android heaps
        // are small, so higher zoom pans over a 3x render instead of re-rendering bigger.
        val renderScale = (1.5f * zoom).coerceAtMost(3f)
        for (page in (currentPage.value - 1)..(currentPage.value + 2)) {
            if (page in 0 until d.pageCount && !pages.containsKey(page)) {
                val png = withContext(Dispatchers.Default) { d.renderPagePng(page, renderScale) }
                pages[page] = decodeImageBitmap(png)
            }
            if (page in 0 until d.pageCount && !spans.containsKey(page)) {
                spans[page] = runCatching {
                    withContext(Dispatchers.Default) { d.textSpans(page) }
                }.onFailure {
                    println("Pagewise: textSpans(page $page) failed: ${it.message}")
                }.getOrDefault(emptyList())
            }
        }
        // Evict far-away pages so large documents don't grow memory without bound
        // (PW-024). +/-2 keeps at most 5 pages alive; Android heap is the constraint.
        // Structured concurrency cancels the loop when the viewport moves
        // between page renders; PDFBox itself is not interruptible mid-page.
        val keep = (currentPage.value - 2)..(currentPage.value + 2)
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
        Row(Modifier.fillMaxSize()) {
            if (outline.isNotEmpty()) {
                ContentsSidebar(outline, currentPage.value) { page ->
                    scope.launch { listState.scrollToItem(page.coerceIn(0, d.pageCount - 1)) }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    items(d.pageCount) { page ->
                        val image = pages[page]
                        if (image != null) {
                            // Drag to select (PW-026): a long press starts a band, dragging
                            // extends it, releasing turns the covered lines into one highlight.
                            var selectionStart by remember(page) { mutableStateOf<PagePoint?>(null) }
                            var selectionEnd by remember(page) { mutableStateOf<PagePoint?>(null) }
                            BoxWithConstraints(
                                Modifier.fillMaxWidth()
                                    .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            ) {
                                val pageWidth = maxWidth * zoom
                            Box(
                                Modifier.width(pageWidth).padding(vertical = 8.dp)
                                    .aspectRatio(image.width.toFloat() / image.height.toFloat())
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
                                    }
                                    .pointerInput(page) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { pos ->
                                                val start = PageGeometry.toPage(
                                                    pos.x, pos.y, size.width.toFloat(), size.height.toFloat(),
                                                )
                                                selectionStart = start
                                                selectionEnd = start
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                selectionEnd = PageGeometry.toPage(
                                                    change.position.x, change.position.y,
                                                    size.width.toFloat(), size.height.toFloat(),
                                                )
                                            },
                                            onDragEnd = {
                                                val from = selectionStart
                                                val to = selectionEnd
                                                selectionStart = null
                                                selectionEnd = null
                                                if (from != null && to != null) {
                                                    val lines = spans[page].orEmpty()
                                                    val picked = PageGeometry.selectBand(lines.map { it.bounds }, from, to)
                                                    if (picked.isNotEmpty()) {
                                                        val now = Clock.System.now()
                                                        scope.launch {
                                                            annotationsRepo.create(
                                                                Annotation(
                                                                    id = newId("hl"), bookId = bookId, pageIndex = page,
                                                                    type = AnnotationType.HIGHLIGHT,
                                                                    selectedText = picked.map { lines[it].text }.joinToString(" "),
                                                                    color = HighlightColors.first(), note = null,
                                                                    bounds = picked.map { PageGeometry.normalize(lines[it].bounds) },
                                                                    createdAt = now, updatedAt = now,
                                                                )
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                selectionStart = null
                                                selectionEnd = null
                                            },
                                        )
                                    }
                                    .pointerInput(page) {
                                        detectTapGestures { pos ->
                                            val point = PageGeometry.toPage(pos.x, pos.y, size.width.toFloat(), size.height.toFloat())
                                            val hit = spans[page].orEmpty().firstOrNull {
                                                PageGeometry.hitTest(point, listOf(it.bounds))
                                            }
                                            if (hit != null) toggleHighlight(hit, page)
                                        }
                                    },
                            ) {
                                Image(
                                    bitmap = image, contentDescription = "Page ${page + 1}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds,
                                )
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
    Row(
        Modifier.fillMaxWidth().height(52.dp).background(RailDark).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.semantics { contentDescription = "Back to library" },
        ) {
            Text("←", color = OnDark, fontSize = 18.sp)
        }
        Text("My library / $title", color = OnDarkSecondary, fontSize = 13.sp,
            maxLines = 1, modifier = Modifier.weight(1f))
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
