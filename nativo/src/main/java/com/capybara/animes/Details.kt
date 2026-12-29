package com.capybara.animes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Details(lib: Library, a: Anime, play: Play, open: (Anime) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val version = Store.version
    val cont = remember(version, a) { Store.cont().firstOrNull { it.name == a.name } }
    val seen = remember(version, a) { Store.seen() }
    val inList = remember(version, a) { a.name in Store.list() }
    var season by rememberSaveable(a.name) { mutableIntStateOf(cont?.s ?: 1) }
    var audio by rememberSaveable(a.name) { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    val logo by produceState("", a.name) { value = Repo.logo(ctx, a) }
    val seasons by produceState(a.seasons, a.name) {
        if (a.tmdb == 0 && a.afId.isNotEmpty()) value = Repo.afSeasons(a).coerceAtLeast(1)
    }
    val episodes by produceState<List<Episode>?>(null, a.name, season) {
        value = null
        if (!a.movie) value = runCatching { Repo.episodes(a, season) }.getOrDefault(emptyList())
    }
    val suggestions = remember(a) {
        val g = a.genres - "Animação"
        lib.all.asSequence().filter { it !== a && it.poster.isNotEmpty() }
            .map { x -> x to x.genres.count { it in g } * 10 + x.rating }
            .filter { it.second >= 10 }.sortedByDescending { it.second }.take(14).map { it.first }.toList()
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                Picture(img(a.backdrop.ifEmpty { a.poster }, "w780"), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black)))
                RoundIcon(IBack, Modifier.padding(10.dp), onClick = back)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                if (logo.isNotEmpty()) AsyncImage(logo, a.name, Modifier.fillMaxWidth(0.66f).height(72.dp), alignment = Alignment.CenterStart, contentScale = ContentScale.Fit)
                else Text(a.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (a.rating > 0) Chip("★ %.1f".format(a.rating), Color(0xFFFFC83D))
                    if (a.year.isNotEmpty()) Chip(a.year)
                    Chip(if (a.movie) "Filme" else "Série")
                    if (!a.movie && seasons > 1) Chip("$seasons temporadas")
                }
                val label = (if (cont != null) "Continuar" else "Assistir") + if (a.movie) "" else " T${cont?.s ?: 1} E${cont?.n ?: 1}"
                BigButton(label, accent, Modifier.fillMaxWidth(), IPlay) {
                    play(a, cont?.s ?: 1, cont?.n ?: 1, cont?.t ?: -1, audio)
                }
                Spacer(Modifier.height(8.dp))
                BigButton(if (inList) "Salvo na minha lista" else "Minha lista", S2, Modifier.fillMaxWidth(), if (inList) ICheck else IPlus) {
                    Store.toggleList(a.name)
                }
                if (cont != null) BigButton("Tirar do Continuar assistindo", S2, Modifier.fillMaxWidth().padding(top = 8.dp)) { Store.remove(a.name) }
                if (a.overview.isNotEmpty()) Text(
                    a.overview, color = Color(0xFFD0D0D0), fontSize = 13.sp, lineHeight = 19.sp,
                    maxLines = if (full) 40 else 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 12.dp).clickable { full = !full }
                )
            }
        }
        if (!a.movie) {
            item {
                Title("Episódios")
                BigButton("Temporada $season" + (if (audio.isEmpty()) "" else " · $audio") + "  ▾", S2, Modifier.padding(start = 14.dp, bottom = 6.dp)) { picking = true }
            }
            val list = episodes
            when {
                list == null -> item { Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { CircularProgressIndicator(color = accent) } }
                list.isEmpty() -> item { Text("Não achei os episódios desta temporada.", color = GRAY, modifier = Modifier.padding(14.dp)) }
                else -> items(list, key = { it.number }) { e ->
                    Row(
                        Modifier.fillMaxWidth().clickable { play(a, season, e.number, -1, audio) }.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.fillMaxWidth(0.38f).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(S2)) {
                            Picture(img(e.image.ifEmpty { a.backdrop }, "w300"), Modifier.fillMaxSize())
                            if ("${a.name}::$season::${e.number}" in seen)
                                Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).clip(RoundedCornerShape(4.dp)).background(accent).padding(horizontal = 5.dp))
                        }
                        Text(
                            "S$season:E${e.number} – ${e.title.ifEmpty { "Episódio ${e.number}" }}", color = Color.White, fontSize = 13.sp,
                            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp).weight(1f)
                        )
                    }
                }
            }
        }
        if (suggestions.isNotEmpty()) item { PosterRow("Sugestões", suggestions, open) }
        item { Spacer(Modifier.height(30.dp)) }
    }

    if (picking) ModalBottomSheet(onDismissRequest = { picking = false }, containerColor = S1) {
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            item { Title("Selecione a temporada") }
            items((1..seasons).flatMap { s -> listOf(s to "Legendado", s to "Dublado") }) { (s, type) ->
                Text(
                    "($type) Temporada $s", color = if (s == season && audio == type) accent else Color.White, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().clickable { season = s; audio = type; picking = false }.padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun Chip(text: String, color: Color = Color.White) = Text(
    text, color = color, fontSize = 11.sp,
    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(S3).padding(horizontal = 8.dp, vertical = 4.dp)
)
