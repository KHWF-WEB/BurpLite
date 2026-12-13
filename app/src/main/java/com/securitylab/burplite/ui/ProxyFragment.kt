package com.securitylab.burplite.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.google.android.material.switchmaterial.SwitchMaterial
import com.securitylab.burplite.R
import com.securitylab.burplite.model.TransactionStore
import com.securitylab.burplite.net.HttpProxyServer
import com.securitylab.burplite.net.ProxyService

class ProxyFragment : Fragment(R.layout.fragment_proxy) {

    private val handler = Handler(Looper.getMainLooper())
    private var currentPending: HttpProxyServer.PendingRequest? = null

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshPending()
            handler.postDelayed(this, 800)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val etPort = view.findViewById<EditText>(R.id.etPort)
        val btnStartStop = view.findViewById<Button>(R.id.btnStartStop)
        val tvStatus = view.findViewById<TextView>(R.id.tvStatus)
        val switchIntercept = view.findViewById<SwitchMaterial>(R.id.switchIntercept)

        fun updateStatus() {
            tvStatus.text = if (TransactionStore.isRunning)
                "الحالة: يعمل على المنفذ ${TransactionStore.listenPort}"
            else "الحالة: متوقف"
            btnStartStop.text = if (TransactionStore.isRunning) "إيقاف البروكسي" else "تشغيل البروكسي"
        }

        switchIntercept.isChecked = TransactionStore.interceptEnabled
        switchIntercept.setOnCheckedChangeListener { _, checked ->
            TransactionStore.interceptEnabled = checked
        }

        btnStartStop.setOnClickListener {
            if (!TransactionStore.isRunning) {
                val port = etPort.text.toString().toIntOrNull() ?: 8080
                val intent = Intent(requireContext(), ProxyService::class.java)
                intent.putExtra("port", port)
                requireContext().startForegroundService(intent)
            } else {
                requireContext().stopService(Intent(requireContext(), ProxyService::class.java))
            }
            handler.postDelayed({ updateStatus() }, 500)
        }

        view.findViewById<Button>(R.id.btnForward).setOnClickListener {
            val pending = currentPending ?: return@setOnClickListener
            val raw = view.findViewById<EditText>(R.id.etPendingRequest).text.toString()
            applyEditedRequest(pending, raw)
            pending.release()
            currentPending = null
        }

        view.findViewById<Button>(R.id.btnDrop).setOnClickListener {
            val pending = currentPending ?: return@setOnClickListener
            pending.drop = true
            pending.release()
            currentPending = null
        }

        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refreshRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refreshRunnable)
    }

    /** يقرأ أول طلب معلّق من البروكسي (إن وجد) ويعرضه للتعديل */
    private fun refreshPending() {
        val view = view ?: return
        val server = ProxyService.instance
        val pending = server?.pendingRequests?.values?.firstOrNull { it.latch.count > 0 }

        val label = view.findViewById<TextView>(R.id.tvPendingLabel)
        val editText = view.findViewById<EditText>(R.id.etPendingRequest)

        if (pending == null) {
            if (currentPending != null) {
                currentPending = null
                label.text = "لا يوجد طلب معلّق حاليًا"
                editText.visibility = View.GONE
            }
            return
        }

        if (currentPending?.tx?.id != pending.tx.id) {
            currentPending = pending
            label.text = "طلب معلّق #${pending.tx.id}: ${pending.editedMethod} ${pending.editedUrl}"
            editText.visibility = View.VISIBLE
            editText.setText(
                "${pending.editedMethod} ${pending.editedUrl} HTTP/1.1\r\n${pending.editedHeaders}\r\n${pending.editedBody}"
            )
        }
    }

    /** يحلّل النص المعدّل من المستخدم ويحدّث حقول الطلب المعلّق قبل تمريره */
    private fun applyEditedRequest(pending: HttpProxyServer.PendingRequest, raw: String) {
        val headerEnd = raw.indexOf("\r\n\r\n")
        val headerPart = if (headerEnd >= 0) raw.substring(0, headerEnd) else raw
        val bodyPart = if (headerEnd >= 0) raw.substring(headerEnd + 4) else ""
        val lines = headerPart.split("\r\n")
        val requestLine = lines.firstOrNull() ?: return
        val parts = requestLine.split(" ")
        if (parts.size >= 2) {
            pending.editedMethod = parts[0]
            pending.editedUrl = parts[1]
        }
        pending.editedHeaders = lines.drop(1).filter { it.isNotBlank() }.joinToString("\r\n") + "\r\n"
        pending.editedBody = bodyPart
    }
}
