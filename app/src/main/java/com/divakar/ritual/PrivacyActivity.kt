package com.divakar.ritual

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class PrivacyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Ritual reads today's step count to show it against your goal. Step data stays on this phone and is never uploaded."
            textSize = 18f
            setPadding(48, 160, 48, 48)
        })
    }
}
