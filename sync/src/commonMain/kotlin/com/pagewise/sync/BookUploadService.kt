package com.pagewise.sync

import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.storage.Sha256
import com.pagewise.sync.storage.StorageApi
import com.pagewise.sync.storage.UploadResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Reads a local book file's bytes by its platform file id. */
interface BookFileSource {
    suspend fun bytesFor(fileId: String): ByteArray?
}

/**
 * Uploads imported book files to the private books bucket (PW-035 wiring).
 * Uploads are upserts, so a retry after failure cannot duplicate; a dropped
 * upload is left for the reconciliation pass rather than failing the import.
 */
class BookUploadService(
    private val storage: StorageApi,
    private val auth: AuthApi,
    private val source: BookFileSource,
    private val scope: CoroutineScope,
) {
    /** Fire-and-forget upload after an import; never throws. */
    fun schedule(bookId: String, fileId: String, fileHash: String?) {
        scope.launch { runCatching { uploadNow(bookId, fileId, fileHash) } }
    }

    /** Upload now; null when signed out or the local file is unreadable. */
    suspend fun uploadNow(bookId: String, fileId: String, fileHash: String?): UploadResult? {
        val owner = auth.currentSession?.user?.id ?: return null
        val bytes = source.bytesFor(fileId) ?: return null
        return storage.upload(owner, bookId, bytes, fileHash ?: Sha256.hex(bytes))
    }
}
