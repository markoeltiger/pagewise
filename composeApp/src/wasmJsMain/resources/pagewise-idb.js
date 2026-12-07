// Pagewise IndexedDB bridge (PW-013) and file helpers (PW-014).
// Loaded by index.html before composeApp.js; called from Kotlin/Wasm via @JsFun.
window.pagewiseIdb = (() => {
  let dbp = null;
  function open() {
    if (!dbp) {
      dbp = new Promise((resolve, reject) => {
        const req = indexedDB.open("pagewise", 2);
        req.onupgradeneeded = () => {
          const db = req.result;
          ["books", "progress", "annotations", "notes", "bookmarks",
           "collections", "links", "files", "outbox", "cursors"].forEach((n) => {
            if (!db.objectStoreNames.contains(n)) db.createObjectStore(n);
          });
        };
        req.onsuccess = () => resolve(req.result);
        req.onerror = () => reject(req.error);
      });
    }
    return dbp;
  }
  function request(r) {
    return new Promise((res, rej) => {
      r.onsuccess = () => res(r.result === undefined ? null : r.result);
      r.onerror = () => rej(r.error);
    });
  }
  return {
    async get(store, key) {
      return request((await open()).transaction(store).objectStore(store).get(key));
    },
    async getAll(store) {
      return request((await open()).transaction(store).objectStore(store).getAll());
    },
    async put(store, key, value) {
      const db = await open();
      return new Promise((res, rej) => {
        const t = db.transaction(store, "readwrite");
        t.objectStore(store).put(value, key);
        t.oncomplete = () => res(true);
        t.onerror = () => rej(t.error);
      });
    },
    async del(store, key) {
      const db = await open();
      return new Promise((res, rej) => {
        const t = db.transaction(store, "readwrite");
        t.objectStore(store).delete(key);
        t.oncomplete = () => res(true);
        t.onerror = () => rej(t.error);
      });
    },
  };
})();

window.pagewiseFiles = {
  // Opens the browser file picker, hashes the PDF with SHA-256, stores its
  // bytes in IndexedDB under the hash, and resolves with a JSON string
  // {hash, name, duplicate} or null when the picker is cancelled.
  pickAndStore() {
    return new Promise((resolve) => {
      const input = document.createElement("input");
      input.type = "file";
      input.accept = "application/pdf,.pdf";
      input.onchange = async () => {
        try {
          const file = input.files && input.files[0];
          if (!file) { resolve(null); return; }
          const buf = await file.arrayBuffer();
          const digest = await crypto.subtle.digest("SHA-256", buf);
          const hash = Array.from(new Uint8Array(digest))
            .map((b) => b.toString(16).padStart(2, "0")).join("");
          const existing = await window.pagewiseIdb.get("files", hash);
          if (!existing) await window.pagewiseIdb.put("files", hash, buf);
          resolve(JSON.stringify({
            hash,
            name: file.name.replace(/\.pdf$/i, ""),
            duplicate: !!existing,
          }));
        } catch (e) {
          resolve(null);
        }
      };
      input.click();
    });
  },
  download(name, text) {
    const blob = new Blob([text], { type: "text/markdown" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = name;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 5000);
    return true;
  },
};

// Flat globals for plain `external fun` declarations on the Kotlin/Wasm side.
window.pagewiseDeviceId = () => {
  let id = window.localStorage.getItem("pagewise_device_id");
  if (!id) {
    id = crypto.randomUUID();
    window.localStorage.setItem("pagewise_device_id", id);
  }
  return id;
};
window.pagewisePickPdf = () => window.pagewiseFiles.pickAndStore();
window.pagewiseFileBase64 = async (hash) => {
  const buf = await window.pagewiseIdb.get("files", hash);
  if (!buf) return null;
  const bytes = new Uint8Array(buf);
  let bin = "";
  for (let i = 0; i < bytes.length; i += 0x8000) {
    bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  }
  return btoa(bin);
};
window.pagewiseFilePutBase64 = async (key, b64) => {
  const bin = atob(b64);
  const buf = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) buf[i] = bin.charCodeAt(i);
  await window.pagewiseIdb.put("files", key, buf);
  return true;
};
window.pagewiseDownload = (name, text) => window.pagewiseFiles.download(name, text);
window.idbGet = (s, k) => window.pagewiseIdb.get(s, k);
window.idbGetAllRaw = (s) => window.pagewiseIdb.getAll(s);
window.idbPut = (s, k, v) => window.pagewiseIdb.put(s, k, v);
window.idbDelete = (s, k) => window.pagewiseIdb.del(s, k);
