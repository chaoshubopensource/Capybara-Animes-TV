package com.capybara.animes

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class PlayerActivity : ComponentActivity() {
    companion object { var anime: Anime? = null }

    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView
    private lateinit var title: TextView
    private lateinit var audio: Button
    private lateinit var next: Button
    private lateinit var message: TextView
    private var sources = emptyList<Source>()
    private var current = 0
    private var season = 1
    private var number = 1
    private var position = 0L
    private var stopUrl: String? = null
    private var loading: Job? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (anime == null) return finish()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        season = savedInstanceState?.getInt("s") ?: intent.getIntExtra("s", 1)
        number = savedInstanceState?.getInt("n") ?: intent.getIntExtra("n", 1)
        position = savedInstanceState?.getLong("p") ?: 0L

        view = PlayerView(this).apply {
            setShowSubtitleButton(true)
            setShowNextButton(false)
            setShowPreviousButton(false)
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        }
        title = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f }
        audio = Button(this).apply { setOnClickListener { switchAudio() } }
        next = Button(this).apply { text = "Próximo ▶"; setOnClickListener { nextEpisode() } }
        message = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER; setPadding(40, 40, 40, 40) }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(40, 20, 40, 20)
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            addView(audio)
            addView(next)
        }
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { bar.visibility = it })

        // segurar a tela acelera pra 2x, sem abrir os controles
        var fast = false
        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (view.isControllerFullyVisible) view.hideController() else view.showController()
                return true
            }
            override fun onLongPress(e: MotionEvent) {
                if (player?.isPlaying != true) return
                fast = true
                view.hideController()
                player?.setPlaybackSpeed(2f)
            }
        })
        view.setOnTouchListener { _, e ->
            gestures.onTouchEvent(e)
            if (fast && (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL)) {
                fast = false
                player?.setPlaybackSpeed(1f)
            }
            true
        }

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        root.addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        root.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        setContentView(root)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }

    override fun onStart() {
        super.onStart()
        if (anime == null) return
        player = ExoPlayer.Builder(this).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build().also {
            view.player = it
            it.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) nextEpisode()
                }
                override fun onPlayerError(error: PlaybackException) {
                    message.text = "Não deu pra tocar este vídeo.\n${error.errorCodeName}"
                }
            })
        }
        if (sources.isEmpty()) load() else start()
    }

    private fun load() {
        val a = anime ?: return
        loading?.cancel()
        title.text = if (a.movie) a.name else "${a.name}  •  T$season E$number"
        next.visibility = View.GONE
        audio.visibility = View.GONE
        message.text = "Carregando…"
        loading = lifecycleScope.launch {
            val found = Repo.sources(applicationContext, a, season, number)
            val preferred = sources.getOrNull(current)?.audio
            sources = found
            current = found.indexOfFirst { it.audio == preferred }.coerceAtLeast(0)
            if (!a.movie) {
                next.visibility = if (Repo.episodes(a, season).any { it.number > number } || season < a.seasons) View.VISIBLE else View.GONE
            }
            if (found.isEmpty()) message.text = "Ainda não tem link pra este episódio." else start()
        }
    }

    private fun start() {
        val p = player ?: return
        val src = sources.getOrNull(current) ?: return
        stopUrl?.let { Repo.endSession(it) }
        val (url, stop) = Repo.session(applicationContext, src.url)
        stopUrl = stop
        message.text = ""
        audio.text = src.audio
        audio.visibility = View.VISIBLE
        audio.isEnabled = sources.size > 1
        val item = MediaItem.Builder().setUri(url)
        if (url.substringBefore('?').endsWith(".m3u8", true)) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        if (src.sub.isNotEmpty()) {
            val vtt = src.sub.replace(Regex("(/Subtitles/\\d+/Stream)\\.ass"), "$1.vtt")
            val ass = vtt.substringBefore('?').endsWith(".ass", true)
            item.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(vtt))
                        .setMimeType(if (ass) MimeTypes.TEXT_SSA else MimeTypes.TEXT_VTT)
                        .setLanguage("pt").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
                )
            )
        }
        p.setMediaItem(item.build(), position)
        p.prepare()
        p.play()
    }

    private fun switchAudio() {
        if (sources.size < 2) return
        position = player?.currentPosition ?: 0L
        current = (current + 1) % sources.size
        start()
    }

    private fun nextEpisode() {
        val a = anime ?: return
        if (a.movie || next.visibility != View.VISIBLE) return
        next.visibility = View.GONE
        player?.stop()
        lifecycleScope.launch {
            val after = Repo.episodes(a, season).firstOrNull { it.number > number }
            if (after != null) number = after.number
            else {
                season++
                number = Repo.episodes(a, season).firstOrNull()?.number ?: 1
            }
            position = 0L
            load()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("s", season)
        outState.putInt("n", number)
        outState.putLong("p", player?.currentPosition ?: position)
    }

    override fun onStop() {
        loading?.cancel()
        player?.let { if (it.mediaItemCount > 0) position = it.currentPosition; it.release() }
        player = null
        stopUrl?.let { Repo.endSession(it) }
        stopUrl = null
        super.onStop()
    }
}
