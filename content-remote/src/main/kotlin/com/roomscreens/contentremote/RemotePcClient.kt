package com.roomscreens.contentremote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class RemotePcPairingInfo(
    val host: String,
    val port: Int,
    val token: String,
    val protocol: String = PROTOCOL_ID,
) {
    fun streamUrl(): String = "http://$host:$port/stream?token=$token"
    fun inputUrl(): String = "http://$host:$port/input?token=$token"

    companion object {
        const val PROTOCOL_ID = "room-screens-lan-mjpeg-v1"

        fun parseQrOrManual(raw: String): RemotePcPairingInfo? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("{")) {
                return runCatching {
                    val o = JSONObject(trimmed)
                    val host = o.getString("host").trim()
                    val port = o.getInt("port")
                    val token = o.getString("token").trim()
                    val proto = o.optString("proto", PROTOCOL_ID)
                    if (host.isEmpty() || port !in 1..65535 || token.isEmpty()) null
                    else RemotePcPairingInfo(host, port, token, proto)
                }.getOrNull()
            }
            // Manual fallback format: host:port:token
            val parts = trimmed.split(":")
            if (parts.size == 3) {
                val port = parts[1].toIntOrNull() ?: return null
                if (parts[0].isNotBlank() && port in 1..65535 && parts[2].isNotBlank()) {
                    return RemotePcPairingInfo(parts[0].trim(), port, parts[2].trim())
                }
            }
            return null
        }
    }
}

sealed class RemotePcState {
    data object Disconnected : RemotePcState()
    data class Connecting(val host: String) : RemotePcState()
    data class Connected(val host: String, val firstFrameMs: Long) : RemotePcState()
    data class Unreachable(val host: String, val reason: String) : RemotePcState()
}

/**
 * Direct LAN PC screen receiver (section 9.6, R-30, GT-9).
 * - Connects strictly to the LAN address from QR pairing or manual entry (no cloud relay).
 * - Carries the permanent non-dismissible SHARED SCREEN label.
 */
class RemotePcClient(
    private val scope: CoroutineScope,
    private val onFrame: (Bitmap) -> Unit,
    private val onState: (RemotePcState) -> Unit,
) {
    private var streamJob: Job? = null
    private var activeInfo: RemotePcPairingInfo? = null
    val permanentLabel: String = "SHARED SCREEN"

    fun connect(info: RemotePcPairingInfo) {
        disconnect()
        activeInfo = info
        onState(RemotePcState.Connecting(info.host))
        val connectStartMs = System.currentTimeMillis()
        streamJob = scope.launch(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(info.streamUrl()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 5000
                    requestMethod = "GET"
                }
                if (conn.responseCode != 200) {
                    onState(RemotePcState.Unreachable(info.host, "HTTP ${conn.responseCode}"))
                    return@launch
                }
                val input = BufferedInputStream(conn.inputStream)
                var gotFirstFrame = false
                while (isActive) {
                    val jpegBytes = readNextJpegFrame(input) ?: break
                    val bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
                    if (bmp != null) {
                        if (!gotFirstFrame) {
                            gotFirstFrame = true
                            onState(RemotePcState.Connected(info.host, System.currentTimeMillis() - connectStartMs))
                        }
                        onFrame(bmp)
                    }
                }
                if (isActive) {
                    onState(RemotePcState.Disconnected)
                }
            } catch (t: Throwable) {
                if (isActive) {
                    onState(RemotePcState.Unreachable(info.host, t.message ?: "Host unreachable on LAN"))
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun sendPointerEvent(normX: Float, normY: Float, click: Boolean) {
        val info = activeInfo ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val conn = (URL(info.inputUrl()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 1000
                    readTimeout = 1000
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                val payload = JSONObject().apply {
                    put("type", if (click) "click" else "move")
                    put("x", normX.coerceIn(0f, 1f).toDouble())
                    put("y", normY.coerceIn(0f, 1f).toDouble())
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            }
        }
    }

    fun sendKeyText(text: String) {
        val info = activeInfo ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val conn = (URL(info.inputUrl()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 1000
                    readTimeout = 1000
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                val payload = JSONObject().apply {
                    put("type", "text")
                    put("text", text)
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            }
        }
    }

    fun disconnect() {
        streamJob?.cancel()
        streamJob = null
        activeInfo = null
        onState(RemotePcState.Disconnected)
    }

    private fun readNextJpegFrame(stream: BufferedInputStream): ByteArray? {
        // Scan for JPEG SOI (0xFF 0xD8) and EOI (0xFF 0xD9) within multipart stream
        var prev = -1
        while (true) {
            val b = stream.read()
            if (b < 0) return null
            if (prev == 0xFF && b == 0xD8) break
            prev = b
        }
        val out = ByteArrayOutputStream()
        out.write(0xFF)
        out.write(0xD8)
        prev = -1
        while (true) {
            val b = stream.read()
            if (b < 0) return null
            out.write(b)
            if (prev == 0xFF && b == 0xD9) break
            prev = b
        }
        return out.toByteArray()
    }
}
