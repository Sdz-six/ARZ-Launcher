package com.monettv.launcher.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

class QrTransferServer(
    private val context: Context,
    private val port: Int = 8765,
    private val exportBackupJson: suspend () -> String,
    private val onWallpaperUploaded: (String) -> Unit,
    private val onScreensaverUploaded: (String) -> Unit,
    private val onBackupUploaded: (String) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var boundPort: Int = port

    val serverUrl: String
        get() = "http://${getLocalIpAddress() ?: "127.0.0.1"}:$boundPort"

    fun start(scope: CoroutineScope, onStarted: (String) -> Unit = {}) {
        stop()
        serverJob = scope.launch(Dispatchers.IO) {
            var socket: ServerSocket? = null
            for (candidate in port..(port + 10)) {
                val attempt = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(candidate))
                    }
                }.getOrNull()
                if (attempt != null) {
                    socket = attempt
                    boundPort = candidate
                    break
                }
            }
            if (socket == null) return@launch
            serverSocket = socket
            val readyUrl = "http://${getLocalIpAddress() ?: "127.0.0.1"}:$boundPort"
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onStarted(readyUrl)
            }
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch(Dispatchers.IO) {
                    runCatching { handleClient(client) }
                }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 60_000
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()

            val headerBytes = readUntilHeaderEnd(input) ?: return
            val headerText = headerBytes.toString(Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore("?")

            val contentLength = lines.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(":")
                ?.trim()
                ?.toIntOrNull() ?: 0

            when {
                method == "GET" && path == "/" -> {
                    sendResponse(output, "200 OK", "text/html; charset=utf-8", UPLOAD_HTML.toByteArray(Charsets.UTF_8))
                }

                method == "GET" && path == "/favicon.ico" -> {
                    sendResponse(output, "204 No Content", "image/x-icon", ByteArray(0))
                }

                method == "GET" && path == "/backup.json" -> {
                    val json = runCatching { exportBackupJson() }.getOrElse { "{}" }
                    sendResponse(
                        output,
                        "200 OK",
                        "application/json; charset=utf-8",
                        json.toByteArray(Charsets.UTF_8),
                        extraHeader = "Content-Disposition: attachment; filename=\"arz_launcher_backup.json\"\r\nCache-Control: no-store\r\n"
                    )
                }

                method == "POST" && (path == "/upload-wallpaper" || path == "/upload-screensaver") -> {
                    if (contentLength <= 0 || contentLength > 25 * 1024 * 1024) {
                        sendResponse(output, "400 Bad Request", "text/plain", "Ukuran file tidak valid".toByteArray())
                        return
                    }
                    val body = readExactBytes(input, contentLength)
                    val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
                    val prefix = if (path == "/upload-wallpaper") "wall_" else "saver_"
                    val outFile = File(dir, "${prefix}${System.currentTimeMillis()}.jpg")
                    outFile.writeBytes(body)

                    // Send HTTP 200 OK first before callback closes the server
                    sendResponse(output, "200 OK", "text/plain; charset=utf-8", "Berhasil dikirim ke ARZ Launcher!".toByteArray())
                    if (path == "/upload-wallpaper") {
                        onWallpaperUploaded(outFile.absolutePath)
                    } else {
                        onScreensaverUploaded(outFile.absolutePath)
                    }
                }

                method == "POST" && path == "/restore-backup" -> {
                    if (contentLength <= 0 || contentLength > 20 * 1024 * 1024) {
                        sendResponse(output, "400 Bad Request", "text/plain", "File backup tidak valid".toByteArray())
                        return
                    }
                    val body = readExactBytes(input, contentLength).toString(Charsets.UTF_8)
                    sendResponse(output, "200 OK", "text/plain; charset=utf-8", "Backup berhasil dipulihkan!".toByteArray())
                    onBackupUploaded(body)
                }

                method == "POST" && path == "/request-device" -> {
                    val body = if (contentLength in 1..4096) {
                        readExactBytes(input, contentLength).toString(Charsets.UTF_8)
                    } else ""
                    runCatching {
                        File(context.filesDir, "stb_requests.txt").appendText("$body\n")
                    }
                    sendResponse(output, "200 OK", "text/plain; charset=utf-8", "Permintaan dukungan TV/STB berhasil dicatat! Terima kasih.".toByteArray())
                }

                else -> {
                    sendResponse(output, "404 Not Found", "text/plain", "Not Found".toByteArray())
                }
            }
        }
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        var matched = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            baos.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) return baos.toByteArray()
            if (baos.size() > 32 * 1024) return null
        }
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        val result = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(result, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return result
    }

    private fun sendResponse(
        output: OutputStream,
        status: String,
        contentType: String,
        body: ByteArray,
        extraHeader: String = ""
    ) {
        val header = "HTTP/1.1 $status\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            extraHeader +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(body)
        output.flush()
    }

    companion object {
        fun getLocalIpAddress(): String? = runCatching {
            val all = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
            val prioritized = all.sortedBy { ni ->
                val n = ni.name.lowercase()
                when {
                    n.startsWith("wlan") || n.startsWith("eth") -> 0
                    n.startsWith("ap") || n.startsWith("en") -> 1
                    n.startsWith("rmnet") || n.startsWith("tun") || n.startsWith("ppp") -> 3
                    else -> 2
                }
            }
            for (ni in prioritized) {
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()

        fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? = runCatching {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        }.getOrNull()

        private val UPLOAD_HTML = """
            <!DOCTYPE html>
            <html lang="id">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>ARZ Launcher — Portal</title>
              <style>
                * { box-sizing: border-box; }
                body {
                  font-family: system-ui, -apple-system, sans-serif;
                  background: radial-gradient(circle at 50% 0%, #1C3270 0%, #091229 48%, #050914 100%);
                  color: #F8FAFC;
                  margin: 0;
                  min-height: 100vh;
                  padding: 24px 16px;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                }
                .wrap { width: 100%; max-width: 420px; }
                .glass-card {
                  background: rgba(255, 255, 255, 0.07);
                  border-radius: 30px;
                  padding: 26px 22px;
                  border: 1px solid rgba(255, 255, 255, 0.16);
                  backdrop-filter: blur(20px);
                  -webkit-backdrop-filter: blur(20px);
                  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.45);
                }
                .page { display: none; animation: fadeIn 0.22s ease; }
                .page.active { display: block; }
                @keyframes fadeIn { from { opacity: 0; transform: translateY(6px); } to { opacity: 1; transform: translateY(0); } }
                .hero { display: flex; flex-direction: column; align-items: center; text-align: center; margin-bottom: 22px; }
                .hero-logo {
                  width: 68px; height: 68px; border-radius: 20px; overflow: hidden;
                  border: 1px solid rgba(255, 255, 255, 0.25);
                  box-shadow: 0 10px 28px rgba(13, 22, 61, 0.65);
                  margin-bottom: 12px;
                }
                .hero h1 { font-size: 21px; font-weight: 700; margin: 0 0 4px; letter-spacing: -0.3px; color: #FFFFFF; }
                .hero p { font-size: 12.5px; color: rgba(226, 232, 240, 0.72); margin: 0; }
                h2 { font-size: 19px; font-weight: 700; margin: 0 0 6px; color: #FFFFFF; }
                p.desc { font-size: 13px; color: rgba(226, 232, 240, 0.72); margin: 0 0 18px; line-height: 1.5; }
                .pill-list { display: flex; flex-direction: column; gap: 10px; }
                .glass-pill {
                  display: flex; align-items: center; justify-content: space-between;
                  width: 100%; padding: 13px 16px; border-radius: 999px;
                  background: rgba(255, 255, 255, 0.08);
                  border: 1px solid rgba(255, 255, 255, 0.14);
                  color: #FFFFFF; cursor: pointer; text-align: left;
                  transition: background 0.16s ease, transform 0.16s ease, border-color 0.16s ease;
                }
                .glass-pill:hover { background: rgba(255, 255, 255, 0.16); border-color: rgba(255, 255, 255, 0.34); transform: translateY(-1px); }
                .pill-left { display: flex; align-items: center; gap: 12px; }
                .pill-ico {
                  width: 34px; height: 34px; border-radius: 999px;
                  background: rgba(255, 255, 255, 0.12);
                  display: flex; align-items: center; justify-content: center; flex-shrink: 0;
                }
                .pill-ico svg { width: 17px; height: 17px; color: #E2E8F0; }
                .pill-title { font-size: 14px; font-weight: 600; }
                .pill-sub { font-size: 11px; color: rgba(226, 232, 240, 0.62); margin-top: 1px; }
                .chev { font-size: 18px; color: rgba(255, 255, 255, 0.55); font-weight: 400; }
                .back-btn {
                  display: inline-flex; align-items: center; gap: 6px;
                  padding: 7px 14px; border-radius: 999px;
                  border: 1px solid rgba(255, 255, 255, 0.16);
                  background: rgba(255, 255, 255, 0.08);
                  color: #F1F5F9; font-size: 12px; font-weight: 600; cursor: pointer; margin-bottom: 16px;
                }
                .section { margin-top: 18px; padding-top: 18px; border-top: 1px solid rgba(255, 255, 255, 0.10); }
                .dropzone {
                  display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px;
                  padding: 18px 14px; border-radius: 20px;
                  border: 1.5px dashed rgba(255, 255, 255, 0.28);
                  background: rgba(255, 255, 255, 0.05);
                  cursor: pointer; text-align: center; margin-bottom: 10px;
                  transition: border-color 0.18s ease, background 0.18s ease;
                }
                .dropzone:hover { border-color: rgba(255, 255, 255, 0.65); background: rgba(255, 255, 255, 0.10); }
                .dropzone input { display: none; }
                .dz-title { font-size: 13px; font-weight: 600; color: #FFFFFF; }
                .dz-sub { font-size: 11.5px; color: rgba(226, 232, 240, 0.68); word-break: break-all; }
                .dz-preview { max-width: 100%; max-height: 120px; border-radius: 12px; margin-top: 6px; display: none; object-fit: cover; }
                button.action, a.btn {
                  display: flex; align-items: center; justify-content: center; gap: 8px; width: 100%;
                  text-decoration: none; border: none; border-radius: 999px; padding: 13px;
                  font-size: 14px; font-weight: 600; background: #FFFFFF; color: #0D163D; cursor: pointer;
                }
                button.sec, a.btn.sec {
                  background: rgba(255, 255, 255, 0.12); color: #FFFFFF;
                  border: 1px solid rgba(255, 255, 255, 0.18); margin-top: 8px;
                }
                a.btn.coffee { background: #FFDD00; color: #111827; }
                .status { margin-top: 10px; font-size: 12.5px; color: #86EFAC; min-height: 18px; text-align: center; }
              </style>
            </head>
            <body>
              <div class="wrap">
                <!-- Halaman 1: Frosted Glass Hero Portal -->
                <div class="glass-card page active" id="page-home">
                  <div class="hero">
                    <div class="hero-logo">
                      <svg viewBox="0 0 108 108" width="68" height="68">
                        <rect width="108" height="108" fill="#0D163D"/>
                        <path d="M20 48 L54 22 L88 48" fill="none" stroke="#FFFFFF" stroke-width="6.5" stroke-linecap="round" stroke-linejoin="round"/>
                        <path d="M29 53 V72 A8 8 0 0 0 37 80 H71 A8 8 0 0 0 79 72 V53" fill="none" stroke="#FFFFFF" stroke-width="6.5" stroke-linecap="round" stroke-linejoin="round"/>
                        <path d="M44 65 H64" fill="none" stroke="#FFFFFF" stroke-width="6.5" stroke-linecap="round"/>
                      </svg>
                    </div>
                    <h1>ARZ Launcher</h1>
                    <p>Portal Kontrol TV & STB</p>
                  </div>

                  <div class="pill-list">
                    <button class="glass-pill" onclick="goPage('wallpaper')">
                      <div class="pill-left">
                        <div class="pill-ico"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z"/></svg></div>
                        <div>
                          <div class="pill-title">Wallpaper</div>
                          <div class="pill-sub">Kirim foto Wallpaper & Screensaver</div>
                        </div>
                      </div>
                      <span class="chev">›</span>
                    </button>

                    <button class="glass-pill" onclick="goPage('backup')">
                      <div class="pill-left">
                        <div class="pill-ico"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M19.35 10.04A7.49 7.49 0 0 0 12 4C9.11 4 6.6 5.64 5.35 8.04A5.994 5.994 0 0 0 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM14 13v4h-4v-4H7l5-5 5 5h-3z"/></svg></div>
                        <div>
                          <div class="pill-title">Backup & Restore</div>
                          <div class="pill-sub">Simpan atau pulihkan setelan JSON</div>
                        </div>
                      </div>
                      <span class="chev">›</span>
                    </button>

                    <button class="glass-pill" onclick="goPage('contact')">
                      <div class="pill-left">
                        <div class="pill-ico"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z"/></svg></div>
                        <div>
                          <div class="pill-title">Contact</div>
                          <div class="pill-sub">Hubungi developer via Email</div>
                        </div>
                      </div>
                      <span class="chev">›</span>
                    </button>

                    <button class="glass-pill" onclick="goPage('support')">
                      <div class="pill-left">
                        <div class="pill-ico"><svg viewBox="0 0 24 24" fill="currentColor"><path d="M20 3H4v10c0 2.21 1.79 4 4 4h6c2.21 0 4-1.79 4-4v-3h2c1.11 0 2-.89 2-2V5c0-1.11-.89-2-2-2zm0 5h-2V5h2v3zM4 19h16v2H4z"/></svg></div>
                        <div>
                          <div class="pill-title">Dukungan</div>
                          <div class="pill-sub">Dukung via SociaBuzz</div>
                        </div>
                      </div>
                      <span class="chev">›</span>
                    </button>
                  </div>
                </div>

                <!-- Halaman 2: Wallpaper & Screensaver -->
                <div class="glass-card page" id="page-wallpaper">
                  <button class="back-btn" onclick="goPage('home')">← Kembali</button>
                  <h2>Wallpaper & Screensaver</h2>
                  <p class="desc">Ketuk kotak kaca di bawah untuk memilih foto dari galeri HP Anda.</p>

                  <label class="dropzone" for="wallFile">
                    <input id="wallFile" type="file" accept="image/*" onchange="previewFile('wallFile','wallName','wallPrev')" />
                    <span class="dz-title">Pilih Wallpaper Utama</span>
                    <span class="dz-sub" id="wallName">Belum ada file dipilih (JPG/PNG)</span>
                    <img id="wallPrev" class="dz-preview" />
                  </label>
                  <button class="action" onclick="sendFile('wallFile', '/upload-wallpaper', 'wallStatus')">Kirim Wallpaper ke TV</button>
                  <div class="status" id="wallStatus"></div>

                  <div class="section">
                    <label class="dropzone" for="saverFile">
                      <input id="saverFile" type="file" accept="image/*" onchange="previewFile('saverFile','saverName','saverPrev')" />
                      <span class="dz-title">Pilih Gambar Screensaver</span>
                      <span class="dz-sub" id="saverName">Belum ada file dipilih (JPG/PNG)</span>
                      <img id="saverPrev" class="dz-preview" />
                    </label>
                    <button class="action" onclick="sendFile('saverFile', '/upload-screensaver', 'saverStatus')">Kirim ke Screensaver</button>
                    <div class="status" id="saverStatus"></div>
                  </div>
                </div>

                <!-- Halaman 3: Backup & Restore -->
                <div class="glass-card page" id="page-backup">
                  <button class="back-btn" onclick="goPage('home')">← Kembali</button>
                  <h2>Backup & Restore</h2>
                  <p class="desc">Simpan seluruh setelan profil, dock, tema, dan folder ke file JSON.</p>

                  <button class="action" onclick="downloadBackup()">Download Backup JSON</button>
                  <div class="status" id="dlStatus"></div>

                  <div class="section">
                    <label class="dropzone" for="backupFile">
                      <input id="backupFile" type="file" accept=".json,application/json" onchange="previewFile('backupFile','backupName',null)" />
                      <span class="dz-title">Pilih File Backup (.json)</span>
                      <span class="dz-sub" id="backupName">Ketuk untuk memilih arz_launcher_backup.json</span>
                    </label>
                    <button class="action" onclick="sendFile('backupFile', '/restore-backup', 'backupStatus')">Restore Backup ke TV</button>
                    <div class="status" id="backupStatus"></div>
                  </div>
                </div>

                <!-- Halaman 4: Contact -->
                <div class="glass-card page" id="page-contact">
                  <button class="back-btn" onclick="goPage('home')">← Kembali</button>
                  <h2>Contact</h2>
                  <p class="desc">Ada masukan, saran fitur, atau laporan bug? Hubungi developer ARZ Launcher melalui email di bawah.</p>

                  <a class="btn" href="https://mail.google.com/mail/?view=cm&to=sidzzzjago@gmail.com" target="_blank" rel="noopener">sidzzzjago@gmail.com</a>
                </div>

                <!-- Halaman 5: Dukungan -->
                <div class="glass-card page" id="page-support">
                  <button class="back-btn" onclick="goPage('home')">← Kembali</button>
                  <h2>Dukungan</h2>
                  <p class="desc">Terima kasih telah memakai ARZ Launcher! Dukungan Anda membantu pengembangan fitur baru ke depannya.</p>

                  <a class="btn" href="https://sociabuzz.com/sidzsz/tribe" target="_blank" rel="noopener">Dukung via SociaBuzz</a>
                </div>
              </div>

              <script>
                function goPage(id) {
                  document.querySelectorAll('.page').forEach(p => p.classList.remove('active'));
                  document.getElementById('page-' + id).classList.add('active');
                }

                function previewFile(inputId, labelId, imgId) {
                  const el = document.getElementById(inputId);
                  const lbl = document.getElementById(labelId);
                  if (!el.files || !el.files[0]) return;
                  const f = el.files[0];
                  const kb = Math.max(1, Math.round(f.size / 1024));
                  lbl.textContent = f.name + ' (' + kb + ' KB)';
                  if (imgId) {
                    const img = document.getElementById(imgId);
                    img.src = URL.createObjectURL(f);
                    img.style.display = 'block';
                  }
                }

                async function downloadBackup() {
                  const st = document.getElementById('dlStatus');
                  st.style.color='#FDE68A'; st.textContent='Menyiapkan backup...';
                  const ctrl = new AbortController();
                  const timer = setTimeout(() => ctrl.abort(), 10000);
                  try {
                    const res = await fetch('/backup.json', { signal: ctrl.signal });
                    clearTimeout(timer);
                    if (!res.ok) throw new Error('HTTP ' + res.status);
                    const blob = await res.blob();
                    const url = URL.createObjectURL(blob);
                    const a = document.createElement('a');
                    a.href = url;
                    a.download = 'arz_launcher_backup.json';
                    document.body.appendChild(a);
                    a.click();
                    a.remove();
                    setTimeout(() => URL.revokeObjectURL(url), 3000);
                    st.style.color='#86EFAC'; st.textContent='Backup berhasil didownload!';
                  } catch (e) {
                    clearTimeout(timer);
                    st.style.color='#FCA5A5'; st.textContent='Gagal download: ' + (e.message || 'Koneksi terputus');
                  }
                }

                async function sendFile(inputId, endpoint, statusId) {
                  const el = document.getElementById(inputId);
                  const st = document.getElementById(statusId);
                  if (!el.files || !el.files[0]) { st.style.color='#FCA5A5'; st.textContent='Pilih file terlebih dahulu.'; return; }
                  st.style.color='#FDE68A'; st.textContent='Mengirim ke TV...';
                  try {
                    const res = await fetch(endpoint, { method: 'POST', body: el.files[0] });
                    const txt = await res.text();
                    st.style.color = res.ok ? '#86EFAC' : '#FCA5A5';
                    st.textContent = txt;
                  } catch (e) {
                    st.style.color='#FCA5A5'; st.textContent='Gagal mengirim: ' + e.message;
                  }
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}
