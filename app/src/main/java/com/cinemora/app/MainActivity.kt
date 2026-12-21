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

        // Keep a dark branded window visible while the saved catalog restores asynchronously.
        window.decorView.setBackgroundColor(android.graphics.Color.rgb(7, 11, 18))
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 14)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 14)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFD8B77A),
                    onPrimary = Color(0xFF111116),
                    secondary = Color(0xFFB69A68),
                    background = Color(0xFF090A0E),
                    surface = Color(0xFF101115),
                    onSurface = Color(0xFFF3F0E9),
                    primaryContainer = Color(0xFF2B2418),
                    onPrimaryContainer = Color(0xFFD8B77A),
                    secondaryContainer = Color(0xFF2B2418),
                    onSecondaryContainer = Color(0xFFD8B77A),
                    surfaceVariant = Color(0xFF171920),
                    onSurfaceVariant = Color(0xFFAAA7A0),
                    outline = Color(0xFF34343B)
                )
            ) {
                CinemoraRoot()
            }
        }
    }
}
