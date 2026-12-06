package com.pagewise.app.di

import com.pagewise.core.usecase.GetLibrary
import com.pagewise.core.usecase.ImportBook
import com.pagewise.core.usecase.UpdateReadingProgress
import org.koin.dsl.module

/**
 * Shared Koin module (PW-009, ADR-0005). Repositories come from platformModule;
 * bindings are replaceable in tests via koin-test.
 */
val appModule = module {
    single { GetLibrary(get()) }
    single { ImportBook(get()) }
    single { UpdateReadingProgress(get()) }
}
