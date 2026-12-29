package com.capybara.animes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.rotate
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
    Cat("acao", "Ação", 0xFFB3121D, "Naruto Shippuden", listOf("luta"), listOf("Ação", "Action & Adventure")),
    Cat("comedia", "Comédia", 0xFFC2620C, "Dragon Ball", listOf("comedia"), listOf("Comédia")),
    Cat("dublado", "Dublado", 0xFF1C7C46, "Jujutsu Kaisen", emptyList(), emptyList()),
    Cat("romance", "Romance", 0xFFB02A68, "Horimiya", listOf("romance"), listOf("Romance")),
    Cat("escolar", "Escolar", 0xFF2F5FAE, "My Hero Academia", listOf("escolar"), emptyList()),
    Cat("aventura", "Aventura", 0xFF0F7D86, "One Piece", emptyList(), listOf("Aventura")),
    Cat("fantasia", "Fantasia", 0xFF5B3FA8, "Frieren e a Jornada para o Além", listOf("fantasia", "isekai"), listOf("Fantasia", "Sci-Fi & Fantasy")),
    Cat("misterio", "Mistério", 0xFF2B3550, "Death Note", listOf("suspense"), listOf("Mistério")),
    Cat("drama", "Drama", 0xFF6D4A3A, "Your Lie in April", listOf("chorar"), listOf("Drama")),
    Cat("terror", "Terror", 0xFF4A1114, "Tokyo Ghoul", listOf("terror"), listOf("Terror")),
    Cat("esporte", "Esporte", 0xFF3F7A1D, "Haikyu!!", listOf("esporte"), emptyList()),
    Cat("filmes", "Filmes", 0xFF8A6D12, "Your Name.", listOf("filmes"), emptyList())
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

/** tela atual: "inicio", "buscar", "lista", "perfil", "todos", "cat:<id>" ou "anime:<nome>" */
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

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            saved.SaveableStateProvider(stack.size.toString() + screen) {
                when {
                    screen == "inicio" -> Home(lib, manual.first, play, open) { tab("buscar") }
                    screen == "buscar" -> Search(lib, query, { query = it }, open) { go("cat:$it") }
                    screen == "lista" -> MyList(lib, open)
                    screen == "perfil" -> ProfileTab(switchProfile) { go("todos") }
                    screen == "todos" -> Grid("Todos os animes", remember(lib) { lib.all.sortedBy { plain(it.name) } }, open, back)
                    screen.startsWith("cat:") -> {
                        val cat = CATS.first { it.id == screen.removePrefix("cat:") }
                        Grid(cat.name, remember(lib, cat, manual) { category(lib, cat, manual.second) }, open, back)
                    }
                    else -> {
                        val a = lib.byName[screen.removePrefix("anime:")]
                        if (a != null) Details(lib, a, play, open, back)
                    }
                }
            }
        }
        if (!screen.startsWith("anime:")) {
            val at = when {
                screen.startsWith("cat:") -> "buscar"
                screen == "todos" -> "perfil"
                else -> screen
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF262626)))
            Row(Modifier.fillMaxWidth().height(54.dp).background(BG)) {
                listOf(
                    Triple("inicio", "Início", IHome), Triple("buscar", "Buscar", ISearch),
                    Triple("lista", "Minha lista", IList), Triple("perfil", "Perfil", IUser)
                ).forEach { (id, name, icon) ->
                    val c = if (id == at) accent else GRAY
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable { tab(id) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Icon(icon, null, tint = c, modifier = Modifier.size(22.dp))
                        Text(name, color = c, fontSize = 10.sp)
                    }
                }
            }
        }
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
private fun Home(lib: Library, manual: Set<String>, play: Play, open: (Anime) -> Unit, search: () -> Unit) {
    val version = Store.version
    val cont = remember(version, lib) { Store.cont().mapNotNull { c -> lib.byName[c.name]?.let { c to it } } }
    val best = remember(manual, lib) { lib.all.filter { it.poster.isNotEmpty() && plain(it.name) in manual }.shuffled() }
    val featured = remember(lib) { lib.rows.firstOrNull { it.first == "Em alta" }?.second.orEmpty().shuffled().take(5) }
    var removing by remember { mutableStateOf<String?>(null) }
    val screen = LocalConfiguration.current.screenWidthDp
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(30.dp))
                Spacer(Modifier.width(8.dp))
                Text("Capybara ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Animes", color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                Icon(ISearch, "Buscar", tint = Color.White, modifier = Modifier.clickable(onClick = search).padding(6.dp).size(22.dp))
            }
        }
        if (featured.isNotEmpty()) item { Featured(featured, play, open) }
        if (cont.isNotEmpty()) item {
            Title("Continuar assistindo")
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(cont, key = { it.second.name }) { (c, a) ->
                    ContinueCard(a, c, Modifier.width((screen * 0.72f).coerceAtMost(340f).dp), { play(a, c.s, c.n, c.t, "") }) { removing = a.name }
                }
            }
        }
        if (best.isNotEmpty()) item { PosterRow("★ Melhor qualidade", best, open) }
        items(lib.rows) { (title, list) ->
            if (title == "Em alta") {
                Title(title)
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list) { a -> Wide(a, Modifier.width((screen * 0.63f).dp), open) }
                }
            } else PosterRow(title, list, open)
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    removing?.let { name ->
        AlertDialog(
            onDismissRequest = { removing = null }, containerColor = S2,
            title = { Text(name, color = Color.White, fontSize = 17.sp) },
            text = { Text("Apagar do \"Continuar assistindo\"?", color = GRAY) },
            confirmButton = { TextButton({ Store.remove(name); removing = null }) { Text("Apagar", color = accent) } },
            dismissButton = { TextButton({ removing = null }) { Text("Cancelar", color = Color.White) } }
        )
    }
}

@Composable
private fun ContinueCard(a: Anime, c: Cont, modifier: Modifier, resume: () -> Unit, remove: () -> Unit) {
    val ctx = LocalContext.current
    val image by produceState(img(a.backdrop.ifEmpty { a.poster }, "w500"), a.name, c.s, c.n) {
        if (!a.movie) Repo.episodeImage(ctx, a, c.s, c.n).takeIf { it.isNotEmpty() }?.let { value = it }
    }
    val total = if (c.d > 0) c.d else 1440
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(S2).press(resume, remove)) {
        Picture(image, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xEE000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 58.dp, bottom = 12.dp)) {
            Text(a.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val left = ((total - c.t) / 60).coerceAtLeast(1)
            Text((if (a.movie) "Filme" else "T${c.s} E${c.n}") + " • $left min restantes", color = Color(0xFFD0D0D0), fontSize = 12.sp)
        }
        RoundIcon(IPlay, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 12.dp), onClick = resume)
        RoundIcon(IClose, Modifier.align(Alignment.TopEnd).padding(6.dp), size = 28, onClick = remove)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x55FFFFFF))) {
            Box(Modifier.fillMaxWidth((c.t.toFloat() / total).coerceIn(0f, 1f)).fillMaxHeight().background(accent))
        }
    }
}

/** cartão deitado do "Em alta", com a logo do anime no lugar do nome */
@Composable
private fun Wide(a: Anime, modifier: Modifier, open: (Anime) -> Unit) {
    val ctx = LocalContext.current
    val logo by produceState("", a.name) { value = Repo.logo(ctx, a) }
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(S2).clickable { open(a) }) {
        Picture(img(a.backdrop, "w780"), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xCC000000))))
        if (logo.isNotEmpty()) Box(Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth(0.52f).fillMaxHeight(0.36f)) {
            coil.compose.AsyncImage(logo, a.name, Modifier.fillMaxSize(), alignment = Alignment.BottomStart, contentScale = ContentScale.Fit)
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
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(S3).padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = GRAY, fontSize = 15.sp)
            BasicTextField(value, change, singleLine = true, textStyle = TextStyle(Color.White, 15.sp), cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Icon(IClose, "Limpar", tint = GRAY, modifier = Modifier.size(20.dp).clickable { change("") })
    }
}

@Composable
private fun Search(lib: Library, query: String, change: (String) -> Unit, open: (Anime) -> Unit, category: (String) -> Unit) {
    val hits by produceState(emptyList<Anime>(), query, lib) {
        kotlinx.coroutines.delay(150)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Repo.search(lib.all, query).take(90) }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Field(query, change, "Buscar anime", Modifier.padding(14.dp)) }
        if (query.isNotBlank()) {
            items(hits.chunked(3)) { GridLine(it, open) }
        } else {
            item { Title("Categorias") }
            items(CATS.chunked(2)) { line ->
                Row(Modifier.padding(horizontal = 14.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEach { c ->
                        val cover = lib.byName[c.cover]?.poster ?: c.recs.firstNotNullOfOrNull { lib.lists[it]?.firstOrNull()?.poster }.orEmpty()
                        val color = Color(c.color)
                        Box(
                            Modifier.weight(1f).height(86.dp).clip(RoundedCornerShape(12.dp))
                                .background(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0.73f))))
                                .clickable { category(c.id) }
                        ) {
                            Picture(
                                img(cover, "w185"),
                                Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 12.dp).rotate(18f).size(54.dp, 78.dp).clip(RoundedCornerShape(6.dp))
                            )
                            Text(c.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun Grid(title: String, list: List<Anime>, open: (Anime) -> Unit, back: () -> Unit) {
    val lines = remember(list) { list.chunked(3) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(IBack, bg = Color.Transparent, onClick = back)
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
        if (list.isEmpty()) Text("Ainda não tem nada aqui.", color = GRAY, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.fillMaxSize()) { items(lines) { GridLine(it, open) } }
    }
}

@Composable
private fun MyList(lib: Library, open: (Anime) -> Unit) {
    val version = Store.version
    val list = remember(version, lib) { Store.list().mapNotNull { lib.byName[it] } }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Title("Minha lista") }
        if (list.isEmpty()) item { Text("Sua lista está vazia. Abra um anime e toque em \"Minha lista\".", color = GRAY, modifier = Modifier.padding(14.dp)) }
        items(list.chunked(3)) { GridLine(it, open) }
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
    var shown by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(600), label = "a")
    val size by animateFloatAsState(if (shown) 1f else 0.7f, tween(700), label = "s")
    LaunchedEffect(Unit) { shown = true }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(130.dp).scale(size).alpha(alpha))
        Row(Modifier.padding(top = 14.dp).alpha(alpha)) {
            Text("Capybara ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text("Animes", color = accent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        }
        CircularProgressIndicator(color = accent, strokeWidth = 3.dp, modifier = Modifier.padding(top = 36.dp).size(28.dp))
    }
}

/** banners em destaque no topo, com a logo do anime */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Featured(list: List<Anime>, play: Play, open: (Anime) -> Unit) {
    val pager = rememberPagerState { list.size }
    LaunchedEffect(pager.settledPage) {
        kotlinx.coroutines.delay(6000)
        pager.animateScrollToPage((pager.currentPage + 1) % list.size)
    }
    HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 14.dp), pageSpacing = 10.dp, verticalAlignment = Alignment.Top) { i ->
        val a = list[i]
        val ctx = LocalContext.current
        val logo by produceState("", a.name) { value = Repo.logo(ctx, a) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(S2).clickable { open(a) }) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                Picture(img(a.backdrop, "w780"), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xCC1F1F1F))))
                if (logo.isNotEmpty()) coil.compose.AsyncImage(
                    logo, a.name, Modifier.align(Alignment.BottomStart).padding(12.dp).size(170.dp, 62.dp),
                    alignment = Alignment.BottomStart, contentScale = ContentScale.Fit
                )
            }
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val info = listOf(a.genres.firstOrNull { it != "Animação" }.orEmpty(), a.year).filter { it.isNotEmpty() }.joinToString(" - ")
                        Text(info, color = GRAY, fontSize = 12.sp)
                    }
                    RoundIcon(IPlay, Modifier.padding(start = 8.dp), size = 44, bg = accent) {
                        val c = Store.cont().firstOrNull { it.name == a.name }
                        play(a, c?.s ?: 1, c?.n ?: 1, c?.t ?: -1, "")
                    }
                    RoundIcon(IInfo, Modifier.padding(start = 10.dp).border(1.dp, Color.White, CircleShape), size = 44, bg = Color.Transparent) { open(a) }
                }
                Text(a.overview, color = Color(0xFFD0D0D0), fontSize = 12.sp, lineHeight = 17.sp, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}
