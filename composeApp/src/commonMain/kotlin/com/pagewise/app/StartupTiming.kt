package com.pagewise.app

import kotlin.time.TimeSource

/**
 * Startup measurement (PW-044). Each platform entry point calls [begin] before
 * it composes anything, and the shell reports the moments that matter on the
 * way to a usable library. The numbers land on stdout, which is where the
 * desktop launcher and the browser console both surface them.
 */
object StartupTiming {
    private var mark: TimeSource.Monotonic.ValueTimeMark? = null

    fun begin() {
        mark = TimeSource.Monotonic.markNow()
    }

    fun elapsedMs(): Long? = mark?.elapsedNow()?.inWholeMilliseconds

    fun report(step: String) {
        val ms = elapsedMs() ?: return
        println("Pagewise startup: $step at ${ms}ms")
    }
}
