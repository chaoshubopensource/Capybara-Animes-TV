package com.capybara.animes

import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Switch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import coil.compose.AsyncImage

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private class Cat(val id: String, val name: String, val color: Long, val cover: String, val recs: List<String>, val genres: List<String>)

private val CATS = listOf(
    Cat("aventura", "Aventura", 0xFF6C9DD0, "One Piece", emptyList(), listOf("Aventura")),
    Cat("acao", "Ação", 0xFF355E78, "Naruto Shippuden", listOf("luta"), listOf("Ação", "Action & Adventure")),
    Cat("comedia", "Comédia", 0xFFAC320F, "Dragon Ball", listOf("comedia"), listOf("Comédia")),
    Cat("dublado", "Dublado", 0xFF3B9155, "Jujutsu Kaisen", emptyList(), emptyList()),
    Cat("drama", "Drama", 0xFF273344, "Your Lie in April", listOf("chorar"), listOf("Drama")),
    Cat("escolar", "Escolar", 0xFF594C48, "My Hero Academia", listOf("escolar"), emptyList()),
    Cat("fantasia", "Fantasia", 0xFFE27220, "Frieren e a Jornada para o Além", listOf("fantasia", "isekai"), listOf("Fantasia", "Sci-Fi & Fantasy")),
    Cat("romance", "Romance", 0xFF8A8998, "Horimiya", listOf("romance"), listOf("Romance")),
    Cat("misterio", "Mistério", 0xFF9E9ABD, "Death Note", listOf("suspense"), listOf("Mistério")),
    Cat("terror", "Terror", 0xFF4A1114, "Tokyo Ghoul", listOf("terror"), listOf("Terror")),
    Cat("esporte", "Esporte", 0xFF2F3D73, "Haikyu!!", listOf("esporte"), emptyList()),
    Cat("filmes", "Filmes", 0xFFC0AF97, "Your Name.", listOf("filmes"), emptyList())
)

private val AVATARS = listOf("brook", "chopper", "franky", "luffy", "nami", "robin", "sanji", "shanks", "usopp", "zoro")
    .map { "https://cdn.anistream.biz/static/avatar/one_piece/$it.jpg" } +
    listOf("annie", "armir", "bertolt", "coonie", "eren", "erwin", "hange", "jean", "krista", "levi", "mikasa", "reiner")
        .map { "https://cdn.anistream.biz/static/avatar/shingeki_no_kyojin/$it.webp" }

@Composable
fun App(play: Play) {
    val ctx = LocalContext.current
    var lib by remember { mutableStateOf(Repo.library) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(!Store.chosen) }
    var manual by remember { mutableStateOf(emptySet<String>() to emptySet<String>()) }
    LaunchedEffect(attempt) {
        failed = false
        runCatching { Repo.load(ctx) { lib = it } }
        failed = lib == null
    }
    LaunchedEffect(Unit) { manual = runCatching { Repo.manual(ctx) }.getOrDefault(manual) }

    var splash by remember { mutableStateOf(!Store.chosen) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1800)
        splash = false
    }
    Box(Modifier.fillMaxSize().background(BG)) {
        val l = lib
        when {
            splash -> Splash()
            picking -> Profiles { Store.me = it; Store.chosen = true; picking = false }
            l != null -> Main(l, manual, play) { picking = true }
            failed -> Column(Modifier.align(Alignment.Center).padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Não foi possível carregar a biblioteca", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(14.dp))
                BigButton("Tentar de novo", accent) { attempt++ }
            }
            else -> CircularProgressIndicator(color = accent, modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** tela atual: "inicio", "lista", "perfil", "editar", "config", "buscar", "cat:<id>", "todos" ou "anime:<nome>" */
@Composable
private fun Main(lib: Library, manual: Pair<Set<String>, Set<String>>, play: Play, switchProfile: () -> Unit) {
    val stack = remember { mutableStateListOf("inicio") }
    val screen = stack.last()
    val saved = rememberSaveableStateHolder()
    var query by remember { mutableStateOf("") }
    val go: (String) -> Unit = { if (stack.last() != it) stack.add(it) }
    val tab: (String) -> Unit = { stack.clear(); stack.add("inicio"); if (it != "inicio") stack.add(it) }
    val open: (Anime) -> Unit = { go("anime:${it.name}") }
    val back = { if (stack.size > 1) { saved.removeState(stack.size.toString() + stack.last()); stack.removeAt(stack.lastIndex) } }
    BackHandler(stack.size > 1) { back() }
    val tabs = screen == "inicio" || screen == "lista" || screen == "perfil"

    Column(Modifier.fillMaxSize()) {
        if (tabs) Header({ query = ""; go("buscar") }) { tab("perfil") }
        Box(Modifier.weight(1f)) {
            saved.SaveableStateProvider(stack.size.toString() + screen) {
                when {
                    screen == "inicio" -> Home(lib, manual, play, open)
                    screen == "lista" -> Favorites(lib, open)
                    screen == "perfil" -> More(go, switchProfile)
                    screen == "editar" -> Editor(if (Store.me.id == GUEST.id) Store.guest() else Store.me) { back() }
                    screen == "config" -> Settings(back)
                    screen == "buscar" -> Search(lib, query, { query = it }, null, open, back) { go("cat:$it") }
                    screen == "todos" -> Grid("Todos os animes", remember(lib) { lib.all.sortedBy { plain(it.name) } }, open, back)
                    screen.startsWith("cat:") -> {
                        val cat = CATS.first { it.id == screen.removePrefix("cat:") }
                        val list = remember(lib, cat, manual) { category(lib, cat, manual.second) }
                        Search(lib, query, { query = it }, cat.name to list, open, back) {}
                    }
                    else -> {
                        val a = lib.byName[screen.removePrefix("anime:")]
                        if (a != null) Details(lib, a, play, open, back)
                    }
                }
            }
        }
        if (tabs) Row(Modifier.fillMaxWidth().height(64.dp).background(BG)) {
            listOf(Triple("inicio", "Início", IHome), Triple("lista", "Favoritos", IHeart), Triple("perfil", "Mais", IMenu))
                .forEach { (id, name, icon) ->
                    val on = id == screen
                    val c = if (on) Color.White else Color(0xFF5C5C5C)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable { tab(id) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Icon(icon, null, tint = c, modifier = Modifier.size(23.dp))
                        Text(name, color = c, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    }
                }
        }
    }
}

@Composable
private fun Header(search: () -> Unit, profile: () -> Unit) {
    Store.version
    Row(Modifier.fillMaxWidth().padding(start = 19.dp, end = 15.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // 5 toques seguidos no logo abrem o painel admin
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val taps = remember { mutableListOf<Long>() }
        Image(painterResource(R.drawable.logo), null, Modifier.size(33.dp).clip(RoundedCornerShape(8.dp)).clickable {
            val now = System.currentTimeMillis()
            taps.removeAll { now - it > 3000 }
            taps.add(now)
            if (taps.size >= 5) {
                taps.clear()
                ctx.startActivity(android.content.Intent(ctx, AdminActivity::class.java))
            }
        })
        Spacer(Modifier.weight(1f))
        Icon(ISearch, "Buscar", tint = Color.White, modifier = Modifier.clip(CircleShape).clickable(onClick = search).padding(8.dp).size(26.dp))
        Spacer(Modifier.width(10.dp))
        Avatar(if (Store.me.id == GUEST.id) Store.guest().avatar else Store.me.avatar, 38, Modifier.clip(CircleShape).clickable(onClick = profile))
    }
}

private fun category(lib: Library, c: Cat, dubbed: Set<String>): List<Anime> {
    if (c.id == "dublado") return lib.all.filter { a ->
        a.poster.isNotEmpty() && (plain(a.name) in dubbed || (listOf(a.name) + a.alt).any { it.contains("dublado", true) })
    }
    val known = if (c.id == "aventura")
        listOf("One Piece", "Hunter x Hunter", "Frieren e a Jornada para o Além", "Made in Abyss").mapNotNull { lib.byName[it] }
    else c.recs.flatMap { lib.lists[it].orEmpty() }
    val rest = lib.all.filter { a ->
        (c.id == "filmes" && a.movie) || a.genres.any { it in c.genres }
    }.sortedByDescending { it.rating }
    return (known + rest).distinct().filter { it.poster.isNotEmpty() }
}

// ---------------- início ----------------
@Composable
private fun Home(lib: Library, manual: Pair<Set<String>, Set<String>>, play: Play, open: (Anime) -> Unit) {
    val version = Store.version
    val cont = remember(version, lib) { Store.cont().mapNotNull { c -> lib.byName[c.name]?.let { c to it } } }
    val history = remember(version, lib) { Store.history().mapNotNull { lib.byName[it] }.take(20) }
    val best = remember(manual, lib) { lib.all.filter { it.poster.isNotEmpty() && plain(it.name) in manual.first }.shuffled() }
    val dubbed = remember(manual, lib) { category(lib, CATS.first { it.id == "dublado" }, manual.second).shuffled().take(20) }
    val recent = remember(lib) { lib.all.filter { it.poster.isNotEmpty() && it.tmdb > 0 }.sortedByDescending { it.year }.take(20) }
    val popular = remember(lib) { lib.rows.firstOrNull { it.first == "Em alta" }?.second.orEmpty() }
    val featured = remember(lib) { popular.filter { it.overview.isNotEmpty() }.randomOrNull() }
    val forYou = remember(lib) { lib.all.filter { it.poster.isNotEmpty() && it.rating >= 7.5 }.shuffled().take(20) }
    var removing by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val news by produceState(remember { Repo.savedNews(ctx) }, lib) { value = Repo.news(ctx, lib) }
    val screen = LocalConfiguration.current.screenWidthDp
    val pad = PaddingValues(horizontal = 19.dp)
    LazyColumn(Modifier.fillMaxSize()) {
        if (popular.isNotEmpty()) item {
            Title("Em alta")
            LazyRow(contentPadding = pad, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(popular) { a -> Wide(a, Modifier.width((screen * 0.6f).dp), open) }
            }
        }
        val fresh = news.mapNotNull { n -> lib.byName[n.anime]?.let { n to it } }
        if (fresh.isNotEmpty()) item {
            Title("Novos episódios")
            LazyRow(contentPadding = pad, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(fresh) { (n, a) ->
                    NewsCard(a, n, Modifier.width((screen * 0.45f).dp)) { play(a, n.season, n.number, -1, n.audio) }
                }
            }
        }
        if (cont.isNotEmpty()) item {
            Title("Continue assistindo")
            LazyRow(contentPadding = pad, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(cont, key = { it.second.name }) { (c, a) ->
                    ContinueCard(a, c, Modifier.width((screen * 0.68f).coerceAtMost(340f).dp), { play(a, c.s, c.n, c.t, "") }) { removing = a.name }
                }
            }
        }
        if (recent.isNotEmpty()) item { PosterRow("Lançamentos recentes", recent, open) }
        if (history.isNotEmpty()) item { PosterRow("Seu histórico", history, open) }
        if (best.isNotEmpty()) item { PosterRow("Melhor qualidade", best, open) }
        if (featured != null) item {
            Title("Destaque")
            Featured(featured, play, open)
        }
        if (dubbed.isNotEmpty()) item { PosterRow("Com dublagem", dubbed, open) }
        items(lib.rows.filter { it.first != "Em alta" }) { (title, list) -> PosterRow(title, list, open) }
        if (forYou.isNotEmpty()) item { PosterRow("Talvez você goste", forYou, open) }
        item { Spacer(Modifier.height(24.dp)) }
    }
    removing?.let { name -> HideDialog({ removing = null }) { Store.remove(name); removing = null } }
}

@Composable
private fun HideDialog(cancel: () -> Unit, hide: () -> Unit) {
    Dialog(onDismissRequest = cancel) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(S1).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Deseja ocultar?", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "O anime será escondido e só aparecerá novamente caso assista mais episódios.",
                color = GRAY, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 20.dp)
            )
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(Color.White).clickable(onClick = hide).padding(14.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(IEyeOff, null, tint = Color.Black, modifier = Modifier.padding(end = 8.dp).size(20.dp))
                Text("Ocultar", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(CircleShape).border(1.dp, Color(0xFF555555), CircleShape)
                    .clickable(onClick = cancel).padding(14.dp), Alignment.Center
            ) { Text("Cancelar", color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ContinueCard(a: Anime, c: Cont, modifier: Modifier, resume: () -> Unit, remove: () -> Unit) {
    val ctx = LocalContext.current
    val episode by produceState<Episode?>(null, a.name, c.s, c.n) {
        if (!a.movie) value = runCatching { Repo.episodes(a, c.s).firstOrNull { it.number == c.n } }.getOrNull()
    }
    val image = episode?.image?.ifEmpty { null } ?: a.backdrop.ifEmpty { a.poster }
    val total = if (c.d > 0) c.d else 1440
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp)).background(S2).press(resume, remove)) {
        Picture(img(image, "w500"), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0x55000000)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xDD000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 19.dp, end = 74.dp, bottom = 18.dp)) {
            val title = if (a.movie) a.name else "${c.n}. " + (episode?.title?.ifEmpty { null } ?: a.name)
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${((total - c.t) / 60).coerceAtLeast(1)} minutos restantes", color = Color(0xFFC4C4C4), fontSize = 11.sp)
        }
        RoundIcon(IPlay, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 17.dp), size = 43, bg = Color(0x66FFFFFF), onClick = resume)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).background(Color(0x55FFFFFF))) {
            Box(Modifier.fillMaxWidth((c.t.toFloat() / total).coerceIn(0f, 1f)).fillMaxHeight().background(accent))
        }
    }
}

/** episódio que acabou de sair, dizendo se é dublado ou legendado */
@Composable
private fun NewsCard(a: Anime, n: Repo.News, modifier: Modifier, watch: () -> Unit) {
    Column(modifier.clickable(onClick = watch)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.58f).clip(RoundedCornerShape(8.dp)).background(S2)) {
            Picture(img(n.image, "w500"), Modifier.fillMaxSize())
            Text(
                if (n.dubbed) "Dublado" else "Legendado", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(7.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xB3000000))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Text(
            a.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp)
        )
        Text(
            "${n.number}. ${n.title.ifEmpty { "Episódio ${n.number}" }}", color = Color(0xFFBDBDBD), fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** cartão deitado do "Em alta", com a logo do anime no lugar do nome */
@Composable
private fun Wide(a: Anime, modifier: Modifier, open: (Anime) -> Unit) {
    val ctx = LocalContext.current
    val logo by produceState("", a.name) { value = Repo.logo(ctx, a) }
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(S2).clickable { open(a) }) {
        Picture(img(a.backdrop, "w500"), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xCC000000))))
        if (logo.isNotEmpty()) Box(Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth(0.55f).fillMaxHeight(0.4f)) {
            AsyncImage(logo, a.name, Modifier.fillMaxSize(), alignment = Alignment.BottomStart, contentScale = ContentScale.Fit)
        }
        else Text(
            a.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
        )
    }
}

// ---------------- buscar ----------------
@Composable
private fun Field(value: String, change: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(S3).padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = GRAY, fontSize = 15.sp)
            BasicTextField(value, change, singleLine = true, textStyle = TextStyle(Color.White, 15.sp, fontFamily = FONT), cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Icon(IClose, "Limpar", tint = GRAY, modifier = Modifier.size(20.dp).clickable { change("") })
    }
}

@Composable
private fun Pill(text: String, on: Boolean, click: () -> Unit) = Text(
    text, color = if (on) Color.Black else GRAY, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.clip(CircleShape).background(if (on) Color.White else Color.Transparent)
        .border(1.dp, if (on) Color.White else Color(0xFF555555), CircleShape).clickable(onClick = click).padding(horizontal = 20.dp, vertical = 9.dp)
)

/** busca; com "category" preenchido, mostra a lista daquela categoria até a pessoa digitar */
@Composable
private fun Search(
    lib: Library, query: String, change: (String) -> Unit, category: Pair<String, List<Anime>>?,
    open: (Anime) -> Unit, back: () -> Unit, pick: (String) -> Unit
) {
    val hits by produceState(emptyList<Anime>(), query, lib) {
        kotlinx.coroutines.delay(150)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Repo.search(lib.all, query).take(90) }
    }
    val focus = remember { FocusRequester() }
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (category == null && !focused) { focused = true; focus.requestFocus() } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(IBack, size = 44, bg = Color.Transparent, onClick = back)
            Row(
                Modifier.padding(start = 6.dp).weight(1f).clip(RoundedCornerShape(20.dp)).background(S2).padding(horizontal = 16.dp, vertical = 17.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(ISearch, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(start = 16.dp)) {
                    if (query.isEmpty()) Text("O que está procurando?", color = GRAY, fontSize = 16.sp)
                    BasicTextField(
                        query, change, singleLine = true, textStyle = TextStyle(Color.White, 16.sp, fontFamily = FONT),
                        cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    )
                }
                if (query.isNotEmpty()) Icon(IClose, "Limpar", tint = GRAY, modifier = Modifier.size(20.dp).clickable { change("") })
            }
        }
        if (category != null && query.isBlank()) Row(Modifier.padding(start = 16.dp, top = 14.dp)) { Pill(category.first, true, back) }
        val list = if (query.isNotBlank()) hits else category?.second
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
            if (list != null) items(list) { Line(it, open) }
            else {
                item { Text("Categorias", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(16.dp)) }
                items(CATS.chunked(2)) { line ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        line.forEach { c -> Tile(lib, c, Modifier.weight(1f)) { pick(c.id) } }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun Tile(lib: Library, c: Cat, modifier: Modifier, click: () -> Unit) {
    val cover = lib.byName[c.cover] ?: c.recs.firstNotNullOfOrNull { lib.lists[it]?.firstOrNull() }
    val color = Color(c.color)
    Box(modifier.aspectRatio(1.6f).clip(RoundedCornerShape(16.dp)).background(color).clickable(onClick = click)) {
        if (cover != null) Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.6f).fillMaxHeight().clip(SLANT)) {
            Picture(img(cover.backdrop.ifEmpty { cover.poster }, "w300"), Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to color, 0.8f to color.copy(alpha = 0.15f))))
        }
        Text(c.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp))
    }
}

private val SLANT = GenericShape { size, _ ->
    moveTo(size.width * 0.45f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
}

/** linha de resultado: capa à esquerda, nome, ano e temporadas, com divisória */
@Composable
private fun Line(a: Anime, open: (Anime) -> Unit, end: @Composable () -> Unit = {}) {
    Column(Modifier.clickable { open(a) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Poster(a, Modifier.width(92.dp), open)
            Column(Modifier.weight(1f).padding(start = 14.dp, top = 4.dp)) {
                Text(a.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                val kind = if (a.movie) "Filme" else if (a.seasons > 1) "${a.seasons} temporadas" else "Série"
                Text(listOf(a.year, kind).filter { it.isNotEmpty() }.joinToString(" · "), color = GRAY, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            end()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF222222)))
    }
}

@Composable
private fun Grid(title: String, list: List<Anime>, open: (Anime) -> Unit, back: () -> Unit) {
    val lines = remember(list) { list.chunked(3) }
    Column(Modifier.fillMaxSize()) {
        TopBar(title, back)
        LazyColumn(Modifier.fillMaxSize()) { items(lines) { GridLine(it, open) } }
    }
}

@Composable
private fun TopBar(title: String, back: () -> Unit) {
    Row(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(IBack, size = 44, bg = Color.Transparent, onClick = back)
        Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun Favorites(lib: Library, open: (Anime) -> Unit) {
    val version = Store.version
    val list = remember(version, lib) { Store.list().mapNotNull { lib.byName[it] } }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Text("Favoritos", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(16.dp)) }
        if (list.isEmpty()) item { Text("Nada aqui ainda. Abra um anime e toque em \"Favoritar\".", color = GRAY, modifier = Modifier.padding(16.dp)) }
        items(list, key = { it.name }) { a ->
            Line(a, open) {
                Icon(IHeartFull, "Desfavoritar", tint = accent, modifier = Modifier.clickable { Store.toggleList(a.name) }.padding(6.dp).size(24.dp))
            }
        }
    }
}

// ---------------- mais ----------------
@Composable
private fun More(go: (String) -> Unit, switchProfile: () -> Unit) {
    Store.version
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(S1).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(if (Store.me.id == GUEST.id) Store.guest().avatar else Store.me.avatar, 96, Modifier.clip(CircleShape))
            Text(Store.me.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
            Icon(ISwap, "Trocar perfil", tint = GRAY, modifier = Modifier.padding(top = 8.dp).clickable(onClick = switchProfile).padding(6.dp).size(24.dp))
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(S1).padding(vertical = 6.dp)) {
            Entry(IEdit, "Editar perfil", "Deixe sua conta do seu jeito") { go("editar") }
            Entry(IGear, "Configurações", "Cor e legendas") { go("config") }
            Entry(IList, "Todos os animes", "O catálogo inteiro") { go("todos") }
        }
        Spacer(Modifier.weight(1f))
        Text("BUILD 0.18 - Capivara", color = Color(0xFF555555), fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun Entry(icon: ImageVector, title: String, subtitle: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
        Column(Modifier.padding(start = 16.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = GRAY, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Settings(back: () -> Unit) {
    Store.version
    Column(Modifier.fillMaxSize()) {
        TopBar("Configurações", back)
        Title("Cor")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            COLORS.forEachIndexed { i, c ->
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(c)
                        .border(if (Store.color == i) 3.dp else 0.dp, if (Store.color == i) Color.White else c, CircleShape)
                        .clickable { Store.color = i }
                )
            }
        }
        Title("Legendas")
        listOf(false to "No áudio original", true to "No áudio dublado").forEach { (dub, name) ->
            var on by remember { mutableStateOf(Store.sub(dub)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(on, { on = it; Store.setSub(dub, it) })
            }
        }
    }
}

@Composable
private fun Avatar(url: String, size: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(size.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A2A36)), Alignment.Center) {
        Icon(IUser, null, tint = Color(0xFF8E8EA3), modifier = Modifier.size((size / 2).dp))
        if (url.isNotEmpty()) Picture(url, Modifier.fillMaxSize())
    }
}

@Composable
private fun ProfileTab(switchProfile: () -> Unit, all: () -> Unit) {
    Store.version
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Title("Perfil")
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(if (Store.me.id == GUEST.id) Store.guest().avatar else Store.me.avatar, 64)
            Text(Store.me.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
        }
        BigButton("Trocar perfil", S2, Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = switchProfile)
        BigButton("Todos os animes", S2, Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = all)
        Title("Cor")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(horizontal = 14.dp)) {
            COLORS.forEachIndexed { i, c ->
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(c)
                        .border(if (Store.color == i) 3.dp else 0.dp, if (Store.color == i) Color.White else c, CircleShape)
                        .clickable { Store.color = i }
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text("app 0.4", color = Color(0xFF555555), fontSize = 11.sp)
    }
}

// ---------------- perfis ----------------
@Composable
private fun Profiles(choose: (Profile) -> Unit) {
    val version = Store.version
    var manage by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Profile?>(null) }
    val own = remember(version) { Store.profiles() }
    val all = listOf(Store.guest()) + own
    val e = editing
    if (e != null) return Editor(e) { editing = null }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Quem está assistindo?", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(26.dp))
        val cells: List<Profile?> = all + if (own.size < 5) listOf(null) else emptyList()
        cells.chunked(3).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(bottom = 18.dp)) {
                line.forEach { p ->
                    Column(
                        Modifier.width(88.dp).clickable {
                            when {
                                p == null -> editing = Profile(System.currentTimeMillis().toString(36), "", "")
                                manage -> editing = p
                                else -> choose(p)
                            }
                        }, horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (p == null) Box(Modifier.size(88.dp).clip(RoundedCornerShape(10.dp)).background(S3), Alignment.Center) {
                            Icon(IPlus, null, tint = GRAY, modifier = Modifier.size(34.dp))
                        } else Avatar(p.avatar, 88)
                        Text(p?.name ?: "Adicionar", color = GRAY, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        BigButton(if (manage) "Concluir" else "Gerenciar perfis", S2) { manage = !manage }
    }
}

@Composable
private fun Editor(p: Profile, done: () -> Unit) {
    var name by remember(p.id) { mutableStateOf(p.name) }
    var avatar by remember(p.id) { mutableStateOf(p.avatar) }
    var sure by remember(p.id) { mutableStateOf(false) }
    val guest = p.id == GUEST.id
    val exists = remember(p.id) { Store.profiles().any { it.id == p.id } }
    BackHandler { done() }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Title(if (guest || exists) "Editar perfil" else "Novo perfil")
            Avatar(avatar, 96)
            Spacer(Modifier.height(14.dp))
            if (!guest) Field(name, { name = it.take(20) }, "Nome")
            Spacer(Modifier.height(14.dp))
        }
        items(AVATARS.chunked(4)) { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.widthIn(max = 360.dp).padding(bottom = 10.dp)) {
                line.forEach { u ->
                    Avatar(u, 70, Modifier.border(if (u == avatar) 3.dp else 0.dp, if (u == avatar) accent else Color.Transparent, RoundedCornerShape(10.dp)).clickable { avatar = u })
                }
            }
        }
        item {
            BigButton("Salvar", accent, Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                if (guest || name.isNotBlank()) {
                    Store.upsert(Profile(p.id, if (guest) GUEST.name else name.trim(), avatar))
                    done()
                }
            }
            BigButton("Cancelar", S2, Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = done)
            if (exists && !guest) BigButton(if (sure) "Confirmar exclusão?" else "Excluir perfil", S2, Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                if (sure) {
                    Store.delete(p)
                    done()
                } else sure = true
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Splash() {
    val t = rememberInfiniteTransition(label = "dots")
    val phase by t.animateFloat(0f, 3f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "p")
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Spacer(Modifier.height(60.dp))
        Image(painterResource(R.drawable.logo), null, Modifier.size(150.dp))
        Row(Modifier.padding(top = 40.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { i ->
                val d = phase - i
                val up = if (d in 0f..1f) kotlin.math.sin(d * Math.PI).toFloat() else 0f
                Image(
                    painterResource(R.drawable.logo), null, Modifier.offset(y = (-10 * up).dp).size(20.dp).alpha(0.5f),
                    colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
                )
            }
        }
    }
}

/** cartão grande, com play e "i" em cima da beirada do banner */
@Composable
private fun Featured(a: Anime, play: Play, open: (Anime) -> Unit) {
    val ctx = LocalContext.current
    val logo by produceState("", a.name) { value = Repo.logo(ctx, a) }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(S1).clickable { open(a) }) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.padding(bottom = 24.dp).fillMaxWidth().aspectRatio(16f / 9f)) {
                Picture(img(a.backdrop, "w500"), Modifier.fillMaxSize())
                if (logo.isNotEmpty()) AsyncImage(
                    logo, a.name, Modifier.align(Alignment.BottomStart).padding(14.dp).size(160.dp, 60.dp),
                    alignment = Alignment.BottomStart, contentScale = ContentScale.Fit
                )
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White).clickable {
                    val c = Store.cont().firstOrNull { it.name == a.name }
                    play(a, c?.s ?: 1, c?.n ?: 1, c?.t ?: -1, "")
                }, Alignment.Center) { Icon(IPlay, "Assistir", tint = Color.Black, modifier = Modifier.size(24.dp)) }
                RoundIcon(IInfo, Modifier.border(1.dp, Color.White, CircleShape), size = 48, bg = S1) { open(a) }
            }
        }
        Column(Modifier.padding(14.dp)) {
            Text(a.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = listOf(a.genres.filter { it != "Animação" }.take(3).joinToString(", "), a.year).filter { it.isNotEmpty() }.joinToString(" - ")
            Text(info, color = GRAY, fontSize = 13.sp)
            Text(a.overview, color = Color(0xFFD0D0D0), fontSize = 13.sp, lineHeight = 18.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
