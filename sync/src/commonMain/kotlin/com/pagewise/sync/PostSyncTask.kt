package com.pagewise.sync

/**
 * Optional task run after a sync pass at app launch. Bound only on platforms
 * with local file storage (desktop/Android); absent on web, so callers must
 * treat it as optional.
 */
interface PostSyncTask {
    fun trigger()
}
