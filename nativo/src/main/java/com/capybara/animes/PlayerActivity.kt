package com.capybara.animes

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PlayerActivity : ComponentActivity() {
    companion object { var anime: Anime? = null }

    private var player by mutableStateOf<ExoPlayer?>(null)
    private var sources by mutableStateOf(emptyList<Source>())
    private var current by mutableIntStateOf(0)
    private var season by mutableIntStateOf(1)
    private var number by mutableIntStateOf(1)
    private var message by mutableStateOf("")
    private var busy by mutableStateOf(true)
    private var hasNext by mutableStateOf(false)
    private var subOn by mutableStateOf(false)
    private var skips by mutableStateOf(emptyList<Repo.Skip>())
    private var position = 0L
    private var wanted = ""
    private var stopUrl: String? = null
    private var loading: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val a = anime ?: return finish()
        Store.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        season = savedInstanceState?.getInt("s") ?: intent.getIntExtra("s", 1)
        number = savedInstanceState?.getInt("n") ?: intent.getIntExtra("n", 1)
        wanted = intent.getStringExtra("audio").orEmpty()
        var at = intent.getIntExtra("at", -1)
        if (at < 0) at = Store.cont().firstOrNull { it.name == a.name && it.s == season && it.n == number }?.t ?: 0
        position = savedInstanceState?.getLong("p") ?: (at * 1000L)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = accent)) { Screen(a) } }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }

    override fun onStart() {
        super.onStart()
        if (anime == null) return
        player = ExoPlayer.Builder(this).build().also {
            it.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    busy = state == Player.STATE_BUFFERING
                    if (state == Player.STATE_ENDED) {
                        save()
                        if (hasNext) nextEpisode()
                    }
                }
                override fun onPlayerError(error: PlaybackException) {
                    busy = false
                    message = "Não deu pra tocar este vídeo (${error.errorCodeName}).\nTente outro áudio em Opções."
                }
            })
        }
        if (sources.isEmpty()) load() else start()
    }

    private fun load() {
        val a = anime ?: return
        loading?.cancel()
        busy = true
        message = ""
        hasNext = false
        skips = emptyList()
        // já entra no "Continuar assistindo", mesmo que o vídeo demore
        Store.put(Cont(a.name, season, number, (position / 1000).toInt(), 0))
        loading = lifecycleScope.launch {
            val before = sources.getOrNull(current)?.audio ?: wanted
            val found = runCatching { Repo.sources(applicationContext, a, season, number) }.getOrDefault(emptyList())
            sources = found
            current = found.indexOfFirst { (it.audio == "Dublado") == (before != "Legendado" && before != "Japonês") }.coerceAtLeast(0)
            if (found.isEmpty()) {
                busy = false
                message = "Ainda não tem link pra este episódio."
            } else start()
            if (!a.movie) {
                hasNext = runCatching { Repo.episodes(a, season).any { it.number > number } }.getOrDefault(false) || season < a.seasons
                skips = Repo.skips(a, season, number)
            }
        }
    }

    private fun start() {
        val p = player ?: return
        val src = sources.getOrNull(current) ?: return
        stopUrl?.let { Repo.endSession(it) }
        val (url, stop) = Repo.session(applicationContext, src.url)
        stopUrl = stop
        message = ""
        subOn = Store.sub(src.audio == "Dublado")
        val item = MediaItem.Builder().setUri(url)
        if (url.substringBefore('?').endsWith(".m3u8", true)) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        // o dublado usa a legenda cadastrada no outro áudio, como no site
        val sub = src.sub.ifEmpty { sources.firstOrNull { it.sub.isNotEmpty() }?.sub.orEmpty() }
        if (sub.isNotEmpty()) {
            val vtt = sub.replace(Regex("(/Subtitles/\\d+/(?:\\d+/)?Stream)\\.(?:ass|ssa|srt)", RegexOption.IGNORE_CASE), "$1.vtt")
            val path = vtt.substringBefore('?').lowercase()
            val type = if (path.endsWith(".ass")) MimeTypes.TEXT_SSA else if (path.endsWith(".srt")) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT
            item.setSubtitleConfigurations(
                listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(vtt)).setMimeType(type).setLanguage("pt").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build())
            )
        }
        subtitles(p)
        p.setMediaItem(item.build(), position)
        p.prepare()
        p.play()
    }

    private fun subtitles(p: ExoPlayer) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subOn).build()
    }

    private fun switchAudio(i: Int) {
        position = player?.currentPosition ?: position
        current = i
        start()
    }

    private fun save() {
        val a = anime ?: return
        val p = player ?: return
        val d = (p.duration.takeIf { it > 0 } ?: return) / 1000
        val t = p.currentPosition / 1000
        if (t < 1) return
        if (d > 300 && t > d - 90) {
            Store.markSeen(a.name, season, number)
            if (a.movie) return Store.remove(a.name)
            if (hasNext) return Store.put(Cont(a.name, season, number + 1, 0, 0))
        }
        Store.put(Cont(a.name, season, number, t.toInt(), d.toInt()))
    }

    private fun nextEpisode() {
        val a = anime ?: return
        if (a.movie || !hasNext) return
        hasNext = false
        player?.stop()
        busy = true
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
        save()
        player?.let { if (it.mediaItemCount > 0) position = it.currentPosition; it.release() }
        player = null
        stopUrl?.let { Repo.endSession(it) }
        stopUrl = null
        super.onStop()
    }

    @Composable
    private fun Screen(a: Anime) {
        val p = player
        var controls by remember { mutableStateOf(true) }
        var options by remember { mutableStateOf(false) }
        var fast by remember { mutableStateOf(false) }
        var touched by remember { mutableIntStateOf(0) }
        var now by remember { mutableLongStateOf(0L) }
        var total by remember { mutableLongStateOf(0L) }
        var playing by remember { mutableStateOf(true) }
        var drag by remember { mutableFloatStateOf(-1f) }

        LaunchedEffect(p) {
            var ticks = 0
            while (true) {
                if (p != null) {
                    now = p.currentPosition
                    total = p.duration.coerceAtLeast(0L)
                    playing = p.playWhenReady
                    if (++ticks % 20 == 0 && p.isPlaying) save()
                }
                delay(500)
            }
        }
        LaunchedEffect(controls, touched, playing, options) {
            if (controls && playing && !options) {
                delay(3500)
                controls = false
            }
        }
        fun jump(ms: Long) {
            p?.seekTo((p.currentPosition + ms).coerceAtLeast(0L))
            touched++
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { PlayerView(it).apply { useController = false } },
                update = { it.player = p }, modifier = Modifier.fillMaxSize()
            )
            // toque mostra os controles; segurar acelera pra 2x sem mostrar nada
            Box(Modifier.fillMaxSize().pointerInput(p) {
                detectTapGestures(
                    onPress = {
                        tryAwaitRelease()
                        if (fast) {
                            fast = false
                            p?.setPlaybackSpeed(1f)
                        }
                    },
                    onLongPress = {
                        if (p?.isPlaying == true) {
                            fast = true
                            controls = false
                            p.setPlaybackSpeed(2f)
                        }
                    },
                    onTap = { if (options) options = false else controls = !controls }
                )
            })

            if (busy) CircularProgressIndicator(color = accent, modifier = Modifier.align(Alignment.Center).size(if (controls) 92.dp else 48.dp))
            if (message.isNotEmpty()) Text(message, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(start = 40.dp, end = 40.dp, top = 140.dp))

            val skip = skips.firstOrNull { now / 1000.0 >= it.start && now / 1000.0 < it.end - 1 }
            if (skip != null) Pill(
                when (skip.type) { "ed" -> "Pular encerramento"; "recap" -> "Pular resumo"; else -> "Pular abertura" },
                Color.White, Color.Black, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 108.dp)
            ) { p?.seekTo((skip.end * 1000).toLong()) }

            if (controls) {
                Box(Modifier.fillMaxSize().background(Color(0x66000000)).pointerInput(Unit) { detectTapGestures { controls = false; options = false } })
                Row(Modifier.align(Alignment.TopStart).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(IBack, bg = Color.Transparent) { finish() }
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(a.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        if (!a.movie) Text("T$season EP.$number", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Skip10("−10") { jump(-10_000) }
                    Box(Modifier.size(92.dp).clip(CircleShape).background(accent.copy(alpha = 0.25f)), Alignment.Center) {
                        RoundIcon(if (playing) IPause else IPlay, size = 72, bg = accent) {
                            if (p != null) p.playWhenReady = !p.playWhenReady
                            playing = !playing
                            touched++
                        }
                    }
                    Skip10("+10") { jump(10_000) }
                }
                Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${clock(if (drag >= 0) (drag * total).toLong() else now)} / ${clock(total)}", color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Pill("Opções", Color(0x33FFFFFF), Color.White) { options = !options }
                        if (hasNext) Pill("Próximo ▶", Color.White, Color.Black, Modifier.padding(start = 10.dp)) { save(); nextEpisode() }
                    }
                    Slider(
                        value = if (drag >= 0) drag else if (total > 0) (now.toFloat() / total).coerceIn(0f, 1f) else 0f,
                        onValueChange = { drag = it; touched++ },
                        onValueChangeFinished = {
                            if (total > 0) {
                                now = (drag * total).toLong()
                                p?.seekTo(now)
                            }
                            drag = -1f
                        },
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color(0x55FFFFFF))
                    )
                }
            }

            if (options) Column(
                Modifier.align(Alignment.CenterEnd).widthIn(min = 220.dp, max = 300.dp).padding(16.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0xF2161616)).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
            ) {
                sources.forEachIndexed { i, s ->
                    Option("Áudio: ${s.audio}", i == current) { options = false; switchAudio(i) }
                }
                if (sources.any { it.sub.isNotEmpty() }) Option(if (subOn) "Legenda: ligada" else "Legenda: desligada", subOn) {
                    subOn = !subOn
                    Store.setSub(sources.getOrNull(current)?.audio == "Dublado", subOn)
                    p?.let { subtitles(it) }
                }
                Option("Fechar", false) { options = false }
            }
            if (fast) Text("2x ▶▶", color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.TopCenter).padding(14.dp))
        }
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    @Composable
    private fun Skip10(text: String, onClick: () -> Unit) = Box(
        Modifier.size(54.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }

    @Composable
    private fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) = Text(
        text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 9.dp)
    )

    @Composable
    private fun Option(text: String, on: Boolean, onClick: () -> Unit) = Text(
        text, color = if (on) accent else Color.White, fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp)
    )
}
