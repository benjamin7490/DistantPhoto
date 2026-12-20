package com.distantphoto.app.mobile.wear

import com.distantphoto.app.shared.RemoteCommand
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed class IncomingWearEvent {
    data class Command(val nodeId: String, val command: RemoteCommand) : IncomingWearEvent()
    data class Ping(val nodeId: String) : IncomingWearEvent()
    data class Wake(val nodeId: String) : IncomingWearEvent()
    data class StopStream(val nodeId: String) : IncomingWearEvent()
}

object WearEventBus {
    private val _events = MutableSharedFlow<IncomingWearEvent>(extraBufferCapacity = 32)
    val events = _events.asSharedFlow()

    @Volatile
    var isUiForeground: Boolean = false

    fun emit(event: IncomingWearEvent) {
        _events.tryEmit(event)
    }
}
