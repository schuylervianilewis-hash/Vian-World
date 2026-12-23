package com.example.feature.pwa

import android.content.Context
import android.util.Base64
import android.webkit.JavascriptInterface
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Portable, origin-scoped snapshot of persistent Web Storage used by an Offline PWA.
 *
 * Chromium's WebView profile is shared by this app process. The legacy pwa_data/{id}
 * directory is not a complete Chromium profile. Capture therefore runs inside the
 * PWA's own https://pwa-{id}.local origin and exports only web-exposed persistent stores.
 */
object PwaSiteDataSnapshot {
    const val MAX_BYTES = 32L * 1024L * 1024L
    const val CHUNK_BYTES = 24 * 1024
    const val CAPTURE_PAGE_PATH = "/__vian_capture__"
    const val RESTORE_PAGE_PATH = "/__vian_restore__"

    fun capturePageUrl(virtualHost: String): String = pageUrl(virtualHost, CAPTURE_PAGE_PATH)
    fun restorePageUrl(virtualHost: String): String = pageUrl(virtualHost, RESTORE_PAGE_PATH)

    private fun pageUrl(virtualHost: String, path: String): String {
        require(virtualHost.matches(Regex("^pwa-[A-Za-z0-9_-]{1,64}\\.local$"))) {
            "Invalid PWA backup virtual host"
        }
        require(path == CAPTURE_PAGE_PATH || path == RESTORE_PAGE_PATH) { "Invalid PWA backup page path" }
        return "https://$virtualHost$path"
    }

    fun captureFile(context: Context, pwaId: String): File =
        File(File(context.filesDir, "pwa_backup_staging"), safeId(pwaId) + ".site-data.json")

    fun pendingFile(context: Context, pwaId: String): File =
        File(File(context.filesDir, "pwa_restore_pending"), safeId(pwaId) + ".site-data.json")

    fun rollbackFile(context: Context, pwaId: String): File =
        File(File(context.filesDir, "pwa_restore_pending"), safeId(pwaId) + ".rollback.json")

    fun failedFile(context: Context, pwaId: String): File =
        File(File(context.filesDir, "pwa_restore_failed"), safeId(pwaId) + ".site-data.json")

    fun safeId(id: String): String {
        require(id.matches(Regex("^[A-Za-z0-9_-]{1,64}$"))) { "Invalid PWA identifier" }
        return id
    }

    fun blankPageHtml(): String =
        "<!doctype html><html><head><meta charset=\"utf-8\"></head><body></body></html>"

    fun captureScript(): String = CAPTURE_SCRIPT

    fun restoreScript(): String = RESTORE_SCRIPT


    class Bridge(
        private val outputFile: File,
        sourceFile: File? = null,
        private val onCaptureComplete: (Boolean, String) -> Unit,
        private val onRestoreComplete: (Boolean, String) -> Unit
    ) {
        @Volatile private var source: File? = sourceFile
        private var output: FileOutputStream? = null
        private var sourceReader: RandomAccessFile? = null
        private var expectedChunks = -1
        private var nextChunk = 0
        private var totalBytes = 0L
        private var captureFailure: String? = null

        @JavascriptInterface
        @Synchronized
        fun beginCapture(chunkCount: Int) {
            closeOutput()
            require(chunkCount in 0..4096) { "Invalid site-data chunk count" }
            outputFile.parentFile?.mkdirs()
            outputFile.delete()
            output = FileOutputStream(outputFile, false)
            expectedChunks = chunkCount
            nextChunk = 0
            totalBytes = 0L
            captureFailure = null
        }

        @JavascriptInterface
        @Synchronized
        fun appendCapture(index: Int, encodedChunk: String) {
            try {
                check(output != null) { "Site-data capture was not started" }
                check(captureFailure == null) { captureFailure ?: "Capture failed" }
                require(index == nextChunk) { "Site-data chunks arrived out of order" }
                val bytes = Base64.decode(encodedChunk, Base64.NO_WRAP)
                totalBytes += bytes.size
                require(totalBytes <= MAX_BYTES) { "PWA site data exceeds the 32 MiB per-app backup limit" }
                output?.write(bytes)
                nextChunk++
            } catch (failure: Throwable) {
                captureFailure = failure.message ?: failure.javaClass.simpleName
            }
        }

        @JavascriptInterface
        @Synchronized
        fun finishCapture(success: Boolean, message: String) {
            closeOutput()
            val failure = captureFailure
            val valid = success && failure == null && expectedChunks == nextChunk &&
                outputFile.isFile && outputFile.length() in 1..MAX_BYTES
            if (!valid) outputFile.delete()
            onCaptureComplete(
                valid,
                when {
                    valid -> ""
                    failure != null -> failure
                    !success -> message.ifBlank { "PWA site-data capture failed" }
                    expectedChunks != nextChunk -> "PWA site-data snapshot was incomplete"
                    else -> "PWA site-data snapshot is invalid"
                }
            )
        }

        @JavascriptInterface
        @Synchronized
        fun getChunk(index: Int): String {
            if (index < 0) return ""
            val file = source ?: return ""
            if (!file.isFile || file.length() > MAX_BYTES) return ""
            return try {
                val input = sourceReader ?: RandomAccessFile(file, "r").also { sourceReader = it }
                val offset = index.toLong() * CHUNK_BYTES
                if (offset >= input.length()) return ""
                input.seek(offset)
                val remaining = (input.length() - offset).coerceAtMost(CHUNK_BYTES.toLong()).toInt()
                val bytes = ByteArray(remaining)
                input.readFully(bytes)
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } catch (_: Throwable) {
                ""
            }
        }

        @JavascriptInterface
        @Synchronized
        fun finishRestore(success: Boolean, message: String) {
            onRestoreComplete(success, message)
        }

        @Synchronized
        fun setSourceFile(file: File?) {
            try { sourceReader?.close() } catch (_: Throwable) {}
            sourceReader = null
            source = file
        }

        @Synchronized
        fun close() {
            closeOutput()
            try { sourceReader?.close() } catch (_: Throwable) {}
            sourceReader = null
        }

        private fun closeOutput() {
            try {
                output?.flush()
                output?.fd?.sync()
            } catch (_: Throwable) {
            }
            try {
                output?.close()
            } catch (_: Throwable) {
            }
            output = null
        }
    }

    private val CAPTURE_SCRIPT = """
        (async function () {
          const bridge = window.VianPwaBackupBridge;
          const fail = function (error) {
            try { bridge.finishCapture(false, String(error && error.message ? error.message : error)); } catch (_) {}
          };
          try {
            if (!bridge) throw new Error("PWA backup bridge is unavailable");
            if (!window.localStorage || !window.indexedDB ||
                typeof indexedDB.databases !== "function" || !window.caches ||
                !navigator.serviceWorker || !navigator.serviceWorker.getRegistrations) {
              throw new Error("This WebView cannot expose all required persistent PWA storage APIs; backup stopped rather than creating an incomplete snapshot");
            }
            const active = new WeakSet();
            const bytesToBase64 = function (buffer) {
              const bytes = new Uint8Array(buffer);
              let binary = "";
              for (let offset = 0; offset < bytes.length; offset += 0x6000) {
                binary += String.fromCharCode.apply(null, bytes.subarray(offset, Math.min(offset + 0x6000, bytes.length)));
              }
              return btoa(binary);
            };
            const encode = async function (value) {
              if (value === null || typeof value === "string" || typeof value === "boolean") return value;
              if (typeof value === "number") {
                if (Number.isNaN(value)) return {__vianType:"Number", value:"NaN"};
                if (value === Infinity) return {__vianType:"Number", value:"Infinity"};
                if (value === -Infinity) return {__vianType:"Number", value:"-Infinity"};
                return value;
              }
              if (typeof value === "undefined") return {__vianType:"Undefined"};
              if (typeof value === "bigint") return {__vianType:"BigInt", value:value.toString()};
              if (typeof value === "function" || typeof value === "symbol") {
                throw new Error("PWA data contains a value that cannot be exported safely");
              }
              if (active.has(value)) throw new Error("PWA data contains a cyclic object that cannot be exported safely");
              active.add(value);
              let result;
              if (value instanceof Date) {
                result = {__vianType:"Date", value:value.toISOString()};
              } else if (typeof File !== "undefined" && value instanceof File) {
                result = {__vianType:"File", name:value.name, lastModified:value.lastModified, mime:value.type, data:bytesToBase64(await value.arrayBuffer())};
              } else if (value instanceof Blob) {
                result = {__vianType:"Blob", mime:value.type, data:bytesToBase64(await value.arrayBuffer())};
              } else if (value instanceof ArrayBuffer) {
                result = {__vianType:"ArrayBuffer", data:bytesToBase64(value)};
              } else if (ArrayBuffer.isView(value)) {
                result = {__vianType:"TypedArray", name:value.constructor.name, data:bytesToBase64(value.buffer.slice(value.byteOffset, value.byteOffset + value.byteLength))};
              } else if (value instanceof Map) {
                const entries = [];
                for (const pair of value.entries()) entries.push([await encode(pair[0]), await encode(pair[1])]);
                result = {__vianType:"Map", entries:entries};
              } else if (value instanceof Set) {
                const entries = [];
                for (const item of value.values()) entries.push(await encode(item));
                result = {__vianType:"Set", entries:entries};
              } else if (value instanceof RegExp) {
                result = {__vianType:"RegExp", source:value.source, flags:value.flags};
              } else if (value instanceof Error) {
                result = {__vianType:"Error", name:value.name, message:value.message, stack:value.stack || ""};
              } else if (Array.isArray(value)) {
                const items = [];
                for (const item of value) items.push(await encode(item));
                result = {__vianType:"Array", items:items};
              } else {
                const prototype = Object.getPrototypeOf(value);
                if (prototype !== Object.prototype && prototype !== null) {
                  throw new Error("PWA data contains unsupported object type: " + Object.prototype.toString.call(value));
                }
                const fields = Object.create(null);
                for (const key of Object.keys(value)) fields[key] = await encode(value[key]);
                result = {__vianType:"Object", fields:fields};
              }
              active.delete(value);
              return result;
            };
            const openDatabase = function (name) {
              return new Promise(function (resolve, reject) {
                const request = indexedDB.open(name);
                request.onsuccess = function () { resolve(request.result); };
                request.onerror = function () { reject(request.error || new Error("Unable to open IndexedDB " + name)); };
                request.onblocked = function () { reject(new Error("IndexedDB database is blocked: " + name)); };
              });
            };
            const exportDatabase = async function (info) {
              const db = await openDatabase(info.name);
              try {
                const stores = [];
                for (const storeName of Array.from(db.objectStoreNames)) {
                  const tx = db.transaction(storeName, "readonly");
                  const store = tx.objectStore(storeName);
                  const indexes = Array.from(store.indexNames).map(function (name) {
                    const index = store.index(name);
                    return {name:index.name, keyPath:index.keyPath, unique:index.unique, multiEntry:index.multiEntry};
                  });
                  const transactionDone = new Promise(function (resolve, reject) {
                    tx.oncomplete = resolve;
                    tx.onerror = function () { reject(tx.error || new Error("IndexedDB read transaction failed")); };
                    tx.onabort = function () { reject(tx.error || new Error("IndexedDB read transaction aborted")); };
                  });
                  const rawRecords = await new Promise(function (resolve, reject) {
                    const rows = [];
                    const request = store.openCursor();
                    request.onerror = function () { reject(request.error || new Error("IndexedDB cursor failed")); };
                    request.onsuccess = function () {
                      const cursor = request.result;
                      if (!cursor) { resolve(rows); return; }
                      rows.push({key:cursor.key, value:cursor.value});
                      cursor.continue();
                    };
                  });
                  await transactionDone;
                  const records = [];
                  for (const row of rawRecords) records.push({key:await encode(row.key), value:await encode(row.value)});
                  stores.push({name:store.name, keyPath:store.keyPath, autoIncrement:store.autoIncrement, indexes:indexes, records:records});
                }
                return {name:db.name, version:db.version, stores:stores};
              } finally {
                db.close();
              }
            };
            const local = [];
            for (let i = 0; i < localStorage.length; i++) {
              const key = localStorage.key(i);
              local.push([key, localStorage.getItem(key)]);
            }
            const dbInfos = await indexedDB.databases();
            const databases = [];
            for (const info of dbInfos) if (info && info.name) databases.push(await exportDatabase(info));
            const cacheEntries = [];
            if (window.caches && typeof caches.keys === "function") {
              for (const cacheName of await caches.keys()) {
                const cache = await caches.open(cacheName);
                const rows = [];
                for (const request of await cache.keys()) {
                  const response = await cache.match(request);
                  if (!response) continue;
                  if (response.type === "opaque" || response.status === 0) {
                    throw new Error("PWA Cache Storage contains an opaque response that cannot be restored portably");
                  }
                  if (response.status === 206) {
                    throw new Error("PWA Cache Storage contains a partial response that cannot be restored safely");
                  }
                  rows.push({
                    url:request.url,
                    requestHeaders:Array.from(request.headers.entries()),
                    status:response.status,
                    statusText:response.statusText,
                    headers:Array.from(response.headers.entries()).filter(function (pair) {
                      return pair[0].toLowerCase() !== "content-encoding" && pair[0].toLowerCase() !== "content-length";
                    }),
                    body:[204, 205, 304].includes(response.status) ? null : bytesToBase64(await response.arrayBuffer())
                  });
                }
                cacheEntries.push({name:cacheName, entries:rows});
              }
            }
            const serviceWorkers = [];
            if (navigator.serviceWorker && navigator.serviceWorker.getRegistrations) {
              for (const registration of await navigator.serviceWorker.getRegistrations()) {
                const worker = registration.active || registration.waiting || registration.installing;
                if (worker && worker.scriptURL && new URL(worker.scriptURL).origin === location.origin) {
                  serviceWorkers.push({scope:registration.scope, scriptURL:worker.scriptURL});
                }
              }
            }
            const snapshot = {
              schemaVersion:1,
              origin:location.origin,
              capturedAt:Date.now(),
              localStorage:local,
              databases:databases,
              caches:cacheEntries,
              serviceWorkers:serviceWorkers
            };
            const text = JSON.stringify(snapshot);
            const bytes = new TextEncoder().encode(text);
            if (bytes.byteLength > 33554432) throw new Error("PWA site data exceeds the 32 MiB per-app backup limit");
            const chunkSize = 24576;
            const count = Math.ceil(bytes.byteLength / chunkSize);
            bridge.beginCapture(count);
            for (let offset = 0, index = 0; offset < bytes.byteLength; offset += chunkSize, index++) {
              bridge.appendCapture(index, bytesToBase64(bytes.subarray(offset, Math.min(offset + chunkSize, bytes.byteLength))));
            }
            bridge.finishCapture(true, "");
          } catch (error) {
            fail(error);
          }
        })();
    """.trimIndent()

    private val RESTORE_SCRIPT = """
        (async function () {
          const bridge = window.VianPwaBackupBridge;
          const finish = function (ok, message) {
            try { bridge.finishRestore(ok, message || ""); } catch (_) {}
          };
          try {
            if (!bridge) throw new Error("PWA restore bridge is unavailable");
            if (!window.localStorage || !window.indexedDB ||
                typeof indexedDB.databases !== "function" || !window.caches ||
                !navigator.serviceWorker || !navigator.serviceWorker.getRegistrations) {
              throw new Error("This WebView cannot restore all required persistent PWA storage APIs");
            }
            let encoded = "";
            for (let index = 0; index < 4096; index++) {
              const part = bridge.getChunk(index);
              if (!part) break;
              encoded += part;
            }
            if (!encoded) throw new Error("PWA site-data snapshot is empty");
            const binary = atob(encoded);
            const bytes = new Uint8Array(binary.length);
            for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
            const snapshot = JSON.parse(new TextDecoder().decode(bytes));
            if (snapshot.schemaVersion !== 1) throw new Error("Unsupported PWA site-data snapshot version");
            if (snapshot.origin !== location.origin) throw new Error("PWA site-data origin does not match this installed PWA");
            const decode = function (value) {
              if (value === null || typeof value !== "object" || !value.__vianType) return value;
              switch (value.__vianType) {
                case "Undefined": return undefined;
                case "BigInt": return BigInt(value.value);
                case "Number": return value.value === "NaN" ? NaN : (value.value === "Infinity" ? Infinity : -Infinity);
                case "Date": return new Date(value.value);
                case "ArrayBuffer": {
                  const raw = atob(value.data);
                  const out = new Uint8Array(raw.length);
                  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
                  return out.buffer;
                }
                case "TypedArray": {
                  const raw = atob(value.data);
                  const out = new Uint8Array(raw.length);
                  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
                  const ctor = window[value.name];
                  if (typeof ctor !== "function") throw new Error("Unsupported typed array: " + value.name);
                  return value.name === "DataView" ? new DataView(out.buffer) : new ctor(out.buffer);
                }
                case "Blob": {
                  const raw = atob(value.data);
                  const out = new Uint8Array(raw.length);
                  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
                  return new Blob([out], {type:value.mime || ""});
                }
                case "File": {
                  const raw = atob(value.data);
                  const out = new Uint8Array(raw.length);
                  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
                  return new File([out], value.name, {type:value.mime || "", lastModified:value.lastModified || 0});
                }
                case "RegExp": return new RegExp(value.source, value.flags);
                case "Map": return new Map(value.entries.map(function (pair) { return [decode(pair[0]), decode(pair[1])]; }));
                case "Set": return new Set(value.entries.map(decode));
                case "Error": {
                  const error = new Error(value.message);
                  error.name = value.name || "Error";
                  error.stack = value.stack || error.stack;
                  return error;
                }
                case "Array": return value.items.map(decode);
                case "Object": {
                  const out = Object.create(null);
                  for (const key of Object.keys(value.fields)) out[key] = decode(value.fields[key]);
                  return out;
                }
                default: throw new Error("Unknown PWA data value type: " + value.__vianType);
              }
            };
            if (navigator.serviceWorker && navigator.serviceWorker.getRegistrations) {
              const registrations = await navigator.serviceWorker.getRegistrations();
              for (const registration of registrations) await registration.unregister();
            }
            localStorage.clear();
            for (const pair of snapshot.localStorage || []) localStorage.setItem(pair[0], pair[1]);
            const deleteDatabase = function (name) {
              return new Promise(function (resolve, reject) {
                const request = indexedDB.deleteDatabase(name);
                request.onsuccess = resolve;
                request.onerror = function () { reject(request.error || new Error("Unable to clear IndexedDB " + name)); };
                request.onblocked = function () { reject(new Error("IndexedDB is still open and cannot be replaced: " + name)); };
              });
            };
            for (const database of snapshot.databases || []) {
              await deleteDatabase(database.name);
              const version = Math.max(1, Number(database.version) || 1);
              const request = indexedDB.open(database.name, version);
              request.onupgradeneeded = function () {
                const db = request.result;
                for (const storeInfo of database.stores || []) {
                  const options = {autoIncrement:!!storeInfo.autoIncrement};
                  if (storeInfo.keyPath !== null && storeInfo.keyPath !== undefined) options.keyPath = storeInfo.keyPath;
                  const store = db.createObjectStore(storeInfo.name, options);
                  for (const indexInfo of storeInfo.indexes || []) {
                    store.createIndex(indexInfo.name, indexInfo.keyPath, {
                      unique:!!indexInfo.unique,
                      multiEntry:!!indexInfo.multiEntry
                    });
                  }
                }
              };
              const db = await new Promise(function (resolve, reject) {
                request.onsuccess = function () { resolve(request.result); };
                request.onerror = function () { reject(request.error || new Error("Unable to recreate IndexedDB " + database.name)); };
                request.onblocked = function () { reject(new Error("IndexedDB restore was blocked: " + database.name)); };
              });
              try {
                for (const storeInfo of database.stores || []) {
                  const tx = db.transaction(storeInfo.name, "readwrite");
                  const store = tx.objectStore(storeInfo.name);
                  for (const record of storeInfo.records || []) {
                    const value = decode(record.value);
                    if (store.keyPath === null) store.put(value, decode(record.key));
                    else store.put(value);
                  }
                  await new Promise(function (resolve, reject) {
                    tx.oncomplete = resolve;
                    tx.onerror = function () { reject(tx.error || new Error("IndexedDB restore transaction failed")); };
                    tx.onabort = function () { reject(tx.error || new Error("IndexedDB restore transaction aborted")); };
                  });
                }
              } finally {
                db.close();
              }
            }
            if (window.caches && typeof caches.keys === "function") {
              for (const name of await caches.keys()) await caches.delete(name);
              for (const cacheInfo of snapshot.caches || []) {
                const cache = await caches.open(cacheInfo.name);
                for (const entry of cacheInfo.entries || []) {
                  let body = null;
                  if (entry.body !== null) {
                    const raw = atob(entry.body || "");
                    body = new Uint8Array(raw.length);
                    for (let i = 0; i < raw.length; i++) body[i] = raw.charCodeAt(i);
                  }
                  const request = new Request(entry.url, {method:"GET", headers:entry.requestHeaders || []});
                  const response = new Response(body, {
                    status:entry.status,
                    statusText:entry.statusText || "",
                    headers:entry.headers || []
                  });
                  await cache.put(request, response);
                }
              }
            }
            if (navigator.serviceWorker && navigator.serviceWorker.register) {
              for (const worker of snapshot.serviceWorkers || []) {
                const script = new URL(worker.scriptURL);
                const scope = new URL(worker.scope);
                if (script.origin !== location.origin || scope.origin !== location.origin) {
                  throw new Error("Refusing to restore a service worker outside this PWA origin");
                }
                await navigator.serviceWorker.register(script.href, {scope:scope.pathname});
              }
            }
            finish(true, "");
          } catch (error) {
            finish(false, String(error && error.message ? error.message : error));
          }
        })();
    """.trimIndent()
}
