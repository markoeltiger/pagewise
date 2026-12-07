package com.pagewise.sync.auth

internal actual fun envOrNull(name: String): String? = System.getenv(name)
