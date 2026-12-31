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
        Follow.schedule(applicationContext)
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        // imagens: muitos downloads ao mesmo tempo e tudo guardado no aparelho
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(applicationContext)
                .okHttpClient {
                    okhttp3.OkHttpClient.Builder()
                        .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 48; maxRequestsPerHost = 16 }).build()
                }
                .memoryCache { coil.memory.MemoryCache.Builder(applicationContext).maxSizePercent(0.3).build() }
                .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("imagens")).maxSizeBytes(300L * 1024 * 1024).build() }
                .respectCacheHeaders(false)
                .components {
                    if (android.os.Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory()) else add(coil.decode.GifDecoder.Factory())
                }
                .crossfade(150)
                .build()
        )
        window.statusBarColor = android.graphics.Color.parseColor("#111111")
        window.navigationBarColor = android.graphics.Color.parseColor("#111111")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = BG, surface = S1, surfaceContainerLow = S1), typography = Typography(bodyLarge = TextStyle(fontFamily = FONT))) {
                App(::play)
                UpdateCheck()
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
