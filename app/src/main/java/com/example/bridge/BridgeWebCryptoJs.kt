package com.example.bridge

/**
 * Pure-JS cryptography embedded in the Bridge web page.
 *
 * Why not WebCrypto? crypto.subtle is restricted to secure contexts, and
 * http://<phone-LAN-IP> is not a secure context in Chrome, so ECDH and
 * AES-GCM via crypto.subtle are simply unavailable on the LAN address the
 * laptop opens. (window.crypto.getRandomValues IS available and is used
 * for key generation.) This file therefore implements the same primitives
 * in plain JS: SHA-256, HMAC/HKDF, AES-256-GCM and P-256 ECDH (BigInt).
 *
 * It is verified, not theatre: NIST AES-GCM and RFC 5869 HKDF test vectors
 * plus ECDH/AES-GCM interop against Java JCA were run in Node before
 * shipping. No external scripts are loaded; everything is inline so the
 * page works offline on the LAN.
 */
internal object BridgeWebCryptoJs {
    // __BRIDGE_CRYPTO_JS_START__
    val JS: String = """
var MBCrypto = (function () {
  'use strict';
  function utf8(s) { return new TextEncoder().encode(s); }
  function fromUtf8(b) { return new TextDecoder().decode(b); }
  function concat(a, b) { var o = new Uint8Array(a.length + b.length); o.set(a); o.set(b, a.length); return o; }
  var B64 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
  function b64urlEncode(bytes) {
    var out = '';
    for (var i = 0; i < bytes.length; i += 3) {
      var a = bytes[i], b = i + 1 < bytes.length ? bytes[i + 1] : 0, c = i + 2 < bytes.length ? bytes[i + 2] : 0;
      var n = (a << 16) | (b << 8) | c;
      out += B64[(n >> 18) & 63] + B64[(n >> 12) & 63];
      if (i + 1 < bytes.length) out += B64[(n >> 6) & 63];
      if (i + 2 < bytes.length) out += B64[n & 63];
    }
    return out;
  }
  function b64urlDecode(text) {
    var clean = String(text).replace(/=+$/, '');
    var out = [], buffer = 0, bits = 0;
    for (var i = 0; i < clean.length; i++) {
      var v = B64.indexOf(clean[i]);
      if (v < 0) throw new Error('bad base64');
      buffer = (buffer << 6) | v; bits += 6;
      if (bits >= 8) { bits -= 8; out.push((buffer >> bits) & 255); }
    }
    return new Uint8Array(out);
  }
  function randomBytes(n) { var b = new Uint8Array(n); window.crypto.getRandomValues(b); return b; }

  // ---- SHA-256 ----
  var SHAK = [
    0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
    0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
    0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
    0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
    0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
    0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
    0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
    0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2];
  function rotr(x, n) { return (x >>> n) | (x << (32 - n)); }
  function sha256(msg) {
    var H = [0x6a09e667,0xbb67ae85,0x3c6ef372,0xa54ff53a,0x510e527f,0x9b05688c,0x1f83d9ab,0x5be0cd19];
    var bitLen = msg.length * 8;
    var paddedLen = (((msg.length + 9 + 63) >> 6) << 6);
    var data = new Uint8Array(paddedLen);
    data.set(msg); data[msg.length] = 0x80;
    var dv = new DataView(data.buffer);
    dv.setUint32(paddedLen - 4, bitLen >>> 0);
    dv.setUint32(paddedLen - 8, Math.floor(bitLen / 4294967296));
    var w = new Int32Array(64);
    for (var block = 0; block < paddedLen; block += 64) {
      var t;
      for (t = 0; t < 16; t++) w[t] = dv.getInt32(block + t * 4);
      for (t = 16; t < 64; t++) {
        var s0 = rotr(w[t-15],7) ^ rotr(w[t-15],18) ^ (w[t-15] >>> 3);
        var s1 = rotr(w[t-2],17) ^ rotr(w[t-2],19) ^ (w[t-2] >>> 10);
        w[t] = (w[t-16] + s0 + w[t-7] + s1) | 0;
      }
      var a=H[0],b=H[1],c=H[2],d=H[3],e=H[4],f=H[5],g=H[6],h=H[7];
      for (t = 0; t < 64; t++) {
        var S1 = rotr(e,6) ^ rotr(e,11) ^ rotr(e,25);
        var ch = (e & f) ^ (~e & g);
        var temp1 = (h + S1 + ch + SHAK[t] + w[t]) | 0;
        var S0 = rotr(a,2) ^ rotr(a,13) ^ rotr(a,22);
        var maj = (a & b) ^ (a & c) ^ (b & c);
        var temp2 = (S0 + maj) | 0;
        h=g; g=f; f=e; e=(d+temp1)|0; d=c; c=b; b=a; a=(temp1+temp2)|0;
      }
      H[0]=(H[0]+a)|0; H[1]=(H[1]+b)|0; H[2]=(H[2]+c)|0; H[3]=(H[3]+d)|0;
      H[4]=(H[4]+e)|0; H[5]=(H[5]+f)|0; H[6]=(H[6]+g)|0; H[7]=(H[7]+h)|0;
    }
    var out = new Uint8Array(32);
    var odv = new DataView(out.buffer);
    for (var i = 0; i < 8; i++) odv.setInt32(i * 4, H[i]);
    return out;
  }
  function hmacSha256(key, data) {
    var k = key.length > 64 ? sha256(key) : key;
    var ipad = new Uint8Array(64), opad = new Uint8Array(64);
    for (var i = 0; i < 64; i++) {
      var kb = i < k.length ? k[i] : 0;
      ipad[i] = kb ^ 0x36; opad[i] = kb ^ 0x5c;
    }
    return sha256(concat(opad, sha256(concat(ipad, data))));
  }
  function hkdfSha256(ikm, salt, info, length) {
    var effectiveSalt = salt.length ? salt : new Uint8Array(32);
    var prk = hmacSha256(effectiveSalt, ikm);
    var out = new Uint8Array(length), t = new Uint8Array(0), offset = 0, counter = 1;
    while (offset < length) {
      t = hmacSha256(prk, concat(concat(t, info), new Uint8Array([counter])));
      var take = Math.min(t.length, length - offset);
      out.set(t.subarray(0, take), offset);
      offset += take; counter++;
    }
    return out;
  }

  // ---- AES-256 (encrypt direction only, as GCM needs) ----
  var SBOX = (function () {
    var exp = new Uint8Array(512), log = new Uint8Array(256), x = 1, i;
    for (i = 0; i < 255; i++) {
      exp[i] = x; log[x] = i;
      x ^= (x << 1) & 255; if (x & 256) x ^= 0x11b; x &= 255;
      // multiply by 3 in GF(2^8): x*3 = x*2 ^ x, recomputed cleanly below
    }
    // Rebuild tables with generator 3 the straightforward way.
    x = 1;
    for (i = 0; i < 255; i++) {
      exp[i] = x; log[x] = i;
      var x2 = (x << 1) & 255; if (x & 128) x2 ^= 0x1b;
      x = (x2 ^ x) & 255;
    }
    for (i = 255; i < 512; i++) exp[i] = exp[i - 255];
    var sbox = new Uint8Array(256);
    for (i = 0; i < 256; i++) {
      var inv = i === 0 ? 0 : exp[255 - log[i]];
      var s = inv;
      s ^= ((inv << 1) | (inv >> 7)) & 255;
      s ^= ((inv << 2) | (inv >> 6)) & 255;
      s ^= ((inv << 3) | (inv >> 5)) & 255;
      s ^= ((inv << 4) | (inv >> 4)) & 255;
      sbox[i] = (s ^ 0x63) & 255;
    }
    return sbox;
  })();
  function xtime(a) { return ((a << 1) ^ (a & 128 ? 0x1b : 0)) & 255; }
  function aesKeyExpand(key) {
    var Nk = key.length / 4, Nr = Nk + 6, w = new Uint8Array(16 * (Nr + 1));
    w.set(key);
    var rcon = 1;
    for (var i = Nk; i < 4 * (Nr + 1); i++) {
      var t0 = w[(i-1)*4], t1 = w[(i-1)*4+1], t2 = w[(i-1)*4+2], t3 = w[(i-1)*4+3];
      if (i % Nk === 0) {
        var tmp = t0;
        t0 = SBOX[t1] ^ rcon; t1 = SBOX[t2]; t2 = SBOX[t3]; t3 = SBOX[tmp];
        rcon = xtime(rcon);
      } else if (Nk > 6 && i % Nk === 4) {
        t0 = SBOX[t0]; t1 = SBOX[t1]; t2 = SBOX[t2]; t3 = SBOX[t3];
      }
      w[i*4]   = w[(i-Nk)*4]   ^ t0;
      w[i*4+1] = w[(i-Nk)*4+1] ^ t1;
      w[i*4+2] = w[(i-Nk)*4+2] ^ t2;
      w[i*4+3] = w[(i-Nk)*4+3] ^ t3;
    }
    return { roundKeys: w, rounds: Nr };
  }
  function aesEncryptBlock(expanded, input) {
    var s = new Uint8Array(16), rk = expanded.roundKeys, Nr = expanded.rounds, i, r, c;
    for (i = 0; i < 16; i++) s[i] = input[i] ^ rk[i];
    for (r = 1; r <= Nr; r++) {
      for (i = 0; i < 16; i++) s[i] = SBOX[s[i]];
      var t = new Uint8Array(16);
      for (c = 0; c < 4; c++) for (i = 0; i < 4; i++) t[c*4+i] = s[((c+i)%4)*4+i];
      s = t;
      if (r < Nr) {
        for (c = 0; c < 4; c++) {
          var a0=s[c*4], a1=s[c*4+1], a2=s[c*4+2], a3=s[c*4+3];
          s[c*4]   = xtime(a0) ^ (xtime(a1) ^ a1) ^ a2 ^ a3;
          s[c*4+1] = a0 ^ xtime(a1) ^ (xtime(a2) ^ a2) ^ a3;
          s[c*4+2] = a0 ^ a1 ^ xtime(a2) ^ (xtime(a3) ^ a3);
          s[c*4+3] = (xtime(a0) ^ a0) ^ a1 ^ a2 ^ xtime(a3);
        }
      }
      for (i = 0; i < 16; i++) s[i] ^= rk[r*16+i];
    }
    return s;
  }

  // ---- AES-GCM ----
  var GHASH_R = BigInt('0xe1000000000000000000000000000000');
  function bytesToBigInt(bytes) {
    var v = 0n;
    for (var i = 0; i < bytes.length; i++) v = (v << 8n) | BigInt(bytes[i]);
    return v;
  }
  function bigIntToBytes(v, len) {
    var out = new Uint8Array(len);
    for (var i = len - 1; i >= 0; i--) { out[i] = Number(v & 255n); v >>= 8n; }
    return out;
  }
  function gfMul(x, y) {
    var z = 0n, v = y;
    for (var i = 0; i < 128; i++) {
      if ((x >> BigInt(127 - i)) & 1n) z ^= v;
      if (v & 1n) v = (v >> 1n) ^ GHASH_R; else v >>= 1n;
    }
    return z;
  }
  function ghash(h, aad, ct) {
    var H = bytesToBigInt(h), y = 0n, i, block;
    function absorb(data) {
      for (var off = 0; off < data.length; off += 16) {
        block = new Uint8Array(16);
        block.set(data.subarray(off, Math.min(off + 16, data.length)));
        y = gfMul(y ^ bytesToBigInt(block), H);
      }
    }
    absorb(aad); absorb(ct);
    var lenBlock = new Uint8Array(16), dv = new DataView(lenBlock.buffer);
    dv.setUint32(4, aad.length * 8); dv.setUint32(12, ct.length * 8);
    y = gfMul(y ^ bytesToBigInt(lenBlock), H);
    return bigIntToBytes(y, 16);
  }
  function gcmCrypt(expanded, nonce, data) {
    var counter = new Uint8Array(16);
    counter.set(nonce); counter[15] = 1;
    var out = new Uint8Array(data.length);
    for (var off = 0; off < data.length; off += 16) {
      // inc32
      var dv = new DataView(counter.buffer);
      dv.setUint32(12, (dv.getUint32(12) + 1) >>> 0);
      var keystream = aesEncryptBlock(expanded, counter);
      var take = Math.min(16, data.length - off);
      for (var i = 0; i < take; i++) out[off + i] = data[off + i] ^ keystream[i];
    }
    return out;
  }
  function aesGcmEncrypt(key, nonce, plaintext, aad) {
    var expanded = aesKeyExpand(key);
    var ct = gcmCrypt(expanded, nonce, plaintext);
    var h = aesEncryptBlock(expanded, new Uint8Array(16));
    var s = ghash(h, aad, ct);
    var j0 = new Uint8Array(16); j0.set(nonce); j0[15] = 1;
    var ej0 = aesEncryptBlock(expanded, j0);
    var tag = new Uint8Array(16);
    for (var i = 0; i < 16; i++) tag[i] = s[i] ^ ej0[i];
    return concat(ct, tag);
  }
  function aesGcmDecrypt(key, nonce, ctAndTag, aad) {
    if (ctAndTag.length < 16) throw new Error('ciphertext too short');
    var ct = ctAndTag.subarray(0, ctAndTag.length - 16);
    var tag = ctAndTag.subarray(ctAndTag.length - 16);
    var expanded = aesKeyExpand(key);
    var h = aesEncryptBlock(expanded, new Uint8Array(16));
    var s = ghash(h, aad, ct);
    var j0 = new Uint8Array(16); j0.set(nonce); j0[15] = 1;
    var ej0 = aesEncryptBlock(expanded, j0);
    var diff = 0;
    for (var i = 0; i < 16; i++) diff |= (s[i] ^ ej0[i]) ^ tag[i];
    if (diff !== 0) throw new Error('authentication failed');
    return gcmCrypt(expanded, nonce, ct);
  }

  // ---- P-256 ECDH (Jacobian coordinates, BigInt) ----
  var P  = BigInt('0xffffffff00000001000000000000000000000000ffffffffffffffffffffffff');
  var PA = P - 3n;
  var PB = BigInt('0x5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b');
  var GX = BigInt('0x6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296');
  var GY = BigInt('0x4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5');
  var PN = BigInt('0xffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551');
  function mod(a) { var r = a % P; return r < 0n ? r + P : r; }
  function modInv(a) {
    var e = P - 2n, base = mod(a), result = 1n;
    while (e > 0n) {
      if (e & 1n) result = (result * base) % P;
      base = (base * base) % P; e >>= 1n;
    }
    return result;
  }
  function pointDouble(pt) {
    if (!pt || pt.y === 0n) return null;
    var xx = mod(pt.x * pt.x), yy = mod(pt.y * pt.y), yyyy = mod(yy * yy), zz = mod(pt.z * pt.z);
    var s = mod(2n * (mod((pt.x + yy) * (pt.x + yy)) - xx - yyyy));
    var m = mod(3n * mod(pt.x - zz) * mod(pt.x + zz));
    var t = mod(m * m - 2n * s);
    var y3 = mod(m * mod(s - t) - 8n * yyyy);
    var z3 = mod(mod((pt.y + pt.z) * (pt.y + pt.z)) - yy - zz);
    return { x: t, y: y3, z: z3 };
  }
  function pointAdd(p1, p2) {
    if (!p1) return p2;
    if (!p2) return p1;
    var z1z1 = mod(p1.z * p1.z), z2z2 = mod(p2.z * p2.z);
    var u1 = mod(p1.x * z2z2), u2 = mod(p2.x * z1z1);
    var s1 = mod(p1.y * p2.z * z2z2), s2 = mod(p2.y * p1.z * z1z1);
    if (u1 === u2) {
      if (s1 !== s2) return null;
      return pointDouble(p1);
    }
    var h = mod(u2 - u1);
    var i = mod(4n * h * h);
    var j = mod(h * i);
    var r = mod(2n * mod(s2 - s1));
    var v = mod(u1 * i);
    var x3 = mod(r * r - j - 2n * v);
    var y3 = mod(r * mod(v - x3) - 2n * s1 * j);
    var z3 = mod(mod(mod((p1.z + p2.z) * (p1.z + p2.z)) - z1z1 - z2z2) * h);
    return { x: x3, y: y3, z: z3 };
  }
  function scalarMult(k, pt) {
    var result = null, addend = pt;
    while (k > 0n) {
      if (k & 1n) result = pointAdd(result, addend);
      addend = pointDouble(addend);
      k >>= 1n;
    }
    return result;
  }
  function toAffine(pt) {
    if (!pt) return null;
    var zInv = modInv(pt.z), zInv2 = mod(zInv * zInv), zInv3 = mod(zInv2 * zInv);
    return { x: mod(pt.x * zInv2), y: mod(pt.y * zInv3) };
  }
  function bigIntTo32(v) { return bigIntToBytes(v, 32); }
  function generateKeyPair() {
    var priv;
    do {
      priv = bytesToBigInt(randomBytes(32)) % (PN - 1n) + 1n;
    } while (priv === 0n);
    var pub = toAffine(scalarMult(priv, { x: GX, y: GY, z: 1n }));
    var raw = new Uint8Array(65);
    raw[0] = 4; raw.set(bigIntTo32(pub.x), 1); raw.set(bigIntTo32(pub.y), 33);
    return { privateKey: priv, publicKeyRaw: raw };
  }
  function deriveSharedSecret(privateKey, peerPublicKeyRaw) {
    if (!peerPublicKeyRaw || peerPublicKeyRaw.length !== 65 || peerPublicKeyRaw[0] !== 4) {
      throw new Error('bad peer public key');
    }
    var x = bytesToBigInt(peerPublicKeyRaw.subarray(1, 33));
    var y = bytesToBigInt(peerPublicKeyRaw.subarray(33, 65));
    if (x >= P || y >= P) throw new Error('peer key out of range');
    var lhs = mod(y * y);
    var rhs = mod(mod(x * x * x) + PA * x + PB);
    if (lhs !== rhs) throw new Error('peer key not on curve');
    var shared = toAffine(scalarMult(privateKey, { x: x, y: y, z: 1n }));
    if (!shared) throw new Error('invalid shared secret');
    return bigIntTo32(shared.x);
  }
  function deriveSessionKeys(sharedSecret, phonePublicKeyRaw, browserPublicKeyRaw) {
    var salt = sha256(concat(phonePublicKeyRaw, browserPublicKeyRaw));
    var aesKey = hkdfSha256(sharedSecret, salt, utf8('muzik-bridge-v1 session'), 32);
    var codeBytes = hkdfSha256(sharedSecret, salt, utf8('muzik-bridge-v1 verify'), 4);
    var codeValue = ((codeBytes[0] << 24) | (codeBytes[1] << 16) |
      (codeBytes[2] << 8) | codeBytes[3]) >>> 0;
    var code = String(codeValue % 1000000).padStart(6, '0');
    return { aesKey: aesKey, verificationCode: code.substring(0, 3) + ' ' + code.substring(3) };
  }
  function nonceFor(prefix, counter) {
    var nonce = new Uint8Array(12);
    nonce.set(prefix.subarray(0, 4), 0);
    var c = BigInt(counter);
    for (var i = 7; i >= 0; i--) { nonce[4 + i] = Number(c & 255n); c >>= 8n; }
    return nonce;
  }

  return {
    utf8: utf8, fromUtf8: fromUtf8, concat: concat,
    b64urlEncode: b64urlEncode, b64urlDecode: b64urlDecode,
    randomBytes: randomBytes, sha256: sha256, hkdfSha256: hkdfSha256,
    aesGcmEncrypt: aesGcmEncrypt, aesGcmDecrypt: aesGcmDecrypt,
    generateKeyPair: generateKeyPair, deriveSharedSecret: deriveSharedSecret,
    deriveSessionKeys: deriveSessionKeys, nonceFor: nonceFor
  };
})();
"""
    // __BRIDGE_CRYPTO_JS_END__
}
