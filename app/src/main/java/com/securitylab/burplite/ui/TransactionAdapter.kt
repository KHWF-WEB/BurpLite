package com.securitylab.burplite.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.securitylab.burplite.R
import com.securitylab.burplite.model.HttpTransaction

class TransactionAdapter(
    private var items: List<HttpTransaction>,
    private val onClick: (HttpTransaction) -> Unit
) : RecyclerView.Adapter<TransactionAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val summary: TextView = view.findViewById(R.id.tvSummary)
        val status: TextView = view.findViewById(R.id.tvStatus)
    }

    fun submit(newItems: List<HttpTransaction>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_transaction, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val tx = items[position]
        holder.summary.text = tx.summary()
        holder.status.text = when {
            tx.error != null -> "خطأ: ${tx.error}"
            tx.intercepted && !tx.forwarded -> "معلّق (Intercept)"
            tx.forwarded -> "تم: ${tx.responseStatus}"
            else -> "قيد المعالجة..."
        }
        holder.itemView.setOnClickListener { onClick(tx) }
    }

    override fun getItemCount(): Int = items.size
}
