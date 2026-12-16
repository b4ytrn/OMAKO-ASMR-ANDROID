package com.omako.asmr.ui.screens.catalog

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CatalogFilterEvent {
    data class ByVa(val vaName: String) : CatalogFilterEvent
    data class ByTagId(val tagId: Long) : CatalogFilterEvent
    data class ByCircle(val circleName: String) : CatalogFilterEvent
}

@Singleton
class CatalogFilterBus @Inject constructor() {
    private val _events = MutableSharedFlow<CatalogFilterEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun send(event: CatalogFilterEvent) {
        _events.tryEmit(event)
    }
}
