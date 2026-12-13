package com.securitylab.burplite.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.securitylab.burplite.R
import com.securitylab.burplite.model.ScanFinding
import com.securitylab.burplite.model.Severity

class FindingAdapter(
    private var items: List<ScanFinding>,
    private val onClick: (ScanFinding) -> Unit
) : RecyclerView.Adapter<FindingAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val severity: TextView = v.findViewById(R.id.tvSeverity)
        val title: TextView = v.findViewById(R.id.tvTitle)
    }

    fun submit(newItems: List<ScanFinding>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_finding, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val f = items[position]
        holder.title.text = f.title
        holder.severity.text = f.severity.name
        holder.severity.setBackgroundColor(
            when (f.severity) {
                Severity.HIGH -> Color.parseColor("#C62828")
                Severity.MEDIUM -> Color.parseColor("#EF6C00")
                Severity.LOW -> Color.parseColor("#F9A825")
                Severity.INFO -> Color.parseColor("#455A64")
            }
        )
        holder.severity.setTextColor(Color.WHITE)
        holder.itemView.setOnClickListener { onClick(f) }
    }

    override fun getItemCount(): Int = items.size
}
