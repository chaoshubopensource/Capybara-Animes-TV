package com.capybara.animes

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Banco no Supabase. Enquanto URL_BASE estiver vazia, o app continua no Firebase.
 * KEY é a chave pública (publishable/anon), nunca a secret.
 */
object Supa {
    private const val URL_BASE = ""
    private const val KEY = ""
    val on get() = URL_BASE.isNotEmpty() && KEY.isNotEmpty()

    private var token = ""
    private var tokenAt = 0L
    private var tokenKind = ""

    private fun call(method: String, path: String, body: String? = null, bearer: String? = null, prefer: String? = null): String {
        val c = URL(URL_BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("apikey", KEY)
        if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
        if (prefer != null) c.setRequestProperty("Prefer", prefer)
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("supa", Context.MODE_PRIVATE)

    private fun keep(ctx: Context, kind: String, r: JSONObject): String {
        token = r.getString("access_token")
        tokenAt = System.currentTimeMillis()
        tokenKind = kind
        prefs(ctx).edit().putString(kind, r.getString("refresh_token")).apply()
        return token
    }

    /** kind "anon" = quem usa o app; "adm" = login do painel */
    @Synchronized
    private fun auth(ctx: Context, kind: String = "anon"): String {
        if (token.isNotEmpty() && tokenKind == kind && System.currentTimeMillis() - tokenAt < 50 * 60_000L) return token
        val saved = prefs(ctx).getString(kind, null)
        if (saved != null) try {
            return keep(ctx, kind, JSONObject(call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", saved).toString())))
        } catch (e: java.io.IOException) {
            // sem internet não é motivo pra criar outra conta anônima
            if (e.message !in listOf("HTTP 400", "HTTP 401", "HTTP 403")) throw e
        }
        if (kind == "adm") throw Exception("entre como admin")
        return keep(ctx, kind, JSONObject(call("POST", "/auth/v1/signup", "{}")))
    }

    fun uid(ctx: Context): String {
        val part = auth(ctx).split('.')[1]
        return JSONObject(String(android.util.Base64.decode(part, android.util.Base64.URL_SAFE))).getString("sub")
    }

    private fun rows(text: String) = JSONArray(text).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k)
    private fun q(v: String) = Uri.encode(v)

    // ---- comentários ----
    fun comments(ctx: Context, thread: String, limit: Int): List<Comment> =
        rows(call("GET", "/rest/v1/comments?thread=eq.${q(thread)}&order=created_at.desc&limit=$limit", bearer = auth(ctx))).map { r ->
            val by = r.optJSONArray("liked_by") ?: JSONArray()
            val at = runCatching {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(r.s("created_at"))!!.time
            }.getOrDefault(System.currentTimeMillis())
            Comment(r.s("id"), r.s("text"), r.s("name"), r.s("avatar"), r.s("uid"), at, by.length(), (0 until by.length()).map { by.getString(it) }, r.s("parent"))
        }

    fun comment(ctx: Context, thread: String, text: String, name: String, avatar: String, parent: String) {
        val row = JSONObject().put("thread", thread).put("text", text).put("name", name).put("avatar", avatar)
        if (parent.isNotEmpty()) row.put("parent", parent)
        call("POST", "/rest/v1/comments", row.toString(), auth(ctx))
    }

    fun like(ctx: Context, id: String, on: Boolean) {
        call("POST", "/rest/v1/rpc/curtir", JSONObject().put("comment_id", id).put("ligado", on).toString(), auth(ctx))
    }

    fun delete(ctx: Context, id: String) {
        call("DELETE", "/rest/v1/comments?id=eq.${q(id)}", bearer = auth(ctx))
    }

    fun count(ctx: Context, thread: String): Int = rows(call("GET", "/rest/v1/comments?thread=eq.${q(thread)}&select=id", bearer = auth(ctx))).size

    // ---- links ----
    fun link(ctx: Context, key: String, kind: String = "anon"): JSONArray? =
        rows(call("GET", "/rest/v1/overrides?key=eq.${q(key)}&select=list", bearer = auth(ctx, kind))).firstOrNull()?.optJSONArray("list")

    fun links(ctx: Context, kind: String = "anon"): HashMap<String, JSONArray> {
        val out = HashMap<String, JSONArray>()
        var from = 0
        do {
            val page = rows(call("GET", "/rest/v1/overrides?select=key,list&order=key&limit=1000&offset=$from", bearer = auth(ctx, kind)))
            page.forEach { out[it.s("key")] = it.optJSONArray("list") ?: JSONArray() }
            from += page.size
        } while (page.size == 1000)
        return out
    }

    // ---- painel admin ----
    fun logged(ctx: Context) = prefs(ctx).getString("adm", null) != null

    fun login(ctx: Context, email: String, password: String) {
        val body = JSONObject().put("email", email).put("password", password).toString()
        keep(ctx, "adm", JSONObject(call("POST", "/auth/v1/token?grant_type=password", body)))
    }

    fun logout(ctx: Context) {
        token = ""
        prefs(ctx).edit().remove("adm").apply()
    }

    fun save(ctx: Context, rows: List<Pair<String, JSONArray>>) {
        for (part in rows.chunked(200)) {
            val body = JSONArray(part.map { JSONObject().put("key", it.first).put("list", it.second) })
            call("POST", "/rest/v1/overrides?on_conflict=key", body.toString(), auth(ctx, "adm"), "resolution=merge-duplicates")
        }
    }

    fun reports(ctx: Context): List<JSONObject> =
        rows(call("GET", "/rest/v1/reports?order=created_at.desc&limit=200", bearer = auth(ctx, "adm"))).onEach { it.put("at", it.s("created_at").take(10)) }

    fun reportStatus(ctx: Context, id: String, status: String) {
        call("PATCH", "/rest/v1/reports?id=eq.${q(id)}", JSONObject().put("status", status).toString(), auth(ctx, "adm"))
    }
}
