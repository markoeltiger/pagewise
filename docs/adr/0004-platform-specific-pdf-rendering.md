# ADR-0004: platform-specific-pdf-rendering

Status: Accepted (2026-12-06)

## Context
PDF rendering quality, text selection and annotation coordinates differ too much between platforms for a single shared renderer, and the TDD lists PDF rendering differences as a top product risk.

## Decision
Define a common PdfEngine/PdfDocument contract in the pdf module. Android uses PdfRenderer initially, desktop uses PDFBox or a native PDFKit adapter, web uses PDF.js. Annotations are stored in normalized page-space coordinates, never device screen coordinates.

## Alternatives considered
A single cross-platform renderer (e.g. MuPDF everywhere): consistent output, but licensing, binary size and Wasm constraints make it costly for v1.

## Consequences
Each platform gets a native-feeling reader, at the cost of three adapters behind one contract. Annotation coordinate consistency across platforms is an explicit validation gate (TDD section 16, item 3).
