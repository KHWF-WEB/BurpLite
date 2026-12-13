package com.securitylab.burplite.ui

import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.securitylab.burplite.R
import com.securitylab.burplite.model.ScanFinding
import com.securitylab.burplite.net.ScannerEngine
import java.util.concurrent.Executors

class ScannerFragment : Fragment(R.layout.fragment_scanner) {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var adapter: FindingAdapter
    private val findings = mutableListOf<ScanFinding>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val etUrl = view.findViewById<EditText>(R.id.etTargetUrl)
        val cbHeaders = view.findViewById<CheckBox>(R.id.cbHeaders)
        val cbXss = view.findViewById<CheckBox>(R.id.cbXss)
        val cbSqli = view.findViewById<CheckBox>(R.id.cbSqli)
        val cbPaths = view.findViewById<CheckBox>(R.id.cbPaths)
        val tvStatus = view.findViewById<TextView>(R.id.tvScanStatus)
        val recycler = view.findViewById<RecyclerView>(R.id.recyclerFindings)

        recycler.layoutManager = LinearLayoutManager(requireContext())
        adapter = FindingAdapter(findings) { showDetail(it) }
        recycler.adapter = adapter

        view.findViewById<Button>(R.id.btnScan).setOnClickListener {
            val url = etUrl.text.toString().trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                tvStatus.text = "أدخل رابطًا كاملاً يبدأ بـ http:// أو https://"
                return@setOnClickListener
            }

            findings.clear()
            adapter.submit(findings.toList())
            ScannerEngine.cancelled = false
            tvStatus.text = "جارِ الفحص..."

            executor.execute {
                val collected = mutableListOf<ScanFinding>()
                if (cbHeaders.isChecked && !ScannerEngine.cancelled) {
                    collected += ScannerEngine.scanSecurityHeaders(url)
                    postUpdate(collected, tvStatus, "تم فحص رؤوس الأمان")
                }
                if (cbXss.isChecked && !ScannerEngine.cancelled) {
                    collected += ScannerEngine.scanReflectedXss(url)
                    postUpdate(collected, tvStatus, "تم فحص XSS")
                }
                if (cbSqli.isChecked && !ScannerEngine.cancelled) {
                    collected += ScannerEngine.scanBasicSqli(url)
                    postUpdate(collected, tvStatus, "تم فحص SQLi")
                }
                if (cbPaths.isChecked && !ScannerEngine.cancelled) {
                    collected += ScannerEngine.scanSensitivePaths(url) { done, total ->
                        mainHandler.post { tvStatus.text = "فحص المسارات: $done / $total" }
                    }
                    postUpdate(collected, tvStatus, "تم فحص المسارات")
                }
                mainHandler.post {
                    tvStatus.text = if (ScannerEngine.cancelled) "تم الإيقاف — ${collected.size} نتيجة"
                    else "انتهى الفحص — ${collected.size} نتيجة"
                }
            }
        }

        view.findViewById<Button>(R.id.btnStopScan).setOnClickListener {
            ScannerEngine.cancelled = true
        }
    }

    private fun postUpdate(collected: List<ScanFinding>, tvStatus: TextView, label: String) {
        mainHandler.post {
            findings.clear()
            findings.addAll(collected)
            adapter.submit(findings.toList())
            tvStatus.text = label
        }
    }

    private fun showDetail(f: ScanFinding) {
        val text = buildString {
            append(f.detail)
            if (f.evidence.isNotEmpty()) append("\n\nدليل/رابط الاختبار:\n").append(f.evidence)
        }
        AlertDialog.Builder(requireContext())
            .setTitle("[${f.severity}] ${f.title}")
            .setMessage(text)
            .setPositiveButton("إغلاق", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        ScannerEngine.cancelled = true
    }
}
