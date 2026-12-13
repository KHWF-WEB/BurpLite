package com.securitylab.burplite.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.securitylab.burplite.R
import com.securitylab.burplite.model.IntruderResult

class IntruderResultAdapter(
    private var items: List<IntruderResult>,
    private val onClick: (IntruderResult) -> Unit
) : RecyclerView.Adapter<IntruderResultAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val payload: TextView = v.findViewById(R.id.tvPayload)
        val status: TextView = v.findViewById(R.id.tvStatus)
        val length: TextView = v.findViewById(R.id.tvLength)
        val time: TextView = v.findViewById(R.id.tvTime)
    }

    fun submit(newItems: List<IntruderResult>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_result, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = items[position]
        holder.payload.text = r.payload
        holder.status.text = if (r.error != null) "خطأ" else r.statusLine.take(3)
        holder.length.text = r.length.toString()
        holder.time.text = "${r.elapsedMs}ms"
        holder.itemView.setOnClickListener { onClick(r) }
    }

    override fun getItemCount(): Int = items.size
}
