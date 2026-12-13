package com.securitylab.burplite.net

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket

data class RawResponse(
    val raw: String,
    val statusLine: String,
    val headers: String,
    val body: String,
    val elapsedMs: Long
)

/** يرسل طلب HTTP خام عبر Socket عادي ويقرأ الرد كاملاً. مناسب لـ HTTP فقط (بدون TLS). */
object RawHttpClient {

    fun send(host: String, port: Int, rawRequest: String, timeoutMs: Int = 10000): RawResponse {
        val start = System.currentTimeMillis()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs
            val normalized = rawRequest.replace("\r\n", "\n").replace("\n", "\r\n")
            socket.getOutputStream().write(normalized.toByteArray())
            socket.getOutputStream().flush()

            val input = BufferedInputStream(socket.getInputStream())
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            try {
                while (true) {
                    val n = input.read(chunk)
                    if (n == -1) break
                    buffer.write(chunk, 0, n)
                }
            } catch (_: Exception) { /* انتهاء مهلة = غالبًا اكتمل الرد */ }

            val elapsed = System.currentTimeMillis() - start
            val raw = String(buffer.toByteArray())
            val splitIdx = raw.indexOf("\r\n\r\n")
            val statusLine = raw.substringBefore("\r\n")
            val headers = if (splitIdx > 0) raw.substring(0, splitIdx) else raw
            val body = if (splitIdx > 0) raw.substring(splitIdx + 4) else ""
            return RawResponse(raw, statusLine, headers, body, elapsed)
        }
    }
}
