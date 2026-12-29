package com.capybara.animes

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        window.statusBarColor = android.graphics.Color.parseColor("#111111")
        window.navigationBarColor = android.graphics.Color.parseColor("#111111")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = BG, surface = S1, surfaceContainerLow = S1), typography = Typography(bodyLarge = TextStyle(fontFamily = FONT))) {
                App(::play)
            }
        }
    }

    private fun play(a: Anime, season: Int, number: Int, at: Int, audio: String) {
        PlayerActivity.anime = a
        startActivity(
            Intent(this, PlayerActivity::class.java).putExtra("s", season).putExtra("n", number).putExtra("at", at).putExtra("audio", audio)
        )
    }
}

typealias Play = (Anime, Int, Int, Int, String) -> Unit
