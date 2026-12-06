package com.pagewise.app.di

import org.koin.core.module.Module

/** Each platform binds its storage and import implementations (ADR-0005). */
expect val platformModule: Module
