package com.example.aiindexingagent

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val textView = TextView(this).apply {
            text = "AI Indexing Agent is running!"
            textSize = 22f
            setPadding(50, 100, 50, 50)
        }
        setContentView(textView)
    }
}
