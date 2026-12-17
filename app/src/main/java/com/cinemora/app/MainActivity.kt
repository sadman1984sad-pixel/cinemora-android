package com.cinemora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = android.graphics.Color.rgb(9, 10, 14)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 14)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFD8B77A),
                    onPrimary = Color(0xFF111116),
                    secondary = Color(0xFFB69A68),
                    background = Color(0xFF090A0E),
                    surface = Color(0xFF171920),
                    onSurface = Color(0xFFF3F0E9)
                )
            ) {
                CinemoraRoot()
            }
        }
    }
}
