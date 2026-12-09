// Pagewise PDF.js bridge (PW-021). Loaded by index.html after pdf.js and
// pagewise-idb.js. Documents are opened from PDF bytes stored in IndexedDB
// (keyed by SHA-256) and kept alive in window._pagewiseDocs until close().
// All return values crossing to Kotlin/Wasm are primitives or JSON strings.
window.pagewisePdf = (() => {
  // pdf.js loads async (it must not block app start); wait for it on first use.
  async function lib() {
    while (!window.pdfjsLib) await new Promise((r) => setTimeout(r, 50));
    if (!window._pagewisePdfWorkerSet) {
      // Vendored alongside the app: no third-party script or worker is fetched.
      window.pdfjsLib.GlobalWorkerOptions.workerSrc = "pdf.worker.min.js";
      window._pagewisePdfWorkerSet = true;
    }
    return window.pdfjsLib;
  }
  const docs = {};
  window._pagewiseDocs = docs;

  async function doc(hash) {
    if (!docs[hash]) {
      const buf = await window.pagewiseIdb.get("files", hash);
      if (!buf) return null;
      docs[hash] = await (await lib()).getDocument({ data: buf }).promise;
    }
    return docs[hash];
  }

  // Group text items into visual lines, like the desktop/Android text layer.
  function linesOf(textContent, viewport) {
    const lines = [];
    let cur = null;
    for (const item of textContent.items) {
      const x = item.transform[4];
      const y = item.transform[5];
      const h = item.height || Math.abs(item.transform[3]) || 10;
      const w = item.width || 0;
      const top = viewport.height - y - h;
      if (cur && Math.abs(cur.top - top) > h * 0.5) {
        lines.push(cur);
        cur = null;
      }
      if (!cur) {
        cur = { text: "", left: x, top: top, right: x + w, bottom: top + h };
      }
      cur.text += item.str;
      cur.left = Math.min(cur.left, x);
      cur.top = Math.min(cur.top, top);
      cur.right = Math.max(cur.right, x + w);
      cur.bottom = Math.max(cur.bottom, top + h);
    }
    if (cur) lines.push(cur);
    return lines
      .filter((l) => l.text.trim().length > 0)
      .map((l) => ({
        text: l.text.trim(),
        left: l.left / viewport.width,
        top: l.top / viewport.height,
        right: l.right / viewport.width,
        bottom: l.bottom / viewport.height,
      }));
  }

  async function resolveOutline(d, items, depth = 0, out = []) {
    for (const it of items || []) {
      let pageIndex = 0;
      try {
        const dest = typeof it.dest === "string" ? await d.getDestination(it.dest) : it.dest;
        if (dest && dest[0]) pageIndex = await d.getPageIndex(dest[0]);
      } catch (e) { /* keep 0 */ }
      out.push({ title: it.title || "", pageIndex, depth });
      await resolveOutline(d, it.items, depth + 1, out);
    }
    return out;
  }

  return {
    // Returns page count, or -1 when the bytes are missing or unreadable.
    async open(hash) {
      try {
        const d = await doc(hash);
        return d ? d.numPages : -1;
      } catch (e) {
        return -1;
      }
    },
    async pageSize(hash, pageIndex) {
      const page = await docs[hash].getPage(pageIndex + 1);
      const vp = page.getViewport({ scale: 1 });
      return JSON.stringify({ width: vp.width, height: vp.height });
    },
    // Renders to an offscreen canvas and returns a PNG data URL.
    async renderPagePng(hash, pageIndex, scale) {
      const page = await docs[hash].getPage(pageIndex + 1);
      const vp = page.getViewport({ scale });
      const canvas = document.createElement("canvas");
      canvas.width = Math.floor(vp.width);
      canvas.height = Math.floor(vp.height);
      await page.render({ canvasContext: canvas.getContext("2d"), viewport: vp }).promise;
      return canvas.toDataURL("image/png");
    },
    async extractText(hash, pageIndex) {
      const page = await docs[hash].getPage(pageIndex + 1);
      const tc = await page.getTextContent();
      return tc.items.map((i) => i.str).join(" ");
    },
    async textSpans(hash, pageIndex) {
      const page = await docs[hash].getPage(pageIndex + 1);
      const vp = page.getViewport({ scale: 1 });
      const tc = await page.getTextContent();
      return JSON.stringify(linesOf(tc, vp));
    },
    async outline(hash) {
      const d = docs[hash];
      const items = await d.getOutline();
      return JSON.stringify(await resolveOutline(d, items));
    },
    close(hash) {
      const d = docs[hash];
      if (d) {
        d.destroy();
        delete docs[hash];
      }
    },
  };
})();

window.pwPdfOpen = (h) => window.pagewisePdf.open(h);
window.pwPdfPageSize = (h, i) => window.pagewisePdf.pageSize(h, i);
window.pwPdfRender = (h, i, scale) => window.pagewisePdf.renderPagePng(h, i, scale);
window.pwPdfText = (h, i) => window.pagewisePdf.extractText(h, i);
window.pwPdfSpans = (h, i) => window.pagewisePdf.textSpans(h, i);
window.pwPdfOutline = (h) => window.pagewisePdf.outline(h);
window.pwPdfClose = (h) => window.pagewisePdf.close(h);
