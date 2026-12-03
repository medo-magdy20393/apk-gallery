package com.eslam.apkgallery

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_LABEL = "com.eslam.apkgallery.EXTRA_LABEL"
        const val EXTRA_COLOR = "com.eslam.apkgallery.EXTRA_COLOR"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val recyclerView = findViewById<RecyclerView>(R.id.galleryGrid)
        recyclerView.layoutManager = GridLayoutManager(this, 3)

        val tiles = generateTiles()
        val adapter = GalleryAdapter(tiles) { tile ->
            val intent = Intent(this, DetailActivity::class.java).apply {
                putExtra(EXTRA_LABEL, tile.label)
                putExtra(EXTRA_COLOR, tile.color)
            }
            startActivity(intent)
        }
        recyclerView.adapter = adapter
    }

    private fun generateTiles(): List<Tile> {
        val colors = intArrayOf(
            0xFFE57373.toInt(), 0xFFF06292.toInt(), 0xFFBA68C8.toInt(), 0xFF9575CD.toInt(), 0xFF7986CB.toInt(),
            0xFF64B5F6.toInt(), 0xFF4FC3F7.toInt(), 0xFF4DD0E1.toInt(), 0xFF4DB6AC.toInt(), 0xFF81C784.toInt(),
            0xFFAED581.toInt(), 0xFFFF8A65.toInt()
        )
        return colors.mapIndexed { index, color ->
            Tile("Tile ${index + 1}", color)
        }
    }
}