package com.securitylab.burplite.model

import java.util.concurrent.atomic.AtomicInteger

/**
 * يمثل طلب HTTP واحد وما يقابله من رد، يُستخدم في History و Repeater.
 */
data class HttpTransaction(
    val id: Int = nextId.incrementAndGet(),
    var method: String = "",
    var url: String = "",
    var requestHeaders: String = "",
    var requestBody: String = "",
    var responseStatus: String = "",
    var responseHeaders: String = "",
    var responseBody: String = "",
    var host: String = "",
    var port: Int = 80,
    var intercepted: Boolean = false,
    var forwarded: Boolean = false,
    var error: String? = null
) {
    companion object {
        private val nextId = AtomicInteger(0)
    }

    fun rawRequest(): String {
        return "$method $url HTTP/1.1\r\n$requestHeaders\r\n$requestBody"
    }

    fun summary(): String = "$method $url"
}
