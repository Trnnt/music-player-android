package com.example.bridge

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyPair

/**
 * Pure format helpers for Bridge Anywhere (v1.6): room/code shapes, MQTT
 * topic names and the pairing link. No Android APIs — unit-tested.
 * Must match BRIDGE_ANYWHERE_SPEC.md exactly; the web player depends on it.
 */
object AnywhereFormat {

    const val WEB_BASE =
        "https://rawcdn.githack.com/Trnnt/music-player-android/main/bridge-web/index.html"

    /** Room = 32 lowercase hex chars (128-bit random). */
    fun isValidRoom(room: String): Boolean =
        room.length == 32 && room.all { it in '0'..'9' || it in 'a'..'f' }

    fun isValidCode(code: String): Boolean =
        code.length == 6 && code.all { it in '0'..'9' }

    fun helloTopic(room: String): String = "muzik/bridge/v1/$room/hello"
    fun pairTopic(room: String): String = "muzik/bridge/v1/$room/pair"
    fun cmdTopic(room: String): String = "muzik/bridge/v1/$room/cmd"
    fun stateTopic(room: String): String = "muzik/bridge/v1/$room/state"
    fun codeTopic(code: String): String = "muzik/bridge/v1/code/$code"

    /** Room + phone public key + code ride in the fragment, never a server log. */
    fun link(room: String, phonePubB64Url: String, code: String): String =
        "$WEB_BASE#r=$room&k=$phonePubB64Url&c=$code"
}

/**
 * First-hello-wins pairing gate: at most one pending pairing per pairing
 * material, and no hello is accepted after the material expires. Pure and
 * unit-tested; [BridgeAnywhereManager] owns the surrounding state.
 */
class PairingGate(private val expiresAtMs: Long) {

    private var pendingId: String? = null

    @Synchronized
    fun tryHello(id: String, nowMs: Long): Boolean {
        if (pendingId != null || nowMs > expiresAtMs) return false
        pendingId = id
        return true
    }

    @Synchronized
    fun pending(): String? = pendingId

    @Synchronized
    fun clear() {
        pendingId = null
    }

    fun isExpired(nowMs: Long): Boolean = nowMs > expiresAtMs
}

/**
 * Encrypted envelope for Anywhere cmd/state topics:
 * `{"ctr":<long>,"data":"<b64url AES-256-GCM ciphertext+tag>"}` with nonce
 * = 4-byte direction prefix || 8-byte BE counter ("MBp1" phone->web,
 * "MBw1" web->phone — distinct from the LAN prefixes) and AAD
 * "muzik-anywhere-v1". Counters start at 0 and strictly increase; the
 * receiver drops ctr <= lastSeen (replay). A failed authentication does
 * NOT advance lastSeen, so garbage with a huge counter cannot lock out
 * the real sender. Pure (BridgeCrypto is JVM-only) and unit-tested.
 */
object AnywhereEnvelope {

    val PHONE_PREFIX = "MBp1".toByteArray(Charsets.UTF_8)
    val WEB_PREFIX = "MBw1".toByteArray(Charsets.UTF_8)
    val AAD = "muzik-anywhere-v1".toByteArray(Charsets.UTF_8)

    private val ENVELOPE_REGEX = Regex(
        """\{\s*"ctr"\s*:\s*(\d{1,19})\s*,\s*"data"\s*:\s*"([A-Za-z0-9_-]+)"\s*\}"""
    )

    fun formatEnvelope(ctr: Long, ciphertextAndTag: ByteArray): String =
        "{\"ctr\":$ctr,\"data\":\"${BridgeCrypto.b64urlEncode(ciphertextAndTag)}\"}"

    /** Returns (ctr, ciphertext) or null for anything malformed. */
    fun parseEnvelope(envelopeJson: String): Pair<Long, ByteArray>? {
        val match = ENVELOPE_REGEX.matchEntire(envelopeJson.trim()) ?: return null
        val ctr = match.groupValues[1].toLongOrNull() ?: return null
        val ciphertext = BridgeCrypto.b64urlDecode(match.groupValues[2]) ?: return null
        return ctr to ciphertext
    }

    class Sender(private val aesKey: ByteArray, private val directionPrefix: ByteArray) {
        private var ctr = -1L

        /** Counter of the most recent envelope, -1 before the first. */
        @Synchronized
        fun currentCtr(): Long = ctr

        @Synchronized
        fun encrypt(plaintext: String): String {
            ctr++
            val ciphertext = BridgeCrypto.aesGcmEncrypt(
                aesKey,
                BridgeCrypto.nonceFor(directionPrefix, ctr),
                plaintext.toByteArray(Charsets.UTF_8),
                AAD
            )
            return formatEnvelope(ctr, ciphertext)
        }
    }

    class Receiver(private val aesKey: ByteArray, private val directionPrefix: ByteArray) {
        private var lastSeenCtr = -1L

        @Synchronized
        fun lastSeenCtr(): Long = lastSeenCtr

        /** Plaintext, or null for replay / malformed / auth failure. */
        @Synchronized
        fun decrypt(envelopeJson: String): String? {
            val (ctr, ciphertext) = parseEnvelope(envelopeJson) ?: return null
            if (ctr <= lastSeenCtr) return null
            val plaintext = BridgeCrypto.aesGcmDecrypt(
                aesKey,
                BridgeCrypto.nonceFor(directionPrefix, ctr),
                ciphertext,
                AAD
            ) ?: return null
            lastSeenCtr = ctr
            return String(plaintext, Charsets.UTF_8)
        }
    }
}

/**
 * MuZik Bridge Anywhere host (v1.6): the same pairing/approval/encrypted
 * session model as LAN Bridge, but carried over a public MQTT relay
 * (WSS, QoS 1, no retained messages) so the laptop can be on any network.
 * The relay only ever sees ciphertext for cmd/state; the plaintext topics
 * are pairing-only (hello/pair + the 6-digit code locator, which reveals
 * the room and the phone's ephemeral public key to whoever knows the
 * short-lived code — that is why approval + verification code still gate
 * everything, exactly like LAN).
 *
 * One Anywhere session at a time. Off by default; keys live only in
 * memory; nothing (keys, plaintext, room, code) is ever logged.
 * Play-on-this-device resolves the direct online stream URL and sends it
 * inside the encrypted state; local-only tracks honestly report
 * handoffError "local_only" instead of pretending to stream.
 */
object BridgeAnywhereManager {

    private const val TAG = "MuZikBridgeAnywhere"
    private const val PAIRING_TTL_MS = 5 * 60 * 1000L
    private const val APPROVAL_TTL_MS = 2 * 60 * 1000L
    private const val SESSION_TTL_MS = 12 * 60 * 60 * 1000L
    private const val LOCATOR_INTERVAL_MS = 20_000L
    private const val MAX_PAYLOAD_BYTES = 64 * 1024

    private val COMMAND_ACTIONS = setOf(
        "toggle", "play", "pause", "next", "prev", "seek", "volume",
        "shuffle", "repeat", "speed", "like", "queuePlay", "playIndex", "retry"
    )

    // ---- UI state (mirrors BridgeManager's shape) ----
    private val _isRunning = MutableStateFlow(false)
    val isRunning = _isRunning.asStateFlow()

    /** True while the MQTT relay connection is up (CONNACK received). */
    private val _connected = MutableStateFlow(false)
    val connected = _connected.asStateFlow()

    private val _code = MutableStateFlow<String?>(null)
    val code = _code.asStateFlow()

    private val _secondsLeft = MutableStateFlow(0)
    val secondsLeft = _secondsLeft.asStateFlow()

    /** Pairing link; also the QR content. */
    private val _qrContent = MutableStateFlow<String?>(null)
    val qrContent = _qrContent.asStateFlow()

    private val _pendingPairing = MutableStateFlow<PendingPairing?>(null)
    val pendingPairing = _pendingPairing.asStateFlow()

    private val _devices = MutableStateFlow<List<BridgeDevice>>(emptyList())
    val devices = _devices.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    /** Plain-words state for the Bridge screen. */
    private val _status = MutableStateFlow("Off")
    val status = _status.asStateFlow()

    // ---- Internals ----
    private class PairingMaterial(
        val room: String,
        val code: String,
        val keyPair: KeyPair,
        val phonePubRaw: ByteArray,
        val phonePubB64: String,
        val expiresAtMs: Long,
        val gate: PairingGate
    )

    private class Session(
        val id: String,
        val room: String,
        val deviceName: String,
        val verificationCode: String,
        val createdAtMs: Long,
        val sender: AnywhereEnvelope.Sender,
        val receiver: AnywhereEnvelope.Receiver,
        @Volatile var active: Boolean = false,
        @Volatile var lastSeenMs: Long = System.currentTimeMillis()
    )

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateLock = Any()
    private val publishLock = Any()

    @Volatile private var appContext: Context? = null
    @Volatile private var material: PairingMaterial? = null
    @Volatile private var session: Session? = null
    @Volatile private var pending: Session? = null
    @Volatile private var pendingExpiresAtMs = 0L
    @Volatile private var isOwner = false
    @Volatile private var streamUrl: String? = null
    @Volatile private var streamSongId: Int? = null
    @Volatile private var handoffError: String? = null
    @Volatile private var handoffErrorSongId: Int? = null
    @Volatile private var firstCmdReceived = false
    @Volatile private var resolvingSongId: Int? = null
    @Volatile private var lastLocatorMs = 0L
    @Volatile private var lastPublishMs = 0L
    @Volatile private var lastPublishedSignature = ""

    private var tickerJob: Job? = null
    private var pairRepublishJob: Job? = null
    private var denyRepeatJob: Job? = null

    private val mqtt = MqttWsClient(listener = object : MqttWsClient.Listener {
        override fun onConnected(brokerUrl: String) {
            _connected.value = true
            _error.value = null
            val active = session
            _status.value = when {
                active != null && active.active -> "Connected to ${active.deviceName}"
                pending != null -> "Waiting for your approval…"
                else -> "Waiting for a device…"
            }
            publishLocator(force = true)
            if (active != null && active.active) publishState()
        }

        override fun onDisconnected(reason: String?) {
            _connected.value = false
            if (_isRunning.value) _status.value = "Reconnecting to relay…"
        }

        override fun onMessage(topic: String, payload: ByteArray) {
            if (payload.size > MAX_PAYLOAD_BYTES) return
            val currentMaterial = material
            val currentSession = session
            when {
                currentMaterial != null &&
                    topic == AnywhereFormat.helloTopic(currentMaterial.room) ->
                    handleHello(String(payload, Charsets.UTF_8))
                currentSession != null &&
                    topic == AnywhereFormat.cmdTopic(currentSession.room) ->
                    handleCmd(currentSession, String(payload, Charsets.UTF_8))
                else -> {
                    // Stale room (rotated) or unknown topic: ignore silently.
                }
            }
        }
    })

    val ownerDeviceName: String?
        get() = if (isOwner) session?.deviceName else null

    // ================= Lifecycle =================

    fun start(context: Context) {
        synchronized(stateLock) {
            if (_isRunning.value) return
            appContext = context.applicationContext
            _error.value = null
            _isRunning.value = true
            _status.value = "Connecting to relay…"
        }
        rotatePairingMaterial()
        mqtt.connect()
        startTicker()
        triggerServiceUpdate()
        Log.d(TAG, "Bridge Anywhere started")
    }

    fun stop() {
        val ending: Session?
        val wasOwner: Boolean
        synchronized(stateLock) {
            if (!_isRunning.value) return
            _isRunning.value = false
            ending = session
            wasOwner = isOwner
            session = null
            pending = null
            material = null
            isOwner = false
            clearStreamLocked()
            handoffError = null
            handoffErrorSongId = null
        }
        tickerJob?.cancel()
        tickerJob = null
        pairRepublishJob?.cancel()
        denyRepeatJob?.cancel()
        // Best effort per spec: tell the laptop before the socket goes.
        if (ending != null && ending.active) {
            publishPlainType(ending, "stopped", queueIfOffline = false)
        }
        mqtt.disconnect()
        _connected.value = false
        _code.value = null
        _qrContent.value = null
        _secondsLeft.value = 0
        _pendingPairing.value = null
        _status.value = "Off"
        updateDevices()
        if (wasOwner) {
            mainHandler.post {
                MusicPlayerManager.bringBackToPhone(
                    MusicPlayerManager.currentTime.value, resumePlaying = false
                )
            }
        }
        triggerServiceUpdate()
        Log.d(TAG, "Bridge Anywhere stopped")
    }

    /** Revoke the paired device and rotate to a fresh room/code. */
    fun revoke() {
        val ending: Session?
        val wasOwner: Boolean
        synchronized(stateLock) {
            ending = session
            wasOwner = isOwner
            session = null
            pending = null
            isOwner = false
            clearStreamLocked()
            handoffError = null
            handoffErrorSongId = null
            _pendingPairing.value = null
        }
        pairRepublishJob?.cancel()
        if (ending != null && ending.active) {
            publishPlainType(ending, "revoked", queueIfOffline = true)
        }
        if (wasOwner) {
            mainHandler.post {
                MusicPlayerManager.bringBackToPhone(
                    MusicPlayerManager.currentTime.value, resumePlaying = false
                )
            }
        }
        if (_isRunning.value) rotatePairingMaterial()
        updateDevices()
        triggerServiceUpdate()
        Log.d(TAG, "Bridge Anywhere session revoked")
    }

    fun approvePairing() {
        val approved: Session
        synchronized(stateLock) {
            val waiting = pending ?: return
            pending = null
            waiting.active = true
            waiting.lastSeenMs = System.currentTimeMillis()
            session = waiting
            approved = waiting
            firstCmdReceived = false
            _pendingPairing.value = null
            // The code/link are single-use and die here. The room itself
            // stays: it is the session's channel until revoke/stop/expiry,
            // and the gate + active session reject any further hello.
            _code.value = null
            _qrContent.value = null
            _secondsLeft.value = 0
            _status.value = "Connected to ${waiting.deviceName}"
        }
        publishPair(approved.room, "approved")
        // QoS 1 to the broker is not delivery to the laptop; republish the
        // approval until the laptop proves it got it with its first cmd.
        pairRepublishJob?.cancel()
        pairRepublishJob = scope.launch {
            repeat(12) {
                delay(5_000)
                if (session !== approved || !approved.active || firstCmdReceived) {
                    return@launch
                }
                publishPair(approved.room, "approved")
            }
        }
        publishState()
        updateDevices()
        triggerServiceUpdate()
        Log.d(TAG, "Bridge Anywhere pairing approved")
    }

    fun denyPairing() {
        val denied: Session
        synchronized(stateLock) {
            val waiting = pending ?: return
            pending = null
            if (session === waiting) session = null
            denied = waiting
            _pendingPairing.value = null
        }
        publishPair(denied.room, "denied")
        // A couple of repeats to the old room in case the first was lost;
        // rotation below already makes the old code/room useless for us.
        denyRepeatJob?.cancel()
        denyRepeatJob = scope.launch {
            delay(2_000)
            publishPair(denied.room, "denied")
            delay(2_000)
            publishPair(denied.room, "denied")
        }
        if (_isRunning.value) rotatePairingMaterial()
        updateDevices()
        triggerServiceUpdate()
        Log.d(TAG, "Bridge Anywhere pairing denied")
    }

    /** "New code" button; only while waiting for a device. */
    fun refreshCode() {
        if (_isRunning.value && session == null && pending == null) {
            rotatePairingMaterial()
        }
    }

    /** Phone-side "Bring back to phone" button. */
    fun bringBackFromPhone() {
        synchronized(stateLock) {
            if (!isOwner) return
            isOwner = false
            clearStreamLocked()
        }
        MusicPlayerManager.bringBackToPhone(
            MusicPlayerManager.currentTime.value,
            resumePlaying = MusicPlayerManager.isPlaying.value
        )
        updateDevices()
        publishStateSoon()
        triggerServiceUpdate()
    }

    private fun clearStreamLocked() {
        streamUrl = null
        streamSongId = null
        resolvingSongId = null
    }

    // ================= Pairing material / locator / ticker =================

    private fun rotatePairingMaterial() {
        if (!_isRunning.value) return
        val fresh: PairingMaterial
        synchronized(stateLock) {
            val old = material
            if (old != null && session == null) {
                mqtt.unsubscribe(AnywhereFormat.helloTopic(old.room))
                mqtt.unsubscribe(AnywhereFormat.cmdTopic(old.room))
            }
            val keyPair = BridgeCrypto.generateKeyPair()
            val phonePub = BridgeCrypto.encodePublicKey(keyPair)
            val expiresAtMs = System.currentTimeMillis() + PAIRING_TTL_MS
            fresh = PairingMaterial(
                room = BridgeCrypto.randomHex(16),
                code = BridgeCrypto.randomPin(),
                keyPair = keyPair,
                phonePubRaw = phonePub,
                phonePubB64 = BridgeCrypto.b64urlEncode(phonePub),
                expiresAtMs = expiresAtMs,
                gate = PairingGate(expiresAtMs)
            )
            material = fresh
            _code.value = fresh.code
            _qrContent.value = AnywhereFormat.link(fresh.room, fresh.phonePubB64, fresh.code)
            _secondsLeft.value = (PAIRING_TTL_MS / 1000).toInt()
            lastLocatorMs = 0L
            if (session == null && pending == null) {
                _status.value = if (mqtt.isConnected) {
                    "Waiting for a device…"
                } else {
                    "Connecting to relay…"
                }
            }
        }
        // Subscribe cmd up front too, so a command sent the instant the
        // laptop sees "approved" cannot fall into a subscribe gap. The
        // handler ignores cmd until a session is approved.
        mqtt.subscribe(AnywhereFormat.helloTopic(fresh.room))
        mqtt.subscribe(AnywhereFormat.cmdTopic(fresh.room))
        publishLocator(force = true)
    }

    private fun publishLocator(force: Boolean = false) {
        val current = material ?: return
        if (session != null || pending != null) return
        if (!mqtt.isConnected) return
        val now = System.currentTimeMillis()
        if (now > current.expiresAtMs) return
        if (!force && now - lastLocatorMs < LOCATOR_INTERVAL_MS) return
        val payload = JSONObject()
            .put("room", current.room)
            .put("phonePub", current.phonePubB64)
            .put("exp", current.expiresAtMs)
            .toString()
        if (mqtt.publish(
                AnywhereFormat.codeTopic(current.code),
                payload.toByteArray(Charsets.UTF_8)
            )
        ) {
            lastLocatorMs = now
        }
    }

    private fun publishPair(room: String, status: String) {
        val payload = JSONObject()
            .put("v", 1)
            .put("status", status)
            .toString()
        mqtt.publish(
            AnywhereFormat.pairTopic(room),
            payload.toByteArray(Charsets.UTF_8),
            queueIfOffline = true
        )
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (_isRunning.value) {
                delay(250)
                tick()
            }
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()

        if (pending != null && now > pendingExpiresAtMs) {
            denyPairing()
            return
        }
        val active = session
        if (active != null && active.active &&
            now - active.createdAtMs > SESSION_TTL_MS
        ) {
            // 12h session TTL: same wire behaviour as a revoke.
            revoke()
            return
        }

        val current = material
        if (current != null && session == null && pending == null) {
            val left = ((current.expiresAtMs - now) / 1000).toInt()
            if (left <= 0) {
                rotatePairingMaterial()
            } else {
                _secondsLeft.value = left
                publishLocator()
            }
        }

        ensureOwnerStream()

        if (active != null && active.active) {
            val signature = stateSignature()
            if (now - lastPublishMs >= 1_000 ||
                (signature != lastPublishedSignature && now - lastPublishMs >= 200)
            ) {
                publishState()
            }
        }
    }

    // ================= Pairing hello =================

    private fun handleHello(payload: String) {
        val body = try {
            JSONObject(payload)
        } catch (e: Exception) {
            return
        }
        if (body.has("v") && body.optInt("v", 1) != 1) return
        val browserPub = BridgeCrypto.b64urlDecode(body.optString("browserPub")) ?: return
        val deviceName = body.optString("deviceName", "Bridge device")
            .take(48).ifBlank { "Bridge device" }

        synchronized(stateLock) {
            val current = material ?: return
            if (session != null || pending != null) return
            val now = System.currentTimeMillis()
            if (now > current.expiresAtMs) return
            val shared = BridgeCrypto.deriveSharedSecret(current.keyPair, browserPub)
                ?: return
            val keys = BridgeCrypto.deriveSessionKeys(
                shared, current.phonePubRaw, browserPub
            )
            val id = BridgeCrypto.randomHex(16)
            // First hello wins; later hellos are ignored until deny/expire.
            if (!current.gate.tryHello(id, now)) return
            val waiting = Session(
                id = id,
                room = current.room,
                deviceName = deviceName,
                verificationCode = keys.verificationCode,
                createdAtMs = now,
                sender = AnywhereEnvelope.Sender(
                    keys.aesKey, AnywhereEnvelope.PHONE_PREFIX
                ),
                receiver = AnywhereEnvelope.Receiver(
                    keys.aesKey, AnywhereEnvelope.WEB_PREFIX
                )
            )
            pending = waiting
            // Approval gets its own window so a hello near code expiry
            // does not leave the user seconds to compare codes. The code
            // itself still dies at its 5-minute expiry for new hellos.
            pendingExpiresAtMs = now + APPROVAL_TTL_MS
            _pendingPairing.value = PendingPairing(
                id = id,
                deviceName = deviceName,
                ip = "Anywhere relay",
                verificationCode = keys.verificationCode,
                expiresAtMs = pendingExpiresAtMs
            )
            _status.value = "Waiting for your approval…"
        }
        triggerServiceUpdate()
        Log.d(TAG, "Bridge Anywhere pairing requested")
    }

    // ================= Encrypted commands =================

    private fun handleCmd(current: Session, envelopeJson: String) {
        if (!current.active || session !== current) return
        // Replay / auth failure / malformed: drop silently, log nothing.
        val plaintext = current.receiver.decrypt(envelopeJson) ?: return
        firstCmdReceived = true
        current.lastSeenMs = System.currentTimeMillis()
        val call = try {
            JSONObject(plaintext)
        } catch (e: Exception) {
            return
        }
        dispatchCmd(current, call)
    }

    private fun dispatchCmd(current: Session, call: JSONObject) {
        val action = call.optString("action")
        try {
            when {
                action in COMMAND_ACTIONS -> {
                    mainHandler.post { runCommand(action, call) }
                    publishStateSoon()
                }
                action == "handoff" -> handleHandoffRequest(current)
                action == "bringBack" -> {
                    val wasOwner = synchronized(stateLock) {
                        val owned = isOwner
                        if (owned) {
                            isOwner = false
                            clearStreamLocked()
                        }
                        owned
                    }
                    if (wasOwner) {
                        val position = call.optInt(
                            "position", MusicPlayerManager.currentTime.value
                        )
                        val playing = call.optBoolean(
                            "playing", MusicPlayerManager.isPlaying.value
                        )
                        mainHandler.post {
                            MusicPlayerManager.bringBackToPhone(position, playing)
                        }
                        updateDevices()
                        triggerServiceUpdate()
                        publishStateSoon()
                    }
                }
                action == "heartbeat" -> {
                    if (isOwner &&
                        MusicPlayerManager.getActiveSong()?.id ==
                        call.optInt("songId", -1)
                    ) {
                        val position = call.optInt("position", 0)
                        val duration = call.optInt("duration", 0)
                        val playing = call.optBoolean("playing", false)
                        mainHandler.post {
                            MusicPlayerManager.remoteHeartbeat(
                                position, duration, playing
                            )
                        }
                    }
                }
                action == "ended" -> {
                    if (isOwner &&
                        MusicPlayerManager.getActiveSong()?.id ==
                        call.optInt("songId", -1)
                    ) {
                        mainHandler.post {
                            MusicPlayerManager.playNextSong(isAuto = true)
                        }
                        publishStateSoon(400)
                    }
                }
                action == "error" -> {
                    if (isOwner) {
                        val message = call.optString(
                            "message", "Playback failed on the device."
                        ).take(200)
                        mainHandler.post {
                            MusicPlayerManager.remotePlaybackError(message)
                        }
                        publishStateSoon()
                    }
                }
                else -> {
                    // Unknown action: ignore; state stream keeps flowing.
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Bridge Anywhere command failed: ${e.javaClass.simpleName}")
        }
    }

    /** Mirror of BridgeManager.runCommand, action-for-action. */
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
                // Same delegation as LAN so Liked Songs stays consistent.
                val handler = BridgeManager.likeHandler
                if (handler != null) handler(song) else manager.toggleFavorite(song.id)
            }
            "queuePlay" -> manager.playQueueItem(call.optInt("index", -1))
            "playIndex" -> manager.setActiveIndex(call.optInt("index", -1))
            "retry" -> manager.retryPlayback()
        }
    }

    // ================= Handoff (play on the laptop) =================

    private fun isOnlineUri(uri: String?): Boolean =
        !uri.isNullOrEmpty() && (
            uri.startsWith("jiosaavn://") ||
                uri.startsWith("http://") ||
                uri.startsWith("https://")
            )

    private fun handleHandoffRequest(current: Session) {
        val song = MusicPlayerManager.getActiveSong()
        when {
            song == null -> {
                setHandoffError("no_song", null)
                publishState()
            }
            !isOnlineUri(song.contentUri) -> {
                // Downloaded/local track: it stays on the phone, honestly.
                setHandoffError("local_only", song.id)
                publishState()
            }
            isOwner && streamSongId == song.id && streamUrl != null -> {
                publishState()
            }
            else -> resolveStream(current, song, manual = true)
        }
    }

    /**
     * While the laptop owns playback and the track changes, resolve the
     * new track's stream URL proactively (the LAN page asks per track;
     * here the phone pushes it in state). A local-only track cannot play
     * there, so playback comes back to the phone instead of going silent.
     */
    private fun ensureOwnerStream() {
        if (!isOwner) return
        val current = session ?: return
        if (!current.active) return
        val song = MusicPlayerManager.getActiveSong() ?: return
        if (streamSongId == song.id && streamUrl != null) return
        if (resolvingSongId == song.id) return
        if (!isOnlineUri(song.contentUri)) {
            synchronized(stateLock) {
                if (!isOwner) return
                isOwner = false
                clearStreamLocked()
            }
            setHandoffError("local_only", song.id)
            mainHandler.post {
                MusicPlayerManager.bringBackToPhone(
                    MusicPlayerManager.currentTime.value,
                    resumePlaying = MusicPlayerManager.isPlaying.value
                )
            }
            updateDevices()
            triggerServiceUpdate()
            publishState()
            return
        }
        resolveStream(current, song, manual = false)
    }

    private fun resolveStream(current: Session, song: Song, manual: Boolean) {
        if (resolvingSongId == song.id) return
        resolvingSongId = song.id
        scope.launch {
            val uri = song.contentUri ?: ""
            val resolved: String? = try {
                when {
                    uri.isEmpty() -> null
                    uri.startsWith("jiosaavn://") ->
                        OnlineMusicService.resolveJioSaavnUrl(
                            uri.removePrefix("jiosaavn://"),
                            MusicPlayerManager.streamQualityKbps.value
                        )
                    uri.startsWith("http://") || uri.startsWith("https://") -> uri
                    else -> null
                }
            } catch (e: Exception) {
                null
            }
            resolvingSongId = null
            var bringBackPaused = false
            synchronized(stateLock) {
                // Session revoked/stopped or track moved on while resolving:
                // the result is stale, drop it (ticker re-resolves if needed).
                if (session === current && current.active &&
                    MusicPlayerManager.getActiveSong()?.id == song.id
                ) {
                    if (resolved.isNullOrEmpty()) {
                        handoffError = "resolve_failed"
                        handoffErrorSongId = song.id
                        if (!manual && isOwner) {
                            // Laptop owns playback but cannot play this
                            // track: bring it back rather than silence.
                            isOwner = false
                            clearStreamLocked()
                            bringBackPaused = true
                        }
                    } else {
                        streamUrl = resolved
                        streamSongId = song.id
                        handoffError = null
                        handoffErrorSongId = null
                        if (manual && !isOwner) {
                            isOwner = true
                            mainHandler.post {
                                MusicPlayerManager.handoffToRemote(current.deviceName)
                            }
                        }
                    }
                }
            }
            if (bringBackPaused) {
                mainHandler.post {
                    MusicPlayerManager.bringBackToPhone(
                        MusicPlayerManager.currentTime.value,
                        resumePlaying = MusicPlayerManager.isPlaying.value
                    )
                }
            }
            updateDevices()
            triggerServiceUpdate()
            publishState()
        }
    }

    private fun setHandoffError(error: String, songId: Int?) {
        handoffError = error
        handoffErrorSongId = songId
    }

    // ================= Encrypted state stream =================

    private fun publishStateSoon(delayMs: Long = 150) {
        scope.launch {
            delay(delayMs)
            publishState()
        }
    }

    private fun publishState() {
        val current = session ?: return
        if (!current.active || !mqtt.isConnected) return
        synchronized(publishLock) {
            // Re-check inside the lock: revoke/stop may have raced us, and
            // counter assignment + publish must stay in order.
            if (session !== current || !current.active) return
            val envelope = current.sender.encrypt(stateJson(current).toString())
            if (mqtt.publish(
                    AnywhereFormat.stateTopic(current.room),
                    envelope.toByteArray(Charsets.UTF_8)
                )
            ) {
                lastPublishMs = System.currentTimeMillis()
                lastPublishedSignature = stateSignature()
            }
        }
    }

    /** {"type":"revoked"|"stopped"} as an encrypted state envelope. */
    private fun publishPlainType(
        ending: Session,
        type: String,
        queueIfOffline: Boolean
    ) {
        synchronized(publishLock) {
            val envelope = ending.sender.encrypt(
                JSONObject().put("type", type).toString()
            )
            mqtt.publish(
                AnywhereFormat.stateTopic(ending.room),
                envelope.toByteArray(Charsets.UTF_8),
                queueIfOffline = queueIfOffline
            )
        }
    }

    /** Cheap change detector so state goes out on change, not only 1s ticks. */
    private fun stateSignature(): String {
        val manager = MusicPlayerManager
        val song = manager.getActiveSong()
        return listOf(
            song?.id, manager.activeIndex.value, manager.isPlaying.value,
            manager.isShuffle.value, manager.repeatMode.value,
            manager.volume.value, manager.playbackSpeed.value,
            manager.remoteSeekNonce.value, manager.trackNonce.value,
            isOwner, streamSongId, handoffError,
            manager.playbackStatus.value.name, manager.playbackError.value,
            manager.queue.value.size,
            if (song == null) false else manager.favorites.value.contains(song.id)
        ).joinToString("|")
    }

    private fun songJson(song: Song): JSONObject = JSONObject()
        .put("id", song.id)
        .put("title", song.title)
        .put("artist", song.artist)
        .put("album", song.album)
        .put("imageUrl", song.imageUrl ?: JSONObject.NULL)
        .put("colorHex", song.colorHex)
        .put("duration", song.duration)
        // Anywhere truth: only online tracks can play on the laptop.
        .put("canStream", isOnlineUri(song.contentUri))

    /** Mirrors BridgeManager.stateJson fields, plus type/stream extras. */
    private fun stateJson(current: Session): JSONObject {
        val manager = MusicPlayerManager
        val song = manager.getActiveSong()
        val songs = manager.songs.value
        val activeIndex = manager.activeIndex.value
        // A handoff error belongs to the track it happened on.
        if (handoffError != null && handoffErrorSongId != null &&
            handoffErrorSongId != song?.id
        ) {
            handoffError = null
            handoffErrorSongId = null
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
        val json = JSONObject()
            .put("type", "state")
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
                else BridgeManager.isLikedProvider?.invoke(song)
                    ?: manager.favorites.value.contains(song.id)
            )
            .put("queue", queueJson)
            .put("upcoming", upcomingJson)
            // Single Anywhere session: owner is only ever phone/you here.
            .put("owner", if (isOwner) "you" else "phone")
            .put(
                "ownerName",
                when {
                    isOwner -> current.deviceName
                    else -> manager.remoteOwnerName.value ?: JSONObject.NULL
                }
            )
            .put("deviceName", current.deviceName)
            .put("seekNonce", manager.remoteSeekNonce.value)
            .put("trackNonce", manager.trackNonce.value)
            .put("serverTime", System.currentTimeMillis())
        val url = streamUrl
        if (isOwner && url != null && streamSongId != null &&
            streamSongId == song?.id
        ) {
            json.put("streamUrl", url)
            json.put("streamSongId", streamSongId)
        }
        handoffError?.let { json.put("handoffError", it) }
        return json
    }

    // ================= Devices / foreground service =================

    private fun updateDevices() {
        val current = session
        _devices.value = if (current != null && current.active) {
            listOf(
                BridgeDevice(
                    id = current.id,
                    name = current.deviceName,
                    ip = "Anywhere relay",
                    lastSeenMs = current.lastSeenMs,
                    isOwner = isOwner,
                    verificationCode = current.verificationCode
                )
            )
        } else {
            emptyList()
        }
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
            Log.w(TAG, "Could not update foreground service: ${e.javaClass.simpleName}")
        }
    }
}
