package com.capybara.animes

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** tudo que o painel admin do site faz (banco e anistream), sem tela */
const val ADMIN_EMAIL = "heitorsoaresgamera@gmail.com"
private const val FB = "AIzaSyDOgirL-EZqUt-2yKp_SiI96YkGXi5qtmA"
private const val DOCS = "projects/mochianimes-45813/databases/(default)/documents"
private const val BASE = "https://app.anistream.biz"
private const val UID0 = "26db78509dc7423bb1c3809f4e210a20"
private const val QUAL = "1080p"

private fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k)
fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

fun normName(s: String) = plain(s).replace(Regex("\\s+"), " ")
fun ovKeyOf(name: String, season: Int, number: String) = "${normName(name)}::S$season::E$number"
private fun docId(key: String) = Uri.encode(key, "!*'()").take(900)

class Entry(val anime: Anime, val series: String, val movie: Boolean, val novos: Int = 0)

class AdminApi(private val ctx: Context, private val lib: Library) {
    private val prefs = ctx.getSharedPreferences("admin", Context.MODE_PRIVATE)
    private var token = ""
    private var tokenAt = 0L

    // ---- login ----
    val logged get() = if (Supa.on) Supa.logged(ctx) else prefs.getString("refresh", null) != null

    suspend fun login(email: String, password: String) = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.login(ctx, email, password)
        val body = JSONObject().put("email", email).put("password", password).put("returnSecureToken", true)
        val r = JSONObject(http("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$FB", body.toString()))
        token = r.getString("idToken")
        tokenAt = System.currentTimeMillis()
        prefs.edit().putString("refresh", r.getString("refreshToken")).apply()
    }

    fun logout() {
        if (Supa.on) return Supa.logout(ctx)
        token = ""
        prefs.edit().remove("refresh").apply()
    }

    private fun auth(): String {
        if (token.isNotEmpty() && System.currentTimeMillis() - tokenAt < 50 * 60_000L) return token
        val saved = prefs.getString("refresh", null) ?: throw Exception("entre como admin")
        val r = JSONObject(
            http("https://securetoken.googleapis.com/v1/token?key=$FB", "grant_type=refresh_token&refresh_token=${Uri.encode(saved)}", "application/x-www-form-urlencoded")
        )
        token = r.getString("id_token")
        tokenAt = System.currentTimeMillis()
        return token
    }

    // ---- links (overrides) ----
    private var cache: HashMap<String, JSONArray>? = null
    private var cacheAt = 0L

    private fun fs(v: Any?): JSONObject = when (v) {
        is JSONObject -> JSONObject().put("mapValue", JSONObject().put("fields", JSONObject().also { f -> v.keys().forEach { f.put(it, fs(v.get(it))) } }))
        is JSONArray -> JSONObject().put("arrayValue", JSONObject().put("values", JSONArray().also { a -> for (i in 0 until v.length()) a.put(fs(v.get(i))) }))
        is Boolean -> JSONObject().put("booleanValue", v)
        is Int, is Long -> JSONObject().put("integerValue", v.toString())
        else -> JSONObject().put("stringValue", v.toString())
    }

    private fun un(v: JSONObject): Any = when {
        v.has("mapValue") -> JSONObject().also { o ->
            val f = v.getJSONObject("mapValue").optJSONObject("fields") ?: JSONObject()
            f.keys().forEach { o.put(it, un(f.getJSONObject(it))) }
        }
        v.has("arrayValue") -> JSONArray().also { a -> v.getJSONObject("arrayValue").optJSONArray("values").objs().forEach { a.put(un(it)) } }
        v.has("integerValue") -> v.optLong("integerValue")
        v.has("booleanValue") -> v.getBoolean("booleanValue")
        else -> v.optString("stringValue")
    }

    suspend fun all(force: Boolean = false): HashMap<String, JSONArray> = withContext(Dispatchers.IO) {
        cache?.let { if (!force || System.currentTimeMillis() - cacheAt < 600_000L) return@withContext it }
        if (Supa.on) return@withContext Supa.links(ctx, "adm").also {
            cache = it
            cacheAt = System.currentTimeMillis()
        }
        val out = HashMap<String, JSONArray>()
        var page = ""
        do {
            val r = JSONObject(http("https://firestore.googleapis.com/v1/$DOCS/overrides?pageSize=300" + if (page.isEmpty()) "" else "&pageToken=${Uri.encode(page)}", token = auth()))
            r.optJSONArray("documents").objs().forEach { d ->
                val f = d.optJSONObject("fields") ?: return@forEach
                val id = d.s("name").substringAfterLast('/')
                val key = f.optJSONObject("key")?.s("stringValue").orEmpty().ifEmpty { Uri.decode(id) }
                val norm = normName(key.substringBefore("::")) + "::" + key.substringAfter("::")
                val list = f.optJSONObject("list")?.let { un(it) } as? JSONArray ?: JSONArray()
                if (id == docId(norm) || norm !in out) out[norm] = list
            }
            page = r.s("nextPageToken")
        } while (page.isNotEmpty())
        cacheAt = System.currentTimeMillis()
        cache = out
        out
    }

    suspend fun one(key: String): JSONArray = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.link(ctx, key, "adm") ?: JSONArray()
        try {
            val d = JSONObject(http("https://firestore.googleapis.com/v1/$DOCS/overrides/${Uri.encode(docId(key), "!*'()")}", token = auth()))
            d.optJSONObject("fields")?.optJSONObject("list")?.let { un(it) } as? JSONArray ?: JSONArray()
        } catch (e: java.io.IOException) {
            if (e.message != "HTTP 404") throw e
            all()[key] ?: JSONArray()
        }
    }

    private fun commit(write: JSONObject) {
        http("https://firestore.googleapis.com/v1/$DOCS:commit", JSONObject().put("writes", JSONArray().put(write)).toString(), token = auth())
    }

    suspend fun set(key: String, list: JSONArray) = withContext(Dispatchers.IO) {
        if (Supa.on) Supa.save(ctx, listOf(key to list))
        else commit(JSONObject().put("update", JSONObject().put("name", "$DOCS/overrides/${docId(key)}").put("fields", JSONObject().put("key", fs(key)).put("list", fs(list)))))
        cache?.put(key, list)
        // o player do app usa essa cópia quando o banco está no limite
        runCatching {
            val file = File(ctx.filesDir, "links.json")
            if (file.exists()) file.writeText(JSONObject(file.readText()).put(key, list).toString())
        }
        Unit
    }

    /** põe (ou troca, se o áudio e a qualidade já existirem) faixas na lista do episódio */
    fun merge(old: JSONArray, add: List<JSONObject>): JSONArray {
        val list = old.objs().toMutableList()
        for (e in add) {
            val q = e.optJSONArray("qualities")?.optString(0).orEmpty()
            val i = list.indexOfFirst { it.s("audio") == e.s("audio") && it.optJSONArray("qualities")?.optString(0).orEmpty() == q }
            if (i >= 0) list[i] = e else list.add(e)
        }
        return JSONArray(list)
    }

    fun entry(audio: String, url: String, quality: String, sub: JSONObject?): JSONObject =
        JSONObject().put("audio", audio).put("url", url).put("qualities", JSONArray().put(quality)).apply { if (sub != null) put("sub", sub) }

    /** lê tudo do Firebase (conta anônima) e grava no Supabase */
    suspend fun copyFromFirebase(say: (String) -> Unit): String = withContext(Dispatchers.IO) {
        say("Lendo os links do Firebase…")
        val anon = JSONObject(http("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$FB", "{\"returnSecureToken\":true}")).getString("idToken")
        val out = HashMap<String, JSONArray>()
        var page = ""
        do {
            val r = JSONObject(http("https://firestore.googleapis.com/v1/$DOCS/overrides?pageSize=300" + if (page.isEmpty()) "" else "&pageToken=${Uri.encode(page)}", token = anon))
            r.optJSONArray("documents").objs().forEach { d ->
                val f = d.optJSONObject("fields") ?: return@forEach
                val id = d.s("name").substringAfterLast('/')
                val key = f.optJSONObject("key")?.s("stringValue").orEmpty().ifEmpty { Uri.decode(id) }
                val norm = normName(key.substringBefore("::")) + "::" + key.substringAfter("::")
                val list = f.optJSONObject("list")?.let { un(it) } as? JSONArray ?: JSONArray()
                if (id == docId(norm) || norm !in out) out[norm] = list
            }
            page = r.s("nextPageToken")
        } while (page.isNotEmpty())
        say("Gravando ${out.size} episódios no Supabase…")
        Supa.save(ctx, out.map { it.key to it.value })
        cache = null
        "✅ ${out.size} episódio(s) copiados."
    }

    // ---- importar o JSON do scraper ----
    suspend fun import(name: String, text: String, audio: String, quality: String, say: (String) -> Unit): String {
        val data = JSONObject(text)
        val obj = data.optJSONArray("animes")?.optJSONObject(0) ?: data
        val eps = obj.optJSONArray("episodes").objs()
        if (eps.isEmpty()) return "Nenhum episódio encontrado nesse JSON."
        val label = data.s("audioLabel").ifEmpty { obj.s("audioLabel") }
        if (eps.none { it.has("tracks") } && label.isNotEmpty() && label.lowercase().startsWith("jap") != audio.lowercase().startsWith("jap"))
            return "Esse JSON é de \"$label\", mas o áudio marcado é \"$audio\". Troque antes de importar."
        val final = name.ifEmpty { obj.s("name") }
        if (final.isEmpty()) return "Escolha o anime antes de importar."
        val saved = all(true)
        var ok = 0
        var skip = 0
        eps.forEachIndexed { i, ep ->
            val num = ep.s("num")
            val m = Regex("(?i)^S(\\d+)E(.+)$").find(num)
            val season = m?.groupValues?.get(1)?.toInt() ?: 1
            val number = m?.groupValues?.get(2) ?: num
            val tracks = ep.optJSONArray("tracks").objs().filter { it.s("url").isNotEmpty() && it.s("audio").isNotEmpty() }
            val add = if (tracks.isNotEmpty()) tracks.map { t ->
                entry(t.s("audio"), t.s("url"), quality, t.s("sub").takeIf { it.isNotEmpty() }?.let { JSONObject().put("type", "url").put("data", it) })
            } else if (ep.s("url").isNotEmpty()) listOf(
                entry(audio, ep.s("url"), quality, ep.s("sub").takeIf { it.isNotEmpty() }?.let { JSONObject().put("type", "url").put("data", it) })
            ) else emptyList()
            if (add.isEmpty() || number.toDoubleOrNull() == null) skip++
            else {
                val key = ovKeyOf(final, season, number.removeSuffix(".0"))
                set(key, merge(saved[key] ?: JSONArray(), add))
                ok++
            }
            say("Importando ${i + 1} de ${eps.size}…")
        }
        return "Importado: $ok episódio(s)" + if (skip > 0) ", $skip ignorado(s)." else "."
    }

    // ---- reports ----
    suspend fun reports(): List<JSONObject> = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.reports(ctx)
        JSONObject(http("https://firestore.googleapis.com/v1/$DOCS/reports?pageSize=200&orderBy=createdAt%20desc", token = auth()))
            .optJSONArray("documents").objs().map { d ->
                val f = d.optJSONObject("fields") ?: JSONObject()
                val o = JSONObject().put("id", d.s("name").substringAfterLast('/')).put("at", d.s("createTime").take(10))
                f.keys().forEach { o.put(it, un(f.getJSONObject(it))) }
                o
            }
    }

    suspend fun reportStatus(id: String, status: String) = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.reportStatus(ctx, id, status)
        commit(
            JSONObject().put("update", JSONObject().put("name", "$DOCS/reports/$id").put("fields", JSONObject().put("status", fs(status))))
                .put("updateMask", JSONObject().put("fieldPaths", JSONArray().put("status")))
        )
    }

    // ---- anistream ----
    var key: String
        get() = prefs.getString("anikey", "").orEmpty()
        set(v) {
            user = ""
            prefs.edit().putString("anikey", v.trim()).remove("series").apply()
        }
    private val queue = Mutex()
    private var user = ""
    var notice: (String) -> Unit = {}

    private suspend fun api(path: String, q: Map<String, String> = emptyMap()): String = queue.withLock {
        withContext(Dispatchers.IO) {
            val url = Uri.parse(BASE + path).buildUpon().apply {
                q.forEach { (k, v) -> appendQueryParameter(k, v) }
                appendQueryParameter("ApiKey", key)
            }.build().toString()
            val waits = listOf(8000L, 25000L, 60000L)
            var t = 0
            var text: String? = null
            while (text == null) {
                try {
                    text = http(url)
                } catch (e: Exception) {
                    val code = e.message.orEmpty().removePrefix("HTTP ").toIntOrNull()
                    if (code == 401) throw Exception("chave da API recusada")
                    if (code != null && code != 429 && code < 500) throw Exception("anistream respondeu HTTP $code")
                    if (t >= waits.size) throw Exception("o anistream não respondeu. Espere uns 10 minutos e tente de novo")
                    notice("O anistream pediu pra ir devagar, esperando ${waits[t] / 1000}s…")
                    delay(waits[t++])
                }
            }
            delay(600)
            text
        }
    }

    suspend fun check() {
        user = ""
        api("/System/Info")
    }

    private suspend fun items(q: Map<String, String>): List<JSONObject> {
        if (user.isEmpty()) user = try {
            JSONObject(api("/Users/Me")).getString("Id")
        } catch (e: Exception) {
            if (e.message.orEmpty().contains("recusada")) throw e
            UID0
        }
        return JSONObject(api("/Users/$user/Items", q)).optJSONArray("Items").objs()
    }

    suspend fun search(name: String) = items(mapOf("searchTerm" to name, "IncludeItemTypes" to "Series,Movie", "Recursive" to "true", "Limit" to "8"))

    /** (temporada, episódio): alguns vêm sem número, aí tira do nome */
    private fun numberOf(e: JSONObject): Pair<Int, Int>? {
        var s = if (e.isNull("ParentIndexNumber")) null else e.optInt("ParentIndexNumber")
        var n = if (e.isNull("IndexNumber")) null else e.optInt("IndexNumber")
        if (s == null || n == null) {
            val name = e.s("Name")
            val m = Regex("(?i)S(\\d+)\\s*E(\\d+)").find(name)
            if (m != null) {
                s = s ?: m.groupValues[1].toInt()
                n = n ?: m.groupValues[2].toInt()
            } else {
                n = n ?: Regex("(?i)(?:\\bep(?:is[oó]dio|isode)?\\.?\\s*|\\bE|#|\\s-\\s|_-_)0*(\\d{1,4})(?:v\\d)?(?=$|\\s*[\\[(\\-–:._])").find(name)?.groupValues?.get(1)?.toInt()
                s = s ?: Regex("(?i)(?:season|temporada)\\s*(\\d+)").find(e.s("SeasonName"))?.groupValues?.get(1)?.toInt()
            }
        }
        val number = n ?: return null
        val season = s ?: 1
        return if (season == 0) null else season to number // especiais ficam de fora
    }

    private fun dash(s: String): String {
        val c = s.replace("-", "")
        return if (c.length == 32) "${c.take(8)}-${c.substring(8, 12)}-${c.substring(12, 16)}-${c.substring(16, 20)}-${c.substring(20)}" else c
    }

    private fun low(m: JSONObject, k: String) = m.s(k).lowercase()
    private fun title(m: JSONObject) = low(m, "DisplayTitle").ifEmpty { low(m, "Title") }

    private fun pickAudio(st: List<JSONObject>): Pair<JSONObject?, JSONObject?> {
        val audio = st.filter { it.s("Type") == "Audio" }
        val ok = setOf("aac", "mp3", "opus", "vorbis")
        fun best(l: List<JSONObject>) = l.firstOrNull { low(it, "Codec") in ok } ?: l.firstOrNull()
        val pt = { m: JSONObject -> low(m, "Language") in setOf("por", "pt", "pt-br", "ptb") }
        val ptTitle = { m: JSONObject -> Regex("portug|dublad|dublagem|brazil|brasil|legenda").containsMatchIn(title(m)) }
        val ja = { m: JSONObject -> low(m, "Language") in setOf("jpn", "ja", "jp") }
        val jaTitle = { m: JSONObject -> Regex("japan|japon").containsMatchIn(title(m)) }
        var dub = best(audio.filter { pt(it) && !jaTitle(it) }) ?: best(audio.filter { ptTitle(it) && !jaTitle(it) })
        var jp = best(audio.filter(ja)) ?: best(audio.filter(jaTitle))
        if (dub == null && jp == null && audio.size == 2 && audio.all { low(it, "Language").isBlank() }) {
            dub = audio.firstOrNull { it.optBoolean("IsDefault") }
            if (dub != null) jp = audio.first { it !== dub }
        }
        if (dub == null && jp == null && audio.size == 1 && low(audio[0], "Language").trim() in setOf("", "und")) {
            if (st.any { it.s("Type") == "Subtitle" }) jp = audio[0] else dub = audio[0]
        }
        return dub to jp
    }

    private class Sub(val m: JSONObject, val lines: Int, val br: Int, val styled: Boolean)

    private suspend fun pickSub(st: List<JSONObject>, id: String, source: String): String? {
        val subs = st.filter { it.s("Type") == "Subtitle" && !Regex("pgs|dvd|vob|hdmv|dvbsub").containsMatchIn(low(it, "Codec")) }
        val pt = subs.filter { low(it, "Language") in setOf("por", "pt", "pt-br", "ptb") || Regex("portug|dublad|brazil|brasil|legenda").containsMatchIn(title(it)) }
        val list = pt.ifEmpty { subs.take(4) }
        if (list.isEmpty()) return null
        fun path(m: JSONObject, ext: String) = "/Videos/${dash(id)}/$source/Subtitles/${m.optInt("Index")}/Stream.$ext"
        fun url(m: JSONObject, ext: String) = "$BASE${path(m, ext)}?ApiKey=$key"
        val got = list.mapNotNull { m ->
            runCatching {
                val t = api(path(m, "ass"))
                val lines = t.lines().filter { it.startsWith("Dialogue:") }.map { it.split(",") }
                val n = lines.count { f ->
                    !Regex("(?i)sign|song|insert|karaoke|romaji|translation|title").containsMatchIn(f.getOrElse(3) { "" }) &&
                        !Regex("\\\\(pos|move|p[1-9])").containsMatchIn(f.drop(9).joinToString(","))
                }
                val br = Regex("(?i)(^|[^a-zà-ú])(não|você|uma|isso|então|que|está)(?![a-zà-ú])").findAll(t).count()
                if (lines.isEmpty()) null else Sub(m, n, br, t.contains("PlayResX") || t.split("\nStyle:").size > 2)
            }.getOrNull()
        }
        if (got.isEmpty()) return url(list[0], "vtt")
        if (pt.isEmpty()) {
            val b = got.maxByOrNull { it.br }!!
            return url((if (b.br > 20) b else got[0]).m, "ass")
        }
        val most = got.maxOf { it.lines }
        return url(got.sortedWith(compareByDescending<Sub> { it.lines >= most * .8 }.thenByDescending { it.styled }.thenByDescending { it.lines })[0].m, "ass")
    }

    private fun hex() = UUID.randomUUID().toString().replace("-", "")

    private fun video(id: String, source: String, tag: String, a: JSONObject) =
        "$BASE/videos/${dash(id)}/main.m3u8?DeviceId=anilib-scraper-01&MediaSourceId=$source" +
            "&VideoCodec=hevc,h264&VideoBitrate=33233505&AudioBitrate=192000&AudioSampleRate=48000&MaxFramerate=23.976025&SegmentContainer=ts&MinSegments=2&TranscodingMaxAudioChannels=6&RequireAvc=false&EnableAudioVbrEncoding=true&VideoStreamIndex=0" +
            "&AudioCodec=${if (low(a, "Codec") in setOf("aac", "mp3")) "copy" else "aac"}&AudioStreamIndex=${a.optInt("Index")}&PlaySessionId=${hex()}&ApiKey=$key" +
            if (tag.isEmpty()) "" else "&Tag=$tag"

    private suspend fun tracks(ep: JSONObject): List<JSONObject> {
        var sources = ep.optJSONArray("MediaSources")
        val empty = ep.optJSONArray("MediaStreams").objs().isEmpty() && sources?.optJSONObject(0)?.optJSONArray("MediaStreams").objs().isEmpty()
        if (empty) {
            items(mapOf("Ids" to ep.s("Id")))
            sources = JSONObject(api("/Items/${ep.s("Id")}/PlaybackInfo", mapOf("UserId" to user))).optJSONArray("MediaSources")
        }
        val src = sources?.optJSONObject(0) ?: JSONObject()
        val source = src.s("Id").ifEmpty { ep.s("Id") }.replace("-", "")
        val st = src.optJSONArray("MediaStreams").objs().ifEmpty { ep.optJSONArray("MediaStreams").objs() }
        val (dub, jp) = pickAudio(st)
        val out = ArrayList<JSONObject>()
        if (dub != null) out.add(entry("Dublado", video(ep.s("Id"), source, src.s("ETag"), dub), QUAL, null))
        if (jp != null) {
            val sub = pickSub(st, ep.s("Id"), source)?.let { JSONObject().put("type", "url").put("data", it) }
            out.add(entry("Japonês", video(ep.s("Id"), source, src.s("ETag"), jp), QUAL, sub))
        }
        return out
    }

    suspend fun register(name: String, series: String, movie: Boolean, onlyNew: Boolean, say: (String) -> Unit): String {
        say("Buscando episódios…")
        val common = mapOf("Recursive" to "true", "Fields" to "MediaStreams,MediaSources")
        val found = if (movie) items(common + ("Ids" to series)).map { (1 to 1) to it }
        else items(common + mapOf("ParentId" to series, "IncludeItemTypes" to "Episode", "SortBy" to "ParentIndexNumber,IndexNumber", "Limit" to "2000"))
            .mapNotNull { e -> numberOf(e)?.let { it to e } }
        val last = found.maxByOrNull { it.first.first * 10000 + it.first.second }?.first
        val saved = all(true)
        fun keyOf(p: Pair<Int, Int>) = ovKeyOf(name, p.first, p.second.toString())
        val eps = if (onlyNew) found.filter { (saved[keyOf(it.first)]?.length() ?: 0) == 0 } else found
        if (eps.isEmpty()) return "Nada novo pra cadastrar." + (last?.let { " Último no anistream: T${it.first} E${it.second}." } ?: "")
        var ok = 0
        var fail = 0
        eps.forEachIndexed { i, (p, ep) ->
            try {
                val add = tracks(ep)
                if (add.isEmpty()) fail++
                else {
                    val key = keyOf(p)
                    // recadastrar troca os links automáticos antigos
                    val old = saved[key].objs().filterNot { o ->
                        o.s("url").contains("anistream.biz/videos/", true) && o.optJSONArray("qualities")?.optString(0) == QUAL
                    }
                    set(key, merge(JSONArray(old), add))
                    ok++
                }
            } catch (e: Exception) {
                if (e.message.orEmpty().let { "403" in it || "recusada" in it }) throw e
                fail++
            }
            say("Cadastrando ${i + 1} de ${eps.size}…")
        }
        return "✅ $ok episódio(s) cadastrado(s)" + if (fail > 0) " · $fail falharam" else ""
    }

    /** troca a chave que está dentro dos links já cadastrados pela atual */
    suspend fun rekey(say: (String) -> Unit): String {
        say("Conferindo a chave…")
        check()
        val re = Regex("(?i)([?&]ApiKey=)[^&]*")
        val k = Uri.encode(key)
        fun swap(u: String) = if (u.contains("anistream.biz/videos/", true)) re.replace(u) { it.groupValues[1] + k } else u
        val todo = all(true).entries.mapNotNull { (key, list) ->
            var changed = false
            val new = list.objs().map { o ->
                val c = JSONObject(o.toString())
                c.put("url", swap(c.s("url")))
                c.optJSONObject("sub")?.let { sub -> sub.put("data", swap(sub.s("data"))) }
                if (c.toString() != o.toString()) changed = true
                c
            }
            if (changed) key to JSONArray(new) else null
        }
        todo.forEachIndexed { i, (key, list) ->
            set(key, list)
            say("Atualizando ${i + 1} de ${todo.size}…")
        }
        return if (todo.isEmpty()) "Todos os links já estão com esta chave." else "✅ ${todo.size} episódio(s) atualizado(s)."
    }

    private suspend fun registered(force: Boolean = false) = all(force).filter { it.value.length() > 0 }.keys.map { it.substringBefore("::") }.toSet()

    suspend fun findNew(): List<Entry> {
        val saved = all(true)
        val names = HashMap<String, Pair<HashMap<Int, String>, HashSet<String>>>()
        val id = Regex("(?i)anistream\\.biz/videos/([0-9a-f-]{32,36})/")
        for ((key, list) in saved) {
            val m = Regex("^(.*)::S(\\d+)::E(.+)$").find(key) ?: continue
            val ep = list.objs().firstNotNullOfOrNull { id.find(it.s("url"))?.groupValues?.get(1) } ?: continue
            val g = names.getOrPut(m.groupValues[1]) { HashMap<Int, String>() to HashSet() }
            g.first[m.groupValues[2].toInt()] = ep.replace("-", "")
            g.second.add(key)
        }
        val cache = runCatching { JSONObject(prefs.getString("series", "{}")!!) }.getOrDefault(JSONObject())
        val missing = names.values.flatMap { it.first.values }.distinct().filter { !cache.has(it) }
        for (part in missing.chunked(40)) items(mapOf("Ids" to part.joinToString(","), "Recursive" to "true")).forEach {
            if (it.s("SeriesId").isNotEmpty()) cache.put(it.s("Id").replace("-", ""), it.s("SeriesId"))
        }
        prefs.edit().putString("series", cache.toString()).apply()
        if (names.isEmpty()) return emptyList()
        val recent = items(mapOf("IncludeItemTypes" to "Episode", "Recursive" to "true", "IsMissing" to "false", "SortBy" to "DateCreated", "SortOrder" to "Descending", "Limit" to "600"))
            .mapNotNull { e -> numberOf(e)?.let { it to e.s("SeriesId") } }
        val out = ArrayList<Entry>()
        for ((name, g) in names) {
            val a = lib.all.firstOrNull { normName(it.name) == name } ?: continue
            for (sid in g.first.values.map { cache.s(it) }.filter { it.isNotEmpty() }.toSet()) {
                val novos = recent.count { (p, s) -> s == sid && ovKeyOf(a.name, p.first, p.second.toString()) !in g.second }
                if (novos > 0) out.add(Entry(a, sid, false, novos))
            }
        }
        return out
    }

    private suspend fun match(a: Anime, first: String = a.name): Entry? {
        for (n in (listOf(first, a.name) + a.alt).distinct().take(3)) {
            val hit = search(n).firstOrNull { (it.s("Type") == "Movie") == a.movie }
            if (hit != null) return Entry(a, hit.s("Id"), a.movie)
        }
        return null
    }

    private suspend fun anilist(query: String, vars: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(http("https://graphql.anilist.co", JSONObject().put("query", query).put("variables", vars).toString())).getJSONObject("data").getJSONObject("Page")
    }

    private fun titles(m: JSONObject?) = listOf("english", "romaji").map { m?.optJSONObject("title")?.s(it).orEmpty() }.filter { it.isNotEmpty() }

    private suspend fun trending() = runCatching {
        anilist("{Page(perPage:25){media(type:ANIME,sort:TRENDING_DESC,isAdult:false){title{romaji english}}}}").optJSONArray("media").objs().map(::titles)
    }.getOrDefault(emptyList())

    private fun inLibrary(names: List<String>) = names.firstNotNullOfOrNull { Repo.search(lib.all, it).firstOrNull() }

    private suspend fun pick(groups: List<List<String>>, max: Int, used: HashSet<String>, has: Set<String>, giants: Boolean, say: (String) -> Unit): List<Entry> {
        val out = ArrayList<Entry>()
        var tries = 0
        for (names in groups) {
            if (out.size >= max || tries >= 12) break
            val a = inLibrary(names) ?: continue
            if (a.name in used || normName(a.name) in has || (!giants && (names + a.name).any { GIANTS.containsMatchIn(it) })) continue
            used.add(a.name)
            tries++
            say("Procurando… ${a.name}")
            match(a, names[0])?.let { out.add(it) }
        }
        return out
    }

    /** em alta e essenciais que ainda não têm link */
    suspend fun suggestions(say: (String) -> Unit): List<Pair<String, Entry>> {
        val has = registered()
        val used = HashSet<String>()
        return pick(trending(), 3, used, has, true, say).map { "🔥 Em alta" to it } +
            pick(ESSENTIAL.map { listOf(it) }, 3, used, has, true, say).map { "⭐ Essencial" to it }
    }

    /** sorteia 5 sem link (2 em alta e 3 famosos, sem os gigantes) e cadastra */
    suspend fun random5(say: (String) -> Unit): String {
        val has = registered(true)
        val used = HashSet<String>()
        val list = pick(trending().shuffled(), 2, used, has, false, say).toMutableList()
        list += pick((ESSENTIAL + FAMOUS).shuffled().map { listOf(it) }, 5 - list.size, used, has, false, say)
        if (list.isEmpty()) return "Não achei nenhum novo pra sortear."
        val done = ArrayList<String>()
        for ((i, x) in list.withIndex()) {
            val r = register(x.anime.name, x.series, x.movie, true) { say("${i + 1}/${list.size} ${x.anime.name}: $it") }
            if (r.startsWith("✅ 0 ") && "falharam" in r) return "Parei em ${x.anime.name}: o servidor está recusando. Tente mais tarde."
            done.add(x.anime.name)
            delay(3000)
        }
        return "✅ Cadastrados: " + done.joinToString(", ")
    }

    /** animes com episódio no ar nos últimos 8 dias que ainda não têm link */
    suspend fun airing(): List<Pair<Anime, Int>> {
        val now = System.currentTimeMillis() / 1000
        val list = anilist(
            "query(\$f:Int,\$t:Int){Page(perPage:50){airingSchedules(airingAt_greater:\$f,airingAt_lesser:\$t,sort:TIME_DESC){episode media{isAdult popularity countryOfOrigin title{romaji english}}}}}",
            JSONObject().put("f", now - 8 * 86400).put("t", now - 4 * 3600)
        ).optJSONArray("airingSchedules").objs()
        val has = registered()
        val index = HashMap<String, Anime>()
        lib.all.filter { !it.movie }.forEach { a -> (listOf(a.name) + a.alt).forEach { index.putIfAbsent(loose(it).replace(" ", ""), a) } }
        val season = Regex("(?i)\\s*(\\b\\d+(st|nd|rd|th) season\\b|\\bseason \\d+\\b|\\bpart \\d+\\b|\\bcour \\d+\\b|\\s[2-9]$|\\s(ii|iii|iv)$).*$")
        return list.mapNotNull { x ->
            val m = x.optJSONObject("media") ?: return@mapNotNull null
            if (m.optBoolean("isAdult") || m.s("countryOfOrigin") != "JP" || m.optInt("popularity") < 2000) return@mapNotNull null
            val names = titles(m)
            val a = (names + names.map { season.replace(it, "") }).firstNotNullOfOrNull { index[loose(it).replace(" ", "")] } ?: return@mapNotNull null
            if (normName(a.name) in has) null else a to x.optInt("episode")
        }.distinctBy { it.first.name }
    }

    suspend fun registerByName(a: Anime, onlyNew: Boolean, say: (String) -> Unit): String {
        val e = match(a) ?: return "O anistream ainda não tem esse."
        return register(a.name, e.series, e.movie, onlyNew, say)
    }
}

private val GIANTS = Regex("(?i)one piece|naruto|boruto|bleach|conan|dragon ball|fairy tail|gintama|black clover|pok[eé]mon|hunter x hunter")
private val ESSENTIAL = listOf("Fullmetal Alchemist: Brotherhood", "Attack on Titan", "Death Note", "Hunter x Hunter", "Demon Slayer", "Jujutsu Kaisen", "Naruto", "One Piece", "Frieren", "Steins;Gate", "Code Geass", "Vinland Saga", "Mob Psycho 100", "Cowboy Bebop", "Your Name", "A Silent Voice", "Spy x Family", "Chainsaw Man", "Haikyu", "My Hero Academia")
private val FAMOUS = listOf("Solo Leveling", "Oshi no Ko", "Kaiju No. 8", "Dandadan", "Sakamoto Days", "Blue Lock", "Tokyo Ghoul", "Sword Art Online", "Re:Zero", "Mushoku Tensei", "Overlord", "No Game No Life", "Toradora", "Erased", "Parasyte", "The Promised Neverland", "Dr. Stone", "Fire Force", "Hell's Paradise", "Bocchi the Rock", "Kaguya", "Horimiya", "Assassination Classroom", "One Punch Man", "Akame ga Kill", "Noragami", "Angel Beats", "Your Lie in April", "Cyberpunk", "Call of the Night")
