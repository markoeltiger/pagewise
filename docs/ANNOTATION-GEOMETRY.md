# Annotation geometry (PW-027)

How highlights, underlines and bookmarks store their position, and why.

## The rule

Every annotation is stored as one or more rectangles in **normalized page
space**: `left`, `top`, `right`, `bottom` in 0..1 relative to the page as
displayed, with (0,0) at the top-left of the page and (1,1) at the bottom-right.
Device pixels, window size, zoom level and DPI never reach the database or the
sync payload (ADR-0004).

## Why

- A highlight drawn at 150% zoom on a phone and at 100% on a Mac must cover the
  same words.
- Screen pixels are not portable: the same page renders at different sizes per
  device, and the web client is not even the same toolkit.
- The export (PW-041) and the sync payload stay readable and comparable.

## Transformations

All of them live in `PageGeometry`
(`core/src/commonMain/kotlin/com/pagewise/core/geometry/PageGeometry.kt`), so
desktop, Android and web share one implementation:

| call | direction | use |
| --- | --- | --- |
| `toScreen(rect, w, h)` | page to canvas | painting a highlight |
| `toPage(x, y, w, h)` | canvas to page | turning a tap into a page point |
| `hitTest(point, rects)` | page | deciding which line was tapped |
| `selectBand(rects, start, end)` | page | the lines a drag selection covered |
| `normalize(rect)` | page to page | ordering and clamping what the engine produced |
| `displayWidth/Height(w, h, rotation)` | points | PDF `/Rotate` handling |
| `rotate(rect, degrees)` | page to page | raw page space into displayed space |

`toScreen` multiplies by the canvas size, so zoom needs no annotation maths: the
same rect covers the same fraction of a page at any zoom.

## Rotation

PDF pages can carry `/Rotate 0|90|180|270`. The renderers draw the page in its
displayed orientation, so a page size is reported as displayed (width and
height swap for quarter turns) and a page's text layer has to follow. PDFBox
reports text positions in raw page space, so the engines normalize against the
MediaBox and then call `rotate(rect, page.rotation)` to move the rect into
displayed space. `PdfBoxEngineTest` pins this down with a `/Rotate 90` page:
the line lands near the top-right, where the raw top-left corner shows after a
quarter turn.

## Validation

- `PageGeometryTest` (JVM, `:core:allTests`): clamping, zoom invariance,
  screen/page round trip, hit tolerance, quarter turns, rotation round trip.
- `PdfBoxEngineTest`: normalized bounds on a plain page and on a `/Rotate 90`
  page.
- A visual check per platform on the same document is still needed; it is part
  of PW-049.
