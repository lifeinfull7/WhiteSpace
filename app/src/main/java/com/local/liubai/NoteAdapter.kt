package com.local.liubai

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class NoteAdapter(
    private val onClick: (NoteItem) -> Unit,
    private val onLongClick: (NoteItem) -> Unit
) : RecyclerView.Adapter<NoteAdapter.VH>() {

    private var items: List<NoteItem> = emptyList()
    private var zoneId: String = "Asia/Hong_Kong"

    fun submitList(newItems: List<NoteItem>, currentZoneId: String) {
        items = newItems
        zoneId = currentZoneId
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val tvNoteTime: TextView = view.findViewById(R.id.tvNoteTime)
        val tvNotePreview: TextView = view.findViewById(R.id.tvNotePreview)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_note, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.tvNoteTime.text = TimeUtils.formatMillis(item.createdAt, zoneId)
        holder.tvNotePreview.text = item.content.trim()
        holder.itemView.setOnClickListener { onClick(item) }
        holder.itemView.setOnLongClickListener {
            onLongClick(item)
            true
        }
    }

    override fun getItemCount(): Int = items.size
}
