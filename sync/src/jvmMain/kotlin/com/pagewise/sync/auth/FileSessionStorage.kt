package com.pagewise.sync.auth

import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/**
 * File-backed session persistence so sign-in survives app restarts (PW-033).
 *
 * The file holds access and refresh tokens, so it is created owner-only:
 * `rwx------` on the directory and `rw-------` on the file where the filesystem
 * supports POSIX permissions (macOS, Linux). Windows has no equivalent here and
 * inherits the user profile's ACLs.
 */
class FileSessionStorage(private val file: File) : SessionStorage {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(): AuthSession? = synchronized(this) {
        runCatching { json.decodeFromString(AuthSession.serializer(), file.readText()) }.getOrNull()
    }

    override suspend fun save(session: AuthSession?) {
        synchronized(this) {
            if (session == null) {
                file.delete()
            } else {
                file.parentFile?.let { dir ->
                    dir.mkdirs()
                    setPermissions(dir, "rwx------")
                }
                // Create the file owner-only before any token is written into it,
                // then write. The window where it exists with looser bits is closed.
                if (!file.exists()) {
                    runCatching {
                        Files.createFile(
                            file.toPath(),
                            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
                        )
                    }
                }
                file.writeText(json.encodeToString(AuthSession.serializer(), session))
                setPermissions(file, "rw-------")
            }
        }
    }

    private fun setPermissions(target: File, posix: String) {
        runCatching {
            Files.setPosixFilePermissions(target.toPath(), PosixFilePermissions.fromString(posix))
        }
    }
}
