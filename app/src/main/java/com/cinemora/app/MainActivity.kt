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
        window.decorView.setBackgroundColor(android.graphics.Color.rgb(8, 6, 16))
        window.statusBarColor = android.graphics.Color.rgb(10, 7, 18)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 14)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFB78CFF),
                    onPrimary = Color(0xFF111116),
                    secondary = Color(0xFF8F5CFF),
                    background = Color(0xFF080610),
                    surface = Color(0xFF151021),
                    onSurface = Color(0xFFF4F0FF),
                    primaryContainer = Color(0xFF28183D),
                    onPrimaryContainer = Color(0xFFD7BDFF),
                    secondaryContainer = Color(0xFF241533),
                    onSecondaryContainer = Color(0xFFC9A7FF),
                    surfaceVariant = Color(0xFF21182E),
                    onSurfaceVariant = Color(0xFFB6A9C9),
                    outline = Color(0xFF49345F)
                )
            ) {
                CinemoraRoot()
            }
        }
    }
}
