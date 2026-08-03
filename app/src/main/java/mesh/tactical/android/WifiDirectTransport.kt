package mesh.tactical.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkInfo
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

class WifiDirectTransport(private val context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val channel = manager?.initialize(appContext, Looper.getMainLooper()) {
        update(WifiDirectStatus.ERROR, "Wi‑Fi Direct channel втрачено", "channel-lost")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionToken = ByteArray(12)
        .also(SecureRandom()::nextBytes)
        .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
    private val discoveredPorts = ConcurrentHashMap<String, Int>()
    private val discoveredNames = ConcurrentHashMap<String, String>()
    private var serviceRequest: WifiP2pDnsSdServiceRequest? = null
    private var receiver: BroadcastReceiver? = null
    private var serverSocket: ServerSocket? = null

    private val _state = MutableStateFlow(
        WifiDirectUiState(
            status = if (manager == null || channel == null) WifiDirectStatus.UNSUPPORTED else WifiDirectStatus.IDLE,
            lastEvent = if (manager == null || channel == null) {
                "Wi‑Fi Direct не підтримується цим пристроєм"
            } else {
                "Wi‑Fi Direct готовий до запуску"
            },
        )
    )
    val state: StateFlow<WifiDirectUiState> = _state.asStateFlow()

    fun start() {
        val p2pManager = manager ?: return update(WifiDirectStatus.UNSUPPORTED, "Wi‑Fi Direct недоступний", "unsupported")
        val p2pChannel = channel ?: return update(WifiDirectStatus.UNSUPPORTED, "Wi‑Fi Direct channel недоступний", "unsupported")
        if (!hasWifiDirectRuntimePermission()) {
            return update(WifiDirectStatus.ERROR, "Надайте Wi‑Fi Direct permission на екрані готовності", "permission-required")
        }
        update(WifiDirectStatus.STARTING, "Запуск Wi‑Fi Direct socket adapter", null)
        registerReceiverIfNeeded()
        startServer()
        p2pManager.clearLocalServices(p2pChannel, action("local-services-cleared") {
            publishService()
            startServiceDiscovery()
        })
    }

    fun connectFirstPeer() {
        val peer = _state.value.peers.firstOrNull { it.port != null }
        if (peer == null) {
            update(_state.value.status, "Немає service peer з портом для підключення", "no-service-peer")
            return
        }
        connectToAddressSuffix(peer.addressSuffix)
    }

    fun stop() {
        val p2pManager = manager
        val p2pChannel = channel
        serviceRequest?.let { request ->
            if (p2pManager != null && p2pChannel != null) {
                p2pManager.removeServiceRequest(p2pChannel, request, action("service-request-removed"))
            }
        }
        serviceRequest = null
        if (p2pManager != null && p2pChannel != null) {
            p2pManager.stopPeerDiscovery(p2pChannel, action("peer-discovery-stopped"))
            p2pManager.clearLocalServices(p2pChannel, action("local-services-cleared"))
            p2pManager.removeGroup(p2pChannel, action("group-removed"))
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        unregisterReceiverIfNeeded()
        discoveredPorts.clear()
        discoveredNames.clear()
        _state.value = WifiDirectUiState(
            status = WifiDirectStatus.STOPPED,
            enabled = _state.value.enabled,
            lastEvent = "Wi‑Fi Direct зупинено",
        )
    }

    fun close() {
        stop()
        scope.cancel()
    }

    private fun startServer() {
        if (serverSocket != null) return
        scope.launch {
            runCatching {
                val socket = ServerSocket(0).also { it.reuseAddress = true }
                serverSocket = socket
                _state.update {
                    it.copy(
                        status = WifiDirectStatus.SOCKET_READY,
                        localPort = socket.localPort,
                        lastEvent = "Direct socket слухає порт ${socket.localPort}",
                        error = null,
                    )
                }
                while (!socket.isClosed) {
                    val client = socket.accept()
                    scope.launch { handleClient(client) }
                }
            }.onFailure { error ->
                if (serverSocket?.isClosed != true) {
                    update(WifiDirectStatus.ERROR, "Не вдалося запустити Direct socket", error.safeMessage())
                }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        runCatching {
            socket.use {
                val input = DataInputStream(it.getInputStream())
                val length = input.readInt()
                if (length < 0 || length > WIFI_DIRECT_MAX_FRAME_BYTES) return@use
                val payload = ByteArray(length)
                input.readFully(payload)
                val text = payload.toString(Charsets.UTF_8)
                val validHello = text.startsWith("$WIFI_DIRECT_PROTOCOL_VERSION|HELLO|")
                _state.update { current ->
                    current.copy(
                        status = if (validHello) WifiDirectStatus.CONNECTED else current.status,
                        lastEvent = if (validHello) "Direct socket hello прийнято" else "Direct socket frame відхилено",
                        error = null,
                    )
                }
                val output = DataOutputStream(it.getOutputStream())
                val ack = wifiDirectHelloPayload(sessionToken)
                output.writeInt(ack.size)
                output.write(ack)
                output.flush()
            }
        }.onFailure { error ->
            update(WifiDirectStatus.ERROR, "Помилка прийому Direct socket", error.safeMessage())
        }
    }

    @SuppressLint("MissingPermission")
    private fun publishService() {
        val p2pManager = manager ?: return
        val p2pChannel = channel ?: return
        if (!hasWifiDirectRuntimePermission()) {
            return update(WifiDirectStatus.ERROR, "Надайте Wi‑Fi Direct permission для service publish", "permission-required")
        }
        val port = serverSocket?.localPort ?: return update(WifiDirectStatus.ERROR, "Direct socket ще не має порту", "port-missing")
        val record = buildWifiDirectServiceRecord(port, sessionToken)
        val service = WifiP2pDnsSdServiceInfo.newInstance("tactical-mesh", WIFI_DIRECT_SERVICE_TYPE, record)
        p2pManager.addLocalService(p2pChannel, service, action("direct-service-published") {
            _state.update { it.copy(lastEvent = "Wi‑Fi Direct service published, port $port", localPort = port, error = null) }
        })
    }

    @SuppressLint("MissingPermission")
    private fun startServiceDiscovery() {
        val p2pManager = manager ?: return
        val p2pChannel = channel ?: return
        val request = WifiP2pDnsSdServiceRequest.newInstance(WIFI_DIRECT_SERVICE_TYPE)
        serviceRequest = request
        p2pManager.setDnsSdResponseListeners(
            p2pChannel,
            { _, _, device ->
                discoveredNames[device.deviceAddress] = device.safeName()
                updatePeers()
            },
            { _, record, device ->
                parseWifiDirectServicePort(record)?.let { port -> discoveredPorts[device.deviceAddress] = port }
                discoveredNames[device.deviceAddress] = device.safeName()
                updatePeers()
            },
        )
        p2pManager.addServiceRequest(p2pChannel, request, action("service-request-added") {
            p2pManager.discoverServices(p2pChannel, action("service-discovery-started") {
                update(WifiDirectStatus.DISCOVERING, "Wi‑Fi Direct шукає service peers", null)
            })
        })
        p2pManager.discoverPeers(p2pChannel, action("peer-discovery-started"))
    }

    @SuppressLint("MissingPermission")
    private fun connectToAddressSuffix(addressSuffix: String) {
        val address = discoveredPorts.keys.firstOrNull { wifiDirectAddressSuffix(it) == addressSuffix } ?: return
        val p2pManager = manager ?: return
        val p2pChannel = channel ?: return
        val config = WifiP2pConfig().apply {
            deviceAddress = address
            wps.setup = WpsInfo.PBC
        }
        p2pManager.connect(p2pChannel, config, action("direct-connect-requested") {
            update(WifiDirectStatus.STARTING, "Запит Wi‑Fi Direct підключення надіслано", null)
        })
    }

    private fun sendHello(host: String, port: Int) {
        scope.launch {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 4_000)
                    val output = DataOutputStream(socket.getOutputStream())
                    val hello = wifiDirectHelloPayload(sessionToken)
                    output.writeInt(hello.size)
                    output.write(hello)
                    output.flush()
                    val input = DataInputStream(socket.getInputStream())
                    val length = input.readInt()
                    if (length < 0 || length > WIFI_DIRECT_MAX_FRAME_BYTES) return@use
                    val ack = ByteArray(length)
                    input.readFully(ack)
                    val validAck = ack.toString(Charsets.UTF_8).startsWith("$WIFI_DIRECT_PROTOCOL_VERSION|HELLO|")
                    if (validAck) {
                        update(WifiDirectStatus.CONNECTED, "Direct socket hello/ack виконано", null)
                    }
                }
            }.onFailure { error ->
                update(WifiDirectStatus.ERROR, "Не вдалося відправити Direct socket hello", error.safeMessage())
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestPeers() {
        val p2pManager = manager ?: return
        val p2pChannel = channel ?: return
        p2pManager.requestPeers(p2pChannel) { peers: WifiP2pDeviceList? ->
            val count = peers?.deviceList?.size ?: 0
            peers?.deviceList.orEmpty().forEach { device ->
                discoveredNames[device.deviceAddress] = device.safeName()
            }
            _state.update { it.copy(peerCount = count, lastEvent = "Wi‑Fi Direct peers: $count") }
            updatePeers()
        }
    }

    private fun handleConnectionChanged(intent: Intent) {
        @Suppress("DEPRECATION")
        val networkInfo = intent.getParcelableExtra<NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)
        if (networkInfo?.isConnected != true) {
            _state.update { it.copy(groupFormed = false, status = WifiDirectStatus.DISCOVERING, lastEvent = "Wi‑Fi Direct group disconnected") }
            return
        }
        val p2pManager = manager ?: return
        val p2pChannel = channel ?: return
        p2pManager.requestConnectionInfo(p2pChannel) { info: WifiP2pInfo? ->
            if (info?.groupFormed != true) return@requestConnectionInfo
            _state.update {
                it.copy(
                    status = WifiDirectStatus.GROUP_READY,
                    groupFormed = true,
                    isGroupOwner = info.isGroupOwner,
                    lastEvent = if (info.isGroupOwner) "Wi‑Fi Direct group owner ready" else "Wi‑Fi Direct client ready",
                    error = null,
                )
            }
            val port = discoveredPorts.values.firstOrNull()
            val host = info.groupOwnerAddress?.hostAddress
            if (!info.isGroupOwner && host != null && port != null) sendHello(host, port)
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerReceiverIfNeeded() {
        if (receiver != null) return
        val p2pManager = manager ?: return
        val p2pChannel = channel ?: return
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val enabled = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1) == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                        _state.update { it.copy(enabled = enabled, lastEvent = if (enabled) "Wi‑Fi Direct увімкнено" else "Wi‑Fi Direct вимкнено") }
                    }
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> requestPeers()
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> handleConnectionChanged(intent)
                    WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> updatePeers()
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(receiver, filter)
        }
        if (hasWifiDirectRuntimePermission()) {
            p2pManager.requestPeers(p2pChannel) { updatePeers() }
        }
    }

    private fun unregisterReceiverIfNeeded() {
        receiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        receiver = null
    }

    private fun updatePeers() {
        val peers = discoveredNames.keys.union(discoveredPorts.keys)
            .sorted()
            .map { address ->
                WifiDirectPeer(
                    addressSuffix = wifiDirectAddressSuffix(address),
                    deviceName = discoveredNames[address] ?: "Wi‑Fi Direct peer",
                    port = discoveredPorts[address],
                )
            }
        _state.update {
            it.copy(
                peers = peers,
                servicePeerCount = peers.count { peer -> peer.port != null },
            )
        }
    }

    private fun hasWifiDirectRuntimePermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }

    private fun action(event: String, onSuccess: (() -> Unit)? = null): WifiP2pManager.ActionListener =
        object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                onSuccess?.invoke()
                if (onSuccess == null) _state.update { it.copy(lastEvent = event, error = null) }
            }

            override fun onFailure(reason: Int) {
                update(WifiDirectStatus.ERROR, "Wi‑Fi Direct action failed: $event", wifiDirectFailureMessage(reason))
            }
        }

    private fun update(status: WifiDirectStatus, event: String, error: String?) {
        _state.update { it.copy(status = status, lastEvent = event, error = error) }
    }

    private fun Throwable.safeMessage(): String = message?.take(96) ?: javaClass.simpleName

    private fun WifiP2pDevice.safeName(): String = deviceName?.take(32)?.ifBlank { "Wi‑Fi Direct peer" } ?: "Wi‑Fi Direct peer"

    private fun wifiDirectFailureMessage(reason: Int): String =
        when (reason) {
            WifiP2pManager.ERROR -> "Wi‑Fi Direct system error. Перевірте Wi‑Fi, геолокацію і дозвіл Nearby/Wi‑Fi."
            WifiP2pManager.P2P_UNSUPPORTED -> "Wi‑Fi Direct не підтримується цим пристроєм або профілем Android."
            WifiP2pManager.BUSY -> "Wi‑Fi Direct зайнятий попередньою операцією. Зачекайте 5–10 секунд або натисніть СТОП і СТАРТ DIRECT."
            WifiP2pManager.NO_SERVICE_REQUESTS -> "Немає активного service request. Натисніть СТОП, потім СТАРТ DIRECT."
            else -> "Wi‑Fi Direct failure reason=$reason"
        }
}
