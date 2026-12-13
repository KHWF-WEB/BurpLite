package com.securitylab.burplite.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.securitylab.burplite.R
import com.securitylab.burplite.model.HttpTransaction
import com.securitylab.burplite.net.RawHttpClient
import java.util.concurrent.Executors

class RepeaterFragment : Fragment(R.layout.fragment_repeater) {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val etHost = view.findViewById<EditText>(R.id.etHost)
        val etPort = view.findViewById<EditText>(R.id.etPort)
        val etRequest = view.findViewById<EditText>(R.id.etRequest)
        val tvResponse = view.findViewById<TextView>(R.id.tvResponse)

        pendingTransaction?.let { tx ->
            etHost.setText(tx.host)
            etPort.setText(tx.port.toString())
            etRequest.setText("${tx.method} ${tx.url} HTTP/1.1\r\n${tx.requestHeaders}\r\n${tx.requestBody}")
            pendingTransaction = null
        }

        view.findViewById<Button>(R.id.btnSend).setOnClickListener {
            val host = etHost.text.toString().trim()
            val port = etPort.text.toString().toIntOrNull() ?: 80
            val raw = etRequest.text.toString()
            tvResponse.text = "جارِ الإرسال..."

            executor.execute {
                val result = try {
                    RawHttpClient.send(host, port, raw).raw
                } catch (e: Exception) {
                    "خطأ: ${e.message}"
                }
                mainHandler.post { tvResponse.text = result }
            }
        }
    }

    companion object {
        /** عندما يضغط المستخدم "إرسال إلى Repeater" من السجل، تُخزَّن هنا مؤقتًا */
        var pendingTransaction: HttpTransaction? = null
    }
}
