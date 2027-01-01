package com.capybara.animes

import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** painel admin feito pro celular */
class AdminActivity : ComponentActivity() {
    private var api: AdminApi? = null
    private var lib by mutableStateOf<Library?>(null)
    private var logged by mutableStateOf(false)
    private var tab by mutableStateOf(0)
    private var busy by mutableStateOf(false)
    private var status by mutableStateOf("")

    // ficam aqui pra não sumir ao trocar de aba
    private var anime by mutableStateOf<Anime?>(null)
    private var query by mutableStateOf("")
    private var season by mutableStateOf("1")
    private var number by mutableStateOf("1")
    private var audio by mutableStateOf("Dublado")
    private var quality by mutableStateOf("1080p")
    private var url by mutableStateOf("")
    private var subUrl by mutableStateOf("")
    private var subFile by mutableStateOf<Uri?>(null)
    private var json by mutableStateOf("")
    private var saved by mutableStateOf<List<JSONObject>?>(null)
    private var reports by mutableStateOf<List<JSONObject>?>(null)
    private var found by mutableStateOf<List<JSONObject>>(emptyList())
    private var news by mutableStateOf<List<Entry>?>(null)
    private var airing by mutableStateOf<List<Pair<Anime, Int>>?>(null)
    private var ideas by mutableStateOf<List<Pair<String, Entry>>?>(null)
    private var hasKey by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = BG)) {
                LaunchedEffect(Unit) {
                    Repo.load(applicationContext) {
                        if (api == null) api = AdminApi(applicationContext, it).also { a ->
                            a.notice = { text -> status = text }
                            logged = a.logged
                            hasKey = a.key.isNotEmpty()
                        }
                        lib = it
                    }
                }
                Screen()
            }
        }
    }

    /** uma tarefa de cada vez, com o andamento no rodapé */
    private fun job(task: suspend (AdminApi) -> String) {
        val a = api ?: return
        if (busy) {
            status = "Espere a tarefa atual terminar."
            return
        }
        busy = true
        status = "Aguarde…"
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lifecycleScope.launch {
            status = try {
                task(a)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val m = e.message.orEmpty()
                "❌ " + when {
                    "403" in m -> "sem permissão. Entre com a conta de admin."
                    "429" in m -> "limite diário do Firebase atingido. Volta às 5h."
                    else -> m.replace(Regex("(?i)ApiKey=[^&\\s]*"), "ApiKey=***")
                }
            }
            busy = false
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun loadSaved() {
        val a = anime ?: return
        val key = ovKeyOf(a.name, season.toIntOrNull() ?: 1, number.ifEmpty { "1" })
        job { api ->
            saved = api.one(key).objs()
            ""
        }
    }

    @Composable
    private fun Screen() {
        Column(Modifier.fillMaxSize().background(BG)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Painel admin", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FONT, modifier = Modifier.weight(1f))
                if (logged) Btn("Sair", S3) { api?.logout(); logged = false }
                Box(Modifier.width(8.dp))
                Btn("Fechar", S3) { finish() }
            }
            val l = lib
            if (l == null) Text("Carregando o catálogo…", color = GRAY, modifier = Modifier.padding(16.dp).weight(1f))
            else if (!logged) Box(Modifier.weight(1f)) { Login() }
            else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val open = reports?.count { it.optString("status") != "resolvido" } ?: 0
                    listOf("Cadastrar", "Automático", "Reports" + if (open > 0) " ($open)" else "").forEachIndexed { i, t ->
                        Btn(t, if (tab == i) accent else S2, Modifier.weight(1f)) {
                            tab = i
                            if (i == 2 && !busy) refreshReports()
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        0 -> Register(l)
                        1 -> Auto(l)
                        else -> Reports()
                    }
                }
            }
            if (status.isNotEmpty()) Text(status, color = Color.White, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().background(S3).padding(14.dp))
        }
    }

    @Composable
    private fun Login() {
        var email by remember { mutableStateOf(ADMIN_EMAIL) }
        var password by remember { mutableStateOf("") }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field("E-mail do admin", email, KeyboardType.Email) { email = it }
            Field("Senha", password, KeyboardType.Password, secret = true) { password = it }
            Btn("Entrar", accent, Modifier.fillMaxWidth()) {
                job { a ->
                    try {
                        a.login(email.trim(), password)
                    } catch (e: Exception) {
                        if ("400" in e.message.orEmpty()) throw Exception("e-mail ou senha errados")
                        throw e
                    }
                    password = ""
                    logged = true
                    ""
                }
            }
        }
    }

    @Composable
    private fun Register(l: Library) {
        val ctx = LocalContext.current
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { subFile = it }
        val results = remember(l, query, anime) { if (anime != null || query.isBlank()) emptyList() else Repo.search(l.all, query).take(15) }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Supa.on) item { Btn("Copiar links do Firebase", S2, Modifier.fillMaxWidth()) { job { it.copyFromFirebase { s -> status = s } } } }
            item { Head("Anime") }
            item {
                val a = anime
                if (a == null) Field("Digite o nome do anime", query) { query = it }
                else Line(a.name, "Toque em Trocar pra escolher outro", a.poster, "Trocar") { anime = null; saved = null }
            }
            items(results) { a ->
                Line(a.name, a.year + if (a.movie) " • Filme" else " • Série", a.poster, "Escolher") {
                    anime = a
                    query = a.name
                    saved = null
                    loadSaved()
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stepper("Temporada", season, Modifier.weight(1f)) { season = it; saved = null }
                    Stepper("Episódio", number, Modifier.weight(1f)) { number = it; saved = null }
                }
            }
            item { Chips("Áudio", listOf("Dublado", "Legendado", "Japonês"), audio) { audio = it } }
            item { Chips("Qualidade", listOf("480p", "720p", "1080p", "4K"), quality) { quality = it } }
            item { Field("Link do vídeo (mp4 ou m3u8)", url) { url = it } }
            item { Field("Link da legenda (opcional)", subUrl) { subUrl = it } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn(if (subFile == null) "Escolher arquivo de legenda" else "Arquivo escolhido ✓", S2, Modifier.weight(1f)) { pick.launch("*/*") }
                    if (subFile != null) Btn("Tirar", S3) { subFile = null }
                }
            }
            item {
                Btn("+ Adicionar/Atualizar", accent, Modifier.fillMaxWidth()) {
                    val a = anime
                    if (a == null || url.isBlank()) status = "Escolha o anime e cole o link."
                    else job { api ->
                        val file = subFile
                        val sub = if (file != null) {
                            val text = ctx.contentResolver.openInputStream(file)!!.bufferedReader().use { it.readText() }
                            if (text.contains("[Script Info]")) JSONObject().put("type", "ass").put("data", text)
                            else JSONObject().put("type", "vtt").put(
                                "data", if (text.trimStart('\uFEFF').startsWith("WEBVTT")) text
                                else "WEBVTT\n\n" + text.trimStart('\uFEFF').replace(Regex("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})"), "$1.$2")
                            )
                        } else if (subUrl.isNotBlank()) JSONObject().put("type", "url").put("data", subUrl.trim()) else null
                        val key = ovKeyOf(a.name, season.toIntOrNull() ?: 1, number.ifEmpty { "1" })
                        val list = api.merge(api.one(key), listOf(api.entry(audio, url.trim(), quality, sub)))
                        api.set(key, list)
                        saved = list.objs()
                        url = ""
                        subUrl = ""
                        subFile = null
                        "✅ Salvo."
                    }
                }
            }
            item { Btn("Ver links deste episódio", S2, Modifier.fillMaxWidth()) { if (anime == null) status = "Escolha o anime primeiro." else loadSaved() } }
            saved?.let { list ->
                item { Head("Já cadastrado pra S$season:E$number") }
                if (list.isEmpty()) item { Text("Nenhum link ainda, usando a fonte automática.", color = GRAY) }
                items(list.size) { i ->
                    val e = list[i]
                    Line(e.optString("audio") + " " + e.optJSONArray("qualities")?.optString(0).orEmpty(), if (e.has("sub")) "com legenda" else "sem legenda", "", "Remover") {
                        val a = anime ?: return@Line
                        job { api ->
                            val key = ovKeyOf(a.name, season.toIntOrNull() ?: 1, number.ifEmpty { "1" })
                            val now = api.one(key).objs().toMutableList()
                            now.removeAll { it.toString() == e.toString() }
                            api.set(key, JSONArray(now))
                            saved = now
                            "Removido."
                        }
                    }
                }
            }
            item { Head("Importar vários episódios (JSON do scraper)") }
            item { Text("Usa o anime, o áudio e a qualidade marcados acima.", color = GRAY, fontSize = 13.sp) }
            item { Field("Cole o JSON", json, lines = 4) { json = it } }
            item {
                Btn("Importar tudo", accent, Modifier.fillMaxWidth()) {
                    val name = anime?.name.orEmpty()
                    if (json.isBlank()) status = "Cole o JSON primeiro."
                    else job { api ->
                        val r = api.import(name, json, audio, quality) { status = it }
                        if (r.startsWith("Importado")) json = ""
                        r
                    }
                }
            }
            item { Box(Modifier.height(16.dp)) }
        }
    }

    @Composable
    private fun Auto(l: Library) {
        var key by remember { mutableStateOf("") }
        var name by remember { mutableStateOf(anime?.name.orEmpty()) }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Head("Chave do anistream") }
            if (!hasKey) {
                item { Field("Cole a chave da API (fica só neste celular)", key, secret = true) { key = it } }
                item {
                    Btn("Salvar chave", accent, Modifier.fillMaxWidth()) {
                        if (key.isNotBlank()) {
                            api?.key = key
                            key = ""
                            hasKey = true
                        }
                    }
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("Trocar chave", S2, Modifier.weight(1f)) { if (!busy) { api?.key = ""; hasKey = false } }
                        Btn("Atualizar links", S2, Modifier.weight(1f)) { job { it.rekey { s -> status = s } } }
                    }
                }
                item { Head("Cadastrar um anime") }
                item { Field("Nome do anime", name) { name = it; found = emptyList() } }
                item {
                    Btn("Buscar no anistream", accent, Modifier.fillMaxWidth()) {
                        job { a ->
                            found = a.search(name.trim())
                            if (found.isEmpty()) "Nada encontrado. Tente o nome em japonês ou inglês." else ""
                        }
                    }
                }
                items(found) { it ->
                    val title = it.optString("Name")
                    val movie = it.optString("Type") == "Movie"
                    Line(title, (if (movie) "Filme " else "Série ") + it.optString("ProductionYear"), "", "Cadastrar") {
                        // o link é salvo com o nome do catálogo, senão o player não acha
                        val a = anime?.takeIf { x -> name.trim() == x.name } ?: Repo.search(l.all, name).firstOrNull()
                        if (a == null) status = "Não achei esse anime no catálogo."
                        else job { api -> "${a.name}: " + api.register(a.name, it.optString("Id"), movie, false) { s -> status = s } }
                    }
                }
                item { Head("Sorteio") }
                item { Btn("🎲 Sortear e cadastrar 5", S2, Modifier.fillMaxWidth()) { job { it.random5 { s -> status = s } } } }
                item { Head("Episódios novos") }
                item {
                    Btn("Procurar episódios novos", S2, Modifier.fillMaxWidth()) {
                        job { a ->
                            news = a.findNew()
                            if (news.isNullOrEmpty()) "Tudo em dia." else ""
                        }
                    }
                }
                val list = news.orEmpty()
                if (list.size > 1) item {
                    Btn("⚡ Cadastrar todos (${list.size})", accent, Modifier.fillMaxWidth()) {
                        job { a ->
                            for (f in list) a.register(f.anime.name, f.series, false, true) { s -> status = "${f.anime.name}: $s" }
                            news = emptyList()
                            "✅ ${list.size} anime(s) atualizados"
                        }
                    }
                }
                items(list) { f ->
                    Line(f.anime.name, "${f.novos} episódio(s) novo(s)", f.anime.poster, "Cadastrar") {
                        job { a -> "${f.anime.name}: " + a.register(f.anime.name, f.series, false, true) { s -> status = s } }
                    }
                }
                item { Head("Lançando agora") }
                item {
                    Btn("📺 Ver animes com episódio novo no ar", S2, Modifier.fillMaxWidth()) {
                        job { a ->
                            airing = a.airing()
                            if (airing.isNullOrEmpty()) "Nada novo: os que estão saindo já têm link." else ""
                        }
                    }
                }
                items(airing.orEmpty()) { (a, n) ->
                    Line(a.name, "Saiu o episódio $n", a.poster, "Cadastrar") { job { api -> "${a.name}: " + api.registerByName(a, true) { s -> status = s } } }
                }
                item { Head("Sugestões pra cadastrar") }
                item {
                    Btn("Ver sugestões", S2, Modifier.fillMaxWidth()) {
                        job { a ->
                            ideas = a.suggestions { s -> status = s }
                            if (ideas.isNullOrEmpty()) "Sem sugestões agora." else ""
                        }
                    }
                }
                items(ideas.orEmpty()) { (why, e) ->
                    Line(e.anime.name, why, e.anime.poster, "Cadastrar") {
                        job { a -> "${e.anime.name}: " + a.register(e.anime.name, e.series, e.movie, false) { s -> status = s } }
                    }
                }
            }
            item { Box(Modifier.height(16.dp)) }
        }
    }

    private fun refreshReports() = job {
        reports = it.reports()
        ""
    }

    @Composable
    private fun Reports() {
        LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Btn("Atualizar lista", S2, Modifier.fillMaxWidth()) { refreshReports() } }
            if (reports?.isEmpty() == true) item { Text("Nenhum report ainda.", color = GRAY) }
            items(reports.orEmpty()) { r ->
                val done = r.optString("status") == "resolvido"
                Line(
                    "${r.optString("anime", "?")} S${r.opt("season")}:E${r.opt("number")}",
                    "${r.optString("reason")} · áudio: ${r.optString("audio", "?")} · ${r.optString("at")}" + if (done) " · resolvido" else "",
                    "", if (done) "Reabrir" else "Resolvido"
                ) {
                    job { a ->
                        a.reportStatus(r.getString("id"), if (done) "aberto" else "resolvido")
                        reports = a.reports()
                        ""
                    }
                }
            }
        }
    }

    // ---- peças da tela (grandes, pra tocar com o dedo) ----
    @Composable
    private fun Head(text: String) = Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FONT, modifier = Modifier.padding(top = 10.dp))

    @Composable
    private fun Btn(text: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(color).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 15.dp), Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FONT, maxLines = 1, overflow = TextOverflow.Ellipsis) }

    @Composable
    private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, secret: Boolean = false, lines: Int = 1, change: (String) -> Unit) =
        OutlinedTextField(
            value, change, label = { Text(label) }, singleLine = lines == 1, maxLines = lines, minLines = lines,
            keyboardOptions = KeyboardOptions(keyboardType = type),
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth()
        )

    @Composable
    private fun Stepper(label: String, value: String, modifier: Modifier, change: (String) -> Unit) = Column(modifier) {
        Text(label, color = GRAY, fontSize = 13.sp)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Btn("−", S2) { change(((value.toIntOrNull() ?: 1) - 1).coerceAtLeast(1).toString()) }
            OutlinedTextField(value, { change(it.filter(Char::isDigit)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
            Btn("+", S2) { change(((value.toIntOrNull() ?: 0) + 1).toString()) }
        }
    }

    @Composable
    private fun Chips(label: String, options: List<String>, selected: String, choose: (String) -> Unit) = Column {
        Text(label, color = GRAY, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> Btn(o, if (o == selected) accent else S2, Modifier.weight(1f)) { choose(o) } }
        }
    }

    @Composable
    private fun Line(title: String, sub: String, image: String, action: String, click: () -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(S1).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (image.isNotEmpty()) Picture(img(image, "w185"), Modifier.padding(end = 10.dp).size(width = 42.dp, height = 60.dp).clip(RoundedCornerShape(8.dp)))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(sub, color = GRAY, fontSize = 12.sp)
            }
            Btn(action, S3, Modifier.padding(start = 8.dp), click)
        }
    }
}
