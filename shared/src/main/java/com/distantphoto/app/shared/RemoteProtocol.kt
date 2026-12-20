package com.distantphoto.app.shared

object RemoteProtocol {
    const val CAPABILITY_PHONE = "distant_photo_phone"
    const val CAPABILITY_WATCH = "distant_photo_watch"

    const val PATH_COMMAND = "/distant_photo/cmd"
    const val PATH_STATE = "/distant_photo/state"
    const val PATH_WAKE = "/distant_photo/wake"
    const val PATH_PING = "/distant_photo/ping"
    const val PATH_STOP_STREAM = "/distant_photo/stop_stream"
    const val PATH_CAPTURE_EVENT = "/distant_photo/capture_event"
    const val PATH_THUMBNAIL = "/distant_photo/thumbnail"

    const val CHANNEL_PREVIEW = "/distant_photo/preview_stream"

    const val FRAME_MAGIC = 0x44504652 // "DPFR"
    const val FRAME_TYPE_PREVIEW_JPEG: Byte = 1
    const val MAX_FRAME_BYTES = 512 * 1024
}
