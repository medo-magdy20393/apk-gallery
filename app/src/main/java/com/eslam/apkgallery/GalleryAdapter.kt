package com.eslam.apkgallery

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

data class Tile(
    val label: String,
    val color: Int
)

class GalleryAdapter(
    private val tiles: List<Tile>,
    private val onClick: (Tile) -> Unit
) : RecyclerView.Adapter<GalleryAdapter.TileViewHolder>() {

    class TileViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val colorView: View = view.findViewById(R.id.tileColor)
        val labelView: TextView = view.findViewById(R.id.tileLabel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TileViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_tile, parent, false)
        return TileViewHolder(view)
    }

    override fun onBindViewHolder(holder: TileViewHolder, position: Int) {
        val tile = tiles[position]
        holder.colorView.setBackgroundColor(tile.color)
        holder.labelView.text = tile.label
        holder.itemView.setOnClickListener { onClick(tile) }
    }

    override fun getItemCount(): Int = tiles.size
}