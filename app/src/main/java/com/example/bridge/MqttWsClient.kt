package com.example.bridge

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.Buffer
import okio.ByteString
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Minimal MQTT 3.1.1 client over secure WebSocket for MuZik Bridge
 * Anywhere (v1.6). No new dependency: OkHttp (already in the app) carries
 * the WebSocket, this file carries just enough MQTT — CONNECT with clean
 * session + 30s keepalive, SUBSCRIBE/UNSUBSCRIBE, QoS 1 PUBLISH with
 * PUBACK handling both ways, PINGREQ, DISCONNECT, auto-reconnect with
 * backoff and broker fallback.
 *
 * The packet codec ([MqttCodec]) and stream reassembly
 * ([MqttStreamDecoder]) are pure Kotlin with no Android APIs, so they are
 * unit-tested on a plain JVM. Topics and payloads are never logged: a
 * topic contains the pairing room and a payload may be pairing material.
 */

// ================= Packet model =================

sealed class MqttPacket {
    data class Connect(
        val clientId: String,
        val keepAliveSec: Int,
        val cleanSession: Boolean,
        val protocolLevel: Int
    ) : MqttPacket()

    data class Connack(val sessionPresent: Boolean, val returnCode: Int) : MqttPacket()

    // ByteArray payload: compare fields, not the data-class equals.
    data class Publish(
        val topic: String,
        val payload: ByteArray,
        val qos: Int,
        val packetId: Int?,
        val dup: Boolean,
        val retain: Boolean
    ) : MqttPacket()

    data class Puback(val packetId: Int) : MqttPacket()

    data class Subscribe(
        val packetId: Int,
        val topics: List<Pair<String, Int>>
    ) : MqttPacket()

    data class Suback(val packetId: Int, val grantedQos: List<Int>) : MqttPacket()

    data class Unsubscribe(val packetId: Int, val topics: List<String>) : MqttPacket()

    data class Unsuback(val packetId: Int) : MqttPacket()

    object Pingreq : MqttPacket()
    object Pingresp : MqttPacket()
    object Disconnect : MqttPacket()

    data class Unknown(val type: Int, val flags: Int, val body: ByteArray) : MqttPacket()
}

// ================= Pure packet codec =================

object MqttCodec {

    const val TYPE_CONNECT = 1
    const val TYPE_CONNACK = 2
    const val TYPE_PUBLISH = 3
    const val TYPE_PUBACK = 4
    const val TYPE_SUBSCRIBE = 8
    const val TYPE_SUBACK = 9
    const val TYPE_UNSUBSCRIBE = 10
    const val TYPE_UNSUBACK = 11
    const val TYPE_PINGREQ = 12
    const val TYPE_PINGRESP = 13
    const val TYPE_DISCONNECT = 14

    /** MQTT variable-length encoding of the Remaining Length field. */
    fun encodeRemainingLength(length: Int): ByteArray {
        require(length in 0..268_435_455) { "remaining length out of range" }
        val out = ArrayList<Byte>(4)
        var value = length
        do {
            var digit = value % 128
            value /= 128
            if (value > 0) digit = digit or 0x80
            out.add(digit.toByte())
        } while (value > 0)
        return ByteArray(out.size) { out[it] }
    }

    private fun utf8Field(text: String): ByteArray {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 0xFFFF) { "MQTT string field too long" }
        return byteArrayOf(
            (bytes.size shr 8 and 0xFF).toByte(),
            (bytes.size and 0xFF).toByte()
        ) + bytes
    }

    private fun u16(value: Int): ByteArray = byteArrayOf(
        (value shr 8 and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun packet(typeAndFlags: Int, body: ByteArray): ByteArray =
        byteArrayOf(typeAndFlags.toByte()) + encodeRemainingLength(body.size) + body

    fun encodeConnect(
        clientId: String,
        keepAliveSec: Int = 30,
        cleanSession: Boolean = true
    ): ByteArray {
        val flags = if (cleanSession) 0x02 else 0x00
        val body = utf8Field("MQTT") +
            byteArrayOf(0x04, flags.toByte()) +
            u16(keepAliveSec) +
            utf8Field(clientId)
        return packet(TYPE_CONNECT shl 4, body)
    }

    fun encodeSubscribe(packetId: Int, topics: List<Pair<String, Int>>): ByteArray {
        var body = u16(packetId)
        for ((topic, qos) in topics) {
            body += utf8Field(topic) + byteArrayOf(qos.toByte())
        }
        // SUBSCRIBE fixed-header flags are reserved and must be 0010.
        return packet((TYPE_SUBSCRIBE shl 4) or 0x02, body)
    }

    fun encodeUnsubscribe(packetId: Int, topics: List<String>): ByteArray {
        var body = u16(packetId)
        for (topic in topics) body += utf8Field(topic)
        return packet((TYPE_UNSUBSCRIBE shl 4) or 0x02, body)
    }

    fun encodePublish(
        topic: String,
        payload: ByteArray,
        qos: Int = 1,
        packetId: Int = 0,
        dup: Boolean = false,
        retain: Boolean = false
    ): ByteArray {
        require(qos in 0..2) { "qos out of range" }
        val flags = (if (dup) 0x08 else 0) or (qos shl 1) or (if (retain) 0x01 else 0)
        var body = utf8Field(topic)
        if (qos > 0) body += u16(packetId)
        body += payload
        return packet((TYPE_PUBLISH shl 4) or flags, body)
    }

    fun encodePuback(packetId: Int): ByteArray =
        packet(TYPE_PUBACK shl 4, u16(packetId))

    fun encodePingreq(): ByteArray = packet(TYPE_PINGREQ shl 4, ByteArray(0))

    fun encodeDisconnect(): ByteArray = packet(TYPE_DISCONNECT shl 4, ByteArray(0))

    private class Reader(private val body: ByteArray) {
        private var pos = 0
        val remaining: Int get() = body.size - pos

        fun readU8(): Int {
            require(pos < body.size) { "truncated packet" }
            return body[pos++].toInt() and 0xFF
        }

        fun readU16(): Int = (readU8() shl 8) or readU8()

        fun readUtf8(): String {
            val length = readU16()
            require(remaining >= length) { "truncated string field" }
            val text = String(body, pos, length, Charsets.UTF_8)
            pos += length
            return text
        }

        fun readRest(): ByteArray {
            val rest = body.copyOfRange(pos, body.size)
            pos = body.size
            return rest
        }
    }

    /**
     * Parse the first MQTT packet in [bytes]. Returns null for a truncated
     * or malformed packet. Extra trailing bytes are ignored (use
     * [MqttStreamDecoder] to split a stream).
     */
    fun parsePacket(bytes: ByteArray): MqttPacket? {
        if (bytes.size < 2) return null
        val type = bytes[0].toInt() shr 4 and 0x0F
        val flags = bytes[0].toInt() and 0x0F
        var remainingLength = 0
        var multiplier = 1
        var index = 1
        while (true) {
            if (index >= bytes.size || index > 4) return null
            val digit = bytes[index].toInt() and 0xFF
            remainingLength += (digit and 0x7F) * multiplier
            index++
            if (digit and 0x80 == 0) break
            multiplier *= 128
            if (multiplier > 128 * 128 * 128) return null
        }
        if (bytes.size < index + remainingLength) return null
        val body = bytes.copyOfRange(index, index + remainingLength)
        return try {
            val reader = Reader(body)
            when (type) {
                TYPE_CONNECT -> {
                    reader.readUtf8() // protocol name ("MQTT")
                    val level = reader.readU8()
                    val connectFlags = reader.readU8()
                    val keepAlive = reader.readU16()
                    val clientId = reader.readUtf8()
                    MqttPacket.Connect(
                        clientId = clientId,
                        keepAliveSec = keepAlive,
                        cleanSession = connectFlags and 0x02 != 0,
                        protocolLevel = level
                    )
                }
                TYPE_CONNACK -> {
                    val ackFlags = reader.readU8()
                    val returnCode = reader.readU8()
                    MqttPacket.Connack(ackFlags and 0x01 != 0, returnCode)
                }
                TYPE_PUBLISH -> {
                    val qos = flags shr 1 and 0x03
                    if (qos == 3) return null
                    val topic = reader.readUtf8()
                    val packetId = if (qos > 0) reader.readU16() else null
                    MqttPacket.Publish(
                        topic = topic,
                        payload = reader.readRest(),
                        qos = qos,
                        packetId = packetId,
                        dup = flags and 0x08 != 0,
                        retain = flags and 0x01 != 0
                    )
                }
                TYPE_PUBACK -> MqttPacket.Puback(reader.readU16())
                TYPE_SUBSCRIBE -> {
                    val packetId = reader.readU16()
                    val topics = ArrayList<Pair<String, Int>>()
                    while (reader.remaining > 0) {
                        topics.add(reader.readUtf8() to reader.readU8())
                    }
                    MqttPacket.Subscribe(packetId, topics)
                }
                TYPE_SUBACK -> {
                    val packetId = reader.readU16()
                    val granted = ArrayList<Int>()
                    while (reader.remaining > 0) granted.add(reader.readU8())
                    MqttPacket.Suback(packetId, granted)
                }
                TYPE_UNSUBSCRIBE -> {
                    val packetId = reader.readU16()
                    val topics = ArrayList<String>()
                    while (reader.remaining > 0) topics.add(reader.readUtf8())
                    MqttPacket.Unsubscribe(packetId, topics)
                }
                TYPE_UNSUBACK -> MqttPacket.Unsuback(reader.readU16())
                TYPE_PINGREQ -> MqttPacket.Pingreq
                TYPE_PINGRESP -> MqttPacket.Pingresp
                TYPE_DISCONNECT -> MqttPacket.Disconnect
                else -> MqttPacket.Unknown(type, flags, body)
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Total byte length of the packet starting at [offset] in a buffer of
     * [available] bytes, or null if more bytes are needed, or -1 if the
     * Remaining Length field is malformed.
     */
    internal fun packetLength(bytes: ByteArray, offset: Int, available: Int): Int? {
        var remainingLength = 0
        var multiplier = 1
        var index = offset + 1
        while (true) {
            if (index >= offset + available) return null
            if (index - offset > 4) return -1
            val digit = bytes[index].toInt() and 0xFF
            remainingLength += (digit and 0x7F) * multiplier
            index++
            if (digit and 0x80 == 0) break
            multiplier *= 128
            if (multiplier > 128 * 128 * 128) return -1
        }
        val total = (index - offset) + remainingLength
        return if (available >= total) total else null
    }
}

/**
 * Reassembles MQTT packets from WebSocket binary messages. Brokers usually
 * send one packet per frame, but the framing does not guarantee it: a
 * frame may carry several packets or half of one.
 */
class MqttStreamDecoder {
    private var buffer = ByteArray(0)

    @Synchronized
    fun reset() {
        buffer = ByteArray(0)
    }

    @Synchronized
    fun feed(bytes: ByteArray): List<MqttPacket> {
        if (bytes.isNotEmpty()) buffer += bytes
        val packets = ArrayList<MqttPacket>()
        while (buffer.size >= 2) {
            val total = MqttCodec.packetLength(buffer, 0, buffer.size)
            if (total == null) break
            if (total < 0) {
                // Malformed stream: drop everything rather than guess.
                buffer = ByteArray(0)
                break
            }
            val packetBytes = buffer.copyOfRange(0, total)
            buffer = buffer.copyOfRange(total, buffer.size)
            MqttCodec.parsePacket(packetBytes)?.let { packets.add(it) }
        }
        return packets
    }
}

// ================= WebSocket transport =================

/**
 * One MQTT-over-WSS connection with reconnect + broker fallback.
 * Listener callbacks arrive on OkHttp threads; the owner must marshal to
 * its own threads as needed. [connect]/[disconnect] are idempotent and
 * the client can be reused across cycles.
 */
class MqttWsClient(
    private val brokers: List<String> = DEFAULT_BROKERS,
    private val clientId: String = "muzik-" + BridgeCrypto.randomHex(8),
    private val listener: Listener
) {
    interface Listener {
        /** MQTT CONNACK accepted; subscriptions have been restored. */
        fun onConnected(brokerUrl: String)

        /** Unexpected drop; a reconnect is already scheduled. */
        fun onDisconnected(reason: String?)

        fun onMessage(topic: String, payload: ByteArray)
    }

    companion object {
        val DEFAULT_BROKERS = listOf(
            "wss://broker.emqx.io:8084/mqtt",
            "wss://broker.hivemq.com:8884/mqtt"
        )
        const val KEEPALIVE_SEC = 30
        private const val TAG = "MuZikBridgeMqtt"
        private const val CONNECT_TIMEOUT_MS = 12_000L
        private const val MAX_OFFLINE_QUEUE = 32
    }

    private data class QueuedPublish(val topic: String, val payload: ByteArray, val qos: Int)

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        // WebSocket-level pings catch silently dead networks; MQTT
        // PINGREQ below satisfies the broker keepalive.
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Any()
    private val decoder = MqttStreamDecoder()
    private val subscriptions = LinkedHashMap<String, Int>()
    private val offlineQueue = ArrayDeque<QueuedPublish>()
    private val pendingAcks = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()
    private val packetIdCounter = AtomicInteger(1)

    @Volatile private var wantConnected = false
    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var mqttConnected = false
    @Volatile private var currentBroker: String? = null
    @Volatile private var lastInboundMs = 0L
    @Volatile private var lastOutboundMs = 0L

    private var reconnectJob: Job? = null
    private var pingJob: Job? = null
    private var connectTimeoutJob: Job? = null
    private var brokerIndex = 0
    private var failedAttempts = 0

    /** True only after CONNACK; publishes before that are not sent. */
    val isConnected: Boolean get() = mqttConnected

    fun connect() {
        synchronized(lock) {
            if (wantConnected) return
            wantConnected = true
            brokerIndex = 0
            failedAttempts = 0
        }
        openSocket()
    }

    /** Intentional stop: best-effort DISCONNECT, no reconnect, queue dropped. */
    fun disconnect() {
        val socket: WebSocket?
        synchronized(lock) {
            wantConnected = false
            socket = webSocket
            webSocket = null
            mqttConnected = false
            subscriptions.clear()
            offlineQueue.clear()
        }
        reconnectJob?.cancel()
        pingJob?.cancel()
        connectTimeoutJob?.cancel()
        failPendingAcks()
        if (socket != null) {
            try {
                socket.send(Buffer().write(MqttCodec.encodeDisconnect()).readByteString())
            } catch (e: Exception) {
                // Best effort only; the close below ends it either way.
            }
            socket.close(1000, "bye")
        }
    }

    fun subscribe(topic: String, qos: Int = 1) {
        synchronized(lock) { subscriptions[topic] = qos }
        if (mqttConnected) {
            sendRaw(MqttCodec.encodeSubscribe(nextPacketId(), listOf(topic to qos)))
        }
    }

    fun unsubscribe(topic: String) {
        synchronized(lock) { subscriptions.remove(topic) }
        if (mqttConnected) {
            sendRaw(MqttCodec.encodeUnsubscribe(nextPacketId(), listOf(topic)))
        }
    }

    /**
     * Publish at QoS 1 (default), not retained. Returns true if the packet
     * was handed to the socket, or — with [queueIfOffline] while a
     * reconnect is in progress — queued for delivery on reconnect (oldest
     * dropped past a small cap). A true result is not a broker PUBACK;
     * use [publishAwait] when that matters.
     */
    fun publish(
        topic: String,
        payload: ByteArray,
        qos: Int = 1,
        queueIfOffline: Boolean = false
    ): Boolean {
        if (!mqttConnected) {
            if (queueIfOffline && wantConnected) {
                synchronized(lock) {
                    while (offlineQueue.size >= MAX_OFFLINE_QUEUE) offlineQueue.pollFirst()
                    offlineQueue.addLast(QueuedPublish(topic, payload, qos))
                }
                return true
            }
            return false
        }
        val packetId = if (qos > 0) nextPacketId() else 0
        return sendRaw(MqttCodec.encodePublish(topic, payload, qos, packetId))
    }

    /** Publish QoS 1 and wait for the broker PUBACK, up to [timeoutMs]. */
    suspend fun publishAwait(topic: String, payload: ByteArray, timeoutMs: Long = 5_000): Boolean {
        if (!mqttConnected) return false
        val packetId = nextPacketId()
        val deferred = CompletableDeferred<Boolean>()
        pendingAcks[packetId] = deferred
        try {
            if (!sendRaw(MqttCodec.encodePublish(topic, payload, 1, packetId))) return false
            return withTimeoutOrNull(timeoutMs) { deferred.await() } ?: false
        } finally {
            pendingAcks.remove(packetId)
        }
    }

    // ---- internals ----

    private fun nextPacketId(): Int {
        while (true) {
            val id = packetIdCounter.getAndIncrement() and 0xFFFF
            if (id != 0) return id
        }
    }

    private fun sendRaw(bytes: ByteArray): Boolean {
        val socket = webSocket ?: return false
        val sent = try {
            socket.send(Buffer().write(bytes).readByteString())
        } catch (e: Exception) {
            false
        }
        if (sent) lastOutboundMs = System.currentTimeMillis()
        return sent
    }

    private fun openSocket() {
        if (!wantConnected || brokers.isEmpty()) return
        val broker = brokers[brokerIndex % brokers.size]
        currentBroker = broker
        decoder.reset()
        mqttConnected = false
        val request = Request.Builder()
            .url(broker)
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()
        val socket = http.newWebSocket(request, socketListener)
        synchronized(lock) { webSocket = socket }
        connectTimeoutJob?.cancel()
        connectTimeoutJob = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (wantConnected && !mqttConnected && webSocket === socket) {
                Log.w(TAG, "MQTT connect timed out, will retry")
                socket.cancel()
            }
        }
    }

    private val socketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            // onOpen can theoretically race the assignment in openSocket().
            val stale = synchronized(lock) {
                when {
                    this@MqttWsClient.webSocket == null -> {
                        this@MqttWsClient.webSocket = webSocket
                        false
                    }
                    this@MqttWsClient.webSocket !== webSocket -> true
                    else -> false
                }
            }
            if (stale) {
                webSocket.close(1000, null)
                return
            }
            lastInboundMs = System.currentTimeMillis()
            val sent = sendRaw(
                MqttCodec.encodeConnect(clientId, KEEPALIVE_SEC, cleanSession = true)
            )
            if (!sent) webSocket.cancel()
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            if (webSocket !== this@MqttWsClient.webSocket) return
            lastInboundMs = System.currentTimeMillis()
            for (packet in decoder.feed(bytes.toByteArray())) {
                handlePacket(webSocket, packet)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            // MQTT over WebSocket is binary; ignore text frames.
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            handleSocketEnd(webSocket, "closed ($code)")
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            handleSocketEnd(webSocket, t.javaClass.simpleName)
        }
    }

    private fun handlePacket(socket: WebSocket, packet: MqttPacket) {
        when (packet) {
            is MqttPacket.Connack -> {
                if (packet.returnCode == 0) {
                    mqttConnected = true
                    failedAttempts = 0
                    connectTimeoutJob?.cancel()
                    restoreSubscriptions()
                    flushOfflineQueue()
                    startPingLoop()
                    Log.d(TAG, "MQTT connected")
                    notifyConnected()
                } else {
                    Log.w(TAG, "MQTT CONNACK refused (${packet.returnCode})")
                    socket.close(1000, "connack refused")
                }
            }
            is MqttPacket.Publish -> {
                if (packet.qos == 1 && packet.packetId != null) {
                    sendRaw(MqttCodec.encodePuback(packet.packetId))
                }
                try {
                    listener.onMessage(packet.topic, packet.payload)
                } catch (e: Exception) {
                    Log.w(TAG, "MQTT message handler failed: ${e.javaClass.simpleName}")
                }
            }
            is MqttPacket.Puback -> pendingAcks.remove(packet.packetId)?.complete(true)
            is MqttPacket.Suback -> {
                if (packet.grantedQos.any { it == 0x80 }) {
                    Log.w(TAG, "MQTT subscription refused by broker")
                }
            }
            else -> {
                // Pingresp / Unsuback / anything else: liveness already noted.
            }
        }
    }

    private fun notifyConnected() {
        try {
            listener.onConnected(currentBroker ?: "")
        } catch (e: Exception) {
            Log.w(TAG, "MQTT connected handler failed: ${e.javaClass.simpleName}")
        }
    }

    private fun restoreSubscriptions() {
        val topics = synchronized(lock) { subscriptions.entries.map { it.key to it.value } }
        if (topics.isNotEmpty()) {
            sendRaw(MqttCodec.encodeSubscribe(nextPacketId(), topics))
        }
    }

    private fun flushOfflineQueue() {
        val queued = synchronized(lock) {
            val drained = ArrayList<QueuedPublish>(offlineQueue)
            offlineQueue.clear()
            drained
        }
        for (item in queued) {
            val packetId = if (item.qos > 0) nextPacketId() else 0
            sendRaw(MqttCodec.encodePublish(item.topic, item.payload, item.qos, packetId))
        }
    }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (wantConnected && mqttConnected) {
                delay(5_000)
                val now = System.currentTimeMillis()
                if (now - lastInboundMs > 60_000) {
                    Log.w(TAG, "MQTT silent too long, reconnecting")
                    webSocket?.cancel()
                    break
                }
                if (now - lastOutboundMs >= 20_000) {
                    sendRaw(MqttCodec.encodePingreq())
                }
            }
        }
    }

    private fun handleSocketEnd(socket: WebSocket, reason: String) {
        val wasConnected: Boolean
        synchronized(lock) {
            if (socket !== webSocket) return
            wasConnected = mqttConnected
            webSocket = null
            mqttConnected = false
            if (!wasConnected) {
                // This broker never accepted us: fall back to the next one.
                // A drop after a good session retries the same broker first.
                brokerIndex++
            }
        }
        pingJob?.cancel()
        connectTimeoutJob?.cancel()
        failPendingAcks()
        if (!wantConnected) return
        Log.w(TAG, "MQTT disconnected ($reason), reconnecting")
        try {
            listener.onDisconnected(reason)
        } catch (e: Exception) {
            Log.w(TAG, "MQTT disconnected handler failed: ${e.javaClass.simpleName}")
        }
        val backoffMs = minOf(30_000L, 1_000L shl minOf(failedAttempts, 5))
        failedAttempts++
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (wantConnected && webSocket == null) openSocket()
        }
    }

    private fun failPendingAcks() {
        val pending = pendingAcks.values.toList()
        pendingAcks.clear()
        for (deferred in pending) deferred.complete(false)
    }
}
