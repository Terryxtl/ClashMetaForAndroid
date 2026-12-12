package com.github.kr328.clash.design.adapter

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

internal class EditableTextListAdapter<T>(
    val values: MutableList<T>,
    private val create: (ViewGroup) -> Holder<T>,
) : RecyclerView.Adapter<EditableTextListAdapter.Holder<T>>() {
    class Holder<T>(root: View, val deleteView: View, val bind: (T) -> Unit) :
        RecyclerView.ViewHolder(root)

    fun addElement(value: T) {
        notifyItemInserted(values.size)
        values.add(value)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = create(parent)

    override fun onBindViewHolder(holder: Holder<T>, position: Int) {
        val current = values[position]

        holder.bind(current)
        holder.deleteView.setOnClickListener {
            val index = values.indexOf(current)
            if (index >= 0) {
                values.removeAt(index)
                notifyItemRemoved(index)
            }
        }
    }

    override fun getItemCount() = values.size
}
