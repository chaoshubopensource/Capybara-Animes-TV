package com.capybara.animes

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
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
    val overview: String, val year: String, val genres: List<String>, val rating: Double, val seasons: Int
) {
    /** nome já preparado pra busca: calculado uma vez, fora da tela */
    val key: String = plain(name)
}

class Library(val all: List<Anime>, val rows: List<Pair<String, List<Anime>>>, val hero: Anime?, val best: List<Anime>)

private val POPULAR = listOf(
    "Attack on Titan", "Demon Slayer", "Jujutsu Kaisen", "Frieren", "Death Note", "Hunter x Hunter", "Naruto",
    "One Piece", "Solo Leveling", "Dandadan", "Fullmetal Alchemist", "Steins;Gate", "Chainsaw Man", "Spy x Family"
)

private val MARKS = Regex("\\p{Mn}+")
data class Episode(val number: Int, val title: String, val overview: String, val image: String)
data class Source(val audio: String, val url: String, val sub: String)

private const val LIB = "https://raw.githubusercontent.com/chaoshubopensource/bibliotecadeanimes/refs/heads/main/"
private const val AF_WORKER = "https://animefirescraper.heitorsoaresgamera.workers.dev"
private const val TMDB_KEY = "7c7ebecdd7283c6934d2364c31a1f173"
private const val FB_KEY = "AIzaSyDOgirL-EZqUt-2yKp_SiI96YkGXi5qtmA"
private const val FB_PROJECT = "mochianimes-45813"

fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    .replace(MARKS, "").lowercase().trim()
private fun loose(s: String) = plain(s).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)
private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun http(url: String, body: String? = null, type: String = "application/json", token: String? = null): String {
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

    /** Monta a tela inicial fora da thread da tela: era isso que travava o app. */
    private fun build(list: List<Anime>): Library {
        val popular = POPULAR.mapNotNull { n ->
            val k = plain(n)
            list.firstOrNull { it.key == k } ?: list.firstOrNull { it.key.startsWith(k) }
        }.distinct()
        val best = list.filter { it.poster.isNotEmpty() && it.rating <= 9.2 }.sortedByDescending { it.rating }
        val good = best.filter { it.rating >= 7.5 }
        fun genre(vararg g: String) = good.asSequence().filter { a -> !a.movie && a.genres.any { it in g } }.take(30).toList()
        val rows = listOf(
            "Populares" to popular,
            "Ação e aventura" to genre("Action & Adventure", "Ação", "Aventura"),
            "Comédia" to genre("Comédia"),
            "Mistério e suspense" to genre("Mistério", "Thriller", "Crime"),
            "Fantasia e ficção" to genre("Sci-Fi & Fantasy", "Fantasia", "Ficção científica"),
            "Drama" to genre("Drama"),
            "Filmes" to good.asSequence().filter { it.movie }.take(30).toList()
        ).filter { it.second.isNotEmpty() }
        return Library(list, rows, popular.randomOrNull() ?: list.firstOrNull(), best.take(60))
    }

    private fun parse(json: String): List<Anime> = JSONObject(json).getJSONArray("animes").objects().map { o ->
        val g = o.optJSONArray("genres")
        Anime(
            o.str("name"), o.optInt("tmdb_id"), o.str("type") == "movie", o.str("poster"), o.str("backdrop"),
            o.str("overview"), o.str("year"), if (g == null) emptyList() else (0 until g.length()).map { g.getString(it) },
            o.optDouble("rating", 0.0), o.optInt("seasons", 1).coerceAtLeast(1)
        )
    }.filter { it.name.isNotEmpty() && (it.genres.isEmpty() || "Animação" in it.genres) }

    /** Abre com a cópia salva (ou a que veio dentro do app) e atualiza por trás. */
    suspend fun load(ctx: Context, onReady: (Library) -> Unit) = withContext(Dispatchers.IO) {
        val file = File(ctx.filesDir, "catalogo.json")
        if (library == null) {
            val local = runCatching { parse(file.readText()) }.getOrNull()
                ?: runCatching { parse(ctx.assets.open("catalogo.json").bufferedReader().use { it.readText() }) }.getOrNull()
            if (!local.isNullOrEmpty()) library = build(local)
        }
        library?.let(onReady)
        val fresh = !file.exists() || System.currentTimeMillis() - file.lastModified() > 6 * 3600_000L
        if (fresh || library == null) {
            val text = http(LIB + "biblioteca_completa.json")
            val list = parse(text)
            file.writeText(text)
            // com a tela já aberta, a novidade entra na próxima vez (não troca tudo no meio do uso)
            if (library == null) {
                build(list).let { library = it; onReady(it) }
            }
        }
    }

    private val episodeCache = HashMap<String, List<Episode>>()

    suspend fun episodes(a: Anime, season: Int): List<Episode> = withContext(Dispatchers.IO) {
        val key = "${a.name}|$season"
        synchronized(episodeCache) { episodeCache[key] }?.let { return@withContext it }
        var list = emptyList<Episode>()
        if (a.tmdb > 0) list = runCatching {
            JSONObject(http("https://api.themoviedb.org/3/tv/${a.tmdb}/season/$season?api_key=$TMDB_KEY&language=pt-BR"))
                .optJSONArray("episodes").objects().map {
                    val still = it.str("still_path")
                    Episode(
                        it.optInt("episode_number"), it.str("name"), it.str("overview"),
                        if (still.isEmpty()) "" else "https://image.tmdb.org/t/p/w500$still"
                    )
                }
        }.getOrDefault(emptyList())
        if (list.isEmpty()) list = runCatching {
            afEpisodes(a).filter { it.optInt("season", 1) == season }
                .map { Episode(it.optInt("number"), it.str("title"), it.str("synopsis"), it.str("still_src")) }
        }.getOrDefault(emptyList())
        if (list.isNotEmpty()) synchronized(episodeCache) { episodeCache[key] = list }
        list
    }

    // ---- AnimeFire (mesma fonte automática do site) ----
    private var afList: List<JSONObject>? = null

    private fun af(path: String) = JSONObject(http("$AF_WORKER/?path=${Uri.encode(path)}")).getJSONObject("data")

    private fun afId(a: Anime): String? {
        val list = afList ?: JSONObject(http(LIB + "biblioteca_animefire%20(1).json"))
            .optJSONArray("animes").objects().also { afList = it }
        val hash = Regex("/([a-zA-Z0-9]{20,})\\.(?:jpg|png|webp)")
        val h = hash.find(a.poster)?.groupValues?.get(1)
        fun titles(o: JSONObject) = o.optJSONObject("titles")?.let { t -> t.keys().asSequence().map { plain(t.str(it)) }.toList() } ?: emptyList()
        val n = plain(a.name)
        val hit = (if (h != null) list.firstOrNull { hash.find(it.str("poster_src"))?.groupValues?.get(1) == h } else null)
            ?: list.firstOrNull { n in titles(it) }
            ?: list.firstOrNull { o -> titles(o).any { loose(it) == loose(n) } }
        return hit?.str("id")
    }

    private fun afEpisodes(a: Anime): List<JSONObject> {
        val id = afId(a) ?: return emptyList()
        return af("/anime/$id?v=3").optJSONArray("episodes").objects()
    }

    private fun afSources(a: Anime, season: Int, number: Int): List<Source> {
        val eps = afEpisodes(a)
        val numeric = eps.any { it.opt("season") is Number }
        val hit = eps.firstOrNull { if (numeric) it.optInt("season") == season && it.optInt("number") == number else season == 1 && it.optInt("number") == number }
            ?: return emptyList()
        return af("/episode/${hit.str("id")}?v=3").optJSONArray("streams").objects().map {
            val audio = if (it.str("audio").contains("dub", true)) "Dublado" else "Japonês"
            Source(audio, it.str("url"), "")
        }.filter { it.url.startsWith("http") }.distinctBy { it.audio }
    }

    // ---- links cadastrados no Firestore ----
    private var token = ""
    private var tokenAt = 0L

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
        val doc = try {
            JSONObject(http(url, token = idToken(ctx)))
        } catch (e: java.io.IOException) {
            if (e.message == "HTTP 404") return emptyList()
            throw e
        }
        val list = doc.optJSONObject("fields")?.optJSONObject("list")?.let { value(it) } as? JSONArray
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
