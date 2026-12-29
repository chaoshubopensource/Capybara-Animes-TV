package com.capybara.animes

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class Profile(val id: String, val name: String, val avatar: String)
data class Cont(val name: String, val s: Int, val n: Int, val t: Int, val d: Int)

val GUEST = Profile("guest", "Convidado", "")

/** Perfis, continuar assistindo, minha lista e preferências (guardados no aparelho). */
object Store {
    private lateinit var p: SharedPreferences
    /** muda a cada gravação: é o que faz a tela se redesenhar */
    var version by mutableIntStateOf(0)
        private set
    var me: Profile = GUEST
    var chosen = false

    fun init(ctx: Context) {
        p = ctx.applicationContext.getSharedPreferences("capy", Context.MODE_PRIVATE)
    }

    private fun array(k: String) = runCatching { JSONArray(p.getString(k, "[]")) }.getOrDefault(JSONArray())
    private fun objects(k: String) = array(k).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
    private fun strings(k: String) = array(k).let { a -> (0 until a.length()).map { a.optString(it) } }
    private fun save(k: String, v: String) {
        p.edit().putString(k, v).apply()
        version++
    }
    private fun key(k: String) = "${me.id}:$k"

    fun profiles(): List<Profile> = objects("profiles").map { Profile(it.optString("id"), it.optString("name"), it.optString("av")) }
    private fun saveProfiles(l: List<Profile>) =
        save("profiles", JSONArray(l.map { JSONObject().put("id", it.id).put("name", it.name).put("av", it.avatar) }).toString())

    fun guest() = GUEST.copy(avatar = p.getString("guestAv", "").orEmpty())
    fun upsert(x: Profile) {
        if (x.id == GUEST.id) return save("guestAv", x.avatar)
        val l = profiles()
        saveProfiles(if (l.any { it.id == x.id }) l.map { if (it.id == x.id) x else it } else l + x)
        if (me.id == x.id) me = x
    }
    fun delete(x: Profile) {
        p.edit().remove("${x.id}:cont").remove("${x.id}:list").remove("${x.id}:seen").remove("${x.id}:likes").apply()
        saveProfiles(profiles().filter { it.id != x.id })
    }

    fun cont(): List<Cont> = objects(key("cont")).map {
        Cont(it.optString("name"), it.optInt("s", 1), it.optInt("n", 1), it.optInt("t"), it.optInt("d"))
    }
    private fun saveCont(l: List<Cont>) = save(
        key("cont"),
        JSONArray(l.take(20).map { JSONObject().put("name", it.name).put("s", it.s).put("n", it.n).put("t", it.t).put("d", it.d) }).toString()
    )
    fun put(c: Cont) {
        saveCont(listOf(c) + cont().filter { it.name != c.name })
        if (c.d > 0 && c.t > c.d * 0.85) markSeen(c.name, c.s, c.n)
    }
    fun remove(name: String) = saveCont(cont().filter { it.name != name })

    fun seen(): Set<String> = strings(key("seen")).toHashSet()
    fun markSeen(name: String, s: Int, n: Int) {
        val l = strings(key("seen"))
        val k = "$name::$s::$n"
        if (k !in l) save(key("seen"), JSONArray((l + k).takeLast(2000)).toString())
    }

    fun list(): List<String> = strings(key("list"))
    fun toggleList(name: String) {
        val l = list()
        save(key("list"), JSONArray(if (name in l) l - name else listOf(name) + l).toString())
    }

    fun likes(): Set<String> = strings(key("likes")).toHashSet()
    fun toggleLike(name: String) {
        val l = strings(key("likes"))
        save(key("likes"), JSONArray(if (name in l) l - name else l + name).toString())
    }

    /** animes já assistidos, do mais recente pro mais antigo */
    fun history(): List<String> = strings(key("seen")).asReversed().map { it.substringBefore("::") }.distinct()

    var color: Int
        get() = p.getInt("color", 5)
        set(v) {
            p.edit().putInt("color", v).apply()
            version++
        }

    fun sub(dub: Boolean) = p.getBoolean(if (dub) "subDub" else "subOn", !dub)
    fun setSub(dub: Boolean, on: Boolean) = p.edit().putBoolean(if (dub) "subDub" else "subOn", on).apply()
}
