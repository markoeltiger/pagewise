package com.pagewise.sync

/**
 * Per-entity conflict policies (PW-038, ADR-0006). Pure functions over
 * local/remote records; no I/O. The one rule above all: never silently
 * discard user-authored content (TDD section 10).
 */
object ConflictResolver {

    /** A versioned note record for revision-based optimistic concurrency. */
    data class NoteVersion(
        val id: String,
        val content: String,
        val revision: Long,
        val updatedAt: String,
    )

    sealed interface NoteResolution {
        /** Remote is strictly newer; apply it locally. */
        data class ApplyRemote(val note: NoteVersion) : NoteResolution

        /** Local is ahead; keep it and upload on the next outbox pass. */
        data class KeepLocal(val note: NoteVersion) : NoteResolution

        /** Identical content; nothing to do. */
        data object NoOp : NoteResolution

        /**
         * Same revision, different content: a real conflict. Both versions
         * are preserved for explicit resolution; neither is discarded.
         */
        data class Conflict(val local: NoteVersion, val remote: NoteVersion) : NoteResolution
    }

    fun resolveNote(local: NoteVersion, remote: NoteVersion): NoteResolution = when {
        local.content == remote.content -> NoteResolution.NoOp
        remote.revision > local.revision -> NoteResolution.ApplyRemote(remote)
        local.revision > remote.revision -> NoteResolution.KeepLocal(local)
        else -> NoteResolution.Conflict(local, remote)
    }

    /** One device's position in a book. */
    data class DeviceProgress(
        val bookId: String,
        val deviceId: String,
        val pageIndex: Int,
        val scrollOffset: Float,
        val updatedAt: String,
    )

    /**
     * Reading progress is per-device: records from different devices never
     * overwrite each other. The "latest position" is computed across
     * devices by timestamp, and only as a read model.
     */
    fun latestPosition(records: List<DeviceProgress>): DeviceProgress? =
        records.maxByOrNull { it.updatedAt }

    /** Merge local and remote per-device records, keyed by (book, device). */
    fun mergeProgress(
        local: List<DeviceProgress>,
        remote: List<DeviceProgress>,
    ): List<DeviceProgress> {
        val merged = LinkedHashMap<Pair<String, String>, DeviceProgress>()
        for (p in local + remote) {
            val key = p.bookId to p.deviceId
            val existing = merged[key]
            if (existing == null || p.updatedAt > existing.updatedAt) merged[key] = p
        }
        return merged.values.toList()
    }

    /**
     * Highlights are independent records: merge by id. When both sides
     * carry the same id, the newer record wins; content is never dropped
     * silently because annotations are only ever replaced by newer edits
     * of the same record.
     */
    fun <T> mergeById(
        local: List<T>,
        remote: List<T>,
        id: (T) -> String,
        updatedAt: (T) -> String,
    ): List<T> {
        val merged = LinkedHashMap<String, T>()
        for (item in local + remote) {
            val key = id(item)
            val existing = merged[key]
            if (existing == null || updatedAt(item) >= updatedAt(existing)) merged[key] = item
        }
        return merged.values.toList()
    }

    /** Collection membership: adds from both sides union; explicit removes win over adds. */
    fun mergeMembership(
        localAdds: Set<Pair<String, String>>,
        remoteAdds: Set<Pair<String, String>>,
        removes: Set<Pair<String, String>>,
    ): Set<Pair<String, String>> = (localAdds + remoteAdds) - removes
}
