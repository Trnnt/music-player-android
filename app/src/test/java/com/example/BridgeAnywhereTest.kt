package com.example

import com.example.bridge.AnywhereEnvelope
import com.example.bridge.AnywhereFormat
import com.example.bridge.BridgeCrypto
import com.example.bridge.MqttCodec
import com.example.bridge.MqttPacket
import com.example.bridge.MqttStreamDecoder
import com.example.bridge.PairingGate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bridge Anywhere (v1.6) pure-logic tests: MQTT packet codec, encrypted
 * envelope + replay protection, room/code/link format, pairing gate.
 * No Android APIs are touched by the code under test.
 */
class BridgeAnywhereTest {

    // ---- MQTT codec ----

    @Test fun connectRoundtrip() {
        val bytes = MqttCodec.encodeConnect("muzik-test123", keepAliveSec = 30, cleanSession = true)
        // Fixed header: CONNECT (0x10) + remaining length, then "MQTT", level 4.
        assertEquals(0x10, bytes[0].toInt() and 0xFF)
        assertEquals("MQTT", String(bytes, 4, 4, Charsets.UTF_8))
        assertEquals(4, bytes[8].toInt() and 0xFF)
        val parsed = MqttCodec.parsePacket(bytes) as MqttPacket.Connect
        assertEquals("muzik-test123", parsed.clientId)
        assertEquals(30, parsed.keepAliveSec)
        assertTrue(parsed.cleanSession)
        assertEquals(4, parsed.protocolLevel)
    }

    @Test fun subscribeRoundtrip() {
        val topics = listOf(
            "muzik/bridge/v1/abc/hello" to 1,
            "muzik/bridge/v1/abc/cmd" to 1
        )
        val bytes = MqttCodec.encodeSubscribe(packetId = 7, topics = topics)
        assertEquals(0x82, bytes[0].toInt() and 0xFF) // SUBSCRIBE + reserved flags
        val parsed = MqttCodec.parsePacket(bytes) as MqttPacket.Subscribe
        assertEquals(7, parsed.packetId)
        assertEquals(topics, parsed.topics)
    }

    @Test fun unsubscribeRoundtrip() {
        val bytes = MqttCodec.encodeUnsubscribe(9, listOf("a/b", "c/d"))
        assertEquals(0xA2, bytes[0].toInt() and 0xFF)
        val parsed = MqttCodec.parsePacket(bytes) as MqttPacket.Unsubscribe
        assertEquals(9, parsed.packetId)
        assertEquals(listOf("a/b", "c/d"), parsed.topics)
    }

    @Test fun publishQos1Roundtrip() {
        val payload = "{\"ctr\":0}".toByteArray(Charsets.UTF_8)
        val bytes = MqttCodec.encodePublish(
            topic = "muzik/bridge/v1/abc/state",
            payload = payload,
            qos = 1,
            packetId = 4242
        )
        assertEquals(0x32, bytes[0].toInt() and 0xFF) // PUBLISH, QoS 1, no dup/retain
        val parsed = MqttCodec.parsePacket(bytes) as MqttPacket.Publish
        assertEquals("muzik/bridge/v1/abc/state", parsed.topic)
        assertArrayEquals(payload, parsed.payload)
        assertEquals(1, parsed.qos)
        assertEquals(4242, parsed.packetId)
        assertFalse(parsed.dup)
        assertFalse(parsed.retain)
    }

    @Test fun publishQos0HasNoPacketId() {
        val bytes = MqttCodec.encodePublish("a/b", byteArrayOf(1, 2, 3), qos = 0)
        val parsed = MqttCodec.parsePacket(bytes) as MqttPacket.Publish
        assertEquals(0, parsed.qos)
        assertNull(parsed.packetId)
        assertArrayEquals(byteArrayOf(1, 2, 3), parsed.payload)
    }

    @Test fun publishLargePayloadUsesMultiByteRemainingLength() {
        val payload = ByteArray(500) { (it % 251).toByte() }
        val bytes = MqttCodec.encodePublish("muzik/bridge/v1/abc/state", payload, qos = 1, packetId = 3)
        val parsed = MqttCodec.parsePacket(bytes) as MqttPacket.Publish
        assertArrayEquals(payload, parsed.payload)
        assertEquals(3, parsed.packetId)
    }

    @Test fun remainingLengthEncodingBoundaries() {
        assertArrayEquals(byteArrayOf(0), MqttCodec.encodeRemainingLength(0))
        assertArrayEquals(byteArrayOf(127), MqttCodec.encodeRemainingLength(127))
        assertArrayEquals(
            byteArrayOf(0x80.toByte(), 0x01),
            MqttCodec.encodeRemainingLength(128)
        )
        assertArrayEquals(
            byteArrayOf(0xFF.toByte(), 0x7F),
            MqttCodec.encodeRemainingLength(16_383)
        )
        assertArrayEquals(
            byteArrayOf(0x80.toByte(), 0x80.toByte(), 0x01),
            MqttCodec.encodeRemainingLength(16_384)
        )
    }

    @Test fun smallPacketsEncodeAndParse() {
        assertArrayEquals(byteArrayOf(0xC0.toByte(), 0), MqttCodec.encodePingreq())
        assertArrayEquals(byteArrayOf(0xE0.toByte(), 0), MqttCodec.encodeDisconnect())
        assertTrue(MqttCodec.parsePacket(MqttCodec.encodePingreq()) is MqttPacket.Pingreq)
        assertTrue(MqttCodec.parsePacket(MqttCodec.encodeDisconnect()) is MqttPacket.Disconnect)

        val puback = MqttCodec.parsePacket(MqttCodec.encodePuback(65535)) as MqttPacket.Puback
        assertEquals(65535, puback.packetId)

        // CONNACK accepted, as a broker sends it.
        val connack = MqttCodec.parsePacket(byteArrayOf(0x20, 0x02, 0x00, 0x00))
            as MqttPacket.Connack
        assertFalse(connack.sessionPresent)
        assertEquals(0, connack.returnCode)

        // SUBACK granting QoS 1 for two topics.
        val suback = MqttCodec.parsePacket(byteArrayOf(0x90.toByte(), 0x04, 0x00, 0x07, 0x01, 0x01))
            as MqttPacket.Suback
        assertEquals(7, suback.packetId)
        assertEquals(listOf(1, 1), suback.grantedQos)

        assertTrue(
            MqttCodec.parsePacket(byteArrayOf(0xD0.toByte(), 0x00)) is MqttPacket.Pingresp
        )
    }

    @Test fun malformedPacketsParseToNull() {
        assertNull(MqttCodec.parsePacket(ByteArray(0)))
        assertNull(MqttCodec.parsePacket(byteArrayOf(0x10)))
        // Truncated publish body.
        val publish = MqttCodec.encodePublish("a/b", ByteArray(10), qos = 1, packetId = 1)
        assertNull(MqttCodec.parsePacket(publish.copyOf(publish.size - 5)))
        // QoS 3 is reserved/invalid.
        assertNull(MqttCodec.parsePacket(byteArrayOf(0x36, 0x00)))
    }

    @Test fun streamDecoderSplitsAndJoinsFrames() {
        val first = MqttCodec.encodePublish("a/one", "hello".toByteArray(), qos = 1, packetId = 1)
        val second = MqttCodec.encodePuback(2)
        val decoder = MqttStreamDecoder()

        // Byte-by-byte feed of the first packet: nothing until complete.
        var packets: List<MqttPacket> = emptyList()
        for (i in first.indices) {
            packets = decoder.feed(byteArrayOf(first[i]))
            if (i < first.size - 1) assertTrue(packets.isEmpty())
        }
        assertEquals(1, packets.size)
        assertEquals("a/one", (packets[0] as MqttPacket.Publish).topic)

        // Two packets in one frame come out together, in order.
        val joined = decoder.feed(second + first)
        assertEquals(2, joined.size)
        assertTrue(joined[0] is MqttPacket.Puback)
        assertTrue(joined[1] is MqttPacket.Publish)
    }

    // ---- Envelope + replay ----

    private fun sessionKeys(): BridgeCrypto.SessionKeys {
        val phone = BridgeCrypto.generateKeyPair()
        val browser = BridgeCrypto.generateKeyPair()
        val phonePub = BridgeCrypto.encodePublicKey(phone)
        val browserPub = BridgeCrypto.encodePublicKey(browser)
        val sharedPhone = BridgeCrypto.deriveSharedSecret(phone, browserPub)
        val sharedBrowser = BridgeCrypto.deriveSharedSecret(browser, phonePub)
        assertNotNull(sharedPhone)
        assertArrayEquals(sharedPhone, sharedBrowser)
        val phoneKeys = BridgeCrypto.deriveSessionKeys(sharedPhone!!, phonePub, browserPub)
        val browserKeys = BridgeCrypto.deriveSessionKeys(sharedBrowser!!, phonePub, browserPub)
        assertArrayEquals(phoneKeys.aesKey, browserKeys.aesKey)
        assertEquals(phoneKeys.verificationCode, browserKeys.verificationCode)
        assertTrue(phoneKeys.verificationCode.matches(Regex("\\d{3} \\d{3}")))
        return phoneKeys
    }

    @Test fun envelopeRoundtripCountersStartAtZero() {
        val keys = sessionKeys()
        val sender = AnywhereEnvelope.Sender(keys.aesKey, AnywhereEnvelope.PHONE_PREFIX)
        val receiver = AnywhereEnvelope.Receiver(keys.aesKey, AnywhereEnvelope.PHONE_PREFIX)

        val first = sender.encrypt("{\"type\":\"state\"}")
        assertTrue(first.startsWith("{\"ctr\":0,\"data\":\""))
        assertEquals("{\"type\":\"state\"}", receiver.decrypt(first))
        assertEquals(0L, receiver.lastSeenCtr())

        val second = sender.encrypt("second")
        assertTrue(second.startsWith("{\"ctr\":1,\"data\":\""))
        assertEquals("second", receiver.decrypt(second))
        assertEquals(1L, sender.currentCtr())
    }

    @Test fun envelopeReplayAndOldCountersDropped() {
        val keys = sessionKeys()
        val sender = AnywhereEnvelope.Sender(keys.aesKey, AnywhereEnvelope.WEB_PREFIX)
        val receiver = AnywhereEnvelope.Receiver(keys.aesKey, AnywhereEnvelope.WEB_PREFIX)

        val e0 = sender.encrypt("zero")
        val e1 = sender.encrypt("one")
        assertEquals("zero", receiver.decrypt(e0))
        assertNull(receiver.decrypt(e0)) // exact replay
        assertEquals("one", receiver.decrypt(e1))
        assertNull(receiver.decrypt(e0)) // older counter after newer
        assertNull(receiver.decrypt(e1)) // replay of latest
    }

    @Test fun envelopeTamperAndWrongDirectionDroppedWithoutLockout() {
        val keys = sessionKeys()
        val sender = AnywhereEnvelope.Sender(keys.aesKey, AnywhereEnvelope.WEB_PREFIX)
        val receiver = AnywhereEnvelope.Receiver(keys.aesKey, AnywhereEnvelope.WEB_PREFIX)

        val good0 = sender.encrypt("good-0")
        assertEquals("good-0", receiver.decrypt(good0))

        // Tampered ciphertext at the next counter: dropped, and lastSeen
        // must not advance or the real next message would be locked out.
        val good1 = sender.encrypt("good-1")
        val (ctr, ciphertext) = AnywhereEnvelope.parseEnvelope(good1)!!
        val tampered = ciphertext.copyOf()
        tampered[0] = (tampered[0].toInt() xor 0x01).toByte()
        assertNull(receiver.decrypt(AnywhereEnvelope.formatEnvelope(ctr, tampered)))
        assertEquals(0L, receiver.lastSeenCtr())
        assertEquals("good-1", receiver.decrypt(good1))

        // A garbage envelope claiming a huge counter cannot lock us out.
        assertNull(
            receiver.decrypt(
                AnywhereEnvelope.formatEnvelope(999_999L, ByteArray(32) { 7 })
            )
        )
        val good2 = sender.encrypt("good-2")
        assertEquals("good-2", receiver.decrypt(good2))

        // Direction prefixes are not interchangeable.
        val phoneSender = AnywhereEnvelope.Sender(keys.aesKey, AnywhereEnvelope.PHONE_PREFIX)
        val webReceiver = AnywhereEnvelope.Receiver(keys.aesKey, AnywhereEnvelope.WEB_PREFIX)
        assertNull(webReceiver.decrypt(phoneSender.encrypt("wrong direction")))
    }

    @Test fun envelopeMalformedDropped() {
        val keys = sessionKeys()
        val receiver = AnywhereEnvelope.Receiver(keys.aesKey, AnywhereEnvelope.WEB_PREFIX)
        assertNull(receiver.decrypt(""))
        assertNull(receiver.decrypt("not json"))
        assertNull(receiver.decrypt("{\"ctr\":-1,\"data\":\"AAAA\"}"))
        assertNull(receiver.decrypt("{\"ctr\":0}"))
        assertNull(receiver.decrypt("{\"data\":\"AAAA\"}"))
        assertNull(AnywhereEnvelope.parseEnvelope("{\"ctr\":0,\"data\":\"!!!\"}"))
        val parsed = AnywhereEnvelope.parseEnvelope("{\"ctr\": 5, \"data\": \"AQID\"}")
        assertNotNull(parsed)
        assertEquals(5L, parsed!!.first)
        assertArrayEquals(byteArrayOf(1, 2, 3), parsed.second)
    }

    // ---- Format + pairing gate ----

    @Test fun roomAndCodeFormat() {
        assertTrue(AnywhereFormat.isValidRoom(BridgeCrypto.randomHex(16)))
        assertTrue(AnywhereFormat.isValidRoom("0123456789abcdef0123456789abcdef"))
        assertFalse(AnywhereFormat.isValidRoom("0123456789abcdef")) // too short
        assertFalse(AnywhereFormat.isValidRoom("0123456789ABCDEF0123456789ABCDEF")) // uppercase
        assertFalse(AnywhereFormat.isValidRoom("zzzz56789abcdef0123456789abcdef0"))
        assertFalse(AnywhereFormat.isValidRoom(""))

        assertTrue(AnywhereFormat.isValidCode("123456"))
        assertTrue(AnywhereFormat.isValidCode(BridgeCrypto.randomPin()))
        assertFalse(AnywhereFormat.isValidCode("12345"))
        assertFalse(AnywhereFormat.isValidCode("1234567"))
        assertFalse(AnywhereFormat.isValidCode("12a456"))
    }

    @Test fun topicsAndLinkMatchSpec() {
        val room = "0123456789abcdef0123456789abcdef"
        assertEquals("muzik/bridge/v1/$room/hello", AnywhereFormat.helloTopic(room))
        assertEquals("muzik/bridge/v1/$room/pair", AnywhereFormat.pairTopic(room))
        assertEquals("muzik/bridge/v1/$room/cmd", AnywhereFormat.cmdTopic(room))
        assertEquals("muzik/bridge/v1/$room/state", AnywhereFormat.stateTopic(room))
        assertEquals("muzik/bridge/v1/code/123456", AnywhereFormat.codeTopic("123456"))
        assertEquals(
            "https://rawcdn.githack.com/Trnnt/music-player-android/main/" +
                "bridge-web/index.html#r=$room&k=PUBKEY&c=123456",
            AnywhereFormat.link(room, "PUBKEY", "123456")
        )
    }

    @Test fun pairingGateFirstHelloWinsAndExpires() {
        val gate = PairingGate(expiresAtMs = 1_000L)
        assertTrue(gate.tryHello("first", nowMs = 500L))
        assertFalse(gate.tryHello("second", nowMs = 600L))
        assertEquals("first", gate.pending())

        gate.clear() // deny: a new hello may try while material is valid
        assertTrue(gate.tryHello("third", nowMs = 900L))

        val expired = PairingGate(expiresAtMs = 1_000L)
        assertFalse(expired.tryHello("late", nowMs = 1_001L))
        assertTrue(expired.isExpired(1_001L))
        assertFalse(expired.isExpired(1_000L))
        assertNull(expired.pending())
    }
}
