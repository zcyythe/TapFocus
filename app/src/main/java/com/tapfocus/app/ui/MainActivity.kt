package com.tapfocus.app.ui

import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tapfocus.app.TapFocusApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val store = (application as TapFocusApp).store
        setContent { FocusApp(store) }
    }

    override fun onResume() {
        super.onResume()
        (application as TapFocusApp).mainUiVisible = true
    }

    override fun onPause() {
        (application as TapFocusApp).mainUiVisible = false
        super.onPause()
    }
}
