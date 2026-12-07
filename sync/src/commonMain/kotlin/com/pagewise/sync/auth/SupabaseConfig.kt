package com.pagewise.sync.auth

/**
 * Supabase project configuration (PW-033).
 *
 * The publishable key is safe to ship in clients: it is only usable with
 * Row Level Security enforced, and it is not the service key.
 * JVM/desktop builds can override both values with environment variables
 * (the compose desktop launcher is a native jpackage binary, so plain env
 * vars are the config channel).
 */
data class SupabaseConfig(
    val url: String,
    val publishableKey: String,
) {
    companion object {
        const val DEFAULT_URL = "https://jsardztbdeszawuiviyu.supabase.co"
        const val DEFAULT_PUBLISHABLE_KEY = "sb_publishable_82TFJ_NOpuTiNPU1hkDYug_4jz7MzT-"

        fun default(): SupabaseConfig {
            val url = envOrNull("PAGEWISE_SUPABASE_URL") ?: DEFAULT_URL
            val key = envOrNull("PAGEWISE_SUPABASE_PUBLISHABLE_KEY") ?: DEFAULT_PUBLISHABLE_KEY
            return SupabaseConfig(url.trimEnd('/'), key)
        }
    }
}

/** Environment lookup; null on platforms without env vars (browser). */
internal expect fun envOrNull(name: String): String?
