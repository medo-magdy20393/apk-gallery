package com.eslam.apkgallery

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity

class DetailActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val label = intent.getStringExtra(MainActivity.EXTRA_LABEL) ?? ""
        val color = intent.getIntExtra(MainActivity.EXTRA_COLOR, 0)

        findViewById<android.widget.TextView>(R.id.detailLabel).text = label
        findViewById<View>(R.id.detailColor).setBackgroundColor(color)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}