# Accessibility (PW-043)

What is in place, what was measured, and what still needs a human or a device.

## Contrast

Ratios are WCAG 2.1 relative luminance ratios, computed from the token hex
values in `composeApp/src/commonMain/kotlin/com/pagewise/app/theme/Color.kt`,
not estimated by eye. Text needs 4.5:1; large text (18pt, or 14pt bold) and
meaningful icons need 3:1.

| Pair | Before | Ratio | Now | Ratio |
| --- | --- | --- | --- | --- |
| Ink on Ivory | #2B2620 on #FAF6EF | 13.92:1 | #2B2620 on #FAF6EF | 13.92:1 |
| InkSecondary on Ivory | #8A8172 on #FAF6EF | 3.57:1 | #6B6252 on #FAF6EF | 5.58:1 |
| MutedGold on Ivory | #B98A2F on #FAF6EF | 2.89:1 | #8A6420 on #FAF6EF | 4.97:1 |
| Terracotta on Ivory (links, labels) | #C4552D on #FAF6EF | 4.16:1 | #B04A25 on #FAF6EF | 5.06:1 |
| OnDark on Terracotta (primary button) | #F2EDE3 on #C4552D | 3.84:1 | #F2EDE3 on #B04A25 | 4.67:1 |
| OnDark on IvoryDark (dark theme body) | #F2EDE3 on #211D18 | 14.36:1 | #F2EDE3 on #211D18 | 14.36:1 |
| OnDarkSecondary on IvoryDark (dark secondary) | #ABA394 on #211D18 | 6.7:1 | #ABA394 on #211D18 | 6.7:1 |
| TerracottaBright on RailDark (page counter) | #E0662F on #17150F | 5.31:1 | #E0662F on #17150F | 5.31:1 |
| TerracottaBright on RailDark (bookmark icon) | #B98A2F on #17150F | 5.86:1 | #E0662F on #17150F | 5.31:1 |

Three tokens were darkened so normal-size text passes: `InkSecondary`,
`MutedGold` and `Terracotta`. The hue and the warm palette are unchanged; the
primary button's label now also clears 4.5:1. `MutedGold` is a light-surface
colour now, so the reader's bookmark icon on the dark toolbar uses
`TerracottaBright` (5.3:1) instead of dropping to 3.4:1.

`parseHighlightColor` and the highlight palette are tints painted over the page,
not text colours, so they are not part of the table.

## Labels and roles

- Every clickable surface is created with `clickable(role = Role.Button)` so
  assistive technology announces a button rather than bare text. That covers the
  library cards, genre and collection chips, notebook tabs, the note actions and
  the settings rows.
- The reader toolbar's icon buttons carry labels: "Back to library", "Zoom out",
  "Zoom in", "Bookmark page". The page counter and zoom readout are plain text.
- Highlight colour swatches are announced by name (Amber, Rust, Sage, Slate) and
  expose their selected state, as radio buttons.
- The library navigation rail icons already carried their destination name.

## Keyboard and focus

On desktop, focusable elements follow composition order, so Tab walks the rail,
the library, then the open screen. Every clickable surface is focusable and
activates with the platform key (Enter/Space). Focus indicators are the
Material defaults; the custom pill chips inherit the ripple and focus state from
`clickable`.

## Typography and scaling

All type is in `sp` through `PagewiseTypography`, so the system font scale
applies. The primary button now uses `heightIn(min = 48.dp)` instead of a fixed
40dp height, so its label can grow without clipping, and 48dp is also the
smallest comfortable touch target. Text fields and cards grow with their
content.

## What is not done

- A real screen-reader pass on Android (TalkBack) and in a browser has not been
  run. The labels are in place; the reading order and the announcement of the
  page canvas are unverified.
- Selection is line granular (PW-026), so a highlight covers whole lines.
- The PDF page is an image plus a text layer; there is no text alternative for
  the rendered page itself, which is inherent to a PDF reader.
- Small inline text links ("Edit", "Delete", "Export") rely on padding for their
  touch area rather than a guaranteed 48dp target.
- No high-contrast theme yet; the dark theme is the only alternative palette.
- The web client's keyboard navigation has not been checked.
