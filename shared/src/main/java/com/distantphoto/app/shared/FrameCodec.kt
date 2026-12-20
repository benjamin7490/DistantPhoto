package com.distantphoto.app.shared

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException

object FrameCodec {
    fun writeFrame(out: DataOutputStream, jpegBytes: ByteArray) {
        if (jpegBytes.isEmpty() || jpegBytes.size > RemoteProtocol.MAX_FRAME_BYTES) return
        out.writeInt(RemoteProtocol.FRAME_MAGIC)
        out.writeByte(RemoteProtocol.FRAME_TYPE_PREVIEW_JPEG.toInt())
        out.writeInt(jpegBytes.size)
        out.write(jpegBytes)
        out.flush()
    }

    /**
     * Reads the next framed JPEG packet from the Wear ChannelClient stream.
     * Returns null on clean EOF or protocol error.
     */
    fun readFrame(input: DataInputStream): ByteArray? {
        return try {
            // Sync on magic header
            var magic = input.readInt()
            while (magic != RemoteProtocol.FRAME_MAGIC) {
                val nextByte = input.readUnsignedByte()
                magic = (magic shl 8) or nextByte
            }
            val type = input.readByte()
            val length = input.readInt()
            if (length <= 0 || length > RemoteProtocol.MAX_FRAME_BYTES) {
                return null
            }
            val payload = ByteArray(length)
            input.readFully(payload)
            if (type == RemoteProtocol.FRAME_TYPE_PREVIEW_JPEG) payload else ByteArray(0)
        } catch (_: EOFException) {
            null
        }
    }
}
