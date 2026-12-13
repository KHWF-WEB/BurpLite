package com.securitylab.burplite.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.securitylab.burplite.R
import com.securitylab.burplite.model.HttpTransaction
import com.securitylab.burplite.model.TransactionStore

class HistoryFragment : Fragment(R.layout.fragment_history), TransactionStore.Listener {

    private lateinit var adapter: TransactionAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val recycler = view.findViewById<RecyclerView>(R.id.recyclerView)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        adapter = TransactionAdapter(TransactionStore.transactions.toList()) { tx -> showDetail(tx) }
        recycler.adapter = adapter

        view.findViewById<Button>(R.id.btnClear).setOnClickListener {
            TransactionStore.clear()
        }
    }

    override fun onResume() {
        super.onResume()
        TransactionStore.addListener(this)
        onTransactionsChanged()
    }

    override fun onPause() {
        super.onPause()
        TransactionStore.removeListener(this)
    }

    override fun onTransactionsChanged() {
        if (::adapter.isInitialized) adapter.submit(TransactionStore.transactions.toList())
    }

    private fun showDetail(tx: HttpTransaction) {
        val text = buildString {
            append("== Request ==\n")
            append("${tx.method} ${tx.url}\n")
            append(tx.requestHeaders)
            append("\n")
            append(tx.requestBody)
            append("\n\n== Response ==\n")
            append(tx.responseStatus).append("\n")
            append(tx.responseHeaders)
            append("\n")
            append(tx.responseBody)
        }

        val scroll = ScrollView(requireContext())
        val tv = TextView(requireContext())
        tv.setPadding(24, 24, 24, 24)
        tv.textSize = 12f
        tv.typeface = android.graphics.Typeface.MONOSPACE
        tv.text = text
        scroll.addView(tv)

        AlertDialog.Builder(requireContext())
            .setTitle("معاملة #${tx.id}")
            .setView(scroll)
            .setPositiveButton("إرسال إلى Repeater") { _, _ ->
                RepeaterFragment.pendingTransaction = tx
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }
}
