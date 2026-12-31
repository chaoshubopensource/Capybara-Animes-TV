package com.capybara.animes

import androidx.compose.ui.draw.rotate

import android.content.Intent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    var talk by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    // pra quem só existe no AnimeFire, "d" traz os dados do TMDB ("a" continua sendo a chave)
    val extra by produceState(if (a.tmdb > 0) Repo.Extra(a, a.name, false) else null, a.name) { if (value == null) value = Repo.extra(a) }
    val d = extra?.view ?: a
    val title = extra?.title ?: a.name
    val logo by produceState("", a.name, extra != null) { if (extra != null) value = Repo.logo(ctx, d) }
    val meta by produceState(Repo.Info(), a.name, extra != null) { if (extra != null) value = Repo.info(d) }
    var follow by remember(a.name) { mutableStateOf(Follow.has(ctx, a.name)) }
    val comments by produceState(0, a.name, talk) { runCatching { value = Repo.commentCount(ctx, thAnime(a)) } }
    var picking by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    val seasons by produceState(a.seasons, a.name) {
        if (a.tmdb == 0 && a.afId.isNotEmpty()) value = Repo.afSeasons(a).coerceAtLeast(1)
    }
    val dubbed by produceState(emptySet<Int>(), a.name, seasons, picking) {
        if (a.movie) return@produceState
        if (picking || seasons == 1) for (s in 1..seasons) {
            if (s !in value && runCatching { Repo.sources(ctx, a, s, 1) }.getOrDefault(emptyList()).any { it.audio == "Dublado" }) value = value + s
        }
    }
    val episodes by produceState<List<Episode>?>(null, a.name, season) {
        value = null
        if (!a.movie) value = runCatching { Repo.episodes(a, season) }.getOrDefault(emptyList())
    }
    val suggestions = remember(d) {
        val g = d.genres - "Animação"
        lib.all.asSequence().filter { it.name != a.name && it.poster.isNotEmpty() }
            .map { x -> x to x.genres.count { it in g } * 10 + x.rating }
            .filter { it.second >= 10 }.sortedByDescending { it.second }.take(14).map { it.first }.toList()
    }

    val liked = remember(version, a) { a.name in Store.likes() }
    var newest by rememberSaveable(a.name) { mutableStateOf(false) }
    val resume = { play(a, cont?.s ?: 1, cont?.n ?: 1, cont?.t ?: -1, audio) }
    val height = (LocalConfiguration.current.screenWidthDp * 1.02f).dp
    // a capa vai até o topo, por trás da barra de status
    val density = androidx.compose.ui.platform.LocalDensity.current
    val top = remember {
        val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        with(density) { (if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0).toDp() }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val window = (ctx as android.app.Activity).window
        @Suppress("DEPRECATION") val before = window.decorView.systemUiVisibility
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = before or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        onDispose {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = before
            window.statusBarColor = android.graphics.Color.parseColor("#111111")
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Box(Modifier.fillMaxWidth().height(height)) {
                    Picture(img(a.poster.ifEmpty { d.backdrop }, "w780"), Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99000000), 0.25f to Color.Transparent, 0.55f to Color.Transparent, 0.8f to Color(0x99111111), 1f to BG)))
                    Row(
                        Modifier.align(Alignment.BottomStart).padding(start = 18.dp).clip(CircleShape).background(accent)
                            .clickable { resume() }.padding(horizontal = 22.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(IPlay, null, tint = Color.White, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                        Text(if (cont != null) "Continuar" else "Assistir", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    if (logo.isNotEmpty()) coil.compose.AsyncImage(
                        logo, title, Modifier.padding(top = 12.dp).fillMaxWidth(0.75f).height(80.dp),
                        alignment = Alignment.CenterStart, contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    ) else Text(title, color = Color.White, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FONT, modifier = Modifier.padding(top = 12.dp))
                    val info = listOf(d.genres.filter { it != "Animação" }.take(3).joinToString(", "), d.year).filter { it.isNotEmpty() }.joinToString(" • ")
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (meta.age.isNotEmpty()) Badge(meta.age, when (meta.age) {
                            "L" -> Color(0xFF00A859); "10" -> Color(0xFF0095DA); "12" -> Color(0xFFE5B000)
                            "14" -> Color(0xFFF5821F); "16" -> Color(0xFFDA251C); else -> Color(0xFF222222)
                        })
                        if (meta.day.isNotEmpty()) Badge(meta.day, Color(0xFF068AC7), ICalendar)
                        Text(info, color = GRAY, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Action(IChat, "Comentários", false, comments) { talk = Triple(thAnime(a), "Comentários", a.name) }
                        Action(if (liked) IThumbFull else IThumb, if (liked) "Curtido" else "Curtir", liked) { Store.toggleLike(a.name) }
                        Action(if (inList) IHeartFull else IHeart, if (inList) "Favoritado" else "Favoritar", inList) { Store.toggleList(a.name) }
                    }
                    if (d.overview.isNotEmpty()) Text(
                        d.overview, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp,
                        maxLines = if (full) 60 else 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { full = !full }
                    )
                    if (d.overview.length > 180) Icon(IDown, "Mais", tint = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally)
                        .padding(top = 6.dp).clickable { full = !full }.padding(8.dp).size(30.dp).rotate(if (full) 180f else 0f))
                }
            }
            if (!a.movie) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (seasons > 1 || dubbed.isNotEmpty()) Selector("Temporada $season" + (if (audio.isEmpty()) "" else " · $audio"), IDown) { picking = true }
                        else Spacer(Modifier.width(1.dp))
                        Selector(if (newest) "Recentes" else "Antigos", ISort) { newest = !newest }
                    }
                }
                val list = episodes?.let { if (newest) it.asReversed() else it }
                when {
                    list == null -> item { Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { CircularProgressIndicator(color = accent) } }
                    list.isEmpty() -> item { Text("Não achei os episódios desta temporada.", color = GRAY, modifier = Modifier.padding(18.dp)) }
                    else -> items(list, key = { it.number }) { e ->
                        Row(
                            Modifier.fillMaxWidth().clickable { play(a, season, e.number, -1, audio) }.padding(horizontal = 18.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val done = "${a.name}::$season::${e.number}" in seen
                            Box(Modifier.fillMaxWidth(0.31f).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(S2)) {
                                Picture(img(e.image.ifEmpty { d.backdrop.ifEmpty { a.poster } }, "w300"), Modifier.fillMaxSize())
                                if (done) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(accent))
                            }
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(
                                    "${e.number}. ${e.title.ifEmpty { "Episódio ${e.number}" }}", color = Color.White, fontSize = 14.sp, lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                if (e.minutes > 0) Text("${e.minutes} minutos", color = GRAY, fontSize = 13.sp)
                            }
                            Icon(IChat, "Comentários do episódio", tint = GRAY, modifier = Modifier.clickable {
                                talk = Triple(thEpisode(a, season, e.number), a.name, "${e.number}. ${e.title}")
                            }.padding(8.dp).size(24.dp))
                        }
                    }
                }
            }
            if (suggestions.isNotEmpty()) item { PosterRow("Talvez você goste", suggestions, open) }
            item { Spacer(Modifier.height(30.dp)) }
        }
        RoundIcon(IBack, Modifier.padding(start = 6.dp, top = top + 6.dp), size = 46, bg = Color.Transparent, onClick = back)
        if (!a.movie) RoundIcon(if (follow) IBellFull else IBell, Modifier.align(Alignment.TopEnd).padding(top = top + 6.dp, end = 56.dp), size = 46, bg = Color.Transparent) {
            follow = !follow
            Follow.set(ctx, a, follow)
            android.widget.Toast.makeText(ctx, if (follow) "Você está seguindo este título." else "Você deixou de seguir este título.", android.widget.Toast.LENGTH_SHORT).show()
        }
        RoundIcon(IShare, Modifier.align(Alignment.TopEnd).padding(top = top + 6.dp, end = 6.dp), size = 46, bg = Color.Transparent) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Assista $title no Capybara Animes!")
            ctx.startActivity(Intent.createChooser(send, null))
        }
    }

    talk?.let { (thread, title, sub) -> Comments(thread, title, sub) { talk = null } }

    if (picking) ModalBottomSheet(onDismissRequest = { picking = false }, containerColor = BG) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Selecione a temporada", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            RoundIcon(IClose, bg = Color.Transparent) { picking = false }
        }
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items((1..seasons).flatMap { s -> listOfNotNull(s to "Legendado", if (s in dubbed) s to "Dublado" else null) }) { (s, type) ->
                val on = s == season && audio == type
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (on) accent else S2).clickable { season = s; audio = type; picking = false }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text((if (type == "Dublado") "(Dublado) " else "") + "Temporada $s", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (type == "Dublado") Text(
                        "DUBLADO", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(S3).padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: Color, icon: ImageVector? = null) = Row(
    Modifier.padding(end = 8.dp).clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = 7.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.padding(end = 4.dp).size(13.dp))
    Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Action(icon: ImageVector, text: String, on: Boolean, count: Int = 0, click: () -> Unit) {
    Column(Modifier.clickable(onClick = click).padding(horizontal = 18.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Icon(icon, null, tint = if (on) accent else Color.White, modifier = Modifier.padding(horizontal = 8.dp).size(28.dp))
            if (count > 0) Text(
                if (count > 999) "%.1fk".format(count / 1000f) else "$count", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(6.dp)).background(accent).padding(horizontal = 4.dp)
            )
        }
        Text(text, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Selector(text: String, icon: ImageVector, click: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(S2).clickable(onClick = click).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Icon(icon, null, tint = Color.White, modifier = Modifier.padding(start = 10.dp).size(18.dp))
    }
}
