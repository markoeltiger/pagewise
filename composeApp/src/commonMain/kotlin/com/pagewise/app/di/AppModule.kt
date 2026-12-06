package com.pagewise.app.di

import org.koin.dsl.module

/**
 * Shared Koin module (PW-009, ADR-0005).
 * Use cases and repository implementations are bound here as they land: data-module
 * repositories in M2 (PW-013), platform bindings (file pickers, PdfEngine adapters)
 * in platform modules with `single { }` overrides, replaceable in tests via
 * koin-test. Nothing is bound yet because no repository implementations exist.
 */
val appModule = module {}
