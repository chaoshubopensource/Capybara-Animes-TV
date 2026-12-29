package com.capybara.animes

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Bg = Color(0xFF0B0B0F)
private val Card = Color(0xFF17171F)
private val Red = Color(0xFFE50914)
private val Muted = Color(0xFF9A9AA8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Red, background = Bg, surface = Bg)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { App() }
            }
        }
    }
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var library by remember { mutableStateOf(Repo.library) }
    var error by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Anime?>(null) }
    var search by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val saver = rememberSaveableStateHolder()

    fun load() = scope.launch {
        error = false
        runCatching { Repo.load(ctx.applicationContext) { library = it } }.onFailure { error = library == null }
    }
    LaunchedEffect(Unit) { load() }
    BackHandler(open != null || search) { if (open != null) open = null else search = false }

    val lib = library
    if (lib == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Não deu pra carregar a biblioteca.")
                Spacer(Modifier.height(12.dp))
                Button({ load() }) { Text("Tentar de novo") }
            } else CircularProgressIndicator()
        }
        return
    }
    val page = open?.let { "a:" + it.name } ?: if (search) "search" else "home"
    saver.SaveableStateProvider(page) {
        val a = open
        when {
            a != null -> Details(a) { open = null }
            search -> Search(lib, query, { query = it }) { open = it }
            else -> Home(lib, { search = true }) { open = it }
        }
    }
}

@Composable
private fun Home(lib: Library, onSearch: () -> Unit, onOpen: (Anime) -> Unit) {
    val rows = lib.rows
    val hero = lib.hero
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        if (hero != null) item {
            Box(Modifier.fillMaxWidth().height(430.dp).clickable { onOpen(hero) }) {
                AsyncImage(hero.poster.ifEmpty { hero.backdrop }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent, Bg))))
                Row(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Capybara ", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Animes", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Red)
                    Spacer(Modifier.weight(1f))
                    TextButton(onSearch) { Text("Buscar", color = Color.White, fontSize = 16.sp) }
                }
                Column(Modifier.align(Alignment.BottomCenter).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(hero.name, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                    Spacer(Modifier.height(10.dp))
                    Button({ onOpen(hero) }, shape = RoundedCornerShape(10.dp)) { Text("▶  Assistir") }
                }
            }
        }
        items(rows, key = { it.first }) { (title, animes) ->
            Text(title, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(animes) { a -> Poster(a, Modifier.width(118.dp)) { onOpen(a) } }
            }
        }
    }
}

@Composable
private fun Poster(a: Anime, modifier: Modifier, onClick: () -> Unit) {
    AsyncImage(
        a.poster, a.name, modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Card).clickable(onClick = onClick),
        contentScale = ContentScale.Crop
    )
}

@Composable
private fun Search(lib: Library, query: String, onQuery: (String) -> Unit, onOpen: (Anime) -> Unit) {
    val found by produceState(lib.best, query, lib) {
        val q = plain(query)
        value = if (q.isEmpty()) lib.best else withContext(Dispatchers.Default) {
            lib.all.filter { it.key.contains(q) }.sortedBy { !it.key.startsWith(q) }.take(90)
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        OutlinedTextField(
            query, onQuery, Modifier.fillMaxWidth().padding(12.dp), singleLine = true,
            placeholder = { Text("Buscar anime ou filme") }, shape = RoundedCornerShape(14.dp)
        )
        LazyVerticalGrid(
            GridCells.Fixed(3), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) { items(found) { a -> Poster(a, Modifier.fillMaxWidth()) { onOpen(a) } } }
    }
}

@Composable
private fun Details(a: Anime, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var season by remember { mutableIntStateOf(1) }
    var episodes by remember { mutableStateOf<List<Episode>?>(null) }
    LaunchedEffect(a, season) {
        episodes = null
        if (!a.movie) episodes = Repo.episodes(a, season)
    }
    fun play(n: Int) {
        PlayerActivity.anime = a
        ctx.startActivity(Intent(ctx, PlayerActivity::class.java).putExtra("s", season).putExtra("n", n))
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(260.dp)) {
                AsyncImage(a.backdrop.ifEmpty { a.poster }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent, Bg))))
                TextButton(onBack, Modifier.statusBarsPadding().padding(4.dp)) { Text("‹ Voltar", color = Color.White, fontSize = 17.sp) }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(a.name, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    listOf(a.year, if (a.movie) "Filme" else "${a.seasons} temporada(s)", a.genres.filter { it != "Animação" }.take(3).joinToString(", "))
                        .filter { it.isNotEmpty() }.joinToString("  •  "),
                    color = Muted, fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Button({ play(1) }, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(10.dp)) {
                    Text(if (a.movie) "▶  Assistir" else "▶  Assistir episódio 1")
                }
                Spacer(Modifier.height(12.dp))
                var full by remember { mutableStateOf(false) }
                Text(
                    a.overview, Modifier.clickable { full = !full }, color = Color(0xFFD0D0DA), fontSize = 14.sp,
                    maxLines = if (full) 40 else 4, overflow = TextOverflow.Ellipsis
                )
            }
            if (!a.movie && a.seasons > 1) LazyRow(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items((1..a.seasons).toList()) { s -> FilterChip(s == season, { season = s }, { Text("Temporada $s") }) }
            }
            Spacer(Modifier.height(10.dp))
        }
        val eps = episodes
        if (!a.movie && eps == null) item {
            Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        if (eps != null && eps.isEmpty()) item { Text("Não achei a lista de episódios.", Modifier.padding(16.dp), color = Muted) }
        if (!a.movie && eps != null) items(eps, key = { "$season-${it.number}" }) { e ->
            Row(Modifier.fillMaxWidth().clickable { play(e.number) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                AsyncImage(
                    e.image.ifEmpty { a.backdrop }, null,
                    Modifier.width(140.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Card),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("${e.number}. ${e.title.ifEmpty { "Episódio ${e.number}" }}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2)
                    Text(e.overview, color = Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
