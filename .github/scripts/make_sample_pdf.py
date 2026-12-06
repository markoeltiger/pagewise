"""Generate a small 3-page PDF with a text line per page (CI seed for screenshots)."""
import sys

def build(path: str) -> None:
    objects = []
    pages = []
    # object 1: catalog, 2: pages tree, 3: font; then per page: content + page objects
    n_pages = 3
    content_ids = [4 + i * 2 for i in range(n_pages)]
    page_ids = [5 + i * 2 for i in range(n_pages)]
    kids = " ".join(f"{pid} 0 R" for pid in page_ids)
    objects.append("<< /Type /Catalog /Pages 2 0 R >>")
    objects.append(f"<< /Type /Pages /Kids [{kids}] /Count {n_pages} >>")
    objects.append("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
    for i in range(n_pages):
        stream = f"BT /F1 28 Tf 72 700 Td (Pagewise CI sample - page {i + 1}) Tj ET"
        objects.append(f"<< /Length {len(stream)} >>\nstream\n{stream}\nendstream")
        objects.append(
            f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
            f"/Resources << /Font << /F1 3 0 R >> >> /Contents {content_ids[i]} 0 R >>"
        )
    # Reorder so object numbers line up: contents then page per page
    ordered = objects[:3]
    for i in range(n_pages):
        ordered.append(objects[3 + i * 2])      # content (id 4 + 2i)
        ordered.append(objects[4 + i * 2])      # page (id 5 + 2i)
    out = bytearray(b"%PDF-1.4\n")
    offsets = [0]
    for num, body in enumerate(ordered, start=1):
        offsets.append(len(out))
        out += f"{num} 0 obj\n{body}\nendobj\n".encode()
    xref_pos = len(out)
    out += f"xref\n0 {len(ordered) + 1}\n0000000000 65535 f \n".encode()
    for off in offsets[1:]:
        out += f"{off:010d} 00000 n \n".encode()
    out += (
        f"trailer\n<< /Size {len(ordered) + 1} /Root 1 0 R >>\n"
        f"startxref\n{xref_pos}\n%%EOF\n"
    ).encode()
    with open(path, "wb") as f:
        f.write(bytes(out))

if __name__ == "__main__":
    build(sys.argv[1])
