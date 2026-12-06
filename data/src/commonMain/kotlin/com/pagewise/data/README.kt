package com.pagewise.data

/**
 * Data layer: repository implementations, database access, remote data sources,
 * DTO mapping and file metadata management (TDD section 4).
 *
 * M2 wires Room (Android/JVM) and the IndexedDB adapter (web) behind the
 * repository contracts in core (PW-013). M5 adds the Supabase remote sources.
 * Implementations are injected with Koin and replaceable in tests.
 */
internal object DataLayerMarker
