package com.pagewise.sync

import com.pagewise.sync.storage.StorageApi

/**
 * Removes a book's stored file once its tombstone is acknowledged (PW-042).
 *
 * Kept out of the Koin module so the behaviour can be tested directly: the
 * transport calls it best effort after a delete lands, and the storage
 * reconciler is the backstop if the file survives.
 */
class BookFileCleanup(
    private val storage: StorageApi,
    private val ownerId: suspend () -> String?,
) {
    suspend fun afterTombstone(entityType: String, id: String) {
        if (entityType != "book") return
        val owner = ownerId() ?: return
        storage.delete(storage.pathFor(owner, id))
    }
}
