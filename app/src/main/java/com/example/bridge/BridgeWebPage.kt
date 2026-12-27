package com.example.bridge

/**
 * The MuZik Bridge web player: one self-contained page served by the phone.
 * No external scripts, fonts or CDN — it works offline on the LAN and the
 * only network traffic is to the phone itself (plus artwork images).
 *
 * Pairing: the QR fragment carries a one-time nonce + the phone's ephemeral
 * ECDH public key; manual pairing uses the short-lived PIN. Either way the
 * browser and phone derive an AES-256-GCM session key (pure-JS crypto, see
 * BridgeWebCryptoJs — WebCrypto is unavailable on LAN-IP HTTP), the user
 * compares the verification code and approves on the phone, and every API
 * payload after that is encrypted with replay-proof counters. Session keys
 * live only in this tab's memory; reloading the page means pairing again.
 */
internal object BridgeWebPage {

    val HTML: String
        get() = HEAD + BridgeWebCryptoJs.JS + APP

    private const val HEAD = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>MuZik Bridge</title>
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  :root { --green:#1ed760; --bg:#121212; --card:#1f1f1f; --surface:#2a2a2a;
          --text:#ffffff; --muted:#b3b3b3; --red:#e22134; }
  body { font-family: -apple-system, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
         background: var(--bg); color: var(--text); min-height: 100vh; overflow-x: hidden; }
  #bgArt { position: fixed; inset: -60px; background-size: cover; background-position: center;
           filter: blur(60px) brightness(.45); transform: scale(1.15); z-index: 0;
           transition: background-image .6s ease; }
  #bgShade { position: fixed; inset: 0; z-index: 1;
             background: linear-gradient(180deg, rgba(18,18,18,.35), rgba(18,18,18,.92) 75%); }
  #app { position: relative; z-index: 2; max-width: 1080px; margin: 0 auto; padding: 20px 24px 48px; }
  header { display: flex; align-items: center; gap: 12px; padding: 8px 0 20px; }
  .logo { width: 38px; height: 38px; border-radius: 50%; background: var(--green);
          display: flex; align-items: center; justify-content: center; flex: none; }
  .logo svg { width: 20px; height: 20px; fill: #000; }
  header h1 { font-size: 20px; font-weight: 800; letter-spacing: .2px; }
  header .sub { color: var(--muted); font-size: 13px; }
  #lockBadge { margin-left: auto; display: flex; align-items: center; gap: 7px;
               background: rgba(30,215,96,.14); color: var(--green); border: 1px solid rgba(30,215,96,.45);
               padding: 7px 13px; border-radius: 999px; font-size: 13px; font-weight: 700; white-space: nowrap; }
  #lockBadge svg { width: 14px; height: 14px; fill: var(--green); }
  #lockBadge.waiting { background: rgba(255,255,255,.08); color: var(--muted); border-color: var(--surface); }
  #lockBadge.waiting svg { fill: var(--muted); }

  /* Pairing */
  #pairCard { max-width: 460px; margin: 6vh auto 0; background: rgba(31,31,31,.94);
              border: 1px solid var(--surface); border-radius: 20px; padding: 34px 32px;
              text-align: center; box-shadow: 0 24px 60px rgba(0,0,0,.55); }
  #pairCard h2 { font-size: 24px; font-weight: 800; margin-bottom: 10px; }
  #pairCard p { color: var(--muted); font-size: 15px; line-height: 1.55; }
  #verifyCode { font-size: 44px; font-weight: 800; letter-spacing: 6px; margin: 22px 0 6px;
                color: var(--green); font-variant-numeric: tabular-nums; }
  .spinner { width: 38px; height: 38px; margin: 22px auto 6px; border-radius: 50%;
             border: 4px solid var(--surface); border-top-color: var(--green);
             animation: spin .8s linear infinite; }
  @keyframes spin { to { transform: rotate(360deg); } }
  #pinInput { width: 100%; margin: 20px 0 14px; padding: 16px; font-size: 30px; text-align: center;
              letter-spacing: 10px; font-weight: 800; color: var(--text); background: #0a0a0a;
              border: 1px solid var(--surface); border-radius: 14px; outline: none; }
  #pinInput:focus { border-color: var(--green); }
  .primaryBtn { width: 100%; padding: 15px; border: none; border-radius: 999px; cursor: pointer;
                background: var(--green); color: #000; font-size: 16px; font-weight: 800; }
  .primaryBtn:hover { filter: brightness(1.08); }
  .primaryBtn:disabled { opacity: .45; cursor: default; }
  .ghostBtn { width: 100%; padding: 13px; margin-top: 12px; border-radius: 999px; cursor: pointer;
              background: transparent; color: var(--text); border: 1px solid var(--surface);
              font-size: 15px; font-weight: 700; }
  #pairError { color: #ff8a94; font-size: 14px; margin-top: 16px; line-height: 1.5; display: none; }
  .hidden { display: none !important; }

  /* Player */
  #player { display: grid; grid-template-columns: minmax(300px, 440px) 1fr; gap: 40px; align-items: start; }
  @media (max-width: 820px) { #player { grid-template-columns: 1fr; gap: 24px; } }
  #artWrap { position: relative; width: 100%; aspect-ratio: 1; border-radius: 16px; overflow: hidden;
             background: var(--card); box-shadow: 0 24px 60px rgba(0,0,0,.6); }
  #artImg { width: 100%; height: 100%; object-fit: cover; display: block; }
  #artFallback { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center;
                 font-size: 110px; font-weight: 800; color: rgba(255,255,255,.85); }
  #contextLabel { color: var(--muted); font-size: 12px; font-weight: 700; letter-spacing: 2px;
                  text-transform: uppercase; margin-bottom: 8px; }
  #songTitle { font-size: clamp(28px, 4vw, 40px); font-weight: 800; line-height: 1.15;
               white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  #songArtist { color: var(--muted); font-size: 18px; margin-top: 6px;
                white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  #ownerBanner { margin-top: 18px; padding: 13px 16px; border-radius: 12px; font-size: 14px;
                 background: rgba(30,215,96,.13); border: 1px solid rgba(30,215,96,.4); line-height: 1.5; }
  #errorBanner { margin-top: 14px; padding: 13px 16px; border-radius: 12px; font-size: 14px;
                 background: rgba(226,33,52,.14); border: 1px solid rgba(226,33,52,.55); line-height: 1.5; }
  #seekRow { margin-top: 26px; }
  input[type=range] { -webkit-appearance: none; appearance: none; width: 100%; height: 5px;
                      border-radius: 3px; background: var(--surface); outline: none; cursor: pointer; }
  input[type=range]::-webkit-slider-thumb { -webkit-appearance: none; width: 15px; height: 15px;
                      border-radius: 50%; background: #fff; cursor: pointer; }
  input[type=range]::-moz-range-thumb { width: 15px; height: 15px; border: none;
                      border-radius: 50%; background: #fff; cursor: pointer; }
  #timeRow { display: flex; justify-content: space-between; color: var(--muted);
             font-size: 13px; margin-top: 8px; font-variant-numeric: tabular-nums; }
  #controls { display: flex; align-items: center; justify-content: space-between; margin-top: 14px; }
  .ctlBtn { background: none; border: none; cursor: pointer; color: var(--muted);
            width: 52px; height: 52px; display: flex; align-items: center; justify-content: center;
            border-radius: 50%; position: relative; }
  .ctlBtn svg { width: 27px; height: 27px; fill: currentColor; }
  .ctlBtn.big svg { width: 40px; height: 40px; }
  .ctlBtn:hover { color: #fff; }
  .ctlBtn.active { color: var(--green); }
  .ctlBtn.active::after { content: ''; position: absolute; bottom: 4px; left: 50%;
                          transform: translateX(-50%); width: 5px; height: 5px;
                          border-radius: 50%; background: var(--green); }
  #playBtn { width: 72px; height: 72px; border-radius: 50%; background: #fff; border: none;
             cursor: pointer; display: flex; align-items: center; justify-content: center; flex: none; }
  #playBtn svg { width: 34px; height: 34px; fill: #000; }
  #playBtn:hover { transform: scale(1.05); }
  #secondaryRow { display: flex; align-items: center; gap: 8px; margin-top: 16px; }
  .miniBtn { background: none; border: none; cursor: pointer; color: var(--muted);
             width: 46px; height: 46px; display: flex; align-items: center; justify-content: center;
             border-radius: 50%; font-size: 13px; font-weight: 800; }
  .miniBtn svg { width: 23px; height: 23px; fill: currentColor; }
  .miniBtn:hover { color: #fff; }
  .miniBtn.active { color: var(--green); }
  #volumeWrap { display: flex; align-items: center; gap: 10px; flex: 1; margin-left: 8px; }
  #volumeWrap svg { width: 20px; height: 20px; fill: var(--muted); flex: none; }
  #handoffBtn { width: 100%; margin-top: 24px; padding: 16px; border-radius: 999px; cursor: pointer;
                font-size: 16px; font-weight: 800; border: 1px solid rgba(30,215,96,.55);
                background: rgba(30,215,96,.15); color: var(--green); }
  #handoffBtn:hover { background: rgba(30,215,96,.25); }
  #handoffBtn:disabled { opacity: .4; cursor: default; }
  #queueCard { background: rgba(31,31,31,.88); border: 1px solid var(--surface);
               border-radius: 16px; padding: 18px; margin-top: 26px; }
  #queueCard h3 { font-size: 16px; font-weight: 800; margin-bottom: 12px; }
  .queueItem { display: flex; align-items: center; gap: 13px; padding: 9px 8px;
               border-radius: 10px; cursor: pointer; }
  .queueItem:hover { background: rgba(255,255,255,.06); }
  .queueItem img, .queueThumb { width: 46px; height: 46px; border-radius: 7px; object-fit: cover;
               background: var(--surface); flex: none; display: flex; align-items: center;
               justify-content: center; font-weight: 800; color: rgba(255,255,255,.8); }
  .queueMeta { min-width: 0; flex: 1; }
  .queueTitle { font-size: 15px; font-weight: 700; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .queueArtist { color: var(--muted); font-size: 13px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .queueDur { color: var(--muted); font-size: 13px; font-variant-numeric: tabular-nums; }
  #queueEmpty { color: var(--muted); font-size: 14px; padding: 6px 8px; }
  #connState { color: var(--muted); font-size: 13px; margin-top: 16px; text-align: center; }
  #connState.bad { color: #ff8a94; }
</style>
</head>
<body>
<div id="bgArt"></div><div id="bgShade"></div>
<div id="app">
  <header>
    <div class="logo"><svg viewBox="0 0 24 24"><path d="M12 3v10.55A4 4 0 1 0 14 17V7h4V3h-6z"/></svg></div>
    <div><h1>MuZik Bridge</h1><div class="sub" id="deviceSub">Cross-play from your phone</div></div>
    <div id="lockBadge" class="waiting">
      <svg viewBox="0 0 24 24"><path d="M18 8h-1V6a5 5 0 0 0-10 0v2H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10a2 2 0 0 0-2-2zm-6 9a2 2 0 1 1 0-4 2 2 0 0 1 0 4zm3.1-9H8.9V6a3.1 3.1 0 0 1 6.2 0v2z"/></svg>
      <span id="lockText">Not paired</span>
    </div>
  </header>

  <section id="pairCard">
    <div id="pairPinView">
      <h2>Pair with your phone</h2>
      <p>Open <b>MuZik Bridge</b> on your phone and scan the QR code, or type the
         6-digit code shown there. Codes expire in 60 seconds and work only once.</p>
      <input id="pinInput" inputmode="numeric" autocomplete="one-time-code"
             maxlength="6" placeholder="000000">
      <button class="primaryBtn" id="pinBtn">Pair securely</button>
    </div>
    <div id="pairWaitView" class="hidden">
      <h2>Confirm on your phone</h2>
      <p>Check this code matches the one on your phone, then tap <b>Approve</b> there.</p>
      <div id="verifyCode">--- ---</div>
      <div class="spinner"></div>
      <p>Waiting for approval…</p>
    </div>
    <div id="pairDoneView" class="hidden">
      <h2 id="pairDoneTitle">Pairing ended</h2>
      <p id="pairDoneText"></p>
      <button class="ghostBtn" id="pairRetryBtn">Try again</button>
    </div>
    <div id="pairError"></div>
  </section>

  <section id="player" class="hidden">
    <div>
      <div id="artWrap">
        <div id="artFallback">M</div>
        <img id="artImg" alt="">
      </div>
      <div id="queueCard">
        <h3 id="queueTitle">Up Next</h3>
        <div id="queueList"></div>
        <div id="queueEmpty" class="hidden">Queue is empty. Songs you queue on the phone appear here.</div>
      </div>
    </div>
    <div>
      <div id="contextLabel">MuZik</div>
      <div id="songTitle">Nothing playing</div>
      <div id="songArtist">Pick a song on your phone</div>
      <div id="ownerBanner" class="hidden"></div>
      <div id="errorBanner" class="hidden"></div>
      <div id="seekRow">
        <input type="range" id="seekBar" min="0" max="100" value="0" step="0.1">
        <div id="timeRow"><span id="elapsed">0:00</span><span id="remaining">-0:00</span></div>
      </div>
      <div id="controls">
        <button class="ctlBtn" id="shuffleBtn" title="Shuffle"><svg viewBox="0 0 24 24"><path d="M10.59 9.17 5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z"/></svg></button>
        <button class="ctlBtn big" id="prevBtn" title="Previous"><svg viewBox="0 0 24 24"><path d="M6 6h2v12H6zm3.5 6 8.5 6V6z"/></svg></button>
        <button id="playBtn" title="Play / pause"><svg id="playIcon" viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg></button>
        <button class="ctlBtn big" id="nextBtn" title="Next"><svg viewBox="0 0 24 24"><path d="M16 6h2v12h-2zM6 18l8.5-6L6 6z"/></svg></button>
        <button class="ctlBtn" id="repeatBtn" title="Repeat"><svg viewBox="0 0 24 24"><path d="M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z"/></svg></button>
      </div>
      <div id="secondaryRow">
        <button class="miniBtn" id="likeBtn" title="Like"><svg viewBox="0 0 24 24"><path d="M12 21s-7.5-4.7-10-9.3C.4 8.6 2.3 5 5.7 5c2 0 3.4 1.1 4.3 2.4h4C15 6.1 16.4 5 18.4 5c3.4 0 5.3 3.6 3.6 6.7C19.5 16.3 12 21 12 21z" transform="scale(.92) translate(1,0)"/></svg></button>
        <button class="miniBtn" id="speedBtn" title="Playback speed">1.0x</button>
        <div id="volumeWrap">
          <svg viewBox="0 0 24 24"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3a4.5 4.5 0 0 0-2.5-4v8a4.5 4.5 0 0 0 2.5-4z"/></svg>
          <input type="range" id="volumeBar" min="0" max="1" step="0.01" value="0.8">
        </div>
      </div>
      <button id="handoffBtn">Play on this device</button>
      <div id="connState">Connected to your phone · encrypted session</div>
    </div>
  </section>
</div>
<audio id="audio" preload="auto"></audio>
<script>
"""

    private const val APP = """
(function () {
  'use strict';
  var C = MBCrypto;
  var el = function (id) { return document.getElementById(id); };
  var audio = el('audio');

  // ---------- Session state (memory only; reload = pair again) ----------
  var session = null; // {sid, aesKey, clientCtr, serverCtr, deviceName}
  var state = null;
  var stateFetchedAt = 0;
  var pollTimer = null, heartbeatTimer = null;
  var loadedKey = null, loadingKey = null, streamTokenAt = 0, errorReportedFor = null;
  var lastSeekNonce = -1, queueSignature = '', pollFailures = 0;
  var seeking = false, volumeTimer = null;

  function deviceName() {
    var ua = navigator.userAgent;
    var browser = /Edg\//.test(ua) ? 'Edge' : /OPR\//.test(ua) ? 'Opera' :
      /Chrome\//.test(ua) ? 'Chrome' : /Firefox\//.test(ua) ? 'Firefox' :
      /Safari\//.test(ua) ? 'Safari' : 'Browser';
    var os = /Windows/.test(ua) ? 'Windows' : /Macintosh|Mac OS/.test(ua) ? 'Mac' :
      /Android/.test(ua) ? 'Android' : /iPhone|iPad/.test(ua) ? 'iOS' :
      /Linux/.test(ua) ? 'Linux' : 'device';
    return browser + ' on ' + os;
  }

  function showPairError(msg) {
    var e = el('pairError');
    e.textContent = msg;
    e.style.display = msg ? 'block' : 'none';
  }
  function pairView(name) {
    el('pairPinView').classList.toggle('hidden', name !== 'pin');
    el('pairWaitView').classList.toggle('hidden', name !== 'wait');
    el('pairDoneView').classList.toggle('hidden', name !== 'done');
  }
  function pairEnded(title, text) {
    el('pairDoneTitle').textContent = title;
    el('pairDoneText').textContent = text;
    pairView('done');
    setLock('Not paired', true);
  }
  function setLock(text, waiting) {
    el('lockText').textContent = text;
    el('lockBadge').classList.toggle('waiting', !!waiting);
  }

  // ---------- Pairing ----------
  function startPairing(proof, phonePubRaw) {
    showPairError('');
    setLock('Pairing securely…', true);
    var keyPair = C.generateKeyPair();
    var shared, keys;
    try {
      shared = C.deriveSharedSecret(keyPair.privateKey, phonePubRaw);
      keys = C.deriveSessionKeys(shared, phonePubRaw, keyPair.publicKeyRaw);
    } catch (e) {
      showPairError('Secure pairing failed in this browser. Try Chrome or Edge, updated.');
      setLock('Not paired', true);
      return;
    }
    el('verifyCode').textContent = keys.verificationCode;
    pairView('wait');
    var ct = C.aesGcmEncrypt(keys.aesKey, C.nonceFor(C.utf8('MBc1'), 0),
      C.utf8(JSON.stringify(proof)), C.utf8('muzik-pair-v1'));
    fetch('/api/pair', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        browserPub: C.b64urlEncode(keyPair.publicKeyRaw),
        deviceName: deviceName(),
        ct: C.b64urlEncode(ct)
      })
    }).then(function (r) { return r.json().then(function (j) { return { ok: r.ok, body: j }; }); })
      .then(function (res) {
        if (!res.ok) throw pairingError(res.body && res.body.error);
        var plain = decryptEnvelope(keys.aesKey, res.body, 'muzik-pair-v1', -1);
        session = {
          sid: null, pairingId: plain.pairingId, aesKey: keys.aesKey,
          clientCtr: 0, serverCtr: res.body.ctr, deviceName: deviceName()
        };
        pollPairStatus();
      })
      .catch(function (err) {
        pairEnded('Pairing failed', err.message);
      });
  }

  function pairingError(code) {
    var messages = {
      code_expired: 'That code expired. Scan the new QR code on your phone, or type the new PIN.',
      pairing_busy: 'Another device is pairing right now. Wait a few seconds and try again.',
      locked_out: 'Too many wrong PIN attempts. Wait a minute, then use the new code on your phone.',
      pairing_failed: 'That code was not accepted. Check the code on your phone and try again.'
    };
    return new Error(messages[code] || 'Pairing failed. Check both devices are on the same Wi-Fi.');
  }

  function decryptEnvelope(aesKey, envelope, aadText, lastServerCtr) {
    if (!envelope || typeof envelope.ctr !== 'number' || envelope.ctr <= lastServerCtr) {
      throw new Error('Replayed or invalid response rejected.');
    }
    var plain = C.aesGcmDecrypt(aesKey, C.nonceFor(C.utf8('MBs1'), envelope.ctr),
      C.b64urlDecode(envelope.ct), C.utf8(aadText));
    return JSON.parse(C.fromUtf8(plain));
  }

  function pollPairStatus() {
    if (!session) return;
    session.clientCtr += 1;
    var ct = C.aesGcmEncrypt(session.aesKey, C.nonceFor(C.utf8('MBc1'), session.clientCtr),
      C.utf8(JSON.stringify({ check: 'status' })), C.utf8('muzik-pair-v1'));
    fetch('/api/pair/status', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        pairingId: session.pairingId, ctr: session.clientCtr, ct: C.b64urlEncode(ct)
      })
    }).then(function (r) { return r.json().then(function (j) { return { ok: r.ok, body: j }; }); })
      .then(function (res) {
        if (!res.ok) throw new Error('Pairing session ended. Scan the QR code again.');
        var plain = decryptEnvelope(session.aesKey, res.body, 'muzik-pair-v1', session.serverCtr);
        session.serverCtr = res.body.ctr;
        if (plain.status === 'approved') {
          session.sid = plain.sessionId;
          onPaired();
        } else if (plain.status === 'denied') {
          session = null;
          pairEnded('Pairing denied', 'The phone denied this device. If that was not you, someone else tried to pair — your music is safe.');
        } else if (plain.status === 'expired') {
          session = null;
          pairEnded('Pairing expired', 'Approval timed out. Scan the new QR code on your phone to try again.');
        } else {
          setTimeout(pollPairStatus, 800);
        }
      })
      .catch(function (err) {
        session = null;
        pairEnded('Pairing failed', err.message);
      });
  }

  function onPaired() {
    el('pairCard').classList.add('hidden');
    el('player').classList.remove('hidden');
    el('deviceSub').textContent = session.deviceName + ' · paired with your phone';
    setLock('Encrypted session', false);
    refreshState();
    pollTimer = setInterval(refreshState, 600);
    heartbeatTimer = setInterval(sendHeartbeat, 1000);
  }

  // ---------- Encrypted API ----------
  function call(method, params) {
    if (!session || !session.sid) return Promise.reject(new Error('not paired'));
    session.clientCtr += 1;
    var ctr = session.clientCtr;
    var payload = params || {};
    payload.method = method;
    payload.ts = Date.now();
    var aad = 'MB1:' + session.sid + ':' + ctr;
    var ct = C.aesGcmEncrypt(session.aesKey, C.nonceFor(C.utf8('MBc1'), ctr),
      C.utf8(JSON.stringify(payload)), C.utf8(aad));
    return fetch('/api/call', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sid: session.sid, ctr: ctr, ct: C.b64urlEncode(ct) })
    }).then(function (r) {
      return r.json().then(function (j) { return { ok: r.ok, status: r.status, body: j }; });
    }).then(function (res) {
      if (!res.ok) {
        var err = new Error((res.body && res.body.error) || 'request failed');
        err.code = res.body && res.body.error;
        throw err;
      }
      var plain = decryptEnvelope(session.aesKey, res.body,
        'MB1:' + session.sid + ':' + res.body.ctr, session.serverCtr);
      session.serverCtr = res.body.ctr;
      return plain;
    });
  }

  function refreshState() {
    if (!session || !session.sid) return;
    call('state', {}).then(function (res) {
      pollFailures = 0;
      el('connState').textContent = 'Connected to your phone · encrypted session';
      el('connState').classList.remove('bad');
      if (res.ok && res.state) applyState(res.state);
    }).catch(function (err) {
      pollFailures += 1;
      if (err.code === 'unknown_session' || err.code === 'session_expired') {
        stopSession('This device was disconnected from the phone. Pair again to reconnect.');
      } else if (pollFailures >= 3) {
        el('connState').textContent = 'Connection lost — check both devices are on the same Wi-Fi. Retrying…';
        el('connState').classList.add('bad');
      }
    });
  }

  function stopSession(message) {
    if (pollTimer) clearInterval(pollTimer);
    if (heartbeatTimer) clearInterval(heartbeatTimer);
    pollTimer = heartbeatTimer = null;
    session = null;
    audio.pause();
    audio.removeAttribute('src');
    loadedKey = null;
    el('player').classList.add('hidden');
    el('pairCard').classList.remove('hidden');
    pairEnded('Disconnected', message);
  }

  function command(action, value, index) {
    var params = { action: action };
    if (value !== undefined) params.value = value;
    if (index !== undefined) params.index = index;
    call('command', params).then(function (res) {
      if (res.ok && res.state) applyState(res.state);
      setTimeout(refreshState, 200);
    }).catch(function () { /* poll loop surfaces connection state */ });
  }

  // ---------- State rendering ----------
  function fmt(sec) {
    sec = Math.max(0, Math.floor(sec || 0));
    return Math.floor(sec / 60) + ':' + String(sec % 60).padStart(2, '0');
  }
  function initials(title) {
    var words = String(title || 'M').trim().split(/\s+/);
    return ((words[0] || 'M')[0] + (words[1] ? words[1][0] : '')).toUpperCase();
  }

  function applyState(next) {
    var previousOwner = state ? state.owner : null;
    state = next;
    stateFetchedAt = Date.now();
    var song = next.song;

    el('contextLabel').textContent = next.context || 'MuZik';
    el('songTitle').textContent = song ? song.title : 'Nothing playing';
    el('songArtist').textContent = song ? song.artist : 'Pick a song on your phone';
    el('artFallback').textContent = song ? initials(song.title) : 'M';
    el('artFallback').style.background = song && song.colorHex ? song.colorHex : '#2a2a2a';
    var img = el('artImg');
    if (song && song.imageUrl) {
      if (img.getAttribute('data-src') !== song.imageUrl) {
        img.setAttribute('data-src', song.imageUrl);
        img.src = song.imageUrl;
        img.style.display = 'block';
        el('bgArt').style.backgroundImage = 'url("' + song.imageUrl.replace(/"/g, '') + '")';
      }
    } else {
      img.removeAttribute('data-src');
      img.removeAttribute('src');
      img.style.display = 'none';
      el('bgArt').style.backgroundImage = 'none';
    }

    el('playIcon').innerHTML = next.isPlaying
      ? '<path d="M6 5h4v14H6zM14 5h4v14h-4z"/>'
      : '<path d="M8 5v14l11-7z"/>';
    el('shuffleBtn').classList.toggle('active', !!next.shuffle);
    el('repeatBtn').classList.toggle('active', next.repeat !== 0);
    el('likeBtn').classList.toggle('active', !!next.liked);
    el('speedBtn').textContent = (Math.round(next.speed * 100) / 100) + 'x';
    if (document.activeElement !== el('volumeBar')) el('volumeBar').value = next.volume;

    var banner = el('ownerBanner');
    if (next.owner === 'you') {
      banner.textContent = 'Playing on this device. Your phone is now the remote — ' +
        'control it from either screen.';
      banner.classList.remove('hidden');
    } else if (next.owner === 'remote') {
      banner.textContent = 'Playing on ' + (next.ownerName || 'another device') +
        '. This screen is a remote control.';
      banner.classList.remove('hidden');
    } else {
      banner.classList.add('hidden');
    }

    var errBanner = el('errorBanner');
    if (next.error) {
      errBanner.textContent = next.error;
      errBanner.classList.remove('hidden');
    } else {
      errBanner.classList.add('hidden');
    }

    var handoff = el('handoffBtn');
    if (next.owner === 'you') {
      handoff.textContent = 'Bring back to phone';
      handoff.disabled = false;
    } else if (!song) {
      handoff.textContent = 'Play on this device';
      handoff.disabled = true;
    } else if (!song.canStream) {
      handoff.textContent = 'This track cannot play on another device';
      handoff.disabled = true;
    } else {
      handoff.textContent = next.owner === 'remote'
        ? 'Play on this device instead' : 'Play on this device';
      handoff.disabled = false;
    }

    renderQueue(next);
    syncAudio(next, previousOwner);
    updateProgress();
  }

  function renderQueue(next) {
    var items = (next.queue && next.queue.length) ? next.queue : (next.upcoming || []);
    var usingQueue = !!(next.queue && next.queue.length);
    var signature = (usingQueue ? 'q' : 'u') + items.map(function (s) { return s.id; }).join(',');
    if (signature === queueSignature) return;
    queueSignature = signature;
    el('queueTitle').textContent = usingQueue ? 'Up Next (queue)' : 'Up Next';
    var list = el('queueList');
    list.innerHTML = '';
    el('queueEmpty').classList.toggle('hidden', items.length > 0);
    items.forEach(function (song, i) {
      var row = document.createElement('div');
      row.className = 'queueItem';
      if (song.imageUrl) {
        var img = document.createElement('img');
        img.src = song.imageUrl;
        img.alt = '';
        row.appendChild(img);
      } else {
        var thumb = document.createElement('div');
        thumb.className = 'queueThumb';
        thumb.textContent = initials(song.title);
        if (song.colorHex) thumb.style.background = song.colorHex;
        row.appendChild(thumb);
      }
      var meta = document.createElement('div');
      meta.className = 'queueMeta';
      var title = document.createElement('div');
      title.className = 'queueTitle';
      title.textContent = song.title;
      var artist = document.createElement('div');
      artist.className = 'queueArtist';
      artist.textContent = song.artist;
      meta.appendChild(title); meta.appendChild(artist);
      row.appendChild(meta);
      var dur = document.createElement('div');
      dur.className = 'queueDur';
      dur.textContent = fmt(song.duration);
      row.appendChild(dur);
      row.addEventListener('click', function () {
        if (usingQueue) command('queuePlay', undefined, i);
        else command('playIndex', undefined, song.index);
      });
      list.appendChild(row);
    });
  }

  function currentPosition() {
    if (!state) return 0;
    if (state.owner === 'you' && loadedKey && isFinite(audio.currentTime)) {
      return audio.currentTime;
    }
    var pos = state.position || 0;
    if (state.isPlaying) pos += (Date.now() - stateFetchedAt) / 1000;
    return Math.min(pos, state.duration || pos);
  }
  function currentDuration() {
    if (state && state.owner === 'you' && isFinite(audio.duration) && audio.duration > 0) {
      return audio.duration;
    }
    return state ? (state.duration || 0) : 0;
  }
  function updateProgress() {
    if (!state || seeking) return;
    var pos = currentPosition(), dur = currentDuration();
    var bar = el('seekBar');
    bar.max = Math.max(dur, 1);
    bar.value = Math.min(pos, dur || pos);
    el('elapsed').textContent = fmt(pos);
    el('remaining').textContent = '-' + fmt(Math.max(0, dur - pos));
  }
  setInterval(updateProgress, 250);

  // ---------- Browser playback (handoff) ----------
  function syncAudio(next, previousOwner) {
    if (next.owner !== 'you') {
      if (previousOwner === 'you' || loadedKey) {
        audio.pause();
        audio.removeAttribute('src');
        audio.load();
        loadedKey = null;
        loadingKey = null;
      }
      return;
    }
    if (!next.song) return;
    audio.volume = next.volume;
    audio.playbackRate = next.speed || 1;
    audio.loop = next.repeat === 2;
    var key = next.song.id + ':' + next.trackNonce;
    if (loadedKey !== key && loadingKey !== key) {
      loadTrack(next, key);
      return;
    }
    if (next.seekNonce !== lastSeekNonce) {
      lastSeekNonce = next.seekNonce;
      if (loadedKey === key && isFinite(audio.duration)) {
        audio.currentTime = Math.min(next.position, audio.duration || next.position);
      }
    }
    if (loadedKey === key) {
      if (next.isPlaying && audio.paused && !audio.ended) {
        audio.play().catch(function () { showTapToPlay(); });
      } else if (!next.isPlaying && !audio.paused) {
        audio.pause();
      }
    }
  }

  function loadTrack(next, key) {
    loadingKey = key;
    var songId = next.song.id;
    var startPos = next.position || 0;
    var autoplay = next.isPlaying;
    call('streamToken', { songId: songId }).then(function (res) {
      if (!res.ok) throw new Error(res.message || 'stream unavailable');
      streamTokenAt = Date.now();
      audio.src = '/api/stream/' + songId + '?st=' + encodeURIComponent(res.token);
      audio.load();
      var onMeta = function () {
        audio.removeEventListener('loadedmetadata', onMeta);
        if (startPos > 0 && isFinite(audio.duration)) {
          audio.currentTime = Math.min(startPos, Math.max(0, audio.duration - 0.5));
        }
        loadedKey = key;
        loadingKey = null;
        lastSeekNonce = state ? state.seekNonce : -1;
        if (autoplay) audio.play().catch(function () { showTapToPlay(); });
        sendHeartbeat();
      };
      audio.addEventListener('loadedmetadata', onMeta);
    }).catch(function (err) {
      loadingKey = null;
      reportStreamError('Could not start playback on this device: ' + err.message +
        ' Use "Bring back to phone" to keep listening there.');
    });
  }

  function showTapToPlay() {
    var banner = el('errorBanner');
    banner.textContent = 'Your browser needs one tap to start audio here — press play.';
    banner.classList.remove('hidden');
  }

  function reportStreamError(message) {
    var key = state && state.song ? state.song.id + ':' + state.trackNonce : 'none';
    if (errorReportedFor === key) return;
    errorReportedFor = key;
    var banner = el('errorBanner');
    banner.textContent = message;
    banner.classList.remove('hidden');
    call('error', { message: message }).catch(function () {});
  }

  function sendHeartbeat() {
    if (!session || !session.sid || !state || state.owner !== 'you' || !state.song) return;
    call('heartbeat', {
      songId: state.song.id,
      position: Math.floor(audio.currentTime || 0),
      duration: isFinite(audio.duration) ? Math.floor(audio.duration) : state.duration,
      playing: !audio.paused && !audio.ended
    }).catch(function () {});
  }

  audio.addEventListener('ended', function () {
    if (!state || state.owner !== 'you' || !state.song) return;
    if (state.repeat === 2) return; // audio.loop handles it
    loadedKey = null;
    call('ended', { songId: state.song.id }).then(function (res) {
      if (res.ok && res.state) applyState(res.state);
      setTimeout(refreshState, 250);
    }).catch(function () {});
  });
  audio.addEventListener('error', function () {
    if (!state || state.owner !== 'you' || !audio.getAttribute('src')) return;
    // Stream tokens expire after 5 minutes; one silent refresh attempt.
    if (Date.now() - streamTokenAt > 4 * 60 * 1000 && loadedKey) {
      var key = loadedKey;
      loadedKey = null;
      loadTrack(state, key);
      return;
    }
    reportStreamError('Playback on this device failed (stream error). ' +
      'Bring it back to the phone or press play to retry.');
  });
  audio.addEventListener('play', sendHeartbeat);
  audio.addEventListener('pause', sendHeartbeat);
  audio.addEventListener('seeked', sendHeartbeat);

  // ---------- Controls ----------
  el('playBtn').addEventListener('click', function () {
    if (state && state.owner === 'you' && loadedKey && audio.paused && state.isPlaying) {
      audio.play().catch(function () {});
      el('errorBanner').classList.add('hidden');
      return;
    }
    command('toggle');
  });
  el('nextBtn').addEventListener('click', function () { command('next'); });
  el('prevBtn').addEventListener('click', function () { command('prev'); });
  el('shuffleBtn').addEventListener('click', function () { command('shuffle'); });
  el('repeatBtn').addEventListener('click', function () { command('repeat'); });
  el('likeBtn').addEventListener('click', function () { command('like'); });
  el('speedBtn').addEventListener('click', function () {
    var speeds = [1, 1.25, 1.5, 2, 0.75];
    var current = state ? state.speed : 1;
    var idx = speeds.indexOf(current);
    command('speed', speeds[(idx + 1) % speeds.length]);
  });
  var seekBar = el('seekBar');
  seekBar.addEventListener('input', function () {
    seeking = true;
    el('elapsed').textContent = fmt(parseFloat(seekBar.value));
    el('remaining').textContent = '-' + fmt(Math.max(0, currentDuration() - parseFloat(seekBar.value)));
  });
  seekBar.addEventListener('change', function () {
    var target = Math.floor(parseFloat(seekBar.value));
    seeking = false;
    if (state && state.owner === 'you' && loadedKey) audio.currentTime = target;
    command('seek', target);
  });
  el('volumeBar').addEventListener('input', function (e) {
    var value = parseFloat(e.target.value);
    if (state && state.owner === 'you') audio.volume = value;
    if (volumeTimer) clearTimeout(volumeTimer);
    volumeTimer = setTimeout(function () { command('volume', value); }, 250);
  });

  el('handoffBtn').addEventListener('click', function () {
    if (!state) return;
    if (state.owner === 'you') {
      var position = Math.floor(audio.currentTime || state.position || 0);
      var playing = !audio.paused && !audio.ended;
      call('bringback', { position: position, playing: playing }).then(function (res) {
        audio.pause();
        audio.removeAttribute('src');
        loadedKey = null;
        if (res.ok && res.state) applyState(res.state);
        setTimeout(refreshState, 250);
      }).catch(function () {});
    } else {
      call('handoff', {}).then(function (res) {
        if (!res.ok) {
          var banner = el('errorBanner');
          banner.textContent = res.message || 'Handoff failed.';
          banner.classList.remove('hidden');
          return;
        }
        if (res.state) applyState(res.state);
        setTimeout(refreshState, 200);
      }).catch(function () {});
    }
  });

  // ---------- Pairing entry points ----------
  el('pinBtn').addEventListener('click', function () {
    var pin = el('pinInput').value.replace(/\D/g, '');
    if (pin.length !== 6) {
      showPairError('Type the 6-digit code shown on your phone.');
      return;
    }
    el('pinBtn').disabled = true;
    fetch('/api/pair-info').then(function (r) {
      return r.json().then(function (j) { return { ok: r.ok, body: j }; });
    }).then(function (res) {
      el('pinBtn').disabled = false;
      if (!res.ok) throw pairingError(res.body && res.body.error);
      startPairing({ pin: pin }, C.b64urlDecode(res.body.phonePub));
    }).catch(function (err) {
      el('pinBtn').disabled = false;
      showPairError(err.message);
    });
  });
  el('pinInput').addEventListener('keydown', function (e) {
    if (e.key === 'Enter') el('pinBtn').click();
  });
  el('pairRetryBtn').addEventListener('click', function () { location.reload(); });

  var fragment = location.hash || '';
  var pairMatch = fragment.match(/#pair=([0-9a-f]+)\.([A-Za-z0-9_-]+)/);
  if (pairMatch) {
    // Remove the one-time secret from the address bar/history immediately.
    history.replaceState(null, '', location.pathname);
    try {
      startPairing({ nonce: pairMatch[1] }, C.b64urlDecode(pairMatch[2]));
    } catch (e) {
      pairEnded('Pairing failed', 'That QR code could not be read. Scan the fresh code on your phone.');
    }
  }
})();
</script>
</body>
</html>
"""
}
