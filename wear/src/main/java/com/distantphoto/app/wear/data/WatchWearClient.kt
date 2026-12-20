package com.distantphoto.app.wear.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.distantphoto.app.shared.CaptureEvent
import com.distantphoto.app.shared.FrameCodec
import com.distantphoto.app.shared.RemoteCameraState
import com.distantphoto.app.shared.RemoteCommand
import com.distantphoto.app.shared.RemoteProtocol
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket

data class PreviewFrame(
    val imageBitmap: ImageBitmap,
    val frameId: Long,
)

data class PhoneLinkStatus(
    val phoneConnected: Boolean = false,
    val phoneNodeId: String? = null,
    val phoneName: String = "Fairphone 6",
    val isConnecting: Boolean = true,
    val isReceivingStream: Boolean = false,
    val viaWifi: Boolean = false,
)

class WatchWearClient(
    private val context: Context,
    private val scope: CoroutineScope,
) : MessageClient.OnMessageReceivedListener {

    private val prefs = context.getSharedPreferences("distant_photo_watch", Context.MODE_PRIVATE)
    private val messageClient = Wearable.getMessageClient(context)
    private val channelClient = Wearable.getChannelClient(context)
    private val nodeClient = Wearable.getNodeClient(context)
    private val capabilityClient = Wearable.getCapabilityClient(context)
    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)

    private val _linkStatus = MutableStateFlow(
        PhoneLinkStatus(
            phoneNodeId = prefs.getString(KEY_NODE_ID, null),
            phoneName = prefs.getString(KEY_PHONE_NAME, "Fairphone 6") ?: "Fairphone 6",
            isConnecting = true,
        )
    )
    val linkStatus: StateFlow<PhoneLinkStatus> = _linkStatus.asStateFlow()

    private val _cameraState = MutableStateFlow(RemoteCameraState())
    val cameraState: StateFlow<RemoteCameraState> = _cameraState.asStateFlow()

    private val _previewFrame = MutableStateFlow<PreviewFrame?>(null)
    val previewFrame: StateFlow<PreviewFrame?> = _previewFrame.asStateFlow()

    private val _lastThumbnail = MutableStateFlow<Bitmap?>(null)
    val lastThumbnail: StateFlow<Bitmap?> = _lastThumbnail.asStateFlow()

    private val _captureEvents = MutableSharedFlow<CaptureEvent>(extraBufferCapacity = 16)
    val captureEvents: SharedFlow<CaptureEvent> = _captureEvents.asSharedFlow()

    // Zero-GC double-buffered inBitmap decoder pool
    private val decodeLock = Any()
    private val bitmapSlots = arrayOfNulls<Bitmap>(2)
    private val imageSlots = arrayOfNulls<ImageBitmap>(2)
    private var slotIndex = 0
    private var frameCounter = 0L

    private var btReaderJob: Job? = null
    private var wifiReaderJob: Job? = null
    private var heartbeatJob: Job? = null
    private var activeBtChannel: ChannelClient.Channel? = null

    @Volatile
    private var activeWifiSocket: Socket? = null
    @Volatile
    private var connectedWifiEndpoint: String = ""
    @Volatile
    private var lastFrameReceivedMs: Long = 0L
    @Volatile
    private var lastStateReceivedMs: Long = 0L
    @Volatile
    private var isWifiReceiving: Boolean = false
    @Volatile
    private var activeWifiNetwork: Network? = null
    private var wifiNetworkCallbackRegistered = false

    private val wifiNetworkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Log.d(TAG, "Watch Wi-Fi network active")
            activeWifiNetwork = network
            val host = _cameraState.value.wifiHost.ifBlank { prefs.getString(KEY_WIFI_HOST, "") ?: "" }
            val port = _cameraState.value.wifiPort.takeIf { it > 0 } ?: prefs.getInt(KEY_WIFI_PORT, 0)
            if (!isWifiReceiving && host.isNotBlank() && port > 0) {
                maybeConnectWifi(host, port)
            }
        }

        override fun onLost(network: Network) {
            if (activeWifiNetwork == network) {
                activeWifiNetwork = null
                stopWifiReader()
            }
        }
    }

    private val channelCallback = object : ChannelClient.ChannelCallback() {
        override fun onChannelOpened(channel: ChannelClient.Channel) {
            if (channel.path == RemoteProtocol.CHANNEL_PREVIEW) {
                Log.d(TAG, "BT preview channel opened from ${channel.nodeId}")
                startReadingBtChannel(channel)
            }
        }

        override fun onChannelClosed(
            channel: ChannelClient.Channel,
            closeReason: Int,
            appSpecificErrorCode: Int,
        ) {
            if (channel.path == RemoteProtocol.CHANNEL_PREVIEW) {
                if (activeBtChannel == channel && !isWifiReceiving) {
                    _linkStatus.value = _linkStatus.value.copy(isReceivingStream = false, viaWifi = false)
                }
            }
        }
    }

    fun start() {
        messageClient.addListener(this)
        channelClient.registerChannelCallback(channelCallback)
        requestHighBandwidthWifi()

        val startMs = System.currentTimeMillis()
        _linkStatus.value = _linkStatus.value.copy(isConnecting = true)

        // 1. Instant zero-delay Wi-Fi reconnect attempt using cached Fairphone endpoint (<80ms!)
        val cachedHost = prefs.getString(KEY_WIFI_HOST, "") ?: ""
        val cachedPort = prefs.getInt(KEY_WIFI_PORT, 0)
        if (cachedHost.isNotBlank() && cachedPort > 0) {
            maybeConnectWifi(cachedHost, cachedPort)
        }

        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            // 2. Instant zero-delay PING to cached node (don't block waiting for capability discovery!)
            val cachedNode = prefs.getString(KEY_NODE_ID, null)
            if (cachedNode != null) {
                sendRaw(cachedNode, RemoteProtocol.PATH_PING, ByteArray(0))
            }

            // 3. Discover live node in parallel
            val discoveredNode = discoverPhoneNode() ?: cachedNode
            if (discoveredNode != null && discoveredNode != cachedNode) {
                sendRaw(discoveredNode, RemoteProtocol.PATH_PING, ByteArray(0))
            }

            // Never auto-wake the phone app in background: if the phone app is closed,
            // the watch displays the clean "Open camera" button so the user decides when to open it.

            while (isActive) {
                val now = System.currentTimeMillis()
                val receiving = (now - lastFrameReceivedMs) < 2500L
                val recentState = (now - lastStateReceivedMs) < 4000L
                val stillConnecting = !receiving && ((now - startMs) < 2200L || recentState)

                val cur = _linkStatus.value
                if (cur.isReceivingStream != receiving || cur.isConnecting != stillConnecting || cur.viaWifi != (receiving && isWifiReceiving)) {
                    _linkStatus.value = cur.copy(
                        isReceivingStream = receiving,
                        isConnecting = stillConnecting,
                        viaWifi = receiving && isWifiReceiving,
                    )
                }

                if (!receiving && _cameraState.value.cameraReady) {
                    _cameraState.value = _cameraState.value.copy(cameraReady = false)
                }

                // Keep trying direct Wi-Fi if advertised
                val st = _cameraState.value
                val host = st.wifiHost.ifBlank { prefs.getString(KEY_WIFI_HOST, "") ?: "" }
                val port = st.wifiPort.takeIf { it > 0 } ?: prefs.getInt(KEY_WIFI_PORT, 0)
                if (!isWifiReceiving && host.isNotBlank() && port > 0) {
                    maybeConnectWifi(host, port)
                }

                val currentId = _linkStatus.value.phoneNodeId ?: discoverPhoneNode()
                if (currentId != null && !receiving) {
                    sendRaw(currentId, RemoteProtocol.PATH_PING, ByteArray(0))
                }
                delay(1800L)
            }
        }
    }

    fun stop() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        val nodeId = _linkStatus.value.phoneNodeId
        if (nodeId != null) {
            scope.launch(Dispatchers.IO) {
                sendRaw(nodeId, RemoteProtocol.PATH_STOP_STREAM, ByteArray(0))
            }
        }
        stopWifiReader()
        releaseHighBandwidthWifi()
        stopReadingBtChannel()
        messageClient.removeListener(this)
        channelClient.unregisterChannelCallback(channelCallback)
    }

    fun wakePhone() {
        _linkStatus.value = _linkStatus.value.copy(isConnecting = true)
        scope.launch(Dispatchers.IO) {
            val nodeId = _linkStatus.value.phoneNodeId ?: discoverPhoneNode() ?: return@launch
            sendRaw(nodeId, RemoteProtocol.PATH_WAKE, ByteArray(0))
            delay(300L)
            sendRaw(nodeId, RemoteProtocol.PATH_PING, ByteArray(0))
        }
    }

    fun sendCommand(command: RemoteCommand) {
        scope.launch(Dispatchers.IO) {
            val nodeId = _linkStatus.value.phoneNodeId ?: discoverPhoneNode() ?: return@launch
            sendRaw(nodeId, RemoteProtocol.PATH_COMMAND, command.toJsonBytes())
        }
    }

    private fun requestHighBandwidthWifi() {
        if (wifiNetworkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.requestNetwork(req, wifiNetworkCallback)
            wifiNetworkCallbackRegistered = true
        }.onFailure { e ->
            Log.w(TAG, "requestNetwork(WIFI) failed: ${e.message}")
        }
    }

    private fun releaseHighBandwidthWifi() {
        if (!wifiNetworkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(wifiNetworkCallback) }
        wifiNetworkCallbackRegistered = false
        activeWifiNetwork = null
    }

    private fun findWifiNetwork(): Network? {
        activeWifiNetwork?.let { return it }
        val cm = connectivityManager ?: return null
        return runCatching {
            @Suppress("DEPRECATION")
            cm.allNetworks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            }
        }.getOrNull()
    }

    @Synchronized
    private fun maybeConnectWifi(host: String, port: Int) {
        val endpoint = "$host:$port"
        if (wifiReaderJob?.isActive == true && connectedWifiEndpoint == endpoint) return
        stopWifiReader()
        connectedWifiEndpoint = endpoint

        wifiReaderJob = scope.launch(Dispatchers.IO) {
            var socket: Socket? = null
            try {
                val wifiNet = findWifiNetwork()
                socket = if (wifiNet != null) wifiNet.socketFactory.createSocket() else Socket()
                socket.tcpNoDelay = true
                socket.receiveBufferSize = 64 * 1024
                socket.soTimeout = 3000
                socket.connect(InetSocketAddress(host, port), 1500)
                activeWifiSocket = socket
                Log.d(TAG, "Connected directly to Fairphone Wi-Fi stream at $endpoint (wifiNet=${wifiNet != null})")

                val dataIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 32 * 1024))
                while (isActive) {
                    val frameBytes = FrameCodec.readFrame(dataIn) ?: break
                    if (frameBytes.isEmpty()) continue
                    val frame = decodeFrameZeroGc(frameBytes)
                    if (frame != null) {
                        isWifiReceiving = true
                        lastFrameReceivedMs = System.currentTimeMillis()
                        _previewFrame.value = frame
                        val cur = _linkStatus.value
                        if (!cur.isReceivingStream || !cur.viaWifi || cur.isConnecting) {
                            _linkStatus.value = cur.copy(
                                phoneConnected = true,
                                isConnecting = false,
                                isReceivingStream = true,
                                viaWifi = true,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Direct Wi-Fi stream unavailable ($endpoint): ${e.message}")
            } finally {
                isWifiReceiving = false
                connectedWifiEndpoint = ""
                runCatching { socket?.close() }
                if (activeWifiSocket === socket) activeWifiSocket = null
                if (_linkStatus.value.viaWifi) {
                    _linkStatus.value = _linkStatus.value.copy(viaWifi = false)
                }
            }
        }
    }

    private fun stopWifiReader() {
        wifiReaderJob?.cancel()
        wifiReaderJob = null
        isWifiReceiving = false
        connectedWifiEndpoint = ""
        runCatching { activeWifiSocket?.close() }
        activeWifiSocket = null
    }

    private fun decodeFrameZeroGc(bytes: ByteArray): PreviewFrame? = synchronized(decodeLock) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null

            val idx = slotIndex
            slotIndex = (slotIndex + 1) and 1

            val existing = bitmapSlots[idx]
            val opts = BitmapFactory.Options().apply {
                inMutable = true
                inPreferredConfig = Bitmap.Config.RGB_565
                inSampleSize = 1
                if (existing != null && !existing.isRecycled && existing.width == w && existing.height == h) {
                    inBitmap = existing
                }
            }

            val decoded = try {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } catch (_: IllegalArgumentException) {
                opts.inBitmap = null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } ?: return null

            if (decoded !== existing) {
                bitmapSlots[idx] = decoded
                imageSlots[idx] = decoded.asImageBitmap()
            }
            val img = imageSlots[idx] ?: decoded.asImageBitmap().also { imageSlots[idx] = it }
            frameCounter++
            PreviewFrame(img, frameCounter)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun discoverPhoneNode(): String? = withContext(Dispatchers.IO) {
        try {
            val capInfo = capabilityClient
                .getCapability(RemoteProtocol.CAPABILITY_PHONE, CapabilityClient.FILTER_REACHABLE)
                .await()
            val preferred = capInfo.nodes.firstOrNull { it.isNearby } ?: capInfo.nodes.firstOrNull()
            if (preferred != null) {
                saveNode(preferred.id, preferred.displayName.ifBlank { "Fairphone 6" })
                return@withContext preferred.id
            }

            val nodes = nodeClient.connectedNodes.await()
            val fallback = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
            if (fallback != null) {
                saveNode(fallback.id, fallback.displayName.ifBlank { "Fairphone 6" })
                return@withContext fallback.id
            }

            _linkStatus.value = _linkStatus.value.copy(phoneConnected = false)
            null
        } catch (e: Exception) {
            Log.w(TAG, "discoverPhoneNode error: ${e.message}")
            null
        }
    }

    private fun saveNode(id: String, name: String) {
        prefs.edit().putString(KEY_NODE_ID, id).putString(KEY_PHONE_NAME, name).apply()
        _linkStatus.value = _linkStatus.value.copy(
            phoneConnected = true,
            phoneNodeId = id,
            phoneName = name,
        )
    }

    private suspend fun sendRaw(nodeId: String, path: String, payload: ByteArray) {
        runCatching {
            messageClient.sendMessage(nodeId, path, payload).await()
        }.onFailure { e ->
            Log.w(TAG, "sendMessage $path failed: ${e.message}")
        }
    }

    private fun startReadingBtChannel(channel: ChannelClient.Channel) {
        stopReadingBtChannel()
        activeBtChannel = channel
        btReaderJob = scope.launch(Dispatchers.IO) {
            try {
                val rawIn = channelClient.getInputStream(channel).await()
                val dataIn = DataInputStream(BufferedInputStream(rawIn, 24 * 1024))
                while (isActive) {
                    val frameBytes = FrameCodec.readFrame(dataIn) ?: break
                    if (frameBytes.isEmpty() || isWifiReceiving) continue
                    val frame = decodeFrameZeroGc(frameBytes)
                    if (frame != null) {
                        lastFrameReceivedMs = System.currentTimeMillis()
                        _previewFrame.value = frame
                        val cur = _linkStatus.value
                        if (!cur.isReceivingStream || cur.isConnecting) {
                            _linkStatus.value = cur.copy(
                                phoneConnected = true,
                                phoneNodeId = channel.nodeId,
                                isConnecting = false,
                                isReceivingStream = true,
                                viaWifi = false,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "BT preview read loop ended: ${e.message}")
            } finally {
                runCatching { channelClient.close(channel) }
                if (activeBtChannel == channel) {
                    activeBtChannel = null
                    if (!isWifiReceiving) {
                        _linkStatus.value = _linkStatus.value.copy(isReceivingStream = false, viaWifi = false)
                    }
                }
            }
        }
    }

    private fun stopReadingBtChannel() {
        btReaderJob?.cancel()
        btReaderJob = null
        activeBtChannel?.let { ch -> runCatching { channelClient.close(ch) } }
        activeBtChannel = null
    }

    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            RemoteProtocol.PATH_STATE -> {
                lastStateReceivedMs = System.currentTimeMillis()
                val state = RemoteCameraState.fromJsonBytes(event.data)
                _cameraState.value = state
                saveNode(event.sourceNodeId, state.phoneName.ifBlank { _linkStatus.value.phoneName })
                if (state.wifiHost.isNotBlank() && state.wifiPort > 0) {
                    prefs.edit()
                        .putString(KEY_WIFI_HOST, state.wifiHost)
                        .putInt(KEY_WIFI_PORT, state.wifiPort)
                        .apply()
                    maybeConnectWifi(state.wifiHost, state.wifiPort)
                }
            }
            RemoteProtocol.PATH_CAPTURE_EVENT -> {
                val capEvent = CaptureEvent.fromJsonBytes(event.data)
                if (capEvent != null) {
                    _captureEvents.tryEmit(capEvent)
                }
            }
            RemoteProtocol.PATH_THUMBNAIL -> {
                if (event.data.isNotEmpty()) {
                    scope.launch(Dispatchers.Default) {
                        val bmp = BitmapFactory.decodeByteArray(event.data, 0, event.data.size)
                        if (bmp != null) {
                            _lastThumbnail.value = bmp
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "WatchWearClient"
        private const val KEY_NODE_ID = "node_id"
        private const val KEY_PHONE_NAME = "phone_name"
        private const val KEY_WIFI_HOST = "wifi_host"
        private const val KEY_WIFI_PORT = "wifi_port"
    }
}
