package com.distantphoto.app.mobile.wear

import android.content.Context
import android.util.Log
import com.distantphoto.app.shared.CaptureEvent
import com.distantphoto.app.shared.FrameCodec
import com.distantphoto.app.shared.PreviewQuality
import com.distantphoto.app.shared.RemoteCameraState
import com.distantphoto.app.shared.RemoteProtocol
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class WatchConnectionStatus(
    val isConnected: Boolean = false,
    val watchNodeId: String? = null,
    val watchName: String = "",
    val isStreaming: Boolean = false,
    val transport: String = "",
    val fps: Int = 0,
)

class PhoneWearBridge(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val messageClient = Wearable.getMessageClient(context)
    private val channelClient = Wearable.getChannelClient(context)
    private val nodeClient = Wearable.getNodeClient(context)
    private val capabilityClient = Wearable.getCapabilityClient(context)

    private val _watchStatus = MutableStateFlow(WatchConnectionStatus())
    val watchStatus: StateFlow<WatchConnectionStatus> = _watchStatus.asStateFlow()

    // Lock-free latest-frame bus: producer pushes frames, Wi-Fi writer or BT writer consumes independently!
    private val frameBus = MutableSharedFlow<ByteArray>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val wifiConnected = AtomicBoolean(false)
    private val btConnected = AtomicBoolean(false)

    @Volatile
    private var watchWantsStream = true

    @Volatile
    private var forceReopenBt = false

    @Volatile
    private var lastBtOpenMs = 0L

    private val btAdaptiveIntervalMs = AtomicLong(68L)

    // Direct local Wi-Fi TCP server (zero BT contention, 30 fps!)
    private var wifiServerSocket: ServerSocket? = null
    private var wifiAcceptJob: Job? = null
    private var activeWifiWriterJob: Job? = null
    @Volatile
    private var activeWifiSocket: Socket? = null

    @Volatile
    var wifiHost: String = ""
        private set

    @Volatile
    var wifiPort: Int = 0
        private set

    private var producerJob: Job? = null
    private var btWriterJob: Job? = null
    private var discoveryJob: Job? = null

    @Volatile
    private var lastThumbnailBytes: ByteArray? = null

    @Volatile
    private var onFpsCallback: ((Int) -> Unit)? = null

    fun startDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                refreshWatchNode()
                delay(4000L)
            }
        }
    }

    suspend fun refreshWatchNode(): String? = withContext(Dispatchers.IO) {
        try {
            val capInfo = capabilityClient
                .getCapability(RemoteProtocol.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE)
                .await()
            val preferred = capInfo.nodes.firstOrNull { it.isNearby } ?: capInfo.nodes.firstOrNull()
            if (preferred != null) {
                _watchStatus.value = _watchStatus.value.copy(
                    isConnected = true,
                    watchNodeId = preferred.id,
                    watchName = preferred.displayName.ifBlank { "Montre Wear OS" },
                )
                return@withContext preferred.id
            }

            val nodes = nodeClient.connectedNodes.await()
            val fallback = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
            if (fallback != null) {
                _watchStatus.value = _watchStatus.value.copy(
                    isConnected = true,
                    watchNodeId = fallback.id,
                    watchName = fallback.displayName.ifBlank { "Montre Wear OS" },
                )
                return@withContext fallback.id
            }

            _watchStatus.value = WatchConnectionStatus(isConnected = false)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Watch discovery error: ${e.message}")
            null
        }
    }

    fun onWatchActive(nodeId: String, reopenChannel: Boolean = false) {
        watchWantsStream = true
        if (reopenChannel && !wifiConnected.get() && (System.currentTimeMillis() - lastBtOpenMs) > 900L) {
            forceReopenBt = true
        }
        if (_watchStatus.value.watchNodeId != nodeId || !_watchStatus.value.isConnected) {
            _watchStatus.value = _watchStatus.value.copy(
                isConnected = true,
                watchNodeId = nodeId,
                watchName = _watchStatus.value.watchName.ifBlank { "Montre Wear OS" },
            )
        }
    }

    fun onWatchPaused() {
        watchWantsStream = false
        stopStreaming()
    }

    fun sendState(state: RemoteCameraState) {
        val nodeId = _watchStatus.value.watchNodeId ?: return
        val enriched = state.copy(wifiHost = wifiHost, wifiPort = wifiPort)
        scope.launch(Dispatchers.IO) {
            runCatching {
                messageClient.sendMessage(nodeId, RemoteProtocol.PATH_STATE, enriched.toJsonBytes()).await()
            }.onFailure { e ->
                Log.w(TAG, "sendState failed: ${e.message}")
            }
        }
    }

    fun sendCaptureEvent(event: CaptureEvent) {
        val nodeId = _watchStatus.value.watchNodeId ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                messageClient.sendMessage(nodeId, RemoteProtocol.PATH_CAPTURE_EVENT, event.toJsonBytes()).await()
            }
        }
    }

    fun setAndSendThumbnail(jpegBytes: ByteArray) {
        lastThumbnailBytes = jpegBytes
        sendCachedThumbnail()
    }

    fun sendCachedThumbnail() {
        val bytes = lastThumbnailBytes ?: return
        val nodeId = _watchStatus.value.watchNodeId ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                messageClient.sendMessage(nodeId, RemoteProtocol.PATH_THUMBNAIL, bytes).await()
            }.onFailure { e ->
                Log.w(TAG, "sendThumbnail failed: ${e.message}")
            }
        }
    }

    private fun ensureWifiServerStarted(onEndpointReady: () -> Unit) {
        if (wifiServerSocket != null && wifiServerSocket?.isClosed == false && wifiAcceptJob?.isActive == true) {
            val ip = findLocalWifiIpv4()
            if (ip != wifiHost) {
                wifiHost = ip
                onEndpointReady()
            }
            return
        }

        wifiAcceptJob?.cancel()
        wifiAcceptJob = scope.launch(Dispatchers.IO) {
            try {
                // Prefer stable port 48621 so Watch can reconnect instantaneously from cache (<80ms!)
                val server = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(java.net.InetSocketAddress(PREFERRED_WIFI_PORT))
                    }
                }.getOrElse {
                    ServerSocket(0).apply { reuseAddress = true }
                }
                wifiServerSocket = server
                wifiHost = findLocalWifiIpv4()
                wifiPort = server.localPort
                Log.d(TAG, "Wi-Fi stream server listening on $wifiHost:$wifiPort")
                onEndpointReady()

                while (isActive && !server.isClosed) {
                    val client = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    startWifiClientWriter(client)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Wi-Fi server error: ${e.message}")
            } finally {
                stopWifiServer()
            }
        }
    }

    private fun startWifiClientWriter(client: Socket) {
        // Close any previous Wi-Fi client cleanly without touching BT locks
        activeWifiWriterJob?.cancel()
        runCatching { activeWifiSocket?.close() }

        activeWifiSocket = client
        wifiConnected.set(true)
        watchWantsStream = true

        activeWifiWriterJob = scope.launch(Dispatchers.IO) {
            try {
                client.tcpNoDelay = true
                client.sendBufferSize = 64 * 1024
                client.soTimeout = 5000
                val out = DataOutputStream(BufferedOutputStream(client.getOutputStream(), 32 * 1024))
                Log.d(TAG, "Watch Wi-Fi stream active from ${client.inetAddress.hostAddress}")
                _watchStatus.value = _watchStatus.value.copy(isStreaming = true, transport = "Wi-Fi")

                var framesInWindow = 0
                var windowStartMs = System.currentTimeMillis()

                frameBus.collect { jpegBytes ->
                    if (!isActive || !watchWantsStream) return@collect
                    FrameCodec.writeFrame(out, jpegBytes)
                    framesInWindow++
                    val now = System.currentTimeMillis()
                    if (now - windowStartMs >= 1000L) {
                        val fps = (framesInWindow * 1000L / (now - windowStartMs)).toInt()
                        framesInWindow = 0
                        windowStartMs = now
                        _watchStatus.value = _watchStatus.value.copy(
                            isStreaming = true,
                            transport = "Wi-Fi",
                            fps = fps,
                        )
                        onFpsCallback?.invoke(fps)
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Watch Wi-Fi writer ended: ${e.message}")
            } finally {
                runCatching { client.close() }
                if (activeWifiSocket === client) {
                    activeWifiSocket = null
                    wifiConnected.set(false)
                    if (!btConnected.get()) {
                        _watchStatus.value = _watchStatus.value.copy(isStreaming = false, transport = "", fps = 0)
                    }
                }
            }
        }
    }

    private fun findLocalWifiIpv4(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val ordered = interfaces.sortedByDescending { it.name.startsWith("wlan") || it.name.startsWith("ap") }
            for (iface in ordered) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress.orEmpty()
                    }
                }
            }
            ""
        }.getOrDefault("")
    }

    fun startStreamingLoop(
        getQuality: () -> PreviewQuality,
        captureJpegOffMain: suspend (maxDim: Int, jpegQuality: Int) -> ByteArray?,
        onWifiEndpointReady: () -> Unit,
        onFpsUpdated: (Int) -> Unit,
    ) {
        onFpsCallback = onFpsUpdated
        watchWantsStream = true
        ensureWifiServerStarted(onWifiEndpointReady)

        // 1. Independent Frame Producer (zero lock contention!)
        if (producerJob?.isActive != true) {
            producerJob = scope.launch(Dispatchers.Default) {
                while (isActive) {
                    val hasWifi = wifiConnected.get()
                    val hasBt = btConnected.get()
                    if (!watchWantsStream || (!hasWifi && !hasBt)) {
                        delay(80L)
                        continue
                    }

                    val q = getQuality()
                    val (maxDim, jpegQ, minInterval) = if (hasWifi) {
                        // Crisp, silky-smooth 30 FPS over direct Wi-Fi!
                        when (q) {
                            PreviewQuality.ECO -> Triple(280, 56, 32L)
                            PreviewQuality.BALANCED -> Triple(340, 64, 32L)
                            PreviewQuality.SHARP -> Triple(420, 74, 38L)
                        }
                    } else {
                        val interval = maxOf(1000L / q.targetFps, btAdaptiveIntervalMs.get())
                        Triple(q.maxDimension, q.jpegQuality, interval)
                    }

                    val t0 = System.currentTimeMillis()
                    val bytes = runCatching { captureJpegOffMain(maxDim, jpegQ) }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        frameBus.tryEmit(bytes)
                    }
                    val wait = minInterval - (System.currentTimeMillis() - t0)
                    if (wait > 0) delay(wait)
                }
            }
        }

        // 2. Independent Bluetooth Fallback Writer (automatically sleeps while Wi-Fi is active!)
        if (btWriterJob?.isActive != true) {
            btWriterJob = scope.launch(Dispatchers.IO) {
                var channel: ChannelClient.Channel? = null
                var btOut: DataOutputStream? = null

                fun closeBt() {
                    btConnected.set(false)
                    runCatching { btOut?.close() }
                    btOut = null
                    channel?.let { ch -> runCatching { channelClient.close(ch) } }
                    channel = null
                }

                try {
                    var framesInWindow = 0
                    var windowStartMs = System.currentTimeMillis()

                    while (isActive) {
                        if (!watchWantsStream || wifiConnected.get()) {
                            if (btOut != null) closeBt()
                            delay(250L)
                            continue
                        }

                        val nodeId = _watchStatus.value.watchNodeId ?: refreshWatchNode()
                        if (nodeId == null) {
                            if (btOut != null) closeBt()
                            delay(900L)
                            continue
                        }

                        if (forceReopenBt) {
                            forceReopenBt = false
                            closeBt()
                        }

                        if (btOut == null) {
                            val opened = withTimeoutOrNull(3000L) {
                                runCatching {
                                    val ch = channelClient.openChannel(nodeId, RemoteProtocol.CHANNEL_PREVIEW).await()
                                    val rawOut = channelClient.getOutputStream(ch).await()
                                    ch to DataOutputStream(BufferedOutputStream(rawOut, 16 * 1024))
                                }.getOrNull()
                            }
                            if (opened == null) {
                                delay(900L)
                                continue
                            }
                            channel = opened.first
                            btOut = opened.second
                            lastBtOpenMs = System.currentTimeMillis()
                            btConnected.set(true)
                            Log.d(TAG, "Opened BT fallback preview channel to watch $nodeId")
                        }

                        // Collect frames until Wi-Fi connects or channel errors
                        try {
                            frameBus.collect { jpegBytes ->
                                if (!isActive || !watchWantsStream || wifiConnected.get() || forceReopenBt) {
                                    throw BtStopSignal()
                                }
                                val out = btOut ?: throw BtStopSignal()
                                val t0 = System.currentTimeMillis()
                                FrameCodec.writeFrame(out, jpegBytes)
                                val writeMs = System.currentTimeMillis() - t0

                                val cur = btAdaptiveIntervalMs.get()
                                val next = when {
                                    writeMs > 80L -> (cur + 16L).coerceAtMost(140L)
                                    writeMs < 25L -> (cur - 4L).coerceAtLeast(52L)
                                    else -> cur
                                }
                                btAdaptiveIntervalMs.set(next)

                                framesInWindow++
                                val now = System.currentTimeMillis()
                                if (now - windowStartMs >= 1000L) {
                                    val fps = (framesInWindow * 1000L / (now - windowStartMs)).toInt()
                                    framesInWindow = 0
                                    windowStartMs = now
                                    if (!wifiConnected.get()) {
                                        _watchStatus.value = _watchStatus.value.copy(
                                            isStreaming = true,
                                            transport = "BT",
                                            fps = fps,
                                        )
                                        onFpsCallback?.invoke(fps)
                                    }
                                }
                            }
                        } catch (_: BtStopSignal) {
                            closeBt()
                        } catch (e: Exception) {
                            Log.w(TAG, "BT fallback write failed: ${e.message}")
                            closeBt()
                            delay(500L)
                        }
                    }
                } finally {
                    closeBt()
                }
            }
        }
    }

    private class BtStopSignal : Exception()

    fun stopStreaming() {
        watchWantsStream = false
        producerJob?.cancel()
        producerJob = null
        btWriterJob?.cancel()
        btWriterJob = null
        activeWifiWriterJob?.cancel()
        activeWifiWriterJob = null
        runCatching { activeWifiSocket?.close() }
        activeWifiSocket = null
        wifiConnected.set(false)
        btConnected.set(false)
        _watchStatus.value = _watchStatus.value.copy(isStreaming = false, transport = "", fps = 0)
    }

    private fun stopWifiServer() {
        runCatching { wifiServerSocket?.close() }
        wifiServerSocket = null
        wifiPort = 0
    }

    fun release() {
        discoveryJob?.cancel()
        wifiAcceptJob?.cancel()
        stopStreaming()
        stopWifiServer()
    }

    companion object {
        private const val TAG = "PhoneWearBridge"
        private const val PREFERRED_WIFI_PORT = 48621
    }
}
