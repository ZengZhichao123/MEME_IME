package com.memeime

import android.app.Activity
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout

class DebugActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 200, 48, 0)
        }

        val editText = EditText(this).apply {
            hint = "Tap to test MemeIME keyboard..."
            textSize = 18f
        }
        layout.addView(editText)
        setContentView(layout)
    }
}
