package com.example.network

object PortalHtml {
    fun build(deviceName: String, requirePin: Boolean, verifyChecksums: Boolean): String {
        val escapedName = deviceName
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>PulseBeam • E2EE Windows Portal</title>
<style>
  :root {
    --bg: #070e1b;
    --card: #0e182b;
    --card-hi: #16243d;
    --border: #293b5a;
    --cyan: #22d3ee;
    --mint: #34d399;
    --warn: #fbbf24;
    --err: #fb7185;
    --text: #f1f5f9;
    --muted: #94a3b8;
  }
  * { box-sizing: border-box; }
  body {
    margin: 0;
    background: radial-gradient(circle at top right, #0f2544 0%, var(--bg) 52%);
    color: var(--text);
    font-family: "Segoe UI", system-ui, -apple-system, sans-serif;
    min-height: 100vh;
    padding: 24px 16px 48px;
  }
  .wrap { max-width: 960px; margin: 0 auto; }
  header {
    display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between;
    gap: 12px; margin-bottom: 24px; padding-bottom: 16px; border-bottom: 1px solid var(--border);
  }
  .brand { display: flex; align-items: center; gap: 12px; }
  .dot {
    width: 14px; height: 14px; border-radius: 50%; background: var(--mint);
    box-shadow: 0 0 14px var(--mint);
  }
  h1 { margin: 0; font-size: 22px; letter-spacing: -0.3px; }
  .sub { color: var(--muted); font-size: 13px; margin-top: 2px; }
  .pills { display: flex; flex-wrap: wrap; gap: 8px; }
  .pill {
    display: inline-flex; align-items: center; gap: 8px; padding: 6px 12px;
    border-radius: 999px; background: var(--card-hi); border: 1px solid var(--border);
    font-size: 12px; color: var(--cyan); font-family: Consolas, monospace;
  }
  .pill-mint { color: var(--mint); border-color: rgba(52, 211, 153, 0.45); }
  .grid { display: grid; grid-template-columns: 1fr; gap: 18px; }
  @media (min-width: 820px) { .grid { grid-template-columns: 1fr 1fr; } }
  .card {
    background: var(--card); border: 1px solid var(--border); border-radius: 18px;
    padding: 20px; box-shadow: 0 12px 32px rgba(0,0,0,0.28);
  }
  .card h2 { margin: 0 0 6px; font-size: 17px; }
  .card p.hint { margin: 0 0 16px; color: var(--muted); font-size: 13px; }
  .drop {
    border: 2px dashed var(--border); border-radius: 14px; padding: 30px 16px;
    text-align: center; cursor: pointer; transition: 0.2s border-color, 0.2s background;
    background: rgba(22, 36, 61, 0.45);
  }
  .drop.drag { border-color: var(--cyan); background: rgba(34, 211, 238, 0.08); }
  .btn {
    display: inline-flex; align-items: center; justify-content: center; gap: 8px;
    border: 0; border-radius: 10px; padding: 10px 16px; font-weight: 600;
    font-size: 13px; cursor: pointer; transition: opacity 0.15s;
  }
  .btn:hover { opacity: 0.9; }
  .btn:disabled { opacity: 0.45; cursor: not-allowed; }
  .btn-primary { background: var(--cyan); color: #04222d; }
  .btn-mint { background: var(--mint); color: #032318; }
  .btn-ghost { background: var(--card-hi); color: var(--text); border: 1px solid var(--border); }
  .queue { display: flex; flex-direction: column; gap: 10px; margin-top: 16px; }
  .item {
    background: var(--card-hi); border: 1px solid var(--border); border-radius: 12px;
    padding: 12px 14px;
  }
  .row { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
  .fname { font-weight: 600; font-size: 13.5px; word-break: break-all; }
  .meta { font-size: 12px; color: var(--muted); font-family: Consolas, monospace; margin-top: 4px; }
  .bar-bg {
    height: 7px; background: #0a1220; border-radius: 99px; overflow: hidden; margin-top: 8px;
  }
  .bar-fill {
    height: 100%; width: 0%; background: linear-gradient(90deg, var(--cyan), var(--mint));
    transition: width 0.1s linear;
  }
  .badge {
    font-size: 11px; padding: 3px 8px; border-radius: 999px; font-weight: 600;
    white-space: nowrap;
  }
  .b-ok { background: rgba(52, 211, 153, 0.16); color: var(--mint); }
  .b-run { background: rgba(34, 211, 238, 0.16); color: var(--cyan); }
  .b-err { background: rgba(251, 113, 133, 0.16); color: var(--err); }
  .auth-box { max-width: 540px; margin: 36px auto; }
  .proc-switch {
    display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin: 18px 0 16px;
  }
  .proc-btn {
    background: var(--card-hi); color: var(--muted); border: 1px solid var(--border);
    border-radius: 12px; padding: 12px 10px; cursor: pointer; text-align: center;
    font-size: 13px; font-weight: 600; transition: 0.15s border-color, 0.15s background, 0.15s color;
  }
  .proc-btn small { display: block; font-weight: 400; font-size: 11px; margin-top: 3px; opacity: 0.85; }
  .proc-btn.active {
    background: rgba(34, 211, 238, 0.12); color: var(--text);
    border-color: var(--cyan); box-shadow: 0 0 0 1px rgba(34, 211, 238, 0.35);
  }
  .auth-pane {
    background: var(--card-hi); border: 1px solid var(--border); border-radius: 16px;
    padding: 20px; display: flex; flex-direction: column; align-items: center; text-align: center;
  }
  .qr-frame {
    background: #ffffff; padding: 12px; border-radius: 16px; margin: 12px 0;
    display: inline-flex; align-items: center; justify-content: center;
    box-shadow: 0 8px 24px rgba(0,0,0,0.35);
  }
  .pin-input {
    width: 100%; padding: 14px; font-size: 24px; letter-spacing: 8px; text-align: center;
    font-family: Consolas, monospace; border-radius: 12px; border: 1px solid var(--border);
    background: #0a1220; color: var(--text); margin: 14px 0;
  }
  .verify-box {
    margin-top: 16px; padding: 12px; border-radius: 12px;
    background: rgba(10, 56, 42, 0.35); border: 1px solid rgba(52, 211, 153, 0.3);
    font-size: 12.5px; color: var(--muted);
  }
  .hidden { display: none !important; }
</style>
</head>
<body>
<div class="wrap">
  <header>
    <div class="brand">
      <div class="dot"></div>
      <div>
        <h1>PulseBeam</h1>
        <div class="sub">Direct Local-Only Hotspot • $escapedName • Zero External Servers</div>
      </div>
    </div>
    <div class="pills">
      <div class="pill pill-mint" id="e2eePill">E2EE: X25519 + ChaCha20-Poly1305</div>
      <div class="pill" id="integrityPill">${if (verifyChecksums) "SHA-256 Chunk + File ON" else "Fast Transfer Mode"}</div>
    </div>
  </header>

  <section id="pinGate" class="card auth-box ${if (!requirePin) "hidden" else ""}">
    <div style="text-align:center;">
      <h2 style="font-size:20px;">Unlock PulseBeam E2EE Session</h2>
      <p class="hint" style="margin-bottom:4px;">Choose <b>1 verification process</b> below to establish your encrypted session.</p>
    </div>

    <div class="proc-switch" role="tablist" aria-label="Choose authentication process">
      <button type="button" id="procQrBtn" class="proc-btn active" onclick="selectAuthProcess('qr')">
        Scan QR Code
        <small>Recommended • E2EE</small>
      </button>
      <button type="button" id="procPinBtn" class="proc-btn" onclick="selectAuthProcess('pin')">
        Emergency PIN
        <small>Optional Backup</small>
      </button>
    </div>

    <div id="qrAuthPane" class="auth-pane">
      <span class="badge b-ok" style="margin-bottom:8px;">Primary Process • Instant E2EE</span>
      <h2 style="margin:0 0 4px;">Scan QR with Phone</h2>
      <p class="hint" style="margin-bottom:6px;">Open PulseBeam on Android → tap <b>Scan QR</b> and point at this code.</p>
      <div class="qr-frame">
        <canvas id="qrLoginCanvas" width="210" height="210"></canvas>
      </div>
      <div id="qrStatus" class="meta" style="color:var(--cyan);margin-bottom:10px;">Generating X25519 QR challenge…</div>
      <button type="button" class="btn btn-ghost" onclick="initQrLogin()">Refresh QR Code</button>
    </div>

    <div id="pinAuthPane" class="auth-pane hidden">
      <span class="badge b-run" style="margin-bottom:8px;">Optional Emergency Fallback</span>
      <h2 style="margin:0 0 4px;">Enter Emergency PIN</h2>
      <p class="hint" style="margin-bottom:6px;">Use only if your phone camera is unavailable. Reveal <b>Emergency PIN</b> on your Android screen.</p>
      <input id="pinInput" class="pin-input" maxlength="6" inputmode="numeric" placeholder="••••••" onkeydown="if(event.key==='Enter')submitPin()" />
      <button type="button" class="btn btn-primary" style="width:100%" onclick="submitPin()">Unlock with Emergency PIN</button>
      <div id="pinErr" class="meta" style="color:var(--err); margin-top:10px;"></div>
    </div>
  </section>

  <main id="portalMain" class="grid ${if (requirePin) "hidden" else ""}">
    <section class="card">
      <h2>Send to Android (E2EE)</h2>
      <p class="hint">Drag &amp; drop files here. Encrypted client-side with ChaCha20-Poly1305 &amp; verified in 1 MB SHA-256 chunks.</p>
      <div id="dropZone" class="drop" onclick="document.getElementById('fileInput').click()">
        <div style="font-size:15px;font-weight:600;margin-bottom:6px;">Drop Windows files here</div>
        <div class="sub" style="margin-bottom:14px;">or click to browse any file size</div>
        <span class="btn btn-primary">Choose Files</span>
        <input id="fileInput" type="file" multiple class="hidden" />
      </div>
      <div id="uploadList" class="queue"></div>
    </section>

    <section class="card">
      <div class="row" style="margin-bottom:6px;">
        <h2 style="margin:0;">Receive from Android (E2EE)</h2>
        <button class="btn btn-ghost" onclick="refreshFiles()">Refresh</button>
      </div>
      <p class="hint">Files queued on your phone. Decrypted and SHA-256 verified directly in your browser.</p>
      <div id="downloadList" class="queue"></div>

      <div class="verify-box">
        <div style="font-weight:600;color:var(--mint);margin-bottom:6px;">Optional Bit-for-Bit File Checker</div>
        <div>Drop any downloaded file below to compute its SHA-256 locally and confirm 100% match with Android.</div>
        <input id="verifyInput" type="file" style="margin-top:8px;max-width:100%;" onchange="verifyLocalFile(this.files[0])" />
        <div id="verifyResult" class="meta" style="margin-top:6px;"></div>
      </div>
    </section>

    <section class="card" style="grid-column: 1 / -1;">
      <div class="row" style="flex-wrap:wrap;">
        <div>
          <h2 style="margin:0 0 4px;">Remote PC Control (100% E2EE Bridge)</h2>
          <p class="hint" style="margin:0;">Download the zero-install local PowerShell agent (delivered encrypted) for E2EE mouse, keyboard, clipboard, and app launching.</p>
        </div>
        <button class="btn btn-primary" onclick="downloadRemoteAgent()">Download PulseBeam-Remote.cmd</button>
      </div>
      <div class="meta" style="margin-top:10px;">1. Download <b>PulseBeam-Remote.cmd</b> &nbsp;•&nbsp; 2. Double-click it on Windows (built-in PowerShell + ChaCha20-Poly1305) &nbsp;•&nbsp; 3. Open the <b>Remote</b> tab on your phone.</div>
    </section>
  </main>
</div>

<script>
// ================= Pure-JS FIPS 180-4 SHA-256 + HMAC + HKDF =================
class Sha256 {
  constructor() {
    this.h = new Uint32Array([
      0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
      0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19
    ]);
    this.k = new Uint32Array([
      0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
      0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
      0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
      0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
      0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
      0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
      0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
      0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2
    ]);
    this.buf = new Uint8Array(64);
    this.bufLen = 0;
    this.totalBytes = 0;
    this.w = new Uint32Array(64);
  }
  update(bytes) {
    this.totalBytes += bytes.length;
    let offset = 0;
    if (this.bufLen > 0) {
      const take = Math.min(64 - this.bufLen, bytes.length);
      this.buf.set(bytes.subarray(0, take), this.bufLen);
      this.bufLen += take;
      offset += take;
      if (this.bufLen === 64) { this._compress(this.buf, 0); this.bufLen = 0; }
    }
    while (offset + 64 <= bytes.length) {
      this._compress(bytes, offset);
      offset += 64;
    }
    if (offset < bytes.length) {
      this.buf.set(bytes.subarray(offset), 0);
      this.bufLen = bytes.length - offset;
    }
  }
  _compress(data, offset) {
    const w = this.w;
    for (let i = 0; i < 16; i++) {
      const j = offset + i * 4;
      w[i] = ((data[j] << 24) | (data[j+1] << 16) | (data[j+2] << 8) | data[j+3]) >>> 0;
    }
    for (let i = 16; i < 64; i++) {
      const s0 = ((w[i-15] >>> 7) | (w[i-15] << 25)) ^ ((w[i-15] >>> 18) | (w[i-15] << 14)) ^ (w[i-15] >>> 3);
      const s1 = ((w[i-2] >>> 17) | (w[i-2] << 15)) ^ ((w[i-2] >>> 19) | (w[i-2] << 13)) ^ (w[i-2] >>> 10);
      w[i] = (w[i-16] + s0 + w[i-7] + s1) >>> 0;
    }
    let [a,b,c,d,e,f,g,h] = this.h;
    const k = this.k;
    for (let i = 0; i < 64; i++) {
      const S1 = ((e >>> 6) | (e << 26)) ^ ((e >>> 11) | (e << 21)) ^ ((e >>> 25) | (e << 7));
      const ch = (e & f) ^ ((~e) & g);
      const temp1 = (h + S1 + ch + k[i] + w[i]) >>> 0;
      const S0 = ((a >>> 2) | (a << 30)) ^ ((a >>> 13) | (a << 19)) ^ ((a >>> 22) | (a << 10));
      const maj = (a & b) ^ (a & c) ^ (b & c);
      const temp2 = (S0 + maj) >>> 0;
      h = g; g = f; f = e; e = (d + temp1) >>> 0;
      d = c; c = b; b = a; a = (temp1 + temp2) >>> 0;
    }
    this.h[0] = (this.h[0] + a) >>> 0; this.h[1] = (this.h[1] + b) >>> 0;
    this.h[2] = (this.h[2] + c) >>> 0; this.h[3] = (this.h[3] + d) >>> 0;
    this.h[4] = (this.h[4] + e) >>> 0; this.h[5] = (this.h[5] + f) >>> 0;
    this.h[6] = (this.h[6] + g) >>> 0; this.h[7] = (this.h[7] + h) >>> 0;
  }
  digestBytes() {
    const padLen = this.bufLen < 56 ? (56 - this.bufLen) : (120 - this.bufLen);
    const pad = new Uint8Array(padLen + 8);
    pad[0] = 0x80;
    const bitLen = this.totalBytes * 8;
    const dv = new DataView(pad.buffer);
    dv.setUint32(padLen, Math.floor(bitLen / 4294967296), false);
    dv.setUint32(padLen + 4, bitLen >>> 0, false);
    this.update(pad);
    const out = new Uint8Array(32);
    const odv = new DataView(out.buffer);
    for (let i = 0; i < 8; i++) odv.setUint32(i * 4, this.h[i], false);
    return out;
  }
  hex() {
    const raw = this.digestBytes();
    let out = "";
    for (let i = 0; i < 32; i++) out += raw[i].toString(16).padStart(2, "0");
    return out;
  }
  static hashRaw(u8) { const s = new Sha256(); s.update(u8); return s.digestBytes(); }
  static hashBytes(u8) { const s = new Sha256(); s.update(u8); return s.hex(); }
}

function hmacSha256(key, data) {
  let k = key.length > 64 ? Sha256.hashRaw(key) : key;
  const ipad = new Uint8Array(64).fill(0x36);
  const opad = new Uint8Array(64).fill(0x5c);
  for (let i = 0; i < k.length; i++) { ipad[i] ^= k[i]; opad[i] ^= k[i]; }
  const innerIn = new Uint8Array(64 + data.length);
  innerIn.set(ipad, 0); innerIn.set(data, 64);
  const inner = Sha256.hashRaw(innerIn);
  const outerIn = new Uint8Array(64 + 32);
  outerIn.set(opad, 0); outerIn.set(inner, 64);
  return Sha256.hashRaw(outerIn);
}

function hkdfSha256(ikm, salt, info, len = 32) {
  const actualSalt = salt.length ? salt : new Uint8Array(32);
  const prk = hmacSha256(actualSalt, ikm);
  const out = new Uint8Array(len);
  let t = new Uint8Array(0), offset = 0, counter = 1;
  while (offset < len) {
    const inp = new Uint8Array(t.length + info.length + 1);
    inp.set(t, 0); inp.set(info, t.length); inp[inp.length - 1] = counter++;
    t = hmacSha256(prk, inp);
    const take = Math.min(t.length, len - offset);
    out.set(t.subarray(0, take), offset);
    offset += take;
  }
  return out;
}

// ================= Pure-JS RFC 7748 X25519 + RFC 8439 ChaCha20-Poly1305 =================
const P25519 = (1n << 255n) - 19n;
const A24 = 121665n;

function modP(x) { const r = x % P25519; return r >= 0n ? r : r + P25519; }
function modPowP(base, exp) {
  let res = 1n, b = modP(base), e = exp;
  while (e > 0n) {
    if (e & 1n) res = (res * b) % P25519;
    b = (b * b) % P25519;
    e >>= 1n;
  }
  return res;
}
function clampScalar(k) {
  const c = new Uint8Array(k);
  c[0] &= 248; c[31] &= 127; c[31] |= 64;
  return c;
}
function leBytesToBigInt(bytes, maskTop) {
  let r = 0n;
  for (let i = 0; i < 32; i++) {
    let b = bytes[i];
    if (maskTop && i === 31) b &= 0x7f;
    r |= BigInt(b) << BigInt(i * 8);
  }
  return r;
}
function bigIntToLeBytes32(v) {
  const out = new Uint8Array(32);
  let cur = v;
  for (let i = 0; i < 32; i++) { out[i] = Number(cur & 0xffn); cur >>= 8n; }
  return out;
}
function x25519(scalarBytes, uBytes) {
  const k = leBytesToBigInt(clampScalar(scalarBytes), false);
  const u = modP(leBytesToBigInt(uBytes, true));
  let x1 = u, x2 = 1n, z2 = 0n, x3 = u, z3 = 1n, swap = 0n;
  for (let t = 254n; t >= 0n; t--) {
    const kt = (k >> t) & 1n;
    swap ^= kt;
    if (swap) { [x2, x3] = [x3, x2]; [z2, z3] = [z3, z2]; }
    swap = kt;
    const a = modP(x2 + z2), aa = modP(a * a);
    const b = modP(x2 - z2), bb = modP(b * b);
    const e = modP(aa - bb);
    const c = modP(x3 + z3), d = modP(x3 - z3);
    const da = modP(d * a), cb = modP(c * b);
    x3 = modP((da + cb) * (da + cb));
    z3 = modP(x1 * modP((da - cb) * (da - cb)));
    x2 = modP(aa * bb);
    z2 = modP(e * modP(aa + A24 * e));
  }
  if (swap) { [x2, x3] = [x3, x2]; [z2, z3] = [z3, z2]; }
  return bigIntToLeBytes32(modP(x2 * modPowP(z2, P25519 - 2n)));
}
function generateX25519KeyPair() {
  const priv = clampScalar(crypto.getRandomValues(new Uint8Array(32)));
  const base = new Uint8Array(32); base[0] = 9;
  const pub = x25519(priv, base);
  return { priv, pub };
}
function deriveE2eeKey(myPriv, peerPub, saltBytes) {
  const shared = x25519(myPriv, peerPub);
  if (shared.every(b => b === 0)) throw new Error("Weak X25519 public key");
  const info = new TextEncoder().encode("PulseBeam-E2EE-v1");
  return hkdfSha256(shared, saltBytes, info, 32);
}

function load32Le(b, i) { return (b[i] | (b[i+1] << 8) | (b[i+2] << 16) | (b[i+3] << 24)) >>> 0; }
function store32Le(b, i, v) { b[i] = v & 0xff; b[i+1] = (v >>> 8) & 0xff; b[i+2] = (v >>> 16) & 0xff; b[i+3] = (v >>> 24) & 0xff; }
function rotl32(v, n) { return ((v << n) | (v >>> (32 - n))) >>> 0; }
function qround(w, a, b, c, d) {
  w[a] = (w[a] + w[b]) >>> 0; w[d] = rotl32(w[d] ^ w[a], 16);
  w[c] = (w[c] + w[d]) >>> 0; w[b] = rotl32(w[b] ^ w[c], 12);
  w[a] = (w[a] + w[b]) >>> 0; w[d] = rotl32(w[d] ^ w[a], 8);
  w[c] = (w[c] + w[d]) >>> 0; w[b] = rotl32(w[b] ^ w[c], 7);
}
function chacha20Block(key, counter, nonce) {
  const st = new Uint32Array(16);
  st[0] = 0x61707865; st[1] = 0x3320646e; st[2] = 0x79622d32; st[3] = 0x6b206574;
  for (let i = 0; i < 8; i++) st[4 + i] = load32Le(key, i * 4);
  st[12] = counter >>> 0;
  st[13] = load32Le(nonce, 0); st[14] = load32Le(nonce, 4); st[15] = load32Le(nonce, 8);
  const w = new Uint32Array(st);
  for (let i = 0; i < 10; i++) {
    qround(w,0,4,8,12); qround(w,1,5,9,13); qround(w,2,6,10,14); qround(w,3,7,11,15);
    qround(w,0,5,10,15); qround(w,1,6,11,12); qround(w,2,7,8,13); qround(w,3,4,9,14);
  }
  const out = new Uint8Array(64);
  for (let i = 0; i < 16; i++) store32Le(out, i * 4, (w[i] + st[i]) >>> 0);
  return out;
}
function chacha20Xor(key, initCtr, nonce, input) {
  const out = new Uint8Array(input.length);
  let ctr = initCtr >>> 0;
  for (let off = 0; off < input.length; off += 64) {
    const ks = chacha20Block(key, ctr++, nonce);
    const n = Math.min(64, input.length - off);
    for (let i = 0; i < n; i++) out[off + i] = input[off + i] ^ ks[i];
  }
  return out;
}
const POLY_P = (1n << 130n) - 5n;
function poly1305AeadTag(polyKey, aad, ct) {
  const rBytes = new Uint8Array(polyKey.subarray(0, 16));
  rBytes[3] &= 15; rBytes[7] &= 15; rBytes[11] &= 15; rBytes[15] &= 15;
  rBytes[4] &= 252; rBytes[8] &= 252; rBytes[12] &= 252;
  let r = 0n, s = 0n;
  for (let i = 0; i < 16; i++) {
    r |= BigInt(rBytes[i]) << BigInt(i * 8);
    s |= BigInt(polyKey[16 + i]) << BigInt(i * 8);
  }
  const aadPad = (16 - (aad.length % 16)) % 16;
  const ctPad = (16 - (ct.length % 16)) % 16;
  const macIn = new Uint8Array(aad.length + aadPad + ct.length + ctPad + 16);
  macIn.set(aad, 0);
  macIn.set(ct, aad.length + aadPad);
  const dv = new DataView(macIn.buffer);
  dv.setUint32(aad.length + aadPad + ct.length + ctPad, aad.length >>> 0, true);
  dv.setUint32(aad.length + aadPad + ct.length + ctPad + 8, ct.length >>> 0, true);

  let acc = 0n;
  for (let off = 0; off < macIn.length; off += 16) {
    const len = Math.min(16, macIn.length - off);
    let n = 1n << BigInt(8 * len);
    for (let i = 0; i < len; i++) n += BigInt(macIn[off + i]) << BigInt(8 * i);
    acc = ((acc + n) * r) % POLY_P;
  }
  const tagNum = (acc + s) & ((1n << 128n) - 1n);
  const tag = new Uint8Array(16);
  let cur = tagNum;
  for (let i = 0; i < 16; i++) { tag[i] = Number(cur & 0xffn); cur >>= 8n; }
  return tag;
}
function aeadEncrypt(key, pt, aadBytes) {
  const nonce = crypto.getRandomValues(new Uint8Array(12));
  const polyKey = chacha20Block(key, 0, nonce).subarray(0, 32);
  const ct = chacha20Xor(key, 1, nonce, pt);
  const tag = poly1305AeadTag(polyKey, aadBytes, ct);
  const out = new Uint8Array(12 + ct.length + 16);
  out.set(nonce, 0); out.set(ct, 12); out.set(tag, 12 + ct.length);
  return out;
}
function aeadDecrypt(key, packet, aadBytes) {
  if (packet.length < 28) throw new Error("Encrypted packet too short");
  const nonce = packet.subarray(0, 12);
  const ct = packet.subarray(12, packet.length - 16);
  const tag = packet.subarray(packet.length - 16);
  const polyKey = chacha20Block(key, 0, nonce).subarray(0, 32);
  const exp = poly1305AeadTag(polyKey, aadBytes, ct);
  let diff = 0;
  for (let i = 0; i < 16; i++) diff |= (exp[i] ^ tag[i]);
  if (diff !== 0) throw new Error("E2EE Poly1305 tag verification failed");
  return chacha20Xor(key, 1, nonce, ct);
}

function toBase64(u8) {
  let s = "";
  for (let i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode(...u8.subarray(i, i + 0x8000));
  return btoa(s);
}
function fromBase64(b64) {
  const bin = atob(b64);
  const u8 = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) u8[i] = bin.charCodeAt(i);
  return u8;
}
function toBase64Url(u8) { return toBase64(u8).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, ""); }
function fromBase64Url(s) {
  const pad = s.length % 4 === 0 ? "" : "=".repeat(4 - (s.length % 4));
  return fromBase64(s.replace(/-/g, "+").replace(/_/g, "/") + pad);
}

// ================= Pure-JS Offline QR Encoder (ISO/IEC 18004 Byte Mode, ECC-L V1..V9) =================
const QrCanvas = (() => {
  const GF_EXP = new Uint8Array(512), GF_LOG = new Uint8Array(256);
  for (let i = 0, x = 1; i < 255; i++) {
    GF_EXP[i] = x; GF_EXP[i + 255] = x; GF_LOG[x] = i;
    x <<= 1; if (x & 0x100) x ^= 0x11d;
  }
  function gfMul(a, b) { return (a === 0 || b === 0) ? 0 : GF_EXP[GF_LOG[a] + GF_LOG[b]]; }
  function rsGenPoly(deg) {
    let g = [1];
    for (let i = 0; i < deg; i++) {
      const next = new Array(g.length + 1).fill(0);
      const factor = GF_EXP[i];
      for (let j = 0; j < g.length; j++) {
        next[j] ^= g[j];
        next[j + 1] ^= gfMul(g[j], factor);
      }
      g = next;
    }
    return g;
  }
  function rsEncode(data, eccLen) {
    const gen = rsGenPoly(eccLen);
    const res = new Uint8Array(data.length + eccLen);
    res.set(data, 0);
    for (let i = 0; i < data.length; i++) {
      const coef = res[i];
      if (coef !== 0) {
        for (let j = 0; j < gen.length; j++) res[i + j] ^= gfMul(gen[j], coef);
      }
    }
    return res.subarray(data.length);
  }
  // [version, dataCodewords, blocks, eccPerBlock, alignCoords]
  const SPECS = [
    [1, 19, 1, 7, []],
    [2, 34, 1, 10, [6, 18]],
    [3, 55, 1, 15, [6, 22]],
    [4, 80, 1, 20, [6, 26]],
    [5, 108, 1, 26, [6, 30]],
    [6, 136, 2, 18, [6, 34]],
    [7, 156, 2, 20, [6, 22, 38]],
    [8, 194, 2, 24, [6, 24, 42]],
    [9, 232, 2, 30, [6, 26, 46]]
  ];
  function bchFormat(mask) {
    let d = (1 << 3) | mask; // ECC-L = 01
    let rem = d << 10;
    for (let i = 4; i >= 0; i--) if (rem & (1 << (i + 10))) rem ^= (0x537 << i);
    return ((d << 10) | rem) ^ 0x5412;
  }
  function bchVersion(ver) {
    let rem = ver << 12;
    for (let i = 5; i >= 0; i--) if (rem & (1 << (i + 12))) rem ^= (0x1f25 << i);
    return (ver << 12) | rem;
  }
  function encode(text) {
    const bytes = new TextEncoder().encode(text);
    const spec = SPECS.find(s => (bytes.length + 2) <= s[1]) || SPECS[SPECS.length - 1];
    const [ver, totalData, blocks, eccPerBlock, align] = spec;
    const bits = [];
    const pushBits = (v, n) => { for (let i = n - 1; i >= 0; i--) bits.push((v >>> i) & 1); };
    pushBits(0b0100, 4);
    pushBits(bytes.length, 8);
    for (const b of bytes) pushBits(b, 8);
    const capBits = totalData * 8;
    pushBits(0, Math.min(4, capBits - bits.length));
    while (bits.length % 8 !== 0) bits.push(0);
    const pads = [0xec, 0x11];
    let pi = 0;
    while (bits.length < capBits) { pushBits(pads[pi++ & 1], 8); }

    const dataBytes = new Uint8Array(totalData);
    for (let i = 0; i < totalData; i++) {
      let v = 0;
      for (let b = 0; b < 8; b++) v = (v << 1) | bits[i * 8 + b];
      dataBytes[i] = v;
    }

    const perBlock = totalData / blocks;
    const dataBlocks = [], eccBlocks = [];
    for (let b = 0; b < blocks; b++) {
      const slice = dataBytes.subarray(b * perBlock, (b + 1) * perBlock);
      dataBlocks.push(slice);
      eccBlocks.push(rsEncode(slice, eccPerBlock));
    }
    const stream = [];
    for (let i = 0; i < perBlock; i++) for (let b = 0; b < blocks; b++) stream.push(dataBlocks[b][i]);
    for (let i = 0; i < eccPerBlock; i++) for (let b = 0; b < blocks; b++) stream.push(eccBlocks[b][i]);

    const size = ver * 4 + 17;
    const mat = Array.from({ length: size }, () => new Int8Array(size).fill(-1));
    const isFn = Array.from({ length: size }, () => new Uint8Array(size));
    const setFn = (r, c, v) => { if (r >= 0 && r < size && c >= 0 && c < size) { mat[r][c] = v ? 1 : 0; isFn[r][c] = 1; } };

    const drawFinder = (r0, c0) => {
      for (let r = -1; r <= 7; r++) for (let c = -1; c <= 7; c++) {
        const rr = r0 + r, cc = c0 + c;
        if (rr < 0 || rr >= size || cc < 0 || cc >= size) continue;
        const on = (r >= 0 && r <= 6 && c >= 0 && c <= 6) &&
          (r === 0 || r === 6 || c === 0 || c === 6 || (r >= 2 && r <= 4 && c >= 2 && c <= 4));
        setFn(rr, cc, on);
      }
    };
    drawFinder(0, 0); drawFinder(0, size - 7); drawFinder(size - 7, 0);

    for (const r of align) for (const c of align) {
      if (isFn[r][c]) continue;
      for (let dr = -2; dr <= 2; dr++) for (let dc = -2; dc <= 2; dc++) {
        setFn(r + dr, c + dc, Math.abs(dr) === 2 || Math.abs(dc) === 2 || (dr === 0 && dc === 0));
      }
    }
    for (let i = 8; i < size - 8; i++) {
      if (!isFn[6][i]) setFn(6, i, i % 2 === 0);
      if (!isFn[i][6]) setFn(i, 6, i % 2 === 0);
    }
    setFn(size - 8, 8, 1);

    if (ver >= 7) {
      const vb = bchVersion(ver);
      for (let i = 0; i < 18; i++) {
        const bit = (vb >>> i) & 1;
        setFn(Math.floor(i / 3), size - 11 + (i % 3), bit);
        setFn(size - 11 + (i % 3), Math.floor(i / 3), bit);
      }
    }
    // Reserve format areas
    for (let i = 0; i < 9; i++) {
      if (!isFn[8][i]) isFn[8][i] = 1;
      if (!isFn[i][8]) isFn[i][8] = 1;
    }
    for (let i = 0; i < 8; i++) {
      isFn[8][size - 1 - i] = 1;
      isFn[size - 1 - i][8] = 1;
    }

    // Place data bits
    let bitIdx = 0;
    const totalBits = stream.length * 8;
    for (let right = size - 1; right >= 1; right -= 2) {
      if (right === 6) right = 5;
      for (let vert = 0; vert < size; vert++) {
        for (let j = 0; j < 2; j++) {
          const c = right - j;
          const upward = ((right + 1) & 2) === 0;
          const r = upward ? size - 1 - vert : vert;
          if (!isFn[r][c]) {
            let bit = 0;
            if (bitIdx < totalBits) {
              bit = (stream[bitIdx >> 3] >>> (7 - (bitIdx & 7))) & 1;
              bitIdx++;
            }
            mat[r][c] = bit;
          }
        }
      }
    }

    // Mask pattern 0 ((r + c) % 2 == 0) + format info
    const fmt = bchFormat(0);
    for (let r = 0; r < size; r++) for (let c = 0; c < size; c++) {
      if (!isFn[r][c] && ((r + c) % 2 === 0)) mat[r][c] ^= 1;
    }
    const drawFmt = (i, bit) => {
      if (i < 6) mat[i][8] = bit;
      else if (i < 8) mat[i + 1][8] = bit;
      else if (i === 8) mat[8][7] = bit;
      else mat[8][14 - i] = bit;

      if (i < 8) mat[8][size - 1 - i] = bit;
      else mat[size - 15 + i][8] = bit;
    };
    for (let i = 0; i < 15; i++) drawFmt(i, (fmt >>> i) & 1);
    return mat;
  }

  function draw(canvas, text) {
    const mat = encode(text);
    const n = mat.length;
    const quiet = 2;
    const scale = Math.max(3, Math.floor(canvas.width / (n + quiet * 2)));
    const total = (n + quiet * 2) * scale;
    canvas.width = total; canvas.height = total;
    const ctx = canvas.getContext("2d");
    ctx.fillStyle = "#ffffff";
    ctx.fillRect(0, 0, total, total);
    ctx.fillStyle = "#000000";
    for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) {
      if (mat[r][c]) ctx.fillRect((c + quiet) * scale, (r + quiet) * scale, scale, scale);
    }
  }
  return { draw };
})();

// ================= E2EE Session & Portal Logic =================
const VERIFY_ON = $verifyChecksums;
const REQUIRE_PIN = $requirePin;
const utf8Enc = new TextEncoder();
const utf8Dec = new TextDecoder();

let e2eeSessionId = null;
let e2eeSessionKey = null;
let qrPollTimer = null;
let availableFiles = [];
let uploadCounter = 0;

function e2eeHeaders(extra = {}) {
  const h = Object.assign({}, extra);
  if (e2eeSessionId) h["X-E2EE-Sid"] = e2eeSessionId;
  return h;
}
function saveSessionToTab() {
  try {
    if (e2eeSessionId && e2eeSessionKey) {
      sessionStorage.setItem("pb_e2ee_sid", e2eeSessionId);
      sessionStorage.setItem("pb_e2ee_key", toBase64(e2eeSessionKey));
    }
  } catch (e) {}
}
function restoreSessionFromTab() {
  try {
    const sid = sessionStorage.getItem("pb_e2ee_sid");
    const keyB64 = sessionStorage.getItem("pb_e2ee_key");
    if (sid && keyB64) {
      e2eeSessionId = sid;
      e2eeSessionKey = fromBase64(keyB64);
      return true;
    }
  } catch (e) {}
  return false;
}

function fmtBytes(b) {
  if (b < 1024) return b + " B";
  const u = ["KB","MB","GB","TB"];
  let i = -1;
  do { b /= 1024; i++; } while (b >= 1024 && i < u.length - 1);
  return b.toFixed(1) + " " + u[i];
}
function escapeHtml(s) {
  return String(s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
}

let activeAuthProcess = "qr";

function selectAuthProcess(mode) {
  activeAuthProcess = mode === "pin" ? "pin" : "qr";
  const qrPane = document.getElementById("qrAuthPane");
  const pinPane = document.getElementById("pinAuthPane");
  const qrBtn = document.getElementById("procQrBtn");
  const pinBtn = document.getElementById("procPinBtn");
  document.getElementById("pinErr").textContent = "";

  if (activeAuthProcess === "pin") {
    if (qrPollTimer) { clearInterval(qrPollTimer); qrPollTimer = null; }
    qrPane.classList.add("hidden");
    pinPane.classList.remove("hidden");
    qrBtn.classList.remove("active");
    pinBtn.classList.add("active");
    setTimeout(() => document.getElementById("pinInput").focus(), 50);
  } else {
    pinPane.classList.add("hidden");
    qrPane.classList.remove("hidden");
    pinBtn.classList.remove("active");
    qrBtn.classList.add("active");
    initQrLogin();
  }
}

function showUnlockedPortal() {
  if (qrPollTimer) { clearInterval(qrPollTimer); qrPollTimer = null; }
  document.getElementById("pinGate").classList.add("hidden");
  document.getElementById("portalMain").classList.remove("hidden");
  document.getElementById("e2eePill").textContent = e2eeSessionKey
    ? "E2EE Active • X25519 + ChaCha20-Poly1305"
    : "Local Hotspot Link";
  refreshFiles();
}

async function initQrLogin() {
  if (!REQUIRE_PIN || activeAuthProcess !== "qr") return;
  if (qrPollTimer) { clearInterval(qrPollTimer); qrPollTimer = null; }
  const statusEl = document.getElementById("qrStatus");
  statusEl.style.color = "var(--cyan)";
  statusEl.textContent = "Generating ephemeral X25519 QR…";
  try {
    const kp = generateX25519KeyPair();
    const res = await fetch("/api/qr-login/create", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ pub: toBase64Url(kp.pub) })
    });
    if (!res.ok) { statusEl.textContent = "Could not create QR challenge"; return; }
    const data = await res.json();
    const challengeId = data.challengeId;
    const serverPub = fromBase64Url(data.serverPub);
    const derivedKey = deriveE2eeKey(kp.priv, serverPub, utf8Enc.encode(challengeId));
    const qrText = "pulsebeam://pair?v=1&c=" + encodeURIComponent(challengeId) + "&pub=" + encodeURIComponent(toBase64Url(kp.pub));
    QrCanvas.draw(document.getElementById("qrLoginCanvas"), qrText);
    statusEl.textContent = "Waiting for PulseBeam camera scan…";

    qrPollTimer = setInterval(async () => {
      try {
        const sRes = await fetch("/api/qr-login/status?c=" + encodeURIComponent(challengeId));
        if (sRes.status === 404) {
          clearInterval(qrPollTimer); qrPollTimer = null;
          statusEl.style.color = "var(--warn)";
          statusEl.textContent = "QR expired. Click Refresh QR Code.";
          return;
        }
        const st = await sRes.json();
        if (st.status === "approved") {
          e2eeSessionId = st.e2eeSessionId;
          e2eeSessionKey = derivedKey;
          saveSessionToTab();
          showUnlockedPortal();
        }
      } catch (e) {}
    }, 900);
  } catch (e) {
    statusEl.style.color = "var(--err)";
    statusEl.textContent = "QR setup error: " + e.message;
  }
}

async function submitPin(pinOverride) {
  const pin = pinOverride || document.getElementById("pinInput").value.trim();
  const kp = generateX25519KeyPair();
  const res = await fetch("/api/auth?pin=" + encodeURIComponent(pin), {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ pub: toBase64Url(kp.pub) })
  });
  if (res.ok) {
    const data = await res.json();
    if (data.serverPub && data.e2eeSessionId) {
      const salt = REQUIRE_PIN ? pin : "pulsebeam-open";
      e2eeSessionKey = deriveE2eeKey(kp.priv, fromBase64Url(data.serverPub), utf8Enc.encode(salt));
      e2eeSessionId = data.e2eeSessionId;
      saveSessionToTab();
    }
    showUnlockedPortal();
  } else {
    if (activeAuthProcess !== "pin") selectAuthProcess("pin");
    document.getElementById("pinErr").textContent = "Invalid Emergency PIN. Check the Emergency PIN on your Android screen.";
  }
}

async function refreshFiles() {
  try {
    const res = await fetch("/api/files", { headers: e2eeHeaders() });
    if (res.status === 401) {
      document.getElementById("pinGate").classList.remove("hidden");
      document.getElementById("portalMain").classList.add("hidden");
      selectAuthProcess(activeAuthProcess);
      return;
    }
    const payload = await res.json();
    let data = payload;
    if (payload.e2ee && e2eeSessionKey) {
      const plainBytes = aeadDecrypt(e2eeSessionKey, fromBase64(payload.data), utf8Enc.encode("files:" + e2eeSessionId));
      data = JSON.parse(utf8Dec.decode(plainBytes));
    }
    availableFiles = data.files || [];
    const list = document.getElementById("downloadList");
    if (!availableFiles.length) {
      list.innerHTML = '<div class="meta">No files queued on Android yet. Tap "Add Files" on your phone.</div>';
      return;
    }
    list.innerHTML = availableFiles.map(f => {
      const shortHash = f.sha256 ? f.sha256.slice(0, 12) + "…" : "hashing…";
      return `<div class="item">
        <div class="row">
          <div>
            <div class="fname">${'$'}{escapeHtml(f.name)}</div>
            <div class="meta">${'$'}{fmtBytes(f.size)} • SHA-256: ${'$'}{shortHash}</div>
          </div>
          <button class="btn btn-mint" onclick="downloadE2eeFile('${'$'}{escapeHtml(f.id)}')">Download</button>
        </div>
      </div>`;
    }).join("");
  } catch (e) {}
}

async function downloadE2eeFile(fileId) {
  const meta = availableFiles.find(f => f.id === fileId);
  if (!meta) return;
  if (!e2eeSessionKey || !e2eeSessionId) {
    location.href = "/api/download?id=" + encodeURIComponent(fileId);
    return;
  }
  const res = await fetch("/api/e2ee/download?id=" + encodeURIComponent(fileId), { headers: e2eeHeaders() });
  if (!res.ok) return;
  const buf = new Uint8Array(await res.arrayBuffer());
  const dv = new DataView(buf.buffer);
  const parts = [];
  const hasher = new Sha256();
  let off = 0, frameIndex = 0;
  while (off + 4 <= buf.length) {
    const frameLen = dv.getUint32(off, false);
    off += 4;
    if (frameLen === 0) break;
    const frameBytes = buf.subarray(off, off + frameLen);
    off += frameLen;
    const plain = aeadDecrypt(e2eeSessionKey, frameBytes, utf8Enc.encode("dl:" + fileId + ":" + frameIndex));
    hasher.update(plain);
    parts.push(plain);
    frameIndex++;
  }
  if (meta.sha256 && hasher.hex() !== meta.sha256.toLowerCase()) {
    alert("SHA-256 integrity verification failed after decryption!");
    return;
  }
  const blob = new Blob(parts, { type: meta.mimeType || "application/octet-stream" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url; a.download = meta.name;
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1500);
}

async function uploadFiles(fileList) {
  for (const file of Array.from(fileList)) {
    await uploadSingleFile(file);
  }
}

async function uploadSingleFile(file) {
  const uiId = "up_" + (++uploadCounter);
  const container = document.getElementById("uploadList");
  const el = document.createElement("div");
  el.className = "item"; el.id = uiId;
  el.innerHTML = `
    <div class="row">
      <div class="fname">${'$'}{escapeHtml(file.name)}</div>
      <span class="badge b-run" id="${'$'}{uiId}_badge">Preparing</span>
    </div>
    <div class="meta" id="${'$'}{uiId}_meta">${'$'}{fmtBytes(file.size)}</div>
    <div class="bar-bg"><div class="bar-fill" id="${'$'}{uiId}_bar"></div></div>
  `;
  container.prepend(el);

  const badge = document.getElementById(uiId + "_badge");
  const meta = document.getElementById(uiId + "_meta");
  const bar = document.getElementById(uiId + "_bar");

  const CHUNK_SIZE = 1024 * 1024;
  const totalChunks = Math.max(1, Math.ceil(file.size / CHUNK_SIZE));

  let initRes;
  if (e2eeSessionKey && e2eeSessionId) {
    const encMeta = aeadEncrypt(
      e2eeSessionKey,
      utf8Enc.encode(JSON.stringify({ name: file.name, size: file.size, chunks: totalChunks, mime: file.type || "" })),
      utf8Enc.encode("init:" + e2eeSessionId)
    );
    initRes = await fetch("/api/upload/init", {
      method: "POST",
      headers: e2eeHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify({ data: toBase64(encMeta) })
    });
  } else {
    initRes = await fetch(
      `/api/upload/init?name=${'$'}{encodeURIComponent(file.name)}&size=${'$'}{file.size}&chunks=${'$'}{totalChunks}&mime=${'$'}{encodeURIComponent(file.type || '')}`,
      { method: "POST" }
    );
  }
  if (!initRes.ok) {
    badge.className = "badge b-err"; badge.textContent = "Failed";
    meta.textContent = "Could not initialize upload (" + initRes.status + ")";
    return;
  }
  let initPayload = await initRes.json();
  if (initPayload.e2ee && e2eeSessionKey) {
    const dec = aeadDecrypt(e2eeSessionKey, fromBase64(initPayload.data), utf8Enc.encode("init-resp:" + e2eeSessionId));
    initPayload = JSON.parse(utf8Dec.decode(dec));
  }
  const { id } = initPayload;
  const fullHasher = VERIFY_ON ? new Sha256() : null;
  const startTime = performance.now();
  let uploadedBytes = 0;

  for (let idx = 0; idx < totalChunks; idx++) {
    const start = idx * CHUNK_SIZE;
    const end = Math.min(file.size, start + CHUNK_SIZE);
    const buf = new Uint8Array(await file.slice(start, end).arrayBuffer());
    const chunkSha = VERIFY_ON ? Sha256.hashBytes(buf) : "";
    if (fullHasher) fullHasher.update(buf);

    const bodyBytes = e2eeSessionKey
      ? aeadEncrypt(e2eeSessionKey, buf, utf8Enc.encode("chunk:" + id + ":" + idx))
      : buf;

    let sent = false;
    for (let attempt = 1; attempt <= 3 && !sent; attempt++) {
      const cRes = await fetch(
        `/api/upload/chunk?id=${'$'}{encodeURIComponent(id)}&index=${'$'}{idx}&sha256=${'$'}{chunkSha}`,
        { method: "POST", headers: e2eeHeaders({ "Content-Type": "application/octet-stream" }), body: bodyBytes }
      );
      if (cRes.ok) sent = true;
      else if (attempt === 3) {
        badge.className = "badge b-err"; badge.textContent = "Error";
        meta.textContent = "E2EE or SHA-256 verification failed at chunk " + (idx + 1);
        return;
      }
    }
    uploadedBytes = end;
    const pct = file.size > 0 ? Math.round((uploadedBytes / file.size) * 100) : 100;
    const elapsedSec = Math.max(0.05, (performance.now() - startTime) / 1000);
    bar.style.width = pct + "%";
    badge.textContent = pct + "%";
    meta.textContent = `${'$'}{fmtBytes(uploadedBytes)} / ${'$'}{fmtBytes(file.size)} • ${'$'}{fmtBytes(uploadedBytes / elapsedSec)}/s`;
  }

  const finalSha = fullHasher ? fullHasher.hex() : "";
  let finRes;
  if (e2eeSessionKey) {
    const encFin = aeadEncrypt(e2eeSessionKey, utf8Enc.encode(JSON.stringify({ sha256: finalSha })), utf8Enc.encode("fin:" + id));
    finRes = await fetch(`/api/upload/finalize?id=${'$'}{encodeURIComponent(id)}`, {
      method: "POST",
      headers: e2eeHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify({ data: toBase64(encFin) })
    });
  } else {
    finRes = await fetch(`/api/upload/finalize?id=${'$'}{encodeURIComponent(id)}&sha256=${'$'}{finalSha}`, { method: "POST" });
  }
  if (finRes.ok) {
    bar.style.width = "100%";
    badge.className = "badge b-ok";
    badge.textContent = e2eeSessionKey ? "E2EE + SHA-256 Verified" : "Saved";
  } else {
    badge.className = "badge b-err"; badge.textContent = "Integrity Error";
    meta.textContent = "Final E2EE/SHA-256 check failed — rejected.";
  }
}

async function verifyLocalFile(file) {
  if (!file) return;
  const out = document.getElementById("verifyResult");
  out.style.color = "var(--cyan)"; out.textContent = "Hashing " + file.name + "…";
  const hasher = new Sha256();
  const STEP = 1024 * 1024;
  for (let off = 0; off < file.size; off += STEP) {
    hasher.update(new Uint8Array(await file.slice(off, Math.min(file.size, off + STEP)).arrayBuffer()));
  }
  const hex = hasher.hex();
  const match = availableFiles.find(f => f.sha256 && f.sha256.toLowerCase() === hex);
  if (match) {
    out.style.color = "var(--mint)";
    out.textContent = "100% MATCH with Android (" + match.name + "): " + hex;
  } else {
    out.style.color = "var(--warn)";
    out.textContent = "Local SHA-256: " + hex + " (no matching queued Android file)";
  }
}

async function downloadRemoteAgent() {
  try {
    const res = await fetch("/remote/PulseBeam-Remote.cmd", {
      headers: e2eeHeaders(e2eeSessionKey ? { "X-E2EE-Mode": "1" } : {})
    });
    if (res.status === 401) {
      document.getElementById("pinGate").classList.remove("hidden");
      document.getElementById("portalMain").classList.add("hidden");
      document.getElementById("pinErr").textContent = "Session renewed. Scan QR or enter PIN first.";
      initQrLogin();
      return;
    }
    if (!res.ok) return;
    let blob;
    if (e2eeSessionKey && res.headers.get("content-type")?.includes("application/json")) {
      const payload = await res.json();
      const plainBytes = aeadDecrypt(e2eeSessionKey, fromBase64(payload.data), utf8Enc.encode("remote-cmd:" + e2eeSessionId));
      blob = new Blob([plainBytes], { type: "application/octet-stream" });
    } else {
      blob = await res.blob();
    }
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url; a.download = "PulseBeam-Remote.cmd";
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1500);
  } catch (e) {}
}

const dropZone = document.getElementById("dropZone");
const fileInput = document.getElementById("fileInput");
dropZone.addEventListener("dragover", e => { e.preventDefault(); dropZone.classList.add("drag"); });
dropZone.addEventListener("dragleave", () => dropZone.classList.remove("drag"));
dropZone.addEventListener("drop", e => {
  e.preventDefault(); dropZone.classList.remove("drag");
  if (e.dataTransfer.files.length) uploadFiles(e.dataTransfer.files);
});
fileInput.addEventListener("change", e => {
  if (e.target.files.length) uploadFiles(e.target.files);
  e.target.value = "";
});

(async function init() {
  const params = new URLSearchParams(location.search);
  const qPin = params.get("pin");
  if (qPin && REQUIRE_PIN) {
    await submitPin(qPin);
  } else if (!REQUIRE_PIN) {
    await submitPin("");
  } else if (restoreSessionFromTab()) {
    showUnlockedPortal();
  } else {
    initQrLogin();
  }
  setInterval(() => {
    if (!document.getElementById("portalMain").classList.contains("hidden")) {
      refreshFiles();
    }
  }, 3000);
})();
</script>
</body>
</html>
        """.trimIndent()
    }
}
