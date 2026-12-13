package com.securitylab.burplite.net

import com.securitylab.burplite.model.HttpTransaction
import com.securitylab.burplite.model.TransactionStore
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

/**
 * بروكسي HTTP بسيط (يدعم HTTP العادي فقط في هذه النسخة).
 * لاستخدامه: اضبط إعدادات الـ Wi-Fi في الهاتف -> Proxy يدوي ->
 *   Host = عنوان هذا الجهاز على الشبكة المحلية، Port = نفس listenPort.
 *
 * ملاحظة أمنية: استخدم هذا فقط على شبكتك/جهازك الخاص أو بإذن صريح للاختبار.
 */
class HttpProxyServer(private val port: Int) {

    @Volatile private var running = false
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    // الطلبات المعلّقة بانتظار موافقة المستخدم عند تفعيل Intercept
    val pendingRequests = ConcurrentHashMap<Int, PendingRequest>()

    class PendingRequest(val tx: HttpTransaction) {
        val latch = CountDownLatch(1)
        @Volatile var drop = false
        // يمكن للواجهة تعديل هذه الحقول قبل تمرير الطلب
        var editedMethod: String = tx.method
        var editedUrl: String = tx.url
        var editedHeaders: String = tx.requestHeaders
        var editedBody: String = tx.requestBody

        fun release() = latch.countDown()
    }

    fun start() {
        if (running) return
        running = true
        pool.execute {
            try {
                serverSocket = ServerSocket()
                serverSocket!!.reuseAddress = true
                serverSocket!!.bind(InetSocketAddress(port))
                TransactionStore.isRunning = true
                while (running) {
                    val client = serverSocket!!.accept()
                    pool.execute { handleClient(client) }
                }
            } catch (e: Exception) {
                // السيرفر توقف أو فشل البدء (مثلاً المنفذ مستخدم)
            } finally {
                TransactionStore.isRunning = false
            }
        }
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        pool.shutdownNow()
        TransactionStore.isRunning = false
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 15000
            val input = BufferedInputStream(client.getInputStream())
            val (requestLine, headers, body) = readRequest(input) ?: return

            val parts = requestLine.split(" ")
            if (parts.size < 2) { client.close(); return }
            val method = parts[0]
            val rawUrl = parts[1]

            // طلبات HTTPS تصل كـ CONNECT host:port - نفتح نفقًا شفافًا (بدون فك تشفير)
            if (method.equals("CONNECT", ignoreCase = true)) {
                handleConnect(client, rawUrl)
                return
            }

            val (host, portNum, path) = parseTarget(rawUrl, headers)
            val tx = HttpTransaction(
                method = method,
                url = if (rawUrl.startsWith("http")) rawUrl else "http://$host$path",
                requestHeaders = headers,
                requestBody = body,
                host = host,
                port = portNum
            )
            TransactionStore.add(tx)

            var finalMethod = method
            var finalPath = path
            var finalHeaders = headers
            var finalBody = body

            if (TransactionStore.interceptEnabled) {
                val pending = PendingRequest(tx)
                pendingRequests[tx.id] = pending
                tx.intercepted = true
                TransactionStore.update(tx)
                pending.latch.await() // ينتظر ضغط المستخدم على Forward/Drop في الواجهة
                pendingRequests.remove(tx.id)
                if (pending.drop) { client.close(); return }
                finalMethod = pending.editedMethod
                finalHeaders = pending.editedHeaders
                finalBody = pending.editedBody
            }

            // تنفيذ الطلب الفعلي نحو الخادم الهدف
            val target = Socket()
            target.connect(InetSocketAddress(host, portNum), 10000)
            val out = BufferedOutputStream(target.getOutputStream())
            out.write("$finalMethod $finalPath HTTP/1.1\r\n".toByteArray())
            out.write(finalHeaders.toByteArray())
            out.write("\r\n".toByteArray())
            if (finalBody.isNotEmpty()) out.write(finalBody.toByteArray())
            out.flush()

            val targetIn = BufferedInputStream(target.getInputStream())
            val responseBytes = readAll(targetIn, target)

            // إرسال الرد للعميل (المتصفح/التطبيق على الهاتف)
            client.getOutputStream().write(responseBytes)
            client.getOutputStream().flush()

            val respText = String(responseBytes)
            val splitIdx = respText.indexOf("\r\n\r\n")
            tx.responseStatus = respText.substringBefore("\r\n")
            tx.responseHeaders = if (splitIdx > 0) respText.substring(0, splitIdx) else respText
            tx.responseBody = if (splitIdx > 0) respText.substring(splitIdx + 4) else ""
            tx.forwarded = true
            TransactionStore.update(tx)

            target.close()
        } catch (e: Exception) {
            // فشل في معالجة هذا الاتصال بعينه فقط - لا يوقف البروكسي كله
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    /**
     * ينفّذ نفق CONNECT (مطلوب لعمل أي موقع HTTPS عبر البروكسي).
     * نظرًا لعدم وجود CA ديناميكي في هذه النسخة، المحتوى يبقى مشفّرًا ولا يظهر في History
     * إلا كمعاملة من نوع "نفق مشفّر" - هذا هو سلوك أي بروكسي بدون MITM فعلي.
     */
    private fun handleConnect(client: Socket, authority: String) {
        val clean = authority.removeSuffix("/")
        val (host, portNum) = if (clean.contains(":")) {
            val (h, p) = clean.split(":", limit = 2)
            Pair(h, p.toIntOrNull() ?: 443)
        } else Pair(clean, 443)
        val tx = HttpTransaction(
            method = "CONNECT",
            url = "https://$host${if (portNum != 443) ":$portNum" else ""}",
            host = host,
            port = portNum,
            requestHeaders = "(نفق HTTPS مشفّر - المحتوى غير مرئي بدون CA ديناميكي)"
        )
        TransactionStore.add(tx)

        try {
            val target = Socket()
            target.connect(InetSocketAddress(host, portNum), 10000)
            client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
            client.getOutputStream().flush()

            tx.responseStatus = "200 Connection Established (tunnel)"
            tx.forwarded = true
            TransactionStore.update(tx)

            val t1 = Thread { pipe(client, target) }
            val t2 = Thread { pipe(target, client) }
            t1.start(); t2.start()
            t1.join(); t2.join()
            target.close()
        } catch (e: Exception) {
            tx.error = e.message
            TransactionStore.update(tx)
        }
    }

    private fun pipe(from: Socket, to: Socket) {
        try {
            val input = from.getInputStream()
            val output = to.getOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n == -1) break
                output.write(buffer, 0, n)
                output.flush()
            }
        } catch (_: Exception) {
            // انتهى أحد الطرفين الاتصال - طبيعي عند إغلاق الصفحة
        } finally {
            try { from.close() } catch (_: Exception) {}
            try { to.close() } catch (_: Exception) {}
        }
    }

    private fun parseTarget(rawUrl: String, headers: String): Triple<String, Int, String> {
        if (rawUrl.startsWith("http://")) {
            val noScheme = rawUrl.removePrefix("http://")
            val slashIdx = noScheme.indexOf('/')
            val authority = if (slashIdx >= 0) noScheme.substring(0, slashIdx) else noScheme
            val path = if (slashIdx >= 0) noScheme.substring(slashIdx) else "/"
            val (h, p) = splitHostPort(authority)
            return Triple(h, p, path)
        }
        // طلب بصيغة نسبية: نجلب الـ Host من الهيدرز
        val hostHeader = headers.lineSequence()
            .firstOrNull { it.startsWith("Host:", ignoreCase = true) }
            ?.substringAfter(":")?.trim() ?: "localhost"
        val (h, p) = splitHostPort(hostHeader)
        return Triple(h, p, rawUrl)
    }

    private fun splitHostPort(authority: String): Pair<String, Int> {
        return if (authority.contains(":")) {
            val (h, p) = authority.split(":", limit = 2)
            Pair(h, p.toIntOrNull() ?: 80)
        } else Pair(authority, 80)
    }

    /** يقرأ سطر الطلب + الهيدرز + الجسم (حسب Content-Length) */
    private fun readRequest(input: BufferedInputStream): Triple<String, String, String>? {
        val headerBytes = ByteArrayOutputStream()
        var prev4 = ByteArray(4)
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            prev4[0] = prev4[1]; prev4[1] = prev4[2]; prev4[2] = prev4[3]; prev4[3] = b.toByte()
            if (prev4[0] == '\r'.code.toByte() && prev4[1] == '\n'.code.toByte() &&
                prev4[2] == '\r'.code.toByte() && prev4[3] == '\n'.code.toByte()) break
            if (headerBytes.size() > 64 * 1024) return null
        }
        val headerText = String(headerBytes.toByteArray())
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull { it.isNotBlank() } ?: return null
        val headerLines = lines.drop(1).filter { it.isNotBlank() }
        val headersStr = headerLines.joinToString("\r\n") + if (headerLines.isNotEmpty()) "\r\n" else ""

        val contentLength = headerLines
            .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0

        val bodyBytes = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val n = input.read(bodyBytes, read, contentLength - read)
            if (n == -1) break
            read += n
        }
        return Triple(requestLine, headersStr, String(bodyBytes, 0, read))
    }

    private fun readAll(input: BufferedInputStream, socket: Socket): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        try {
            socket.soTimeout = 10000
            while (true) {
                val n = input.read(chunk)
                if (n == -1) break
                buffer.write(chunk, 0, n)
            }
        } catch (_: Exception) {
            // انتهاء المهلة يعني غالبًا أن الرد اكتمل (لا يوجد Content-Length ولا اتصال يُغلق بنظافة)
        }
        return buffer.toByteArray()
    }
}
