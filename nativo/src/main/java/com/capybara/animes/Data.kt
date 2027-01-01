package com.capybara.animes

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.UUID

data class Anime(
    val name: String, val tmdb: Int, val movie: Boolean, val poster: String, val backdrop: String,
    val overview: String, val year: String, val genres: List<String>, val rating: Double, val seasons: Int,
    var afId: String = "", var alt: List<String> = emptyList()
) {
    /** nomes já preparados pra busca: calculados uma vez só */
    val titles: List<String> by lazy { (listOf(name) + alt).map(::loose).filter { it.isNotEmpty() }.distinct() }
}

class Library(val all: List<Anime>) {
    val byName: Map<String, Anime> = HashMap<String, Anime>().also { m -> all.forEach { m.putIfAbsent(it.name, it) } }
    val lists = HashMap<String, List<Anime>>()
    var rows: List<Pair<String, List<Anime>>> = emptyList()
}

private val MARKS = Regex("\\p{Mn}+")
private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")
data class Episode(val number: Int, val title: String, val overview: String, val image: String, val minutes: Int = 0)
data class Source(val audio: String, val url: String, val sub: String)

private const val LIB = "https://raw.githubusercontent.com/chaoshubopensource/bibliotecadeanimes/refs/heads/main/"
private const val AF_WORKER = "https://animefirescraper.heitorsoaresgamera.workers.dev"
private const val TMDB_KEY = "7c7ebecdd7283c6934d2364c31a1f173"
private const val FB_KEY = "AIzaSyDOgirL-EZqUt-2yKp_SiI96YkGXi5qtmA"
private const val FB_PROJECT = "mochianimes-45813"

fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    .replace(MARKS, "").lowercase().trim()
fun loose(s: String) = plain(s).replace(NOT_WORD, " ").trim()

private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)
private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

internal fun http(url: String, body: String? = null, type: String = "application/json", token: String? = null): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 30000
    if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
    if (body != null) {
        c.doOutput = true
        c.setRequestProperty("Content-Type", type)
        c.outputStream.use { it.write(body.toByteArray()) }
    }
    try {
        if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

object Repo {
    @Volatile var library: Library? = null

    private fun parse(json: String): List<Anime> = JSONObject(json).getJSONArray("animes").objects().map { o ->
        val g = o.optJSONArray("genres")
        Anime(
            o.str("name"), o.optInt("tmdb_id"), o.str("type") == "movie", o.str("poster"), o.str("backdrop"),
            o.str("overview"), o.str("year"), if (g == null) emptyList() else (0 until g.length()).map { g.getString(it) },
            o.optDouble("rating", 0.0), o.optInt("seasons", 1).coerceAtLeast(1)
        )
    }.filter { a ->
        a.name.isNotEmpty() && !nsfw(a.name) && (if (a.movie) "movie:" else "tv:") + a.tmdb !in NOT_ANIME &&
            (a.genres.isEmpty() || "Animação" in a.genres)
    }

    private fun nsfw(n: String) = n.lowercase().let { l -> NSFW.any { it in l } }

    private val HASH = Regex("/([a-zA-Z0-9]{20,})\\.(?:jpg|png|webp)")
    private fun hashOf(u: String) = HASH.find(u)?.groupValues?.get(1)
    private fun titlesOf(o: JSONObject): List<String> =
        o.optJSONObject("titles")?.let { t -> t.keys().asSequence().map { t.str(it) }.filter { it.isNotEmpty() }.toList() } ?: emptyList()

    /** Junta com o catálogo do AnimeFire, como o site: liga os iguais e acrescenta os que só existem lá. */
    private fun merge(list: List<Anime>, af: List<JSONObject>): List<Anime> {
        val byHash = HashMap<String, JSONObject>()
        val byName = HashMap<String, JSONObject>()
        af.forEach { c ->
            hashOf(c.str("poster_src"))?.let { byHash.putIfAbsent(it, c) }
            titlesOf(c).forEach { byName.putIfAbsent(plain(it), c) }
        }
        val used = HashSet<String>()
        list.forEach { a ->
            val hit = hashOf(a.poster)?.let { byHash[it] } ?: byName[plain(a.name)] ?: return@forEach
            a.afId = hit.str("id"); a.alt = titlesOf(hit); used.add(a.afId)
        }
        val extra = af.filter { it.str("id") !in used }.map { c ->
            val t = titlesOf(c)
            Anime(
                t.firstOrNull() ?: "Sem título", 0, false, c.str("poster_src"), c.str("poster_src"), "",
                c.str("published_at").take(4), emptyList(), 0.0, 1, c.str("id"), t
            )
        }.filter { !nsfw(it.name) }
        return list + extra
    }

    private fun build(list: List<Anime>): Library {
        val lib = Library(list)
        val idx = HashMap<String, Anime>()
        val alt = HashMap<String, Anime>()
        fun put(m: HashMap<String, Anime>, a: Anime, t: String) {
            val k = loose(t).replace(" ", "") + if (a.movie) "|m" else ""
            val o = m[k]
            if (k.isNotEmpty() && (o == null || (o.tmdb == 0 && a.tmdb > 0))) m[k] = a
        }
        list.forEach { a -> if (a.poster.isNotEmpty()) { put(idx, a, a.name); a.alt.forEach { put(alt, a, it) } } }
        fun rec(names: String, movie: Boolean): List<Anime> = names.split('|').mapNotNull { t ->
            val k = loose(t).replace(" ", "")
            if (movie) idx["$k|m"] ?: alt["$k|m"]
            else idx[k] ?: alt[k] ?: search(list, t).firstOrNull { a ->
                !a.movie && a.poster.isNotEmpty() && a.titles.any { it.replace(" ", "").startsWith(k) }
            }
        }.distinct()
        RECS.forEach { (k, v) -> lib.lists[k] = rec(v, k == "filmes") }
        lib.lists["escolar"] = rec(ESCOLAR, false)
        lib.lists["terror"] = rec(TERROR, false)
        val known = listOf("luta", "classicos", "isekai", "comedia", "romance", "suspense", "sombrio", "fantasia")
            .flatMap { lib.lists[it].orEmpty() }.distinct()
        fun mix(l: List<Anime>) = l.shuffled().take(15)
        lib.rows = listOf(
            "Em alta" to mix(known.filter { it.backdrop.isNotEmpty() }),
            "Ação" to mix(lib.lists["luta"].orEmpty()), "Comédia" to mix(lib.lists["comedia"].orEmpty()),
            "Romance" to mix(lib.lists["romance"].orEmpty()), "Fantasia" to mix(lib.lists["fantasia"].orEmpty()),
            "Clássicos" to mix(lib.lists["classicos"].orEmpty())
        ).filter { it.second.size >= 4 }
        return lib
    }

    // ---- busca (mesmas regras do site) ----
    private fun near(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        if (i == a.length && i == b.length) return true
        fun cut(s: String, n: Int) = if (n >= s.length) "" else s.substring(n)
        return cut(a, i + 1) == cut(b, i + 1) || cut(a, i + 1) == cut(b, i) || cut(a, i) == cut(b, i + 1) ||
            (a.getOrNull(i) == b.getOrNull(i + 1) && a.getOrNull(i + 1) == b.getOrNull(i) && cut(a, i + 2) == cut(b, i + 2))
    }

    private val akaList by lazy { AKA.map { g -> g.split('|').map(::loose) } }

    fun search(list: List<Anime>, query: String): List<Anime> {
        val q = loose(query)
        if (q.isEmpty()) return emptyList()
        val qc = q.replace(" ", "")
        val qw = q.split(' ')
        val targets = akaList.filter { g -> g.any { v -> v == q || v.replace(" ", "") == qc || (qc.length >= 4 && v.startsWith(q)) } }
            .flatten().filter { it.length > 3 }.map { " $it " }
        val out = ArrayList<Pair<Anime, Int>>()
        for (a in list) {
            var score = 0
            for (t in a.titles) {
                val c = t.replace(" ", "")
                var v = when {
                    t == q || c == qc -> 100
                    t.startsWith(q) || c.startsWith(qc) -> 90
                    qc.length >= 2 && " $t".contains(" $q") -> 80
                    qc.length >= 3 && c.contains(qc) -> 70
                    qw.size > 1 && t.split(' ').let { w -> qw.all { p -> w.any { it.startsWith(p) } } } -> 65
                    qc.length >= 2 && t.split(' ').joinToString("") { it.take(1) } == qc -> 60
                    qc.length >= 4 && t.split(' ').let { w ->
                        qw.all { p -> w.any { if (p.length < 4) it.startsWith(p) else near(p, it) || near(p, it.take(p.length)) } }
                    } -> 40
                    else -> 0
                }
                if (targets.isNotEmpty() && targets.any { " $t ".contains(it) }) v = maxOf(v, 95)
                score = maxOf(score, v)
            }
            if (score > 0) out.add(a to score)
        }
        return out.sortedWith(
            compareByDescending<Pair<Anime, Int>> { it.second }.thenByDescending { it.first.rating }.thenBy { it.first.name.length }
        ).map { it.first }
    }

    private fun asset(ctx: Context, name: String) = ctx.assets.open(name).bufferedReader().use { it.readText() }

    /** Abre com a cópia salva (ou a que veio dentro do app) e atualiza por trás. */
    suspend fun load(ctx: Context, onReady: (Library) -> Unit) {
        withContext(Dispatchers.IO) {
            val file = File(ctx.filesDir, "catalogo.json")
            val afFile = File(ctx.filesDir, "animefire.json")
            fun read(f: File) = runCatching { f.readText() }.getOrNull() ?: asset(ctx, f.name)
            fun afParse() = runCatching { JSONObject(read(afFile)).optJSONArray("animes").objects() }
                .getOrDefault(emptyList()).also { if (it.isNotEmpty()) afList = it }
            if (library == null) runCatching {
                val l = merge(parse(read(file)), afParse())
                if (l.isNotEmpty()) library = build(l)
            }
            library?.let { withContext(Dispatchers.Main) { onReady(it) } }
            val stale = !file.exists() || System.currentTimeMillis() - file.lastModified() > 6 * 3600_000L
            if (stale || library == null) runCatching {
                runCatching { http(LIB + "biblioteca_animefire%20(1).json").also { afFile.writeText(it) } }
                val text = http(LIB + "biblioteca_completa.json")
                val l = parse(text)
                file.writeText(text)
                // com a tela já aberta, a novidade entra na próxima vez
                if (library == null) {
                    val lib = build(merge(l, afParse()))
                    library = lib
                    withContext(Dispatchers.Main) { onReady(lib) }
                }
            }
        }
    }

    // ---- logos (lista pronta + TMDB, como no site) ----
    private var logoList: Map<String, String>? = null
    private val logoMemory = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun logo(ctx: Context, a: Anime): String = withContext(Dispatchers.IO) {
        logoMemory[a.name]?.let { return@withContext it }
        val prefs = ctx.getSharedPreferences("logos", Context.MODE_PRIVATE)
        prefs.getString(a.name, null)?.let { logoMemory[a.name] = it; return@withContext it }
        val known = synchronized(logoMemory) {
            logoList ?: runCatching {
                JSONObject(http(LIB + "logo%20url.txt")).optJSONArray("animes").objects()
                    .associate { it.str("name").lowercase() to it.str("logo_url") }
            }.getOrNull()?.also { logoList = it }
        }
        var url = known?.get(a.name.lowercase()).orEmpty()
        if (url.isEmpty() && a.tmdb > 0) url = runCatching {
            val kind = if (a.movie) "movie" else "tv"
            val logos = JSONObject(http("https://api.themoviedb.org/3/$kind/${a.tmdb}/images?api_key=$TMDB_KEY&include_image_language=pt,en,ja,null"))
                .optJSONArray("logos").objects()
            fun rank(l: JSONObject) = listOf("pt", "en", "ja").indexOf(l.str("iso_639_1")).let { if (it < 0) 3 else it }
            logos.sortedWith(compareBy<JSONObject> { rank(it) }.thenByDescending { it.optDouble("vote_average", 0.0) })
                .firstOrNull()?.let { "https://image.tmdb.org/t/p/w300" + it.str("file_path") }.orEmpty()
        }.getOrElse { return@withContext "" }
        logoMemory[a.name] = url
        if (url.isNotEmpty()) prefs.edit().putString(a.name, url).apply()
        url
    }

    // ---- quais animes têm link cadastrado ("Melhor qualidade" e "Dublado") ----
    /** devolve (nomes com link, nomes com dublado), já normalizados */
    suspend fun manual(ctx: Context): Pair<Set<String>, Set<String>> = withContext(Dispatchers.IO) {
        val prefs = ctx.getSharedPreferences("capy", Context.MODE_PRIVATE)
        // a lista inteira conta na cota grátis do Firebase: baixa no máximo 1x por dia
        fun saved(k: String) = prefs.getStringSet(k, emptySet()).orEmpty().toSet()
        val links = File(ctx.filesDir, "links.json")
        if (links.exists() && System.currentTimeMillis() - prefs.getLong("manualAt", 0) < 86_400_000L) return@withContext saved("manual") to saved("dub")
        val names = HashSet<String>()
        val dubbed = HashSet<String>()
        var page = ""
        val all = JSONObject()
        if (Supa.on) {
            runCatching {
                val dubbed = HashSet<String>()
                val found = HashSet<String>()
                Supa.links(ctx).forEach { (key, list) ->
                    all.put(key, list)
                    if (list.length() > 0) found.add(key.substringBefore("::"))
                    if ((0 until list.length()).any { list.getJSONObject(it).optString("audio") == "Dublado" }) dubbed.add(key.substringBefore("::"))
                }
                links.writeText(all.toString())
                prefs.edit().putStringSet("manual", found).putStringSet("dubbed", dubbed).putLong("manualAt", System.currentTimeMillis()).apply()
            }
            return@withContext saved("manual") to saved("dub")
        }
        val ok = runCatching {
            do {
                val r = JSONObject(
                    http(
                        "https://firestore.googleapis.com/v1/projects/$FB_PROJECT/databases/(default)/documents/overrides?pageSize=300" +
                            if (page.isEmpty()) "" else "&pageToken=${Uri.encode(page)}", token = idToken(ctx)
                    )
                )
                r.optJSONArray("documents").objects().forEach { d ->
                    val f = d.optJSONObject("fields") ?: return@forEach
                    val list = f.optJSONObject("list")?.let { value(it) } as? JSONArray
                    if (list == null || list.length() == 0) return@forEach
                    val key = f.optJSONObject("key")?.str("stringValue").orEmpty().ifEmpty { Uri.decode(d.str("name").substringAfterLast('/')) }
                    val n = plain(key.substringBefore("::")).replace(Regex("\\s+"), " ")
                    all.put(n + "::" + key.substringAfter("::"), list)
                    names.add(n)
                    if (list.objects().any { it.str("audio").contains("dublado", true) }) dubbed.add(n)
                }
                page = r.str("nextPageToken")
            } while (page.isNotEmpty())
        }.isSuccess
        if (ok) runCatching { links.writeText(all.toString()) }
        if (ok) prefs.edit().putStringSet("manual", names).putStringSet("dub", dubbed).putLong("manualAt", System.currentTimeMillis()).apply()
        if (ok) names to dubbed
        else prefs.getStringSet("manual", emptySet()).orEmpty().toSet() to prefs.getStringSet("dub", emptySet()).orEmpty().toSet()
    }

    // ---- comentários (mesmo banco do site) ----
    private const val DOCS = "projects/$FB_PROJECT/databases/(default)/documents"

    suspend fun uid(ctx: Context): String = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.uid(ctx)
        val part = idToken(ctx).split('.')[1]
        JSONObject(String(android.util.Base64.decode(part, android.util.Base64.URL_SAFE))).getString("user_id")
    }

    suspend fun comments(ctx: Context, thread: String, limit: Int): List<Comment> = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.comments(ctx, thread, limit)
        val r = JSONObject(http("https://firestore.googleapis.com/v1/$DOCS/threads/$thread/comments?pageSize=$limit&orderBy=createdAt%20desc", token = idToken(ctx)))
        r.optJSONArray("documents").objects().map { d ->
            val f = d.getJSONObject("fields")
            fun s(k: String) = f.optJSONObject(k)?.optString("stringValue").orEmpty()
            val by = f.optJSONObject("likedBy")?.let { value(it) } as? JSONArray
            val at = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                    .parse(f.getJSONObject("createdAt").getString("timestampValue"))!!.time }
                .getOrDefault(System.currentTimeMillis())
            Comment(
                d.str("name").substringAfterLast('/'), s("text"), s("name"), s("avatar"), s("uid"), at,
                f.optJSONObject("likes")?.optInt("integerValue") ?: 0,
                if (by == null) emptyList() else (0 until by.length()).map { by.getString(it) }, s("parent")
            )
        }
    }

    private fun commit(ctx: Context, write: JSONObject) {
        http("https://firestore.googleapis.com/v1/$DOCS:commit", JSONObject().put("writes", JSONArray().put(write)).toString(), token = idToken(ctx))
    }

    suspend fun comment(ctx: Context, thread: String, text: String, name: String, avatar: String, parent: String) {
        if (Supa.on) return withContext(Dispatchers.IO) { Supa.comment(ctx, thread, text, name, avatar, parent) }
        val me = uid(ctx)
        withContext(Dispatchers.IO) {
            fun s(v: String) = JSONObject().put("stringValue", v)
            val fields = JSONObject().put("text", s(text)).put("name", s(name)).put("avatar", s(avatar)).put("uid", s(me))
                .put("likes", JSONObject().put("integerValue", "0"))
                .put("likedBy", JSONObject().put("arrayValue", JSONObject()))
            if (parent.isNotEmpty()) fields.put("parent", s(parent))
            val id = UUID.randomUUID().toString().replace("-", "").take(20)
            commit(
                ctx, JSONObject()
                    .put("update", JSONObject().put("name", "$DOCS/threads/$thread/comments/$id").put("fields", fields))
                    .put("updateTransforms", JSONArray().put(JSONObject().put("fieldPath", "createdAt").put("setToServerValue", "REQUEST_TIME")))
                    .put("currentDocument", JSONObject().put("exists", false))
            )
        }
    }

    suspend fun like(ctx: Context, thread: String, id: String, on: Boolean) {
        if (Supa.on) return withContext(Dispatchers.IO) { Supa.like(ctx, id, on) }
        val me = uid(ctx)
        withContext(Dispatchers.IO) {
            val who = JSONObject().put("values", JSONArray().put(JSONObject().put("stringValue", me)))
            commit(
                ctx, JSONObject().put(
                    "transform", JSONObject().put("document", "$DOCS/threads/$thread/comments/$id").put(
                        "fieldTransforms", JSONArray()
                            .put(JSONObject().put("fieldPath", "likes").put("increment", JSONObject().put("integerValue", if (on) "1" else "-1")))
                            .put(JSONObject().put("fieldPath", "likedBy").put(if (on) "appendMissingElements" else "removeAllFromArray", who))
                    )
                )
            )
        }
    }

    suspend fun deleteComment(ctx: Context, thread: String, id: String) = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.delete(ctx, id)
        commit(ctx, JSONObject().put("delete", "$DOCS/threads/$thread/comments/$id"))
    }

    // ---- idade, dia do próximo episódio e último que saiu (TMDB) ----
    class Info(val age: String = "", val day: String = "")

    suspend fun info(a: Anime): Info = withContext(Dispatchers.IO) {
        val main = if (a.tmdb <= 0) Info() else runCatching {
            val kind = if (a.movie) "movie" else "tv"
            val extra = if (a.movie) "release_dates" else "content_ratings"
            val o = JSONObject(http("https://api.themoviedb.org/3/$kind/${a.tmdb}?api_key=$TMDB_KEY&language=pt-BR&append_to_response=$extra"))
            val br = o.optJSONObject(extra)?.optJSONArray("results").objects().firstOrNull { it.str("iso_3166_1") == "BR" }
            val age = if (br == null) "" else if (!a.movie) br.str("rating")
                else br.optJSONArray("release_dates").objects().map { it.str("certification") }.firstOrNull { it.isNotEmpty() }.orEmpty()
            val next = o.optJSONObject("next_episode_to_air")?.str("air_date").orEmpty()
            val day = if (next.isEmpty()) "" else java.util.Calendar.getInstance().let { c ->
                c.time = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(next)!!
                listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
            }
            Info(age, day)
        }.getOrDefault(Info())
        if (a.movie || main.day.isNotEmpty()) main else Info(main.age, airingDay(a))
    }

    private fun weekday(ms: Long) = java.util.Calendar.getInstance().let { c ->
        c.timeInMillis = ms
        listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
    }

    private fun airingDay(a: Anime): String = runCatching {
        val query = "query($" + "s:String){Page(perPage:6){media(search:$" + "s,type:ANIME,status:RELEASING,sort:SEARCH_MATCH){title{romaji english}nextAiringEpisode{airingAt}}}}"
        val wanted = (listOf(a.name) + a.alt).map { loose(it) }.toSet()
        for (t in (listOf(a.name) + a.alt).distinct().take(2)) {
            val body = JSONObject().put("query", query).put("variables", JSONObject().put("s", t)).toString()
            val media = JSONObject(http("https://graphql.anilist.co", body)).getJSONObject("data").getJSONObject("Page").optJSONArray("media").objects()
            // só vale se o nome bater, pra não mostrar o dia de outro anime
            val hit = media.firstOrNull { m ->
                val title = m.optJSONObject("title")
                listOf("romaji", "english").any { k -> loose(title?.str(k).orEmpty()) in wanted }
            }
            val at = hit?.optJSONObject("nextAiringEpisode")?.optLong("airingAt") ?: continue
            return@runCatching weekday(at * 1000)
        }
        ""
    }.getOrDefault("")

    suspend fun latest(tmdb: Int, af: String): String = withContext(Dispatchers.IO) {
        if (tmdb > 0) JSONObject(http("https://api.themoviedb.org/3/tv/$tmdb?api_key=$TMDB_KEY")).optJSONObject("last_episode_to_air")
            ?.let { "T${it.optInt("season_number")} E${it.optInt("episode_number")}" }.orEmpty()
        else if (af.isNotEmpty()) af("/anime/$af?v=3").optJSONArray("episodes").objects()
            .maxByOrNull { it.optInt("season", 1) * 10000 + it.optInt("number") }
            ?.let { "T${it.optInt("season", 1)} E${it.optInt("number")}" }.orEmpty()
        else ""
    }

    suspend fun commentCount(ctx: Context, thread: String): Int = withContext(Dispatchers.IO) {
        if (Supa.on) return@withContext Supa.count(ctx, thread)
        val query = JSONObject().put("structuredAggregationQuery", JSONObject()
            .put("structuredQuery", JSONObject().put("from", JSONArray().put(JSONObject().put("collectionId", "comments"))))
            .put("aggregations", JSONArray().put(JSONObject().put("alias", "n").put("count", JSONObject()))))
        val r = JSONArray(http("https://firestore.googleapis.com/v1/$DOCS/threads/$thread:runAggregationQuery", query.toString(), token = idToken(ctx)))
        r.getJSONObject(0).getJSONObject("result").getJSONObject("aggregateFields").getJSONObject("n").optInt("integerValue")
    }

    // ---- legenda .ass ----
    private val subCache = HashMap<String, String>()
    private val DIALOGUE_TAGS = Regex("\\{[^}]*\\}|\\\\[Nnh]")

    private fun isAss(t: String) = t.contains("[Script Info]")
    private fun isFlat(t: String) = !t.contains("PlayResX", true) && Regex("(?m)^Style:").findAll(t).count() < 2
    private fun lines(t: String): Set<String> = t.lineSequence().filter { it.startsWith("Dialogue:") }
        .map { it.split(",", limit = 10).getOrElse(9) { "" }.replace(DIALOGUE_TAGS, " ").lowercase().replace(Regex("\\s+"), " ").trim() }
        .filter { it.isNotEmpty() }.toHashSet()

    /** legenda sem estilo ganha a cara da Crunchyroll */
    private fun style(t: String): String {
        val py = Regex("(?m)^PlayResY\\s*:\\s*(\\d+)").find(t)?.groupValues?.get(1)?.toIntOrNull() ?: 288
        val k = py / 288.0
        return t.replace(Regex("(?m)^Style:\\s*([^,]+),[^\r\n]*")) { m ->
            "Style: ${m.groupValues[1]},Trebuchet MS,${(19 * k).toInt()},&H00FFFFFF,&H000000FF,&H00000000,&H80000000," +
                "-1,0,0,0,100,100,0,0,1,${1.3 * k},${0.6 * k},2,${(16 * k).toInt()},${(16 * k).toInt()},${(16 * k).toInt()},1"
        }
    }

    /** devolve o texto .ass (com estilo, se o servidor tiver) ou null se não existir */
    suspend fun ass(url: String): String? = withContext(Dispatchers.IO) {
        synchronized(subCache) { subCache[url] }?.let { return@withContext it }
        val assUrl = url.replace(Regex("(/Subtitles/\\d+/(?:\\d+/)?Stream)\\.(?:vtt|srt)", RegexOption.IGNORE_CASE), "$1.ass")
        var text = runCatching { http(assUrl) }.getOrNull()?.takeIf(::isAss) ?: return@withContext null
        if (isFlat(text)) {
            val m = Regex("^(.*/Subtitles/)(\\d+)(/(?:\\d+/)?Stream)\\.\\w+(\\?.*)?$", RegexOption.IGNORE_CASE).find(url)
            val want = lines(text)
            if (m != null && want.isNotEmpty()) for (i in 0..7) {
                if (i.toString() == m.groupValues[2]) continue
                val other = runCatching { http("${m.groupValues[1]}$i${m.groupValues[3]}.ass${m.groupValues[4]}") }.getOrNull() ?: continue
                if (!isAss(other) || isFlat(other)) continue
                val has = lines(other)
                if (want.count { it in has } > want.size * 0.6) {
                    text = other
                    break
                }
            }
            if (isFlat(text)) text = style(text)
        }
        synchronized(subCache) { subCache[url] = text }
        text
    }

    // ---- pular abertura / encerramento (AniSkip) ----
    class Skip(val type: String, val start: Double, val end: Double)

    suspend fun skips(a: Anime, season: Int, number: Int): List<Skip> = withContext(Dispatchers.IO) {
        // no AniList cada temporada é um título; da 2ª em diante o número não bate, então só a 1ª
        if (a.movie || season != 1) return@withContext emptyList()
        runCatching {
            val query = "query($" + "s:String){Page(perPage:5){media(search:$" + "s,type:ANIME,sort:SEARCH_MATCH){idMal format}}}"
            var id = 0
            for (t in (a.alt + a.name).take(3)) {
                val body = JSONObject().put("query", query).put("variables", JSONObject().put("s", t)).toString()
                val media = JSONObject(http("https://graphql.anilist.co", body)).getJSONObject("data")
                    .getJSONObject("Page").optJSONArray("media").objects()
                id = media.firstOrNull { it.optInt("idMal") > 0 && it.str("format") in listOf("TV", "TV_SHORT", "ONA") }?.optInt("idMal") ?: 0
                if (id > 0) break
            }
            if (id == 0) return@withContext emptyList()
            JSONObject(http("https://api.aniskip.com/v2/skip-times/$id/$number?types[]=op&types[]=ed&types[]=recap&episodeLength=0"))
                .optJSONArray("results").objects().map {
                    val i = it.getJSONObject("interval")
                    Skip(it.str("skipType"), i.getDouble("startTime"), i.getDouble("endTime"))
                }
        }.getOrDefault(emptyList())
    }

    /** imagem do episódio pro "Continuar assistindo": TMDB/AnimeFire, depois a do próprio servidor do link */
    suspend fun episodeImage(ctx: Context, a: Anime, season: Int, number: Int): String = withContext(Dispatchers.IO) {
        val own = runCatching { episodes(a, season).firstOrNull { it.number == number }?.image }.getOrNull().orEmpty()
        if (own.isNotEmpty()) return@withContext own
        val rx = Regex("^(https://[^?]*anistream\\.biz[^?]*?)/videos/([0-9a-f-]{32,36})/", RegexOption.IGNORE_CASE)
        runCatching { saved(ctx, a, season, number).firstNotNullOfOrNull { rx.find(it.url) } }.getOrNull()
            ?.let { "${it.groupValues[1]}/Items/${it.groupValues[2].replace("-", "")}/Images/Primary?fillWidth=500&quality=80" }.orEmpty()
    }

    private val episodeCache = HashMap<String, List<Episode>>()

    suspend fun episodes(a: Anime, season: Int): List<Episode> = withContext(Dispatchers.IO) {
        val key = "${a.name}|$season"
        synchronized(episodeCache) { episodeCache[key] }?.let { return@withContext it }
        var list = emptyList<Episode>()
        if (a.tmdb > 0) list = runCatching {
            JSONObject(http("https://api.themoviedb.org/3/tv/${a.tmdb}/season/$season?api_key=$TMDB_KEY&language=pt-BR"))
                .optJSONArray("episodes").objects().filter(::aired).map {
                    val still = it.str("still_path")
                    Episode(
                        it.optInt("episode_number"), it.str("name"), it.str("overview"),
                        if (still.isEmpty()) "" else "https://image.tmdb.org/t/p/w500$still", it.optInt("runtime")
                    )
                }
        }.getOrDefault(emptyList())
        if (list.isEmpty()) list = runCatching {
            afEpisodes(a).filter { it.optInt("season", 1) == season }
                .map { Episode(it.optInt("number"), it.str("title"), it.str("synopsis"), it.str("still_src")) }
        }.getOrDefault(emptyList())
        if (a.tmdb == 0 && season == 1) {
            val x = extra(a)
            if (!x.sequel && x.view.tmdb > 0) {
                // fotos, nome e duração do TMDB, mas só dos episódios que o AnimeFire tem
                val more = runCatching {
                    JSONObject(http("https://api.themoviedb.org/3/tv/${x.view.tmdb}/season/1?api_key=$TMDB_KEY&language=pt-BR"))
                        .optJSONArray("episodes").objects().associateBy { it.optInt("episode_number") }
                }.getOrDefault(emptyMap())
                list = list.map { e ->
                    val t = more[e.number] ?: return@map e
                    val still = t.str("still_path")
                    Episode(
                        e.number, e.title.ifEmpty { t.str("name") }, e.overview,
                        if (still.isEmpty()) e.image else "https://image.tmdb.org/t/p/w500$still", t.optInt("runtime")
                    )
                }
            }
        }
        list = list.distinctBy { it.number }
        if (list.isNotEmpty()) synchronized(episodeCache) { episodeCache[key] = list }
        list
    }

    /** episódio que já foi ao ar (o TMDB lista também os que ainda vão sair) */
    private fun aired(e: JSONObject): Boolean {
        val date = e.str("air_date")
        if (date.isEmpty()) return e.str("still_path").isNotEmpty()
        return date <= java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    }

    // ---- novos episódios (AniList diz o que saiu; só entra o que já tem vídeo) ----
    class News(
        val anime: String, val season: Int, val number: Int, val title: String,
        val image: String, val audio: String, val at: Long
    ) {
        val dubbed get() = audio.contains("dublado", true)
    }

    private const val NEWS_TTL = 60 * 60_000L
    private val SEASON_END = Regex("(?i)\\s*(\\b\\d+(st|nd|rd|th) season\\b|\\bseason \\d+\\b|\\bpart \\d+\\b|\\bcour \\d+\\b|\\s[2-9]$|\\s(ii|iii|iv)$).*$")

    fun savedNews(ctx: Context): List<News> = runCatching {
        JSONArray(File(ctx.filesDir, "novos.json").readText()).objects().map {
            News(it.str("anime"), it.optInt("s"), it.optInt("n"), it.str("title"), it.str("image"), it.str("audio"), it.optLong("at"))
        }
    }.getOrDefault(emptyList())

    suspend fun news(ctx: Context, lib: Library): List<News> = withContext(Dispatchers.IO) {
        val file = File(ctx.filesDir, "novos.json")
        val old = savedNews(ctx)
        if (old.isNotEmpty() && System.currentTimeMillis() - file.lastModified() < NEWS_TTL) return@withContext old
        val found = runCatching { findNews(ctx, lib) }.getOrDefault(emptyList())
        if (found.isEmpty()) return@withContext old
        runCatching {
            val out = JSONArray()
            found.forEach {
                out.put(JSONObject().put("anime", it.anime).put("s", it.season).put("n", it.number).put("title", it.title)
                    .put("image", it.image).put("audio", it.audio).put("at", it.at))
            }
            file.writeText(out.toString())
        }
        found
    }

    private suspend fun findNews(ctx: Context, lib: Library): List<News> {
        val now = System.currentTimeMillis() / 1000
        val query = "query($" + "f:Int,$" + "t:Int){Page(perPage:50){airingSchedules(airingAt_greater:$" + "f,airingAt_lesser:$" +
            "t,sort:TIME_DESC){airingAt media{isAdult popularity countryOfOrigin title{romaji english native}}}}}"
        val body = JSONObject().put("query", query).put("variables", JSONObject().put("f", now - 8 * 86400).put("t", now - 3600))
        val list = JSONObject(http("https://graphql.anilist.co", body.toString())).getJSONObject("data")
            .getJSONObject("Page").optJSONArray("airingSchedules").objects()
        fun key(t: String) = loose(t).replace(" ", "")
        val index = HashMap<String, Anime>()
        lib.all.forEach { a ->
            if (!a.movie) (listOf(a.name) + a.alt).forEach { t ->
                val k = key(t)
                val other = index[k]
                if (k.isNotEmpty() && (other == null || (other.tmdb == 0 && a.tmdb > 0))) index[k] = a
            }
        }
        val hits = LinkedHashMap<String, Pair<Anime, Long>>()
        for (x in list) {
            val m = x.optJSONObject("media") ?: continue
            if (m.optBoolean("isAdult") || m.str("countryOfOrigin") != "JP" || m.optInt("popularity") < 2000) continue
            val t = m.optJSONObject("title") ?: continue
            val titles = listOf(t.str("english"), t.str("romaji"), t.str("native")).filter { it.isNotEmpty() }
            val a = titles.firstNotNullOfOrNull { index[key(it)] }
                ?: titles.firstNotNullOfOrNull { index[key(it.replace(SEASON_END, ""))] }
                ?: continue
            hits.putIfAbsent(a.name, a to x.optLong("airingAt") * 1000)
            if (hits.size >= 16) break
        }
        // de 4 em 4, pra ir rápido sem afogar os servidores
        return hits.values.chunked(4).flatMap { group ->
            kotlinx.coroutines.coroutineScope {
                group.map { (a, at) -> async(Dispatchers.IO) { runCatching { newsOf(ctx, a, at) }.getOrDefault(emptyList()) } }.awaitAll()
            }.flatten()
        }.sortedByDescending { it.at }
    }

    private suspend fun newsOf(ctx: Context, a: Anime, at: Long): List<News> {
        val view = extra(a).view
        if (view.tmdb <= 0) return emptyList()
        fun api(path: String) = JSONObject(http("https://api.themoviedb.org/3/tv/${view.tmdb}$path?api_key=$TMDB_KEY&language=pt-BR"))
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        fun near(e: JSONObject) = e.str("air_date").let { it.isNotEmpty() && kotlin.math.abs(day.parse(it)!!.time - at) < 6 * 86_400_000L }
        val tv = api("")
        val episode = tv.optJSONObject("last_episode_to_air")?.takeIf(::near)
            ?: tv.optJSONArray("seasons").objects().map { it.optInt("season_number") }.filter { it > 0 }.sortedDescending().take(2)
                .firstNotNullOfOrNull { s -> api("/season/$s").optJSONArray("episodes").objects().lastOrNull(::near) }
            ?: return emptyList()
        val season = episode.optInt("season_number")
        var number = episode.optInt("episode_number")

        // o último que saiu pode ainda não ter vídeo: aí mostra o anterior
        var sources = sources(ctx, a, season, number)
        if (sources.isEmpty() && number > 1) sources = sources(ctx, a, season, --number)
        if (sources.isEmpty()) return emptyList()

        fun card(n: Int, audio: String, time: Long): News {
            val e = if (n == episode.optInt("episode_number")) episode
                else runCatching { api("/season/$season/episode/$n") }.getOrDefault(JSONObject())
            val still = e.str("still_path")
            val image = if (still.isEmpty()) view.backdrop.ifEmpty { a.poster } else "https://image.tmdb.org/t/p/w500$still"
            return News(a.name, season, n, e.str("name"), image, audio, time)
        }

        val dub = sources.firstOrNull { it.audio.contains("dublado", true) }
        if (dub != null) return listOf(card(number, dub.audio, at))
        val out = arrayListOf(card(number, sources.first().audio, at))
        // a dublagem costuma vir semanas depois: procura o último episódio dublado
        val af = runCatching { afEpisodes(a) }.getOrDefault(emptyList())
        val links = runCatching { JSONObject(File(ctx.filesDir, "links.json").readText()) }.getOrDefault(JSONObject())
        val key = plain(a.name).replace(Regex("\\s+"), " ")
        fun dubbed(n: Int): Boolean =
            links.optJSONArray("$key::S$season::E$n").objects().any { it.str("audio").contains("dublado", true) } ||
                runCatching { afStreams(af, season, n).any { it.audio == "Dublado" } }.getOrDefault(false)
        if (number > 1 && dubbed(1)) {
            var low = 1
            var high = number - 1
            while (low < high) {
                val mid = (low + high + 1) / 2
                if (dubbed(mid)) low = mid else high = mid - 1
            }
            // quando o dublado avança, ele volta pro começo da fileira
            val prefs = ctx.getSharedPreferences("dubs", Context.MODE_PRIVATE)
            val before = prefs.getString("$key::$season", null)?.split('|')
            val last = before?.getOrNull(0)?.toIntOrNull()
            val time = when {
                last == null -> at - 1
                low > last -> System.currentTimeMillis()
                else -> before.getOrNull(1)?.toLongOrNull() ?: (at - 1)
            }
            prefs.edit().putString("$key::$season", "$low|$time").apply()
            out.add(card(low, "Dublado", time))
        }
        return out
    }

    // ---- AnimeFire (mesma fonte automática do site) ----
    private var afList: List<JSONObject>? = null

    private fun af(path: String) = JSONObject(http("$AF_WORKER/?path=${Uri.encode(path)}")).getJSONObject("data")

    private fun afId(a: Anime): String? {
        if (a.afId.isNotEmpty()) return a.afId
        val list = afList ?: JSONObject(http(LIB + "biblioteca_animefire%20(1).json"))
            .optJSONArray("animes").objects().also { afList = it }
        val n = plain(a.name)
        val hit = list.firstOrNull { o -> titlesOf(o).any { plain(it) == n } }
            ?: list.firstOrNull { o -> titlesOf(o).any { loose(it) == loose(n) } }
        return hit?.str("id")
    }

    private fun afEpisodes(a: Anime): List<JSONObject> {
        val id = afId(a) ?: return emptyList()
        return af("/anime/$id?v=3").optJSONArray("episodes").objects()
    }

    suspend fun afSeasons(a: Anime): Int = withContext(Dispatchers.IO) {
        runCatching { afEpisodes(a).maxOfOrNull { it.optInt("season", 1) } ?: 1 }.getOrDefault(1)
    }

    private fun afSources(a: Anime, season: Int, number: Int) = afStreams(afEpisodes(a), season, number)

    private fun afStreams(eps: List<JSONObject>, season: Int, number: Int): List<Source> {
        val numeric = eps.any { it.opt("season") is Number }
        val hit = eps.firstOrNull { if (numeric) it.optInt("season") == season && it.optInt("number") == number else season == 1 && it.optInt("number") == number }
            ?: return emptyList()
        return af("/episode/${hit.str("id")}?v=3").optJSONArray("streams").objects()
            // várias resoluções do mesmo áudio vêm separadas: a maior primeiro
            .sortedByDescending { it.optJSONArray("qualities")?.optString(0).orEmpty().filter(Char::isDigit).toIntOrNull() ?: 0 }
            .map {
            val audio = if (it.str("audio").contains("dub", true)) "Dublado" else "Japonês"
            Source(audio, it.str("url"), "")
        }.filter { it.url.startsWith("http") }.distinctBy { it.audio }
    }

    // ---- links cadastrados no Firestore ----
    private var token = ""
    private var tokenAt = 0L

    @Synchronized
    private fun idToken(ctx: Context): String {
        if (token.isNotEmpty() && System.currentTimeMillis() - tokenAt < 50 * 60_000L) return token
        val prefs = ctx.getSharedPreferences("capy", Context.MODE_PRIVATE)
        val saved = prefs.getString("refresh", null)
        val refreshed = if (saved == null) null else runCatching {
            JSONObject(
                http(
                    "https://securetoken.googleapis.com/v1/token?key=$FB_KEY",
                    "grant_type=refresh_token&refresh_token=${Uri.encode(saved)}", "application/x-www-form-urlencoded"
                )
            )
        }.getOrNull()
        if (refreshed != null) {
            token = refreshed.getString("id_token")
        } else {
            val r = JSONObject(http("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$FB_KEY", "{\"returnSecureToken\":true}"))
            token = r.getString("idToken")
            prefs.edit().putString("refresh", r.getString("refreshToken")).apply()
        }
        tokenAt = System.currentTimeMillis()
        return token
    }

    private fun value(v: JSONObject): Any? = when {
        v.has("stringValue") -> v.getString("stringValue")
        v.has("mapValue") -> JSONObject().also { out ->
            val f = v.getJSONObject("mapValue").optJSONObject("fields") ?: JSONObject()
            f.keys().forEach { out.put(it, value(f.getJSONObject(it))) }
        }
        v.has("arrayValue") -> JSONArray().also { out ->
            v.getJSONObject("arrayValue").optJSONArray("values").objects().forEach { out.put(value(it)) }
        }
        else -> null
    }

    private fun saved(ctx: Context, a: Anime, season: Int, number: Int): List<Source> {
        val key = "${plain(a.name).replace(Regex("\\s+"), " ")}::S$season::E$number"
        val docId = Uri.encode(key, "!*'()").take(900)
        val url = "https://firestore.googleapis.com/v1/projects/$FB_PROJECT/databases/(default)/documents/overrides/${Uri.encode(docId, "!*'()")}"
        // primeiro o link atual no banco; se não achar ou o banco falhar, a lista guardada no aparelho
        val live = runCatching {
            if (Supa.on) return@runCatching Supa.link(ctx, key)
            JSONObject(http(url, token = idToken(ctx))).optJSONObject("fields")?.optJSONObject("list")?.let { value(it) } as? JSONArray
        }
        val list = live.getOrNull() ?: runCatching { JSONObject(File(ctx.filesDir, "links.json").readText()).optJSONArray(key) }.getOrNull()
        return list.objects().map {
            Source(it.str("audio").ifEmpty { "Dublado" }, it.str("url"), it.optJSONObject("sub")?.takeIf { s -> s.str("type") == "url" }?.str("data") ?: "")
        }.filter { it.url.startsWith("http") }
    }

    /** Links cadastrados primeiro; o automático completa o áudio que faltar. */
    suspend fun sources(ctx: Context, a: Anime, season: Int, number: Int): List<Source> = withContext(Dispatchers.IO) {
        val manual = runCatching { saved(ctx, a, season, number) }.getOrDefault(emptyList()).distinctBy { it.audio }
        val auto = if (manual.any { it.audio == "Dublado" }) emptyList()
        else runCatching { afSources(a, season, number) }.getOrDefault(emptyList())
        (manual + auto.filter { x -> manual.none { it.audio == x.audio } }).sortedBy { if (it.audio == "Dublado") 0 else 1 }
    }

    /** o link do AnimeFire vem disfarçado (.jpg) e pode ser uma playlist HLS: olha o começo do arquivo */
    suspend fun isPlaylist(url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 4000
            c.readTimeout = 4000
            c.setRequestProperty("Range", "bytes=0-63")
            try {
                c.inputStream.use { input ->
                    val buffer = ByteArray(64)
                    var size = 0
                    while (size < buffer.size) {
                        val n = input.read(buffer, size, buffer.size - size)
                        if (n < 0) break
                        size += n
                    }
                    String(buffer, 0, size).trimStart('\uFEFF', ' ', '\r', '\n').startsWith("#EXTM3U")
                }
            } finally {
                c.disconnect()
            }
        }.getOrDefault(false)
    }

    // ---- quem só existe no AnimeFire: completa com o TMDB (nome, sinopse, gêneros, fotos) ----
    private val extras = java.util.concurrent.ConcurrentHashMap<String, Extra>()
    private val SEQUEL = Regex("(?i)(season|temporada|part|cour)\\b|\\s(\\d+|II|III|IV)\\s*(\\(.*\\))?$")

    class Extra(val view: Anime, val title: String, val sequel: Boolean)

    suspend fun extra(a: Anime): Extra = withContext(Dispatchers.IO) {
        if (a.tmdb > 0) return@withContext Extra(a, a.name, false)
        extras[a.name]?.let { return@withContext it }
        val names = (listOf(a.name) + a.alt).map { it.replace(Regex("(?i)\\s*\\((dublado|legendado)\\)"), "").trim() }.filter { it.isNotEmpty() }.distinct()
        val sequel = names.any { SEQUEL.containsMatchIn(it) }
        val found = runCatching {
            val wanted = names.map { loose(it).replace(" ", "") }.toSet()
            var id = 0
            for (n in names.map { it.replace(Regex("(?i)\\s*(\\d+(st|nd|rd|th) season|season \\d+|part \\d+)"), "") }.distinct().take(3)) {
                val list = JSONObject(http("https://api.themoviedb.org/3/search/tv?api_key=$TMDB_KEY&language=pt-BR&query=${Uri.encode(n)}"))
                    .optJSONArray("results").objects().filter { r ->
                        val g = r.optJSONArray("genre_ids")
                        r.str("original_language") in setOf("ja", "zh", "ko") && g != null && (0 until g.length()).any { g.optInt(it) == 16 }
                    }
                // nome igual, ou o único anime que a busca achou
                val hit = list.firstOrNull { loose(it.str("name")).replace(" ", "") in wanted || loose(it.str("original_name")).replace(" ", "") in wanted }
                    ?: list.singleOrNull()
                if (hit != null) { id = hit.optInt("id"); break }
            }
            if (id == 0) return@runCatching Extra(a, a.name, sequel)
            val o = JSONObject(http("https://api.themoviedb.org/3/tv/$id?api_key=$TMDB_KEY&language=pt-BR"))
            val overview = o.str("overview").ifEmpty {
                JSONObject(http("https://api.themoviedb.org/3/tv/$id?api_key=$TMDB_KEY&language=en-US")).str("overview")
            }
            val back = o.str("backdrop_path")
            val view = a.copy(
                tmdb = id, overview = overview,
                year = o.str("first_air_date").take(4).ifEmpty { a.year },
                genres = o.optJSONArray("genres").objects().map { it.str("name") },
                backdrop = if (back.isEmpty()) a.backdrop else "https://image.tmdb.org/t/p/w1280$back"
            )
            Extra(view, if (sequel) a.name else o.str("name").ifEmpty { a.name }, sequel)
        }.getOrNull() ?: return@withContext Extra(a, a.name, sequel) // sem internet: tenta de novo depois
        extras[a.name] = found
        found
    }

    private fun isServer(url: String) = Regex("anistream\\.biz/videos/[^?]+\\.m3u8", RegexOption.IGNORE_CASE).containsMatchIn(url)

    /** Cada reprodução usa uma sessão própria no servidor; devolve (link, link pra encerrar). */
    fun session(ctx: Context, url: String): Pair<String, String?> {
        if (!isServer(url)) return url to null
        val prefs = ctx.getSharedPreferences("capy", Context.MODE_PRIVATE)
        val device = prefs.getString("device", null)
            ?: ("capy-app-" + UUID.randomUUID().toString().take(12)).also { prefs.edit().putString("device", it).apply() }
        val play = UUID.randomUUID().toString().replace("-", "")
        val uri = Uri.parse(url)
        val q = LinkedHashMap<String, String>()
        uri.queryParameterNames.forEach { q[it] = uri.getQueryParameter(it) ?: "" }
        q["DeviceId"] = device
        q["PlaySessionId"] = play
        q["MinSegments"] = "1"
        if (q["AudioCodec"] in listOf("copy", "opus", "vorbis")) q["AudioCodec"] = "aac"
        val out = uri.buildUpon().clearQuery()
        q.forEach { (k, v) -> out.appendQueryParameter(k, v) }
        val stop = uri.buildUpon().path("/Videos/ActiveEncodings").clearQuery()
            .appendQueryParameter("deviceId", device).appendQueryParameter("playSessionId", play)
            .appendQueryParameter("ApiKey", q["ApiKey"] ?: "")
        return out.build().toString() to stop.build().toString()
    }

    fun endSession(url: String) {
        Thread {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.requestMethod = "DELETE"
                c.responseCode
                c.disconnect()
            }
        }.start()
    }
}
