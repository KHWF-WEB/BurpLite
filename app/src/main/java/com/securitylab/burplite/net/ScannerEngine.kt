package com.securitylab.burplite.net

import com.securitylab.burplite.model.ScanFinding
import com.securitylab.burplite.model.Severity
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * فحص آلي أساسي جدًا - ليس بديلاً عن محرك Burp Scanner الحقيقي،
 * لكنه يغطي أكثر الأخطاء شيوعًا ويصلح كنقطة بداية تعليمية/سريعة.
 *
 * كل الفحوصات هنا تستخدم تقنيات معروفة وعامة (موجودة في أي مرجع OWASP) وليست
 * استغلالًا لثغرة محددة غير مُصلحة؛ الهدف اكتشاف أخطاء تهيئة شائعة فقط.
 */
object ScannerEngine {

    private const val MAX_BODY = 200_000
    @Volatile var cancelled = false

    private val sensitivePaths = listOf(
        "/.env", "/.git/config", "/.git/HEAD", "/backup.zip", "/backup.sql",
        "/config.php.bak", "/.DS_Store", "/wp-login.php", "/server-status",
        "/.well-known/security.txt", "/phpinfo.php", "/admin", "/admin/login",
        "/.htaccess", "/web.config", "/swagger.json", "/actuator/health"
    )

    private val sqlErrorPatterns = listOf(
        "sql syntax", "mysql_fetch", "unclosed quotation mark", "ora-01756",
        "sqlite3::", "pg_query", "postgresql", "odbc sql server driver",
        "warning: mysql", "unterminated quoted string"
    )

    data class FetchResult(val code: Int, val headers: Map<String, List<String>>, val body: String)

    private fun fetch(urlStr: String, timeoutMs: Int = 10000): FetchResult {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        if (conn is HttpsURLConnection) { /* يستخدم مكدس TLS الافتراضي لأندرويد */ }
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", "BurpLite-Scanner/0.1")
        return try {
            val code = conn.responseCode
            val body = try {
                (conn.errorStream ?: conn.inputStream).bufferedReader().readText().take(MAX_BODY)
            } catch (_: Exception) { "" }
            FetchResult(code, conn.headerFields ?: emptyMap(), body)
        } finally {
            conn.disconnect()
        }
    }

    fun scanSecurityHeaders(baseUrl: String): List<ScanFinding> {
        val findings = mutableListOf<ScanFinding>()
        val result = try { fetch(baseUrl) } catch (e: Exception) {
            return listOf(ScanFinding(Severity.INFO, "تعذّر الاتصال", e.message ?: ""))
        }
        val headerNames = result.headers.keys.filterNotNull().map { it.lowercase() }

        val checks = listOf(
            "strict-transport-security" to "لا يوجد HSTS — إن كان الموقع يعمل عبر HTTPS فهذا يعرّضه لهجمات تخفيض البروتوكول",
            "x-content-type-options" to "لا يوجد X-Content-Type-Options — قد يسمح للمتصفح بتخمين نوع المحتوى (MIME sniffing)",
            "x-frame-options" to "لا يوجد X-Frame-Options — الصفحة قد تكون عرضة لـ Clickjacking",
            "content-security-policy" to "لا يوجد Content-Security-Policy — طبقة حماية إضافية ضد XSS غير مفعّلة"
        )
        for ((header, desc) in checks) {
            if (header !in headerNames) {
                findings.add(ScanFinding(Severity.LOW, "رأس أمان مفقود: $header", desc))
            }
        }
        if (findings.isEmpty()) {
            findings.add(ScanFinding(Severity.INFO, "رؤوس الأمان الأساسية موجودة", "لم يتم رصد نقص في الرؤوس المفحوصة"))
        }
        return findings
    }

    fun scanReflectedXss(targetUrl: String): List<ScanFinding> {
        val findings = mutableListOf<ScanFinding>()
        val params = extractParams(targetUrl)
        if (params.isEmpty()) {
            findings.add(ScanFinding(Severity.INFO, "لا توجد معاملات (parameters) في الرابط لفحصها", ""))
            return findings
        }
        val marker = "buRpLiteXSS"
        val payload = "$marker\"'><svg onload=alert(1)>"
        for (param in params.keys) {
            if (cancelled) break
            val testUrl = replaceParam(targetUrl, param, payload)
            try {
                val result = fetch(testUrl)
                if (result.body.contains(payload)) {
                    findings.add(
                        ScanFinding(
                            Severity.HIGH,
                            "احتمال XSS منعكس في المعامل: $param",
                            "القيمة المحقونة ظهرت في الرد دون تنقية (unescaped)",
                            evidence = testUrl
                        )
                    )
                } else if (result.body.contains(marker)) {
                    findings.add(
                        ScanFinding(
                            Severity.LOW,
                            "انعكاس جزئي في المعامل: $param",
                            "ظهر جزء من المدخل لكن يبدو أنه خضع لبعض التنقية",
                            evidence = testUrl
                        )
                    )
                }
            } catch (_: Exception) { }
        }
        if (findings.isEmpty()) findings.add(ScanFinding(Severity.INFO, "لم يُرصد XSS منعكس في المعاملات المفحوصة", ""))
        return findings
    }

    fun scanBasicSqli(targetUrl: String): List<ScanFinding> {
        val findings = mutableListOf<ScanFinding>()
        val params = extractParams(targetUrl)
        if (params.isEmpty()) {
            findings.add(ScanFinding(Severity.INFO, "لا توجد معاملات (parameters) في الرابط لفحصها", ""))
            return findings
        }
        for (param in params.keys) {
            if (cancelled) break
            val testUrl = replaceParam(targetUrl, param, (params[param] ?: "") + "'")
            try {
                val result = fetch(testUrl)
                val lower = result.body.lowercase()
                val matched = sqlErrorPatterns.firstOrNull { lower.contains(it) }
                if (matched != null) {
                    findings.add(
                        ScanFinding(
                            Severity.HIGH,
                            "احتمال SQL Injection (قائم على الأخطاء) في المعامل: $param",
                            "ظهرت رسالة خطأ قاعدة بيانات نموذجية بعد إضافة علامة اقتباس: \"$matched\"",
                            evidence = testUrl
                        )
                    )
                }
            } catch (_: Exception) { }
        }
        if (findings.isEmpty()) findings.add(ScanFinding(Severity.INFO, "لم تُرصد أخطاء SQL واضحة في المعاملات المفحوصة", ""))
        return findings
    }

    fun scanSensitivePaths(baseUrl: String, onProgress: (Int, Int) -> Unit = { _, _ -> }): List<ScanFinding> {
        val findings = mutableListOf<ScanFinding>()
        val url = URL(baseUrl)
        val origin = "${url.protocol}://${url.host}${if (url.port != -1) ":${url.port}" else ""}"

        for ((i, path) in sensitivePaths.withIndex()) {
            if (cancelled) break
            onProgress(i + 1, sensitivePaths.size)
            try {
                val result = fetch(origin + path, timeoutMs = 6000)
                if (result.code in 200..299) {
                    findings.add(
                        ScanFinding(
                            Severity.MEDIUM,
                            "مسار مكشوف محتمل: $path",
                            "استجاب الخادم بالحالة ${result.code} على هذا المسار",
                            evidence = origin + path
                        )
                    )
                }
            } catch (_: Exception) { }
        }
        if (findings.isEmpty()) findings.add(ScanFinding(Severity.INFO, "لم يُعثر على مسارات حساسة من القائمة المدمجة", ""))
        return findings
    }

    private fun extractParams(urlStr: String): Map<String, String> {
        val query = try { URL(urlStr).query } catch (e: Exception) { null } ?: return emptyMap()
        return query.split("&").mapNotNull {
            val kv = it.split("=", limit = 2)
            if (kv.size == 2) kv[0] to kv[1] else null
        }.toMap()
    }

    private fun replaceParam(urlStr: String, param: String, newValue: String): String {
        val url = URL(urlStr)
        val query = url.query ?: return urlStr
        val encoded = java.net.URLEncoder.encode(newValue, "UTF-8")
        val newQuery = query.split("&").joinToString("&") { pair ->
            val kv = pair.split("=", limit = 2)
            if (kv.size == 2 && kv[0] == param) "${kv[0]}=$encoded" else pair
        }
        val base = urlStr.substringBefore("?")
        return "$base?$newQuery"
    }
}
