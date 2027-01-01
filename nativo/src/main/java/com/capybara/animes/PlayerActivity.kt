package com.capybara.animes

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.media3.ui.AspectRatioFrameLayout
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
    private var after by mutableStateOf<Pair<Int, Int>?>(null) // próxima (temporada, episódio)
    private var subOn by mutableStateOf(false)
    private var skips by mutableStateOf(emptyList<Repo.Skip>())
    private var assText by mutableStateOf<String?>(null)
    private var waiting = false
    private var crunchy by mutableStateOf(false)
    private var cues by mutableStateOf("") // legenda simples (quando não tem .ass)
    private var quality by mutableIntStateOf(0) // 0 = automática
    private var zoom by mutableStateOf(false)
    private var pip by mutableStateOf(false)
    private var speed by mutableStateOf(1f)
    private var starting: Job? = null
    private var position = 0L
    private var wanted = ""
    private var stopUrl: String? = null
    private var loading: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val a = anime ?: return finish()
        Store.init(this)
        crunchy = getSharedPreferences("capy", MODE_PRIVATE).getBoolean("crunchy", false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.also {
            it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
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

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }

    private fun miniPlayer() {
        if (Build.VERSION.SDK_INT >= 26) runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }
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
                        nextEpisode()
                    }
                }
                override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                    cues = cueGroup.cues.mapNotNull { it.text?.toString() }.joinToString("\n")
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
        starting?.cancel()
        assText = null
        cues = ""
        busy = true
        message = ""
        after = null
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
                after = runCatching {
                    Repo.episodes(a, season).firstOrNull { it.number > number }?.let { season to it.number }
                        ?: Repo.episodes(a, season + 1).firstOrNull()?.let { season + 1 to it.number }
                }.getOrNull()
                skips = Repo.skips(a, season, number)
            }
        }
    }

    private fun start() {
        val src = sources.getOrNull(current) ?: return
        message = ""
        busy = true
        subOn = Store.sub(src.audio == "Dublado")
        assText = null
        // o dublado usa a legenda cadastrada no outro áudio, como no site
        val sub = src.sub.ifEmpty { sources.firstOrNull { it.sub.isNotEmpty() }?.sub.orEmpty() }
        starting?.cancel()
        starting = lifecycleScope.launch {
            val wantAss = sub.isNotEmpty() && AssEngine.available
            val p = player ?: return@launch
            stopUrl?.let { Repo.endSession(it) }
            val (url, stop) = Repo.session(applicationContext, src.url)
            stopUrl = stop
            waiting = wantAss
            val item = MediaItem.Builder().setUri(url)
            val path0 = url.substringBefore('?').lowercase()
            val hls = path0.endsWith(".m3u8") || (!path0.endsWith(".mp4") && !path0.endsWith(".mkv") && Repo.isPlaylist(url))
            if (hls) item.setMimeType(MimeTypes.APPLICATION_M3U8)
            if (sub.isNotEmpty()) {
                // legenda simples: só aparece se o .ass falhar
                val vtt = sub.replace(Regex("(/Subtitles/\\d+/(?:\\d+/)?Stream)\\.(?:ass|ssa|srt)", RegexOption.IGNORE_CASE), "$1.vtt")
                val path = vtt.substringBefore('?').lowercase()
                val type = if (path.endsWith(".ass")) MimeTypes.TEXT_SSA else if (path.endsWith(".srt")) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT
                item.setSubtitleConfigurations(
                    listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(vtt)).setMimeType(type).setLanguage("pt").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build())
                )
            }
            subtitles(p)
            p.setMediaItem(item.build(), position)
            p.setPlaybackSpeed(speed)
            p.prepare()
            p.play()
            if (!wantAss) return@launch
            val file = java.io.File(cacheDir, "sub_${sub.substringBefore('?').hashCode()}.ass")
            var ass = runCatching { file.readText() }.getOrNull()?.takeIf { it.contains("[Script Info]") }
            var tries = 0
            while (ass == null && tries++ < 3) {
                ass = Repo.ass(sub)?.also { text -> runCatching { file.writeText(text) } }
                if (ass == null) delay(2000)
            }
            assText = ass
            waiting = false
            subtitles(p)
        }
    }

    private fun subtitles(p: ExoPlayer) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subOn || waiting || assText != null).build()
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
            after?.let { return Store.put(Cont(a.name, it.first, it.second, 0, 0)) }
        }
        Store.put(Cont(a.name, season, number, t.toInt(), d.toInt()))
    }

    private fun nextEpisode() {
        val next = after ?: return
        after = null
        player?.stop()
        player?.clearMediaItems() // senão o tempo do episódio antigo seria salvo no novo
        season = next.first
        number = next.second
        position = 0L
        load()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("s", season)
        outState.putInt("n", number)
        outState.putLong("p", player?.currentPosition ?: position)
    }

    override fun onStop() {
        loading?.cancel()
        starting?.cancel()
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
        var options by remember { mutableStateOf("") }
        var volume by remember { mutableIntStateOf(-1) }
        var fast by remember { mutableStateOf(false) }
        var touched by remember { mutableIntStateOf(0) }
        var now by remember { mutableLongStateOf(0L) }
        var total by remember { mutableLongStateOf(0L) }
        var buffered by remember { mutableLongStateOf(0L) }
        var playing by remember { mutableStateOf(true) }
        var drag by remember { mutableFloatStateOf(-1f) }
        val episode by produceState("", season, number) {
            value = ""
            if (!a.movie) value = runCatching { Repo.episodes(a, season).firstOrNull { it.number == number }?.title }.getOrNull().orEmpty()
        }

        LaunchedEffect(p) {
            var ticks = 0
            while (true) {
                if (p != null) {
                    now = p.currentPosition
                    total = p.duration.coerceAtLeast(0L)
                    buffered = p.bufferedPosition
                    playing = p.playWhenReady
                    if (++ticks % 20 == 0 && p.isPlaying) save()
                }
                delay(500)
            }
        }
        LaunchedEffect(controls, touched, playing, options) {
            if (controls && playing && options.isEmpty() && drag < 0) {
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
                factory = { PlayerView(it).apply {
                    useController = false
                    subtitleView?.setApplyEmbeddedStyles(false)
                    subtitleView?.setStyle(androidx.media3.ui.CaptionStyleCompat(
                        android.graphics.Color.WHITE, 0, 0, androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, null))
                } },
                update = {
                    it.player = p
                    it.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    it.subtitleView?.visibility = if (pip && assText == null) View.VISIBLE else View.GONE
                }, modifier = Modifier.fillMaxSize()
            )
            // a legenda é redesenhada mais abaixo, por cima dos controles
            var frame by remember { mutableIntStateOf(0) }
            var assView by remember { mutableStateOf<AssView?>(null) }
            val shownAss = remember(assText, crunchy) { assText?.let { if (crunchy) crunchyroll(it) else it } }
            AndroidView(
                factory = { AssView(it).also { v -> v.onFrame = { frame++ }; assView = v } },
                update = {
                    it.player = p
                    it.zoom = zoom
                    it.on = subOn
                    it.alpha = if (pip) 1f else 0f
                    it.load(shownAss)
                    it.invalidate()
                }, modifier = Modifier.fillMaxSize()
            )
            if (pip) return@Box
            // toque mostra os controles; dois toques pulam 10s; segurar acelera pra 2x
            Box(Modifier.fillMaxSize().pointerInput(p) {
                detectTapGestures(
                    onPress = {
                        tryAwaitRelease()
                        if (fast) {
                            fast = false
                            p?.setPlaybackSpeed(speed)
                        }
                    },
                    onLongPress = {
                        if (p?.isPlaying == true) {
                            fast = true
                            controls = false
                            p.setPlaybackSpeed(2f)
                        }
                    },
                    onDoubleTap = { jump(if (it.x < size.width / 2) -10_000L else 10_000L) },
                    onTap = { if (options.isNotEmpty()) options = "" else controls = !controls }
                )
            }.pointerInput(Unit) {
                // arrastar pra cima/baixo no lado direito muda o volume
                val audio = getSystemService(android.media.AudioManager::class.java)
                val music = android.media.AudioManager.STREAM_MUSIC
                var level = 0f
                var right = false
                detectVerticalDragGestures(
                    onDragStart = { right = it.x > size.width / 2; level = audio.getStreamVolume(music).toFloat() },
                    onDragEnd = { volume = -1 }, onDragCancel = { volume = -1 }
                ) { _, dy ->
                    if (right) {
                        val max = audio.getStreamMaxVolume(music)
                        level = (level - dy / size.height * max * 1.3f).coerceIn(0f, max.toFloat())
                        audio.setStreamVolume(music, level.toInt(), 0)
                        volume = level.toInt()
                    }
                }
            })
            if (volume >= 0) Row(
                Modifier.align(Alignment.TopCenter).padding(top = 92.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x99000000)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(IVolume, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Text("$volume", color = Color.White, fontSize = 19.sp, modifier = Modifier.padding(start = 8.dp))
            }

            if (controls) Box(Modifier.fillMaxSize().background(Color(0x55000000)))
            if (busy) CircularProgressIndicator(color = accent, modifier = Modifier.align(Alignment.Center).size(56.dp))
            if (message.isNotEmpty()) Text(message, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(start = 40.dp, end = 40.dp, top = 140.dp))

            val skip = skips.firstOrNull { now / 1000.0 >= it.start && now / 1000.0 < it.end - 1 }
            if (skip != null) Pill(
                when (skip.type) { "ed" -> "Pular encerramento"; "recap" -> "Pular resumo"; else -> "Pular abertura" },
                Color.White, Color.Black, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 108.dp)
            ) { p?.seekTo((skip.end * 1000).toLong()) }

            if (controls) {
                if (!busy) Icon(
                    if (playing) IPause else IPlay, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.Center).clip(CircleShape).clickable {
                        if (p != null) p.playWhenReady = !p.playWhenReady
                        playing = !playing
                        touched++
                    }.size(70.dp)
                )
                // o resto desvia da câmera; o play fica no meio exato da tela
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(start = 17.dp, top = 27.dp).size(56.dp).clip(CircleShape).clickable { finish() },
                    Alignment.Center
                ) { Icon(IBack, "Voltar", tint = Color.White, modifier = Modifier.size(36.dp)) }
                Text(
                    if (a.movie) a.name else "$number. ${episode.ifEmpty { "Episódio $number" }}",
                    color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FONT, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(3f, 3f), 6f)), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopCenter).padding(start = 90.dp, end = 90.dp, top = 40.dp)
                )
                Column(Modifier.align(Alignment.BottomCenter).padding(start = 19.dp, end = 19.dp, bottom = 5.dp)) {
                    val shown = if (drag >= 0) drag else if (total > 0) (now.toFloat() / total).coerceIn(0f, 1f) else 0f
                    SeekBar(
                        shown, if (total > 0) (buffered.toFloat() / total).coerceIn(0f, 1f) else 0f,
                        if (total > 0) skips.map { (it.start * 1000 / total).toFloat().coerceIn(0f, 1f) to (it.end * 1000 / total).toFloat().coerceIn(0f, 1f) } else emptyList(),
                        move = { drag = it; touched++ },
                        release = {
                            if (total > 0 && drag >= 0) {
                                now = (drag * total).toLong()
                                p?.seekTo(now)
                            }
                            drag = -1f
                            touched++
                        }
                    )
                    Box(Modifier.fillMaxWidth().height(50.dp)) {
                        Row(Modifier.align(Alignment.CenterStart).offset(x = (-5).dp)) {
                            Text(clock((shown * total).toLong()), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("  ·  ${clock(total)}", color = Color(0xFFBBBBBB), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        if (after != null) Row(
                            Modifier.align(Alignment.Center).clickable { save(); nextEpisode() }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Próximo episódio", color = Color.White, fontSize = 14.sp, fontFamily = FONT)
                            Icon(IRight, null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                        }
                        Row(Modifier.align(Alignment.CenterEnd).offset(x = 19.dp)) {
                            RoundIcon(IGear, size = 50, bg = Color.Transparent) { options = "menu" }
                            RoundIcon(ICast, size = 50, bg = Color.Transparent) {
                                runCatching { startActivity(android.content.Intent("android.settings.CAST_SETTINGS")) }
                            }
                            RoundIcon(if (zoom) IFit else IAspect, size = 50, bg = Color.Transparent) { zoom = !zoom; touched++ }
                            if (Build.VERSION.SDK_INT >= 26) RoundIcon(IPip, size = 50, bg = Color.Transparent) { controls = false; miniPlayer() }
                        }
                    }
                }
                }
            }

            // legenda sempre na frente da interface (Canvas não rouba os toques)
            if (subOn && assText != null) Canvas(Modifier.fillMaxSize()) {
                frame // redesenha quando o libass entrega um quadro novo
                drawIntoCanvas { c -> assView?.draw(c.nativeCanvas) }
            }
            if (subOn && assText == null && !waiting && cues.isNotEmpty()) Box(
                Modifier.align(Alignment.BottomCenter).padding(start = 48.dp, end = 48.dp, bottom = 22.dp)
            ) {
                val base = androidx.compose.ui.text.TextStyle(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FONT, textAlign = TextAlign.Center)
                Text(cues, style = base.copy(color = Color.Black, drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(9f, join = androidx.compose.ui.graphics.StrokeJoin.Round)))
                Text(cues, style = base.copy(color = Color.White))
            }

            if (options.isNotEmpty()) {
                Box(Modifier.fillMaxSize().background(Color(0x88000000)).clickable { options = "" })
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.9f).heightIn(max = 300.dp)
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color(0xFF222222))
                        .verticalScroll(rememberScrollState()).padding(vertical = 14.dp)
                ) {
                    val title = mapOf("menu" to "Configurações", "quality" to "Qualidade", "speed" to "Velocidade", "audio" to "Áudio")[options].orEmpty()
                    Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FONT, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
                    val heights = p?.currentTracks?.groups.orEmpty().filter { it.type == C.TRACK_TYPE_VIDEO }
                        .flatMap { g -> (0 until g.length).map { g.getTrackFormat(it).height } }.filter { it > 0 }.distinct().sortedDescending()
                    fun choose(h: Int) {
                        quality = h
                        p?.let {
                            val b = it.trackSelectionParameters.buildUpon()
                            if (h == 0) b.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE).setMinVideoSize(0, 0)
                            else b.setMaxVideoSize(Int.MAX_VALUE, h).setMinVideoSize(0, h)
                            it.trackSelectionParameters = b.build()
                        }
                        options = ""
                    }
                    when (options) {
                        "menu" -> {
                            val h = p?.videoSize?.height ?: 0
                            Option("Qualidade - (${if (h > 0) "${h}p" else "Automática"})", false, IHd) { options = "quality" }
                            Option("Velocidade", false, ISpeed) { options = "speed" }
                            if (sources.size > 1) Option("Áudio - (${sources.getOrNull(current)?.audio.orEmpty()})", false, IAudio) { options = "audio" }
                            if (sources.any { it.sub.isNotEmpty() }) Option(if (subOn) "Legenda: ligada" else "Legenda: desligada", false, ICc) {
                                subOn = !subOn
                                Store.setSub(sources.getOrNull(current)?.audio == "Dublado", subOn)
                                p?.let { subtitles(it) }
                            }
                            if (sources.any { it.sub.isNotEmpty() }) Option(if (crunchy) "Estilo Crunchyroll: ligado" else "Estilo Crunchyroll: desligado", crunchy, ICc) {
                                crunchy = !crunchy
                                getSharedPreferences("capy", MODE_PRIVATE).edit().putBoolean("crunchy", crunchy).apply()
                            }
                        }
                        "quality" -> {
                            Option("Automática", quality == 0) { choose(0) }
                            heights.forEach { h -> Option("${h}p", quality == h) { choose(h) } }
                        }
                        "speed" -> listOf(1f, 1.25f, 1.5f, 2f).forEach { v ->
                            Option("${v.toString().removeSuffix(".0")}x", speed == v) { speed = v; p?.setPlaybackSpeed(v); options = "" }
                        }
                        "audio" -> sources.forEachIndexed { i, s -> Option(s.audio, i == current) { options = ""; switchAudio(i) } }
                    }
                }
            }
            if (fast) Text("2x ▶▶", color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.TopCenter).padding(14.dp))
        }
    }

    /** barra fina: o que carregou, abertura/encerramento marcados e a bolinha */
    @Composable
    private fun SeekBar(value: Float, loaded: Float, marks: List<Pair<Float, Float>>, move: (Float) -> Unit, release: () -> Unit) {
        val color = accent
        Canvas(
            Modifier.fillMaxWidth().offset(y = 5.dp).height(20.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { move((it.x / size.width).coerceIn(0f, 1f)); release() })
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { move((it.x / size.width).coerceIn(0f, 1f)) },
                        onDragEnd = { release() }, onDragCancel = { release() }
                    ) { change, _ -> move((change.position.x / size.width).coerceIn(0f, 1f)) }
                }
        ) {
            val y = center.y
            val line = 2.5.dp.toPx()
            fun bar(from: Float, to: Float, c: Color, at: Float = y) =
                drawLine(c, Offset(size.width * from, at), Offset(size.width * to, at), line, StrokeCap.Round)
            bar(0f, 1f, Color(0x44FFFFFF))
            bar(0f, loaded, Color(0xFFFFCDD2))
            bar(0f, value, color)
            marks.forEach { bar(it.first, it.second, Color(0xAAFFFFFF), y - line) }
            drawCircle(color, 6.dp.toPx(), Offset(size.width * value, y))
        }
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    @Composable
    private fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) = Text(
        text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 9.dp)
    )

    @Composable
    private fun Option(text: String, on: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) = Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.padding(end = 18.dp).size(24.dp))
        Text(text, color = if (on) accent else Color.White, fontSize = 15.sp, fontFamily = FONT)
    }
}
