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
        window.decorView.setBackgroundColor(android.graphics.Color.rgb(9, 6, 16))
        window.statusBarColor = android.graphics.Color.rgb(9, 6, 16)
        window.navigationBarColor = android.graphics.Color.rgb(9, 6, 16)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFC49AFF),
                    onPrimary = Color(0xFF090610),
                    secondary = Color(0xFF9656FF),
                    background = Color(0xFF090610),
                    surface = Color(0xFF151021),
                    onSurface = Color(0xFFF0EAF8),
                    primaryContainer = Color(0xFF21142F),
                    onPrimaryContainer = Color(0xFFE0D6F0),
                    secondaryContainer = Color(0xFF21142F),
                    onSecondaryContainer = Color(0xFFC49AFF),
                    surfaceVariant = Color(0xFF21142F),
                    onSurfaceVariant = Color(0xFFA99FBD),
                    outline = Color(0xFF38264F)
                )
            ) {
                CinemoraRoot()
            }
        }
    }
}
