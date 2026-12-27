package com.example.bridge

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.MusicPlayerManager
import com.example.data.Song
import com.example.service.MusicService
import com.example.service.OnlineMusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.security.KeyPair
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** A paired (or pairing) Bridge device, for the phone UI. */
data class BridgeDevice(
    val id: String,
    val name: String,
    val ip: String,
    val lastSeenMs: Long,
    val isOwner: Boolean,
    val verificationCode: String
)

/** A pairing attempt waiting for the user to approve it on the phone. */
data class PendingPairing(
    val id: String,
    val deviceName: String,
    val ip: String,
    val verificationCode: String,
    val expiresAtMs: Long
)

/**
 * MuZik Bridge host (v1.3): cross-play to a laptop/other device with zero
 * infrastructure. The phone runs a small embedded HTTP server on the LAN
 * (pure Kotlin ServerSocket — no server dependency, full control over
 * Range streaming and the security envelope) and serves a self-contained
 * web player. No account, no cloud, nothing to install on the laptop.
 *
 * Security model (user requirement: a reusable QR is a risk):
 *  - The QR contains a ONE-TIME pairing nonce + the phone's ephemeral
 *    ECDH public key, in the URL fragment (never sent to the server in
 *    the page request). It expires after 60 seconds, is invalidated by a
 *    single successful pairing attempt, and auto-rotates with a countdown.
 *    A screenshot of an old QR is useless. The manual PIN has the same
 *    60-second life, constant-time comparison and lockout after 5 fails.
 *  - Pairing completes only after the user approves on the phone, comparing
 *    a verification code shown on both phone and laptop (derived from the
 *    ECDH secret, so a man-in-the-middle produces mismatched codes).
 *  - After pairing, every API payload (state, commands, queue, likes,
 *    heartbeats) is AES-256-GCM encrypted with counter-derived nonces and
 *    monotonic counters: sniffing reveals nothing, replays are rejected,
 *    plaintext API calls are rejected. Keys live only in memory, sessions
 *    expire after 12 hours or when the bridge is switched off, and each
 *    device can be revoked from the phone.
 *  - Audio bytes are the one honest exception: a browser <audio> element
 *    cannot decrypt, so the stream travels as plain HTTP on the LAN,
 *    gated by a short-lived (5 min), single-track, session+IP-bound token
 *    issued over the encrypted channel. Someone sniffing the LAN could
 *    capture that one track's audio; they cannot control playback or see
 *    your library/state. This is documented in README/docs.
 *  - Private-LAN source IPs only; bridge off by default; no filesystem
 *    exposure (audio served by song id from queue/library only).
 */
object BridgeManager {

    private const val TAG = "MuZikBridge"
    private const val BASE_PORT = 8765
    private const val PAIRING_TTL_MS = 60_000L
    private const val APPROVAL_TTL_MS = 60_000L
    private const val SESSION_TTL_MS = 12 * 60 * 60 * 1000L
    private const val STREAM_TOKEN_TTL_MS = 5 * 60 * 1000L
    private const val MAX_BODY_BYTES = 64 * 1024
    private const val MAX_PIN_FAILURES = 5
    private const val PIN_LOCKOUT_MS = 60_000L

    private val CLIENT_PREFIX = "MBc1".toByteArray(Charsets.UTF_8)
    private val SERVER_PREFIX = "MBs1".toByteArray(Charsets.UTF_8)
    private val PAIR_AAD = "muzik-pair-v1".toByteArray(Charsets.UTF_8)

    // ---- UI state ----
    private val _isRunning = MutableStateFlow(false)
    val isRunning = _isRunning.asStateFlow()

    private val _url = MutableStateFlow<String?>(null)
    val url = _url.asStateFlow()

    /** Other valid Wi-Fi/hotspot URLs, shown if the primary doesn't load. */
    private val _alternateUrls = MutableStateFlow<List<String>>(emptyList())
    val alternateUrls = _alternateUrls.asStateFlow()

    /** Plain-words connectivity self-check for the Bridge screen. */
    private val _diagnostic = MutableStateFlow<String?>(null)
    val diagnostic = _diagnostic.asStateFlow()

    private val _qrContent = MutableStateFlow<String?>(null)
    val qrContent = _qrContent.asStateFlow()

    private val _pin = MutableStateFlow<String?>(null)
    val pin = _pin.asStateFlow()

    private val _secondsLeft = MutableStateFlow(0)
    val secondsLeft = _secondsLeft.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _devices = MutableStateFlow<List<BridgeDevice>>(emptyList())
    val devices = _devices.asStateFlow()

    private val _pendingPairing = MutableStateFlow<PendingPairing?>(null)
    val pendingPairing = _pendingPairing.asStateFlow()

    /**
     * Like handling is delegated to the UI layer so Liked Songs snapshots
     * stay consistent with the phone UI. Set by MainScreen.
     */
    @Volatile var likeHandler: ((Song) -> Unit)? = null
    @Volatile var isLikedProvider: ((Song) -> Boolean)? = null

    // ---- Internals ----
    private class PairingMaterial(
        val nonceHex: String,
        val pin: String,
        val keyPair: KeyPair,
        val phonePubRaw: ByteArray,
        val expiresAtMs: Long,
        @Volatile var nonceUsed: Boolean = false
    )

    private class Session(
        val id: String,
        val deviceName: String,
        val ip: String,
        val userAgent: String,
        val aesKey: ByteArray,
        val verificationCode: String,
        val createdAtMs: Long,
        @Volatile var active: Boolean = false,
        @Volatile var denied: Boolean = false,
        @Volatile var lastSeenMs: Long = System.currentTimeMillis(),
        @Volatile var lastClientCtr: Long = -1,
        @Volatile var serverCtr: Long = -1
    )

    private class StreamGrant(
        val sessionId: String,
        val songId: Int,
        val ip: String,
        val expiresAtMs: Long
    )

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var appContext: Context? = null
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var primaryIp: String? = null
    @Volatile private var port: Int = BASE_PORT
    private var acceptThread: Thread? = null
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "muzik-bridge-io").apply { isDaemon = true }
    }
    private var rotationJob: Job? = null

    @Volatile private var material: PairingMaterial? = null
    private val sessions = ConcurrentHashMap<String, Session>()
    private val streamGrants = ConcurrentHashMap<String, StreamGrant>()
    @Volatile private var pendingSessionId: String? = null
    @Volatile private var ownerSessionId: String? = null

    private val pinFailures = ConcurrentHashMap<String, Int>()
    private val pinLockoutUntil = ConcurrentHashMap<String, Long>()

    private var nsdManager: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    // ================= Lifecycle =================

    fun start(context: Context) {
        if (_isRunning.value) return
        appContext = context.applicationContext
        _error.value = null

        val addresses = findLanAddresses()
        if (addresses.isEmpty()) {
            // Never fall back to a mobile-data (cellular/CGNAT) address:
            // a laptop can never reach it. Say so plainly instead.
            _error.value = "No Wi-Fi or hotspot address found. Mobile data " +
                "alone cannot host Bridge — connect this phone to Wi-Fi " +
                "(same network as your laptop) or turn on the phone " +
                "hotspot and join it from the laptop, then try again."
            return
        }

        var socket: ServerSocket? = null
        var chosenPort = BASE_PORT
        for (candidate in BASE_PORT until BASE_PORT + 10) {
            try {
                // Wildcard bind (0.0.0.0): reachable on every Wi-Fi/hotspot
                // address the phone has, so one wrong address guess can no
                // longer make Bridge unreachable. The private-LAN client-IP
                // check in handleClient keeps the security model unchanged.
                socket = ServerSocket(candidate, 50)
                chosenPort = candidate
                break
            } catch (e: Exception) {
                Log.w(TAG, "Port $candidate unavailable: ${e.message}")
            }
        }
        if (socket == null) {
            _error.value = "Could not start the Bridge server (ports busy). " +
                "Turn the Bridge off and on again."
            return
        }

        serverSocket = socket
        port = chosenPort
        _isRunning.value = true
        publishAddresses(addresses)
        rotatePairingMaterial()
        registerNsd(context, chosenPort)
        acquireMulticastLock(context)

        acceptThread = Thread({ acceptLoop(socket) }, "muzik-bridge-accept").apply {
            isDaemon = true
            start()
        }
        startRotationLoop()
        updateDevices()
        // Keep the process alive via the existing foreground service; its
        // notification shows Bridge status while it runs.
        triggerServiceUpdate()
        Log.d(TAG, "Bridge started")
    }

    fun stop() {
        if (!_isRunning.value && serverSocket == null) return
        // If a laptop owns playback, bring it back to the phone paused at
        // the last known position — never blast audio unexpectedly.
        if (ownerSessionId != null) {
            ownerSessionId = null
            mainHandler.post {
                MusicPlayerManager.bringBackToPhone(
                    MusicPlayerManager.currentTime.value, resumePlaying = false
                )
            }
        }
        _isRunning.value = false
        rotationJob?.cancel()
        rotationJob = null
        try { serverSocket?.close() } catch (e: Exception) {}
        serverSocket = null
        acceptThread = null
        unregisterNsd()
        releaseMulticastLock()
        sessions.clear()
        streamGrants.clear()
        pendingSessionId = null
        material = null
        pinFailures.clear()
        pinLockoutUntil.clear()
        _url.value = null
        _alternateUrls.value = emptyList()
        _diagnostic.value = null
        primaryIp = null
        _qrContent.value = null
        _pin.value = null
        _secondsLeft.value = 0
        _pendingPairing.value = null
        updateDevices()
        triggerServiceUpdate()
        Log.d(TAG, "Bridge stopped")
    }

    /** Revoke one paired device immediately. */
    fun kick(deviceId: String) {
        val session = sessions.remove(deviceId) ?: return
        streamGrants.entries.removeIf { it.value.sessionId == deviceId }
        if (ownerSessionId == deviceId) {
            ownerSessionId = null
            mainHandler.post {
                MusicPlayerManager.bringBackToPhone(
                    MusicPlayerManager.currentTime.value, resumePlaying = false
                )
            }
        }
        if (pendingSessionId == deviceId) {
            pendingSessionId = null
            _pendingPairing.value = null
            rotatePairingMaterial()
        }
        Log.d(TAG, "Revoked device ${session.deviceName}")
        updateDevices()
        triggerServiceUpdate()
    }

    fun approvePairing() {
        val id = pendingSessionId ?: return
        val session = sessions[id] ?: return
        session.active = true
        session.lastSeenMs = System.currentTimeMillis()
        pendingSessionId = null
        _pendingPairing.value = null
        // The used QR/PIN dies here; a fresh one is issued for the next device.
        rotatePairingMaterial()
        updateDevices()
        triggerServiceUpdate()
    }

    fun denyPairing() {
        val id = pendingSessionId ?: return
        val session = sessions[id]
        session?.denied = true
        pendingSessionId = null
        _pendingPairing.value = null
        rotatePairingMaterial()
        updateDevices()
    }

    /** Phone-side "Bring back to phone" button. */
    fun bringBackFromPhone() {
        if (ownerSessionId == null) return
        ownerSessionId = null
        MusicPlayerManager.bringBackToPhone(
            MusicPlayerManager.currentTime.value,
            resumePlaying = MusicPlayerManager.isPlaying.value
        )
        updateDevices()
        triggerServiceUpdate()
    }

    val ownerDeviceName: String?
        get() = ownerSessionId?.let { sessions[it]?.deviceName }

    // ================= Pairing material rotation =================

    private fun rotatePairingMaterial() {
        if (!_isRunning.value) return
        val keyPair = BridgeCrypto.generateKeyPair()
        val phonePub = BridgeCrypto.encodePublicKey(keyPair)
        val nonceHex = BridgeCrypto.randomHex(16)
        val pin = BridgeCrypto.randomPin()
        material = PairingMaterial(
            nonceHex = nonceHex,
            pin = pin,
            keyPair = keyPair,
            phonePubRaw = phonePub,
            expiresAtMs = System.currentTimeMillis() + PAIRING_TTL_MS
        )
        val base = _url.value ?: return
        // Secret + phone public key ride in the URL fragment: browsers do
        // not send fragments to the server, so they never hit the wire in
        // the page request or any log.
        _qrContent.value = base + "/#pair=" + nonceHex + "." +
            BridgeCrypto.b64urlEncode(phonePub)
        _pin.value = pin
        _secondsLeft.value = (PAIRING_TTL_MS / 1000).toInt()
    }

    /** "New code" button on the bridge screen. */
    fun refreshPairingCode() {
        if (_isRunning.value && pendingSessionId == null) rotatePairingMaterial()
    }

    private fun startRotationLoop() {
        rotationJob?.cancel()
        rotationJob = scope.launch {
            var ipCheckCounter = 0
            while (_isRunning.value) {
                delay(1000)
                val now = System.currentTimeMillis()

                // Approval timeout: kill the attempt, rotate the code.
                val pending = _pendingPairing.value
                if (pending != null && now > pending.expiresAtMs) {
                    denyPairing()
                }

                val current = material
                if (current != null && pendingSessionId == null) {
                    val left = ((current.expiresAtMs - now) / 1000).toInt()
                    if (left <= 0) {
                        rotatePairingMaterial()
                    } else {
                        _secondsLeft.value = left
                    }
                }

                // Session expiry + stale cleanup.
                var changed = false
                sessions.entries.removeIf { (_, session) ->
                    val expired = now - session.createdAtMs > SESSION_TTL_MS ||
                        (session.denied && now - session.lastSeenMs > 30_000)
                    if (expired) changed = true
                    expired
                }
                streamGrants.entries.removeIf { now > it.value.expiresAtMs }
                if (changed) updateDevices()

                // Wi-Fi/hotspot change: the wildcard socket keeps listening,
                // so just refresh the shown URLs (and QR) to stay truthful.
                if (++ipCheckCounter >= 5) {
                    ipCheckCounter = 0
                    refreshAddresses()
                }
            }
        }
    }

    /** One reachable Wi-Fi/hotspot address of this phone. */
    private data class LanAddress(val iface: String, val ip: String, val score: Int)

    /** Publish primary/alternate URLs + diagnostic from discovered addresses. */
    private fun publishAddresses(addresses: List<LanAddress>) {
        val primary = addresses.first()
        primaryIp = primary.ip
        _url.value = "http://${primary.ip}:$port"
        _alternateUrls.value = addresses.drop(1)
            .map { "http://${it.ip}:$port" }
            .distinct()
        _diagnostic.value = "Listening on port $port · " +
            addresses.joinToString(" · ") { "${it.iface} ${it.ip}" }
    }

    /**
     * Re-scan LAN addresses while running. If the primary address changed
     * (Wi-Fi reconnect, hotspot toggled), update the shown URL and rotate
     * the pairing code so the QR never points at a dead address. Existing
     * paired sessions keep working: the socket is wildcard-bound.
     */
    private fun refreshAddresses() {
        val addresses = findLanAddresses()
        if (addresses.isEmpty()) {
            _diagnostic.value = "Listening on port $port · no Wi-Fi/hotspot " +
                "address right now — reconnect Wi-Fi or hotspot."
            return
        }
        val primaryChanged = addresses.first().ip != primaryIp
        publishAddresses(addresses)
        if (!primaryChanged &&
            _error.value?.startsWith("Network address changed") == true
        ) {
            _error.value = null
        }
        if (primaryChanged) {
            Log.w(TAG, "LAN address changed, refreshing Bridge URL/QR")
            if (pendingSessionId == null) rotatePairingMaterial()
            _error.value = "Network address changed — use the new address " +
                "or QR code shown here to connect."
        }
    }

    /**
     * All Wi-Fi/hotspot addresses of this phone, best first.
     *
     * Whitelist approach (v1.4.1 fix): only known LAN interface families
     * count — Wi-Fi client, hotspot/AP, Wi-Fi Direct, ethernet, USB
     * tethering. Cellular (rmnet/ccmni/...) and VPN (tun/...) interfaces
     * are excluded entirely: their 10.x carrier-NAT addresses look
     * "private" but no laptop can ever reach them, and showing one made
     * Bridge look broken in real testing.
     */
    private fun findLanAddresses(): List<LanAddress> {
        return try {
            val found = mutableListOf<LanAddress>()
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                val score = when {
                    // Hotspot/AP first: when the hotspot is on, its gateway
                    // address is the one the laptop can actually reach.
                    name.startsWith("ap") || name.startsWith("swlan") ||
                        name.startsWith("softap") || name.contains("hotspot") -> 0
                    name.startsWith("wlan") || name.contains("wifi") -> 1
                    name.startsWith("p2p") -> 2
                    name.startsWith("eth") || name.startsWith("rndis") ||
                        name.startsWith("usb") || name.startsWith("ncm") -> 3
                    // Everything else (rmnet*, ccmni*, tun*, ppp*, clat*,
                    // v4-*, dummy*, ...) is cellular/VPN/virtual: never a
                    // Bridge address.
                    else -> continue
                }
                for (addr in iface.inetAddresses) {
                    if (addr !is Inet4Address || addr.isLoopbackAddress) continue
                    val ip = addr.hostAddress ?: continue
                    if (!isPrivateIp(ip)) continue
                    found.add(LanAddress(name, ip, score))
                }
            }
            found.sortedWith(compareBy({ it.score }, { it.iface }, { it.ip }))
                .distinctBy { it.ip }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun isPrivateIp(ip: String): Boolean {
        val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        return when {
            parts[0] == 10 -> true
            parts[0] == 172 && parts[1] in 16..31 -> true
            parts[0] == 192 && parts[1] == 168 -> true
            parts[0] == 127 -> true
            else -> false
        }
    }

    private fun registerNsd(context: Context, port: Int) {
        try {
            val manager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
                ?: return
            nsdManager = manager
            val info = NsdServiceInfo().apply {
                serviceName = "MuZik Bridge"
                serviceType = "_muzik._tcp"
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {}
                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "NSD registration failed: $errorCode")
                }
                override fun onServiceUnregistered(info: NsdServiceInfo) {}
                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            }
            nsdListener = listener
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(TAG, "NSD unavailable: ${e.message}")
        }
    }

    private fun unregisterNsd() {
        try {
            nsdListener?.let { nsdManager?.unregisterService(it) }
        } catch (e: Exception) {}
        nsdListener = null
        nsdManager = null
    }

    private fun acquireMulticastLock(context: Context) {
        try {
            val wifi = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            multicastLock = wifi.createMulticastLock("muzik-bridge").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Multicast lock unavailable: ${e.message}")
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (e: Exception) {}
        multicastLock = null
    }

    private fun triggerServiceUpdate() {
        val context = appContext ?: return
        try {
            val intent = Intent(context, MusicService::class.java).apply {
                action = MusicService.ACTION_UPDATE_NOTIFICATION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not update foreground service: ${e.message}")
        }
    }

    private fun updateDevices() {
        _devices.value = sessions.values
            .filter { it.active }
            .sortedBy { it.createdAtMs }
            .map {
                BridgeDevice(
                    id = it.id,
                    name = it.deviceName,
                    ip = it.ip,
                    lastSeenMs = it.lastSeenMs,
                    isOwner = it.id == ownerSessionId,
                    verificationCode = it.verificationCode
                )
            }
    }

    // ================= HTTP server =================

    private fun acceptLoop(socket: ServerSocket) {
        while (_isRunning.value && !socket.isClosed) {
            try {
                val client = socket.accept()
                executor.execute { handleClient(client) }
            } catch (e: Exception) {
                if (_isRunning.value && !socket.isClosed) {
                    Log.w(TAG, "Accept failed: ${e.message}")
                }
                break
            }
        }
    }

    private class Request(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: ByteArray,
        val remoteIp: String
    )

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 15_000
            val remoteIp = socket.inetAddress?.hostAddress ?: ""
            if (!isPrivateIp(remoteIp)) {
                writeJson(socket, 403, JSONObject().put("error", "forbidden"))
                return
            }
            val request = readRequest(socket, remoteIp) ?: return
            route(socket, request)
        } catch (e: Exception) {
            // Client disconnects are routine; never log secrets or bodies.
            Log.d(TAG, "Connection closed: ${e.javaClass.simpleName}")
        } finally {
            try { socket.close() } catch (e: Exception) {}
        }
    }

    private fun readRequest(socket: Socket, remoteIp: String): Request? {
        val input = BufferedInputStream(socket.getInputStream())
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        val terminator = byteArrayOf(13, 10, 13, 10)
        while (headerBytes.size() < 16 * 1024) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            matched = if (b.toByte() == terminator[matched]) matched + 1 else 0
            if (matched == 4) break
        }
        val headerText = headerBytes.toString(Charsets.UTF_8.name())
        val lines = headerText.split("\r\n")
        if (lines.isEmpty()) return null
        val parts = lines[0].split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val target = parts[1]
        val headers = mutableMapOf<String, String>()
        for (line in lines.drop(1)) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] =
                    line.substring(idx + 1).trim()
            }
        }
        val path: String
        val query = mutableMapOf<String, String>()
        val qIndex = target.indexOf('?')
        if (qIndex >= 0) {
            path = target.substring(0, qIndex)
            for (pair in target.substring(qIndex + 1).split("&")) {
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    query[URLDecoder.decode(pair.substring(0, eq), "UTF-8")] =
                        URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                }
            }
        } else {
            path = target
        }
        var body = ByteArray(0)
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength > 0) {
            if (contentLength > MAX_BODY_BYTES) return null
            body = ByteArray(contentLength)
            var read = 0
            while (read < contentLength) {
                val n = input.read(body, read, contentLength - read)
                if (n == -1) break
                read += n
            }
            if (read < contentLength) body = body.copyOf(read)
        }
        return Request(method, path, query, headers, body, remoteIp)
    }

    private fun route(socket: Socket, request: Request) {
        when {
            request.method == "GET" && (request.path == "/" || request.path == "/index.html") ->
                writeResponse(
                    socket, 200, "text/html; charset=utf-8",
                    BridgeWebPage.HTML.toByteArray(Charsets.UTF_8),
                    mapOf(
                        "Cache-Control" to "no-store",
                        "X-Content-Type-Options" to "nosniff",
                        "X-Frame-Options" to "DENY",
                        "Referrer-Policy" to "no-referrer",
                        "Content-Security-Policy" to
                            "default-src 'self'; img-src 'self' https: data:; " +
                            "media-src 'self'; style-src 'unsafe-inline'; " +
                            "script-src 'unsafe-inline'; connect-src 'self'; " +
                            "frame-ancestors 'none'; base-uri 'none'"
                    )
                )
            request.method == "GET" && request.path == "/favicon.ico" ->
                writeResponse(socket, 204, "text/plain", ByteArray(0), emptyMap())
            request.method == "GET" && request.path == "/api/pair-info" ->
                handlePairInfo(socket)
            request.method == "POST" && request.path == "/api/pair" ->
                handlePair(socket, request)
            request.method == "POST" && request.path == "/api/pair/status" ->
                handlePairStatus(socket, request)
            request.method == "POST" && request.path == "/api/call" ->
                handleCall(socket, request)
            (request.method == "GET" || request.method == "HEAD") &&
                request.path.startsWith("/api/stream/") ->
                handleStream(socket, request)
            else -> writeJson(socket, 404, JSONObject().put("error", "not_found"))
        }
    }

    private fun writeResponse(
        socket: Socket,
        code: Int,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String>
    ) {
        val reason = when (code) {
            200 -> "OK"; 204 -> "No Content"; 206 -> "Partial Content"
            400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"
            404 -> "Not Found"; 409 -> "Conflict"; 416 -> "Range Not Satisfiable"
            429 -> "Too Many Requests"; 502 -> "Bad Gateway"
            else -> "Error"
        }
        val out = socket.getOutputStream()
        val head = StringBuilder()
        head.append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
        head.append("Content-Type: ").append(contentType).append("\r\n")
        head.append("Content-Length: ").append(body.size).append("\r\n")
        head.append("Connection: close\r\n")
        for ((k, v) in extraHeaders) head.append(k).append(": ").append(v).append("\r\n")
        head.append("\r\n")
        out.write(head.toString().toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun writeJson(socket: Socket, code: Int, json: JSONObject) {
        writeResponse(
            socket, code, "application/json; charset=utf-8",
            json.toString().toByteArray(Charsets.UTF_8),
            mapOf("Cache-Control" to "no-store", "X-Content-Type-Options" to "nosniff")
        )
    }

    // ================= Pairing =================

    private fun handlePairInfo(socket: Socket) {
        val current = material
        if (current == null || System.currentTimeMillis() > current.expiresAtMs) {
            writeJson(socket, 409, JSONObject().put("error", "code_expired"))
            return
        }
        writeJson(
            socket, 200, JSONObject()
                .put("phonePub", BridgeCrypto.b64urlEncode(current.phonePubRaw))
                .put(
                    "expiresInSec",
                    ((current.expiresAtMs - System.currentTimeMillis()) / 1000).toInt()
                )
        )
    }

    private fun handlePair(socket: Socket, request: Request) {
        val now = System.currentTimeMillis()
        val current = material
        if (current == null || now > current.expiresAtMs) {
            writeJson(socket, 409, JSONObject().put("error", "code_expired"))
            return
        }
        if (pendingSessionId != null) {
            writeJson(socket, 409, JSONObject().put("error", "pairing_busy"))
            return
        }
        val lockout = pinLockoutUntil[request.remoteIp] ?: 0
        if (now < lockout) {
            writeJson(socket, 429, JSONObject().put("error", "locked_out"))
            return
        }
        val body = try {
            JSONObject(String(request.body, Charsets.UTF_8))
        } catch (e: Exception) {
            writeJson(socket, 400, JSONObject().put("error", "bad_request"))
            return
        }
        val browserPub = BridgeCrypto.b64urlDecode(body.optString("browserPub"))
        val ciphertext = BridgeCrypto.b64urlDecode(body.optString("ct"))
        val deviceName = body.optString("deviceName", "Bridge device")
            .take(48).ifBlank { "Bridge device" }
        if (browserPub == null || ciphertext == null) {
            writeJson(socket, 400, JSONObject().put("error", "bad_request"))
            return
        }
        val shared = BridgeCrypto.deriveSharedSecret(current.keyPair, browserPub)
        if (shared == null) {
            writeJson(socket, 400, JSONObject().put("error", "bad_key"))
            return
        }
        val keys = BridgeCrypto.deriveSessionKeys(shared, current.phonePubRaw, browserPub)
        val plaintext = BridgeCrypto.aesGcmDecrypt(
            keys.aesKey, BridgeCrypto.nonceFor(CLIENT_PREFIX, 0), ciphertext, PAIR_AAD
        )
        if (plaintext == null) {
            writeJson(socket, 401, JSONObject().put("error", "pairing_failed"))
            return
        }
        val proof = try {
            JSONObject(String(plaintext, Charsets.UTF_8))
        } catch (e: Exception) {
            writeJson(socket, 401, JSONObject().put("error", "pairing_failed"))
            return
        }

        val nonceProof = proof.optString("nonce", "")
        val pinProof = proof.optString("pin", "")
        val nonceOk = nonceProof.isNotEmpty() && !current.nonceUsed &&
            BridgeCrypto.constantTimeEquals(nonceProof, current.nonceHex)
        val pinOk = pinProof.isNotEmpty() &&
            BridgeCrypto.constantTimeEquals(pinProof, current.pin)

        if (!nonceOk && !pinOk) {
            if (pinProof.isNotEmpty()) {
                val failures = (pinFailures[request.remoteIp] ?: 0) + 1
                pinFailures[request.remoteIp] = failures
                if (failures >= MAX_PIN_FAILURES) {
                    pinLockoutUntil[request.remoteIp] = now + PIN_LOCKOUT_MS
                    pinFailures.remove(request.remoteIp)
                    mainHandler.post { rotatePairingMaterial() }
                }
            }
            writeJson(socket, 401, JSONObject().put("error", "pairing_failed"))
            return
        }

        // Single use: the nonce dies the moment it is presented correctly,
        // even before approval, so it can never be replayed.
        current.nonceUsed = true
        pinFailures.remove(request.remoteIp)

        val session = Session(
            id = BridgeCrypto.randomHex(16),
            deviceName = deviceName,
            ip = request.remoteIp,
            userAgent = request.headers["user-agent"]?.take(160) ?: "",
            aesKey = keys.aesKey,
            verificationCode = keys.verificationCode,
            createdAtMs = now
        )
        session.lastClientCtr = 0
        sessions[session.id] = session
        pendingSessionId = session.id
        _pendingPairing.value = PendingPairing(
            id = session.id,
            deviceName = deviceName,
            ip = request.remoteIp,
            verificationCode = keys.verificationCode,
            expiresAtMs = now + APPROVAL_TTL_MS
        )
        triggerServiceUpdate()

        val responsePlain = JSONObject()
            .put("status", "pending")
            .put("pairingId", session.id)
            .put("verificationCode", keys.verificationCode)
        writeEncrypted(socket, session, responsePlain, PAIR_AAD)
    }

    private fun handlePairStatus(socket: Socket, request: Request) {
        val body = try {
            JSONObject(String(request.body, Charsets.UTF_8))
        } catch (e: Exception) {
            writeJson(socket, 400, JSONObject().put("error", "bad_request"))
            return
        }
        val session = sessions[body.optString("pairingId")]
        if (session == null) {
            writeJson(socket, 401, JSONObject().put("error", "unknown_pairing"))
            return
        }
        val ctr = body.optLong("ctr", -1)
        val ciphertext = BridgeCrypto.b64urlDecode(body.optString("ct"))
        if (ciphertext == null || ctr <= session.lastClientCtr) {
            writeJson(socket, 401, JSONObject().put("error", "replay_rejected"))
            return
        }
        val plaintext = BridgeCrypto.aesGcmDecrypt(
            session.aesKey, BridgeCrypto.nonceFor(CLIENT_PREFIX, ctr), ciphertext, PAIR_AAD
        )
        if (plaintext == null) {
            writeJson(socket, 401, JSONObject().put("error", "auth_failed"))
            return
        }
        session.lastClientCtr = ctr
        session.lastSeenMs = System.currentTimeMillis()

        val status = when {
            session.denied -> "denied"
            session.active -> "approved"
            pendingSessionId == session.id -> "pending"
            else -> "expired"
        }
        val responsePlain = JSONObject()
            .put("status", status)
            .put("verificationCode", session.verificationCode)
        if (status == "approved") responsePlain.put("sessionId", session.id)
        writeEncrypted(socket, session, responsePlain, PAIR_AAD)
        if (status == "denied" || status == "expired") {
            sessions.remove(session.id)
        }
    }

    /** Encrypt a response envelope with the session's next server counter. */
    private fun writeEncrypted(
        socket: Socket,
        session: Session,
        plaintextJson: JSONObject,
        aad: ByteArray
    ) {
        val ctr = synchronized(session) { ++session.serverCtr }
        val ciphertext = BridgeCrypto.aesGcmEncrypt(
            session.aesKey,
            BridgeCrypto.nonceFor(SERVER_PREFIX, ctr),
            plaintextJson.toString().toByteArray(Charsets.UTF_8),
            aad
        )
        writeJson(
            socket, 200, JSONObject()
                .put("ctr", ctr)
                .put("ct", BridgeCrypto.b64urlEncode(ciphertext))
        )
    }

    // ================= Encrypted API =================

    private fun handleCall(socket: Socket, request: Request) {
        val body = try {
            JSONObject(String(request.body, Charsets.UTF_8))
        } catch (e: Exception) {
            writeJson(socket, 400, JSONObject().put("error", "bad_request"))
            return
        }
        val sessionId = body.optString("sid")
        val session = sessions[sessionId]
        if (session == null || !session.active) {
            writeJson(socket, 401, JSONObject().put("error", "unknown_session"))
            return
        }
        if (System.currentTimeMillis() - session.createdAtMs > SESSION_TTL_MS) {
            kick(session.id)
            writeJson(socket, 401, JSONObject().put("error", "session_expired"))
            return
        }
        val ctr = body.optLong("ctr", -1)
        val ciphertext = BridgeCrypto.b64urlDecode(body.optString("ct"))
        if (ciphertext == null || ctr <= session.lastClientCtr) {
            writeJson(socket, 401, JSONObject().put("error", "replay_rejected"))
            return
        }
        val aad = "MB1:$sessionId:$ctr".toByteArray(Charsets.UTF_8)
        val plaintext = BridgeCrypto.aesGcmDecrypt(
            session.aesKey, BridgeCrypto.nonceFor(CLIENT_PREFIX, ctr), ciphertext, aad
        )
        if (plaintext == null) {
            writeJson(socket, 401, JSONObject().put("error", "auth_failed"))
            return
        }
        session.lastClientCtr = ctr
        session.lastSeenMs = System.currentTimeMillis()

        val call = try {
            JSONObject(String(plaintext, Charsets.UTF_8))
        } catch (e: Exception) {
            writeJson(socket, 400, JSONObject().put("error", "bad_request"))
            return
        }
        // Freshness: reject calls stamped far from phone time.
        val ts = call.optLong("ts", 0)
        if (ts > 0 && kotlin.math.abs(System.currentTimeMillis() - ts) > 5 * 60 * 1000) {
            writeJson(socket, 401, JSONObject().put("error", "stale_request"))
            return
        }

        val result = dispatchCall(session, call)
        val responseCtr = synchronized(session) { ++session.serverCtr }
        val responseAad = "MB1:$sessionId:$responseCtr".toByteArray(Charsets.UTF_8)
        val responseCiphertext = BridgeCrypto.aesGcmEncrypt(
            session.aesKey,
            BridgeCrypto.nonceFor(SERVER_PREFIX, responseCtr),
            result.toString().toByteArray(Charsets.UTF_8),
            responseAad
        )
        writeJson(
            socket, 200, JSONObject()
                .put("ctr", responseCtr)
                .put("ct", BridgeCrypto.b64urlEncode(responseCiphertext))
        )
    }

    private fun dispatchCall(session: Session, call: JSONObject): JSONObject {
        val method = call.optString("method")
        return try {
            when (method) {
                "state" -> okWithState(session)
                "command" -> {
                    val action = call.optString("action")
                    mainHandler.post { runCommand(action, call) }
                    okWithState(session)
                }
                "handoff" -> {
                    val song = MusicPlayerManager.getActiveSong()
                    when {
                        song == null -> errorJson("no_song", "Nothing is playing yet.")
                        song.contentUri.isNullOrEmpty() -> errorJson(
                            "not_streamable",
                            "This track has no audio source to play on another device."
                        )
                        else -> {
                            ownerSessionId = session.id
                            mainHandler.post {
                                MusicPlayerManager.handoffToRemote(session.deviceName)
                            }
                            updateDevices()
                            triggerServiceUpdate()
                            okWithState(session)
                        }
                    }
                }
                "bringback" -> {
                    if (ownerSessionId != session.id) {
                        errorJson("not_owner", "This device is not the playback owner.")
                    } else {
                        val position = call.optInt(
                            "position", MusicPlayerManager.currentTime.value
                        )
                        val playing = call.optBoolean(
                            "playing", MusicPlayerManager.isPlaying.value
                        )
                        ownerSessionId = null
                        mainHandler.post {
                            MusicPlayerManager.bringBackToPhone(position, playing)
                        }
                        updateDevices()
                        triggerServiceUpdate()
                        okWithState(session)
                    }
                }
                "heartbeat" -> {
                    if (ownerSessionId == session.id) {
                        val songId = call.optInt("songId", -1)
                        if (MusicPlayerManager.getActiveSong()?.id == songId) {
                            val position = call.optInt("position", 0)
                            val duration = call.optInt("duration", 0)
                            val playing = call.optBoolean("playing", false)
                            mainHandler.post {
                                MusicPlayerManager.remoteHeartbeat(position, duration, playing)
                            }
                        }
                    }
                    JSONObject().put("ok", true)
                }
                "ended" -> {
                    if (ownerSessionId == session.id &&
                        MusicPlayerManager.getActiveSong()?.id == call.optInt("songId", -1)
                    ) {
                        mainHandler.post { MusicPlayerManager.playNextSong(isAuto = true) }
                    }
                    okWithState(session)
                }
                "error" -> {
                    if (ownerSessionId == session.id) {
                        val message = call.optString("message", "Playback failed on the device.")
                            .take(200)
                        mainHandler.post { MusicPlayerManager.remotePlaybackError(message) }
                    }
                    okWithState(session)
                }
                "streamToken" -> {
                    val songId = call.optInt("songId", -1)
                    val song = findSong(songId)
                    if (song == null || song.contentUri.isNullOrEmpty()) {
                        errorJson("not_streamable", "Track is not available to stream.")
                    } else {
                        // One live stream token per session: issuing a new one
                        // revokes the previous track's token.
                        streamGrants.entries.removeIf { it.value.sessionId == session.id }
                        val token = BridgeCrypto.randomHex(24)
                        streamGrants[token] = StreamGrant(
                            sessionId = session.id,
                            songId = songId,
                            ip = session.ip,
                            expiresAtMs = System.currentTimeMillis() + STREAM_TOKEN_TTL_MS
                        )
                        JSONObject()
                            .put("ok", true)
                            .put("token", token)
                            .put("expiresInSec", (STREAM_TOKEN_TTL_MS / 1000).toInt())
                    }
                }
                else -> errorJson("unknown_method", "Unknown Bridge method.")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Bridge call failed: ${e.javaClass.simpleName}")
            errorJson("internal", "Bridge request failed.")
        }
    }

    private fun runCommand(action: String, call: JSONObject) {
        val manager = MusicPlayerManager
        when (action) {
            "toggle" -> manager.togglePlay()
            "play" -> manager.setPlaying(true)
            "pause" -> manager.setPlaying(false)
            "next" -> manager.playNextSong()
            "prev" -> manager.playPrevSong()
            "seek" -> manager.setCurrentTime(call.optInt("value", 0))
            "volume" -> manager.setVolume(call.optDouble("value", 0.8).toFloat())
            "shuffle" -> manager.toggleShuffle()
            "repeat" -> manager.toggleRepeatMode()
            "speed" -> manager.setPlaybackSpeed(call.optDouble("value", 1.0).toFloat())
            "like" -> manager.getActiveSong()?.let { song ->
                val handler = likeHandler
                if (handler != null) handler(song) else manager.toggleFavorite(song.id)
            }
            "queuePlay" -> manager.playQueueItem(call.optInt("index", -1))
            "playIndex" -> manager.setActiveIndex(call.optInt("index", -1))
            "retry" -> manager.retryPlayback()
        }
    }

    private fun errorJson(code: String, message: String): JSONObject =
        JSONObject().put("ok", false).put("error", code).put("message", message)

    private fun okWithState(session: Session): JSONObject =
        JSONObject().put("ok", true).put("state", stateJson(session))

    private fun songJson(song: Song): JSONObject = JSONObject()
        .put("id", song.id)
        .put("title", song.title)
        .put("artist", song.artist)
        .put("album", song.album)
        .put("imageUrl", song.imageUrl ?: JSONObject.NULL)
        .put("colorHex", song.colorHex)
        .put("duration", song.duration)
        .put("canStream", !song.contentUri.isNullOrEmpty())

    private fun stateJson(session: Session): JSONObject {
        val manager = MusicPlayerManager
        val song = manager.getActiveSong()
        val songs = manager.songs.value
        val activeIndex = manager.activeIndex.value
        val owner = when {
            ownerSessionId == null -> "phone"
            ownerSessionId == session.id -> "you"
            else -> "remote"
        }
        val queueJson = JSONArray()
        manager.queue.value.forEach { queueJson.put(songJson(it)) }
        val upcomingJson = JSONArray()
        if (activeIndex >= 0) {
            var added = 0
            var i = activeIndex + 1
            while (i < songs.size && added < 12) {
                upcomingJson.put(songJson(songs[i]).put("index", i))
                i++
                added++
            }
        }
        return JSONObject()
            .put("song", if (song != null) songJson(song) else JSONObject.NULL)
            .put("index", activeIndex)
            .put("isPlaying", manager.isPlaying.value)
            .put("position", manager.currentTime.value)
            .put("duration", manager.totalDuration.value)
            .put("status", manager.playbackStatus.value.name)
            .put("error", manager.playbackError.value ?: JSONObject.NULL)
            .put("context", manager.contextLabel.value)
            .put("shuffle", manager.isShuffle.value)
            .put("repeat", manager.repeatMode.value)
            .put("volume", manager.volume.value.toDouble())
            .put("speed", manager.playbackSpeed.value.toDouble())
            .put(
                "liked",
                if (song == null) false
                else isLikedProvider?.invoke(song)
                    ?: manager.favorites.value.contains(song.id)
            )
            .put("queue", queueJson)
            .put("upcoming", upcomingJson)
            .put("owner", owner)
            .put("ownerName", ownerDeviceName ?: JSONObject.NULL)
            .put("deviceName", session.deviceName)
            .put("seekNonce", manager.remoteSeekNonce.value)
            .put("trackNonce", manager.trackNonce.value)
            .put("serverTime", System.currentTimeMillis())
    }

    private fun findSong(songId: Int): Song? {
        val manager = MusicPlayerManager
        return manager.songs.value.firstOrNull { it.id == songId }
            ?: manager.queue.value.firstOrNull { it.id == songId }
            ?: manager.recentlyPlayed.value.firstOrNull { it.id == songId }
            ?: manager.continueListening.value.firstOrNull { it.song.id == songId }?.song
    }

    // ================= Audio stream endpoint =================

    private fun handleStream(socket: Socket, request: Request) {
        val songId = request.path.removePrefix("/api/stream/").toIntOrNull()
        val token = request.query["st"] ?: ""
        val grant = streamGrants[token]
        val now = System.currentTimeMillis()
        if (songId == null || grant == null || grant.songId != songId ||
            grant.ip != request.remoteIp || now > grant.expiresAtMs ||
            sessions[grant.sessionId]?.active != true
        ) {
            writeJson(socket, 401, JSONObject().put("error", "stream_token_invalid"))
            return
        }
        val song = findSong(songId)
        val uri = song?.contentUri
        if (song == null || uri.isNullOrEmpty()) {
            writeJson(socket, 404, JSONObject().put("error", "not_streamable"))
            return
        }
        val range = request.headers["range"]
        val headOnly = request.method == "HEAD"
        socket.soTimeout = 60_000
        when {
            uri.startsWith("jiosaavn://") -> {
                val encrypted = uri.removePrefix("jiosaavn://")
                val resolved = runBlocking {
                    OnlineMusicService.resolveJioSaavnUrl(
                        encrypted, MusicPlayerManager.streamQualityKbps.value
                    )
                }
                if (resolved.isNullOrEmpty()) {
                    writeJson(socket, 502, JSONObject().put("error", "stream_resolve_failed"))
                } else {
                    proxyHttpStream(socket, resolved, range, headOnly, saavnHeaders = true)
                }
            }
            uri.startsWith("http://") || uri.startsWith("https://") ->
                proxyHttpStream(
                    socket, uri, range, headOnly,
                    saavnHeaders = uri.contains("saavncdn.com")
                )
            else -> serveLocalStream(socket, uri, range, headOnly)
        }
    }

    private fun proxyHttpStream(
        socket: Socket,
        url: String,
        range: String?,
        headOnly: Boolean,
        saavnHeaders: Boolean
    ) {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            )
            if (saavnHeaders) {
                connection.setRequestProperty("Referer", "https://www.jiosaavn.com/")
            }
            if (!range.isNullOrBlank()) connection.setRequestProperty("Range", range)
            val code = connection.responseCode
            if (code !in 200..299) {
                writeJson(socket, 502, JSONObject().put("error", "upstream_failed"))
                return
            }
            val out = socket.getOutputStream()
            val head = StringBuilder()
            head.append("HTTP/1.1 ").append(code)
                .append(if (code == 206) " Partial Content" else " OK").append("\r\n")
            head.append("Content-Type: ")
                .append(connection.contentType ?: "audio/mpeg").append("\r\n")
            val length = connection.contentLengthLong
            if (length >= 0) head.append("Content-Length: ").append(length).append("\r\n")
            connection.getHeaderField("Content-Range")?.let {
                head.append("Content-Range: ").append(it).append("\r\n")
            }
            head.append("Accept-Ranges: bytes\r\n")
            head.append("Cache-Control: no-store\r\n")
            head.append("Connection: close\r\n\r\n")
            out.write(head.toString().toByteArray(Charsets.UTF_8))
            if (!headOnly) {
                connection.inputStream.use { input -> copyStream(input, out) }
            }
            out.flush()
        } catch (e: Exception) {
            Log.d(TAG, "Stream proxy ended: ${e.javaClass.simpleName}")
        } finally {
            try { connection?.disconnect() } catch (e: Exception) {}
        }
    }

    private fun serveLocalStream(
        socket: Socket,
        uriString: String,
        range: String?,
        headOnly: Boolean
    ) {
        val context = appContext ?: return
        try {
            val uri = Uri.parse(uriString)
            val resolver = context.contentResolver
            var length = -1L
            var mime = "audio/mpeg"
            if (uri.scheme == "content") {
                mime = resolver.getType(uri) ?: mime
                resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (idx >= 0 && !cursor.isNull(idx)) length = cursor.getLong(idx)
                        }
                    }
                if (length < 0) {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { length = it.length }
                }
            } else {
                val file = File(uri.path ?: uriString)
                if (file.exists()) length = file.length()
                mime = when (file.extension.lowercase()) {
                    "m4a", "aac" -> "audio/mp4"
                    "ogg", "opus" -> "audio/ogg"
                    "wav" -> "audio/wav"
                    "flac" -> "audio/flac"
                    else -> "audio/mpeg"
                }
            }
            if (length < 0) {
                writeJson(socket, 404, JSONObject().put("error", "file_not_found"))
                return
            }

            var start = 0L
            var end = length - 1
            var partial = false
            if (!range.isNullOrBlank() && range.startsWith("bytes=")) {
                val spec = range.removePrefix("bytes=").substringBefore(",")
                val dash = spec.indexOf('-')
                if (dash >= 0) {
                    val startPart = spec.substring(0, dash).trim()
                    val endPart = spec.substring(dash + 1).trim()
                    when {
                        startPart.isEmpty() && endPart.isNotEmpty() -> {
                            val suffix = endPart.toLongOrNull() ?: 0
                            start = maxOf(0, length - suffix)
                        }
                        startPart.isNotEmpty() -> {
                            start = startPart.toLongOrNull() ?: 0
                            if (endPart.isNotEmpty()) {
                                end = minOf(endPart.toLongOrNull() ?: end, length - 1)
                            }
                        }
                    }
                    partial = true
                }
            }
            if (start > end || start >= length) {
                val out = socket.getOutputStream()
                out.write(
                    ("HTTP/1.1 416 Range Not Satisfiable\r\n" +
                        "Content-Range: bytes */$length\r\n" +
                        "Content-Length: 0\r\nConnection: close\r\n\r\n")
                        .toByteArray(Charsets.UTF_8)
                )
                out.flush()
                return
            }
            val count = end - start + 1
            val out = socket.getOutputStream()
            val head = StringBuilder()
            head.append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            head.append("Content-Type: ").append(mime).append("\r\n")
            head.append("Content-Length: ").append(count).append("\r\n")
            if (partial) {
                head.append("Content-Range: bytes ").append(start).append('-')
                    .append(end).append('/').append(length).append("\r\n")
            }
            head.append("Accept-Ranges: bytes\r\n")
            head.append("Cache-Control: no-store\r\n")
            head.append("Connection: close\r\n\r\n")
            out.write(head.toString().toByteArray(Charsets.UTF_8))
            if (!headOnly) {
                val input: InputStream = if (uri.scheme == "content") {
                    resolver.openInputStream(uri)
                        ?: throw IllegalStateException("cannot open stream")
                } else {
                    FileInputStream(File(uri.path ?: uriString))
                }
                input.use { stream ->
                    skipFully(stream, start)
                    copyStream(stream, out, count)
                }
            }
            out.flush()
        } catch (e: Exception) {
            Log.d(TAG, "Local stream ended: ${e.javaClass.simpleName}")
        }
    }

    private fun skipFully(input: InputStream, bytes: Long) {
        var remaining = bytes
        val buffer = ByteArray(8192)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (read == -1) break
                remaining -= read
            }
        }
    }

    private fun copyStream(input: InputStream, out: OutputStream, maxBytes: Long = -1) {
        val buffer = ByteArray(32 * 1024)
        var remaining = maxBytes
        while (true) {
            val toRead = if (remaining < 0) buffer.size
            else minOf(buffer.size.toLong(), remaining).toInt()
            if (toRead <= 0) break
            val read = input.read(buffer, 0, toRead)
            if (read == -1) break
            out.write(buffer, 0, read)
            if (remaining > 0) remaining -= read
        }
        out.flush()
    }
}
