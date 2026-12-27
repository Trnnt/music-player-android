package com.example.bridge

import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * MuZik Bridge session cryptography (v1.3 security upgrade).
 *
 * Threat model: an attacker on the same Wi-Fi can sniff plain HTTP, replay
 * captured requests, and screenshot an old pairing QR. Defences:
 *  - one-time, 60-second pairing nonce/PIN (handled in BridgeManager),
 *  - ephemeral ECDH (P-256) key exchange authenticated out-of-band by the
 *    phone public key inside the QR code and by a verification code the
 *    user compares on phone vs laptop before approving,
 *  - HKDF-SHA256 session key, AES-256-GCM encrypted API payloads with
 *    counter-derived unique nonces and monotonic counters (replay-proof).
 *
 * The browser side cannot use WebCrypto here: crypto.subtle requires a
 * secure context and http://<LAN-IP> is not one in Chrome. The served page
 * therefore embeds a small pure-JS implementation of the same primitives
 * (see BridgeWebCryptoJs), verified against NIST/RFC test vectors and
 * JCA interop. This file is the phone side, using JCA only, and is kept
 * free of Android APIs so it can be unit-tested on a plain JVM.
 */
object BridgeCrypto {

    private val random = SecureRandom()

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also { random.nextBytes(it) }

    fun randomHex(byteCount: Int): String =
        randomBytes(byteCount).joinToString("") { "%02x".format(it) }

    /** 6-digit pairing PIN. */
    fun randomPin(): String = "%06d".format(random.nextInt(1_000_000))

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean =
        MessageDigest.isEqual(a, b)

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    // ---------- Base64url (no padding), pure Kotlin for minSdk 24 ----------

    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun b64urlEncode(data: ByteArray): String {
        val sb = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i + 3 <= data.size) {
            val n = (data[i].toInt() and 0xFF shl 16) or
                (data[i + 1].toInt() and 0xFF shl 8) or (data[i + 2].toInt() and 0xFF)
            sb.append(B64[n shr 18 and 63]).append(B64[n shr 12 and 63])
                .append(B64[n shr 6 and 63]).append(B64[n and 63])
            i += 3
        }
        when (data.size - i) {
            1 -> {
                val n = data[i].toInt() and 0xFF shl 16
                sb.append(B64[n shr 18 and 63]).append(B64[n shr 12 and 63])
            }
            2 -> {
                val n = (data[i].toInt() and 0xFF shl 16) or (data[i + 1].toInt() and 0xFF shl 8)
                sb.append(B64[n shr 18 and 63]).append(B64[n shr 12 and 63])
                    .append(B64[n shr 6 and 63])
            }
        }
        return sb.toString()
    }

    fun b64urlDecode(text: String): ByteArray? {
        val clean = text.trim().trimEnd('=')
        if (clean.isEmpty() || clean.length % 4 == 1) return null
        val out = ArrayList<Byte>(clean.length * 3 / 4 + 3)
        var buffer = 0
        var bits = 0
        for (c in clean) {
            val v = B64.indexOf(c)
            if (v < 0) return null
            buffer = buffer shl 6 or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add((buffer shr bits and 0xFF).toByte())
            }
        }
        return ByteArray(out.size) { out[it] }
    }

    // ---------- ECDH P-256 ----------

    fun generateKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), random)
        return generator.generateKeyPair()
    }

    /** Raw uncompressed point encoding: 0x04 || X(32) || Y(32). */
    fun encodePublicKey(keyPair: KeyPair): ByteArray {
        val pub = keyPair.public as ECPublicKey
        val out = ByteArray(65)
        out[0] = 0x04
        copyPadded(pub.w.affineX, out, 1)
        copyPadded(pub.w.affineY, out, 33)
        return out
    }

    private fun copyPadded(value: BigInteger, out: ByteArray, offset: Int) {
        val bytes = value.toByteArray()
        val srcPos = maxOf(0, bytes.size - 32)
        val len = minOf(32, bytes.size)
        System.arraycopy(bytes, srcPos, out, offset + (32 - len), len)
    }

    private val ecParams: ECParameterSpec by lazy {
        val ap = java.security.AlgorithmParameters.getInstance("EC")
        ap.init(ECGenParameterSpec("secp256r1"))
        ap.getParameterSpec(ECParameterSpec::class.java)
    }

    /**
     * ECDH shared secret (the X coordinate, 32 bytes) with a peer public key
     * in raw uncompressed form. Returns null for any malformed/off-curve key.
     */
    fun deriveSharedSecret(keyPair: KeyPair, peerPublicKeyRaw: ByteArray): ByteArray? {
        if (peerPublicKeyRaw.size != 65 || peerPublicKeyRaw[0] != 0x04.toByte()) return null
        return try {
            val x = BigInteger(1, peerPublicKeyRaw.copyOfRange(1, 33))
            val y = BigInteger(1, peerPublicKeyRaw.copyOfRange(33, 65))
            val params = ecParams
            val p = (params.curve.field as java.security.spec.ECFieldFp).p
            if (x >= p || y >= p) return null
            // On-curve check: y^2 = x^3 + a*x + b (mod p)
            val lhs = y.modPow(BigInteger.TWO, p)
            val rhs = x.modPow(BigInteger.valueOf(3), p)
                .add(params.curve.a.multiply(x)).add(params.curve.b).mod(p)
            if (lhs != rhs) return null
            val peerKey = KeyFactory.getInstance("EC")
                .generatePublic(ECPublicKeySpec(ECPoint(x, y), params))
            val agreement = KeyAgreement.getInstance("ECDH")
            agreement.init(keyPair.private)
            agreement.doPhase(peerKey, true)
            val secret = agreement.generateSecret()
            // JCA returns the X coordinate; normalise to exactly 32 bytes.
            when {
                secret.size == 32 -> secret
                secret.size < 32 -> ByteArray(32).also {
                    System.arraycopy(secret, 0, it, 32 - secret.size, secret.size)
                }
                else -> secret.copyOfRange(secret.size - 32, secret.size)
            }
        } catch (e: Exception) {
            null
        }
    }

    // ---------- HKDF-SHA256 (RFC 5869) ----------

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prk = hmacSha256(effectiveSalt, ikm)
        val out = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val take = minOf(t.size, length - offset)
            System.arraycopy(t, 0, out, offset, take)
            offset += take
            counter++
        }
        return out
    }

    fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    /**
     * Derive the AES-256 session key and the human verification code from
     * the ECDH secret. Salt binds the key to both public keys, so a MITM
     * substituting either key produces a different key AND a different
     * verification code on each side — which is what the user compares.
     */
    class SessionKeys(val aesKey: ByteArray, val verificationCode: String)

    fun deriveSessionKeys(
        sharedSecret: ByteArray,
        phonePublicKeyRaw: ByteArray,
        browserPublicKeyRaw: ByteArray
    ): SessionKeys {
        val salt = sha256(phonePublicKeyRaw + browserPublicKeyRaw)
        val aesKey = hkdfSha256(
            sharedSecret, salt, "muzik-bridge-v1 session".toByteArray(Charsets.UTF_8), 32
        )
        val codeBytes = hkdfSha256(
            sharedSecret, salt, "muzik-bridge-v1 verify".toByteArray(Charsets.UTF_8), 4
        )
        val codeValue = ((codeBytes[0].toInt() and 0xFF) shl 24 or
            ((codeBytes[1].toInt() and 0xFF) shl 16) or
            ((codeBytes[2].toInt() and 0xFF) shl 8) or
            (codeBytes[3].toInt() and 0xFF)).toLong() and 0xFFFFFFFFL
        val code = "%06d".format(codeValue % 1_000_000)
        return SessionKeys(aesKey, code.substring(0, 3) + " " + code.substring(3))
    }

    // ---------- AES-256-GCM envelope ----------

    /**
     * Nonce layout: 4-byte direction prefix || 8-byte big-endian counter.
     * Direction prefixes differ per sender, counters only increase, so a
     * (key, nonce) pair is never reused within a session.
     */
    fun nonceFor(directionPrefix: ByteArray, counter: Long): ByteArray {
        val nonce = ByteArray(12)
        System.arraycopy(directionPrefix, 0, nonce, 0, 4)
        for (i in 0 until 8) {
            nonce[4 + i] = (counter shr (56 - 8 * i) and 0xFF).toByte()
        }
        return nonce
    }

    fun aesGcmEncrypt(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, nonce)
        )
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        return cipher.doFinal(plaintext)
    }

    /** Returns null on any authentication failure. */
    fun aesGcmDecrypt(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        aad: ByteArray
    ): ByteArray? = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, nonce)
        )
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        cipher.doFinal(ciphertextAndTag)
    } catch (e: Exception) {
        null
    }
}
