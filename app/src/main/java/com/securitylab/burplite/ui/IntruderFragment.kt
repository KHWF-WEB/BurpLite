package com.securitylab.burplite.ui

import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.securitylab.burplite.R
import com.securitylab.burplite.model.IntruderResult
import com.securitylab.burplite.net.RawHttpClient
import java.util.concurrent.Executors

class IntruderFragment : Fragment(R.layout.fragment_intruder) {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var adapter: IntruderResultAdapter
    private val results = mutableListOf<IntruderResult>()
    @Volatile private var attackRunning = false

    private val markerRegex = Regex("§[^§]*§")

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val etHost = view.findViewById<EditText>(R.id.etHost)
        val etPort = view.findViewById<EditText>(R.id.etPort)
        val etTemplate = view.findViewById<EditText>(R.id.etTemplate)
        val etPayloads = view.findViewById<EditText>(R.id.etPayloads)
        val tvStatus = view.findViewById<TextView>(R.id.tvAttackStatus)
        val recycler = view.findViewById<RecyclerView>(R.id.recyclerResults)

        recycler.layoutManager = LinearLayoutManager(requireContext())
        adapter = IntruderResultAdapter(results) { showResultDetail(it) }
        recycler.adapter = adapter

        view.findViewById<Button>(R.id.btnStartAttack).setOnClickListener {
            if (attackRunning) return@setOnClickListener

            val host = etHost.text.toString().trim()
            val port = etPort.text.toString().toIntOrNull() ?: 80
            val template = etTemplate.text.toString()
            val payloads = etPayloads.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }

            if (host.isEmpty() || template.isBlank() || payloads.isEmpty()) {
                tvStatus.text = "تحتاج: Host + قالب الطلب + قائمة Payloads على الأقل"
                return@setOnClickListener
            }
            if (!markerRegex.containsMatchIn(template)) {
                tvStatus.text = "ضع §...§ حول نقطة الاستبدال داخل قالب الطلب أولاً"
                return@setOnClickListener
            }

            results.clear()
            adapter.submit(results.toList())
            attackRunning = true
            tvStatus.text = "0 / ${payloads.size}"

            executor.execute { runAttack(host, port, template, payloads, tvStatus) }
        }

        view.findViewById<Button>(R.id.btnStopAttack).setOnClickListener {
            attackRunning = false
        }
    }

    private fun runAttack(host: String, port: Int, template: String, payloads: List<String>, tvStatus: TextView) {
        val normalizedTemplate = template.replace("\r\n", "\n").replace("\n", "\r\n")

        for ((index, payload) in payloads.withIndex()) {
            if (!attackRunning) break

            val substituted = markerRegex.replace(normalizedTemplate) { payload }
            val raw = fixContentLength(substituted)

            val result = try {
                val resp = RawHttpClient.send(host, port, raw)
                IntruderResult(
                    index = index,
                    payload = payload,
                    statusLine = resp.statusLine,
                    length = resp.body.toByteArray().size,
                    elapsedMs = resp.elapsedMs,
                    rawRequest = raw,
                    rawResponse = resp.raw
                )
            } catch (e: Exception) {
                IntruderResult(
                    index = index, payload = payload, statusLine = "-", length = 0,
                    elapsedMs = 0, rawRequest = raw, rawResponse = "", error = e.message
                )
            }

            results.add(0, result)
            mainHandler.post {
                adapter.submit(results.toList())
                tvStatus.text = "${index + 1} / ${payloads.size}"
            }
        }

        attackRunning = false
        mainHandler.post {
            if (tvStatus.text.toString() != "جاهز") tvStatus.text = "${tvStatus.text} — انتهى"
        }
    }

    /** يحدّث قيمة Content-Length تلقائيًا بعد استبدال الـ payload حتى لا يرفض الخادم الطلب */
    private fun fixContentLength(request: String): String {
        val splitIdx = request.indexOf("\r\n\r\n")
        if (splitIdx < 0) return request
        val headerPart = request.substring(0, splitIdx)
        val bodyPart = request.substring(splitIdx + 4)
        if (!headerPart.contains("Content-Length", ignoreCase = true)) return request

        val newHeaderLines = headerPart.split("\r\n").map { line ->
            if (line.startsWith("Content-Length", ignoreCase = true))
                "Content-Length: ${bodyPart.toByteArray().size}"
            else line
        }
        return newHeaderLines.joinToString("\r\n") + "\r\n\r\n" + bodyPart
    }

    private fun showResultDetail(r: IntruderResult) {
        val text = buildString {
            append("== Payload ==\n").append(r.payload).append("\n\n")
            append("== Request ==\n").append(r.rawRequest).append("\n\n")
            append("== Response ==\n")
            append(if (r.error != null) "خطأ: ${r.error}" else r.rawResponse)
        }
        val scroll = ScrollView(requireContext())
        val tv = TextView(requireContext())
        tv.setPadding(24, 24, 24, 24)
        tv.textSize = 12f
        tv.typeface = android.graphics.Typeface.MONOSPACE
        tv.text = text
        scroll.addView(tv)

        AlertDialog.Builder(requireContext())
            .setTitle("نتيجة #${r.index + 1}")
            .setView(scroll)
            .setPositiveButton("إغلاق", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        attackRunning = false
    }
}
