package com.distantphoto.app.mobile.wear

import android.content.Intent
import android.util.Log
import com.distantphoto.app.mobile.MainActivity
import com.distantphoto.app.shared.RemoteCommand
import com.distantphoto.app.shared.RemoteProtocol
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class PhoneWearListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val nodeId = messageEvent.sourceNodeId
        when (messageEvent.path) {
            RemoteProtocol.PATH_WAKE -> {
                // Only launch phone camera when the user explicitly taps "Open camera" on the watch!
                Log.d(TAG, "Received explicit WAKE from watch $nodeId")
                launchCameraActivityIfNeeded()
                WearEventBus.emit(IncomingWearEvent.Wake(nodeId))
            }
            RemoteProtocol.PATH_PING -> {
                // Never auto-relaunch the phone app on background pings — only respond if UI is open
                if (WearEventBus.isUiForeground) {
                    WearEventBus.emit(IncomingWearEvent.Ping(nodeId))
                }
            }
            RemoteProtocol.PATH_STOP_STREAM -> {
                WearEventBus.emit(IncomingWearEvent.StopStream(nodeId))
            }
            RemoteProtocol.PATH_COMMAND -> {
                val cmd = RemoteCommand.fromJsonBytes(messageEvent.data)
                if (cmd != null && WearEventBus.isUiForeground) {
                    WearEventBus.emit(IncomingWearEvent.Command(nodeId, cmd))
                }
            }
        }
    }

    private fun launchCameraActivityIfNeeded() {
        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
                putExtra("from_watch", true)
            }
            startActivity(intent)
        }.onFailure { e ->
            Log.w(TAG, "Could not auto-launch MainActivity from background: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "PhoneWearListener"
    }
}
