package com.antidop.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.antidop.music.weathermap.WeatherMapScreen

/**
 * Mode Peta Cuaca: activity full-screen portrait terpisah agar miniplayer
 * musik tidak menimpa peta. Isi layar ada di paket weathermap.
 */
class WeatherMapActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF2375FF),
                    secondary = Color(0xFFFF8A00),
                    background = Color(0xFF0C1220),
                    surface = Color(0xFF14181F),
                    onBackground = Color.White,
                    onSurface = Color.White,
                ),
                typography = Typography(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0C1220))
                ) {
                    WeatherMapScreen(onBack = { finish() })
                }
            }
        }
    }
}
