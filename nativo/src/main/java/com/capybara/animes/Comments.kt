package com.capybara.animes

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class Comment(
    val id: String, val text: String, val name: String, val avatar: String, val uid: String,
    val at: Long, val likes: Int, val likedBy: List<String>, val parent: String
)

/** mesmos nomes de conversa do site, então os comentários aparecem nos dois */
private fun key(a: Anime) = if (a.tmdb > 0) a.tmdb.toString()
    else Base64.encodeToString(a.name.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
fun thAnime(a: Anime) = "a_${if (a.movie) "m" else "t"}_${key(a)}"
fun thEpisode(a: Anime, s: Int, n: Int) = "e_${key(a)}_${s}_$n"

private val GIF = Regex("^https://([a-z0-9-]+\\.)*(nekos\\.best|klipy\\.com|giphy\\.com|tenor\\.com)/[^\\s\"'<>]+\\.(gif|webp)$", RegexOption.IGNORE_CASE)

private fun ago(t: Long): String {
    val m = (System.currentTimeMillis() - t) / 60000
    return when {
        m < 1 -> "agora"
        m < 60 -> "há $m min"
        m < 1440 -> "há ${m / 60} h"
        else -> "há ${m / 1440} d"
    }
}

@Composable
fun Comments(thread: String, title: String, subtitle: String, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Comment>?>(null) }
    var error by remember { mutableStateOf("") }
    var uid by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var replying by remember { mutableStateOf<Comment?>(null) }
    var sending by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var limit by remember { mutableIntStateOf(20) }
    LaunchedEffect(reload, limit) {
        runCatching { uid = Repo.uid(ctx); list = Repo.comments(ctx, thread, limit); error = "" }
            .onFailure { error = "Não foi possível carregar os comentários (${it.message})." }
    }
    fun act(block: suspend () -> Unit) {
        scope.launch {
            runCatching { block(); error = "" }.onFailure { error = "Não deu certo (${it.message})." }
            reload++
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(BG).imePadding()) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(IBack, size = 44, bg = Color.Transparent, onClick = close)
                Column(Modifier.padding(start = 10.dp)) {
                    Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (subtitle.isNotEmpty()) Text(subtitle, color = GRAY, fontSize = 13.sp, maxLines = 1)
                }
            }
            if (error.isNotEmpty()) Text(error, color = accent, fontSize = 13.sp, modifier = Modifier.padding(16.dp).clickable { reload++ })
            val all = list
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (all == null) {
                    if (error.isEmpty()) CircularProgressIndicator(color = accent, modifier = Modifier.align(Alignment.Center))
                } else if (all.isEmpty()) Text("Seja o primeiro a comentar.", color = GRAY, modifier = Modifier.align(Alignment.Center))
                else {
                    val ids = all.map { it.id }.toSet()
                    val replies = all.filter { it.parent in ids }.sortedBy { it.at }.groupBy { it.parent }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(all.filter { it.parent !in ids }, key = { it.id }) { c ->
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                for (x in listOf(c) + replies[c.id].orEmpty()) {
                                    val reply = x.id != c.id
                                    Row(
                                        Modifier.padding(start = if (reply) 52.dp else 0.dp, top = if (reply) 8.dp else 0.dp).fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp)).background(if (reply) S1 else Color.Transparent)
                                            .padding(if (reply) 10.dp else 0.dp)
                                    ) {
                                        Box(Modifier.size(if (reply) 28.dp else 42.dp).clip(CircleShape).background(S3), Alignment.Center) {
                                            Text(x.name.take(1).uppercase(), color = GRAY, fontSize = 13.sp)
                                            if (x.avatar.isNotEmpty()) Picture(x.avatar, Modifier.fillMaxSize())
                                        }
                                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                            Text(x.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            if (GIF.matches(x.text)) AsyncImage(x.text, "GIF", Modifier.padding(top = 4.dp).fillMaxWidth(0.85f).heightIn(min = 90.dp).clip(RoundedCornerShape(10.dp)))
                                            else Text(x.text, color = Color(0xFFDDDDDD), fontSize = 14.sp)
                                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                val liked = uid in x.likedBy
                                                Row(Modifier.clickable { act { Repo.like(ctx, thread, x.id, !liked) } }.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(if (liked) IHeartFull else IHeart, "Curtir", tint = if (liked) accent else GRAY, modifier = Modifier.size(18.dp))
                                                    Text(" ${x.likes}", color = GRAY, fontSize = 12.sp)
                                                }
                                                Text("Responder", color = GRAY, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { replying = c }.padding(end = 16.dp))
                                                if (x.uid == uid) Text("Excluir", color = GRAY, fontSize = 12.sp, modifier = Modifier.clickable { act { Repo.deleteComment(ctx, thread, x.id) } }.padding(end = 16.dp))
                                                Text(ago(x.at), color = Color(0xFF777777), fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (all.size >= limit) item("mais") {
                            Text("Ver comentários mais antigos", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { limit += 20 }.padding(16.dp))
                        }
                    }
                }
            }
            replying?.let { r -> Text("Respondendo ${r.name}  ✕", color = GRAY, fontSize = 12.sp, modifier = Modifier.clickable { replying = null }.padding(horizontal = 20.dp, vertical = 4.dp)) }
            Row(
                Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(S2)
                    .border(1.dp, S3, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (text.isEmpty()) Text("Adicione um comentário…", color = GRAY, fontSize = 14.sp)
                    BasicTextField(text, { text = it.take(500) }, maxLines = 4, textStyle = TextStyle(Color.White, 14.sp, fontFamily = FONT), cursorBrush = SolidColor(accent), modifier = Modifier.fillMaxWidth())
                }
                Text("Enviar", color = if (text.isBlank() || sending) GRAY else accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp).clickable(enabled = text.isNotBlank() && !sending) {
                    sending = true
                    act {
                        try {
                            val me = if (Store.me.id == GUEST.id) Store.guest() else Store.me
                            Repo.comment(ctx, thread, text.trim(), me.name, me.avatar, replying?.id.orEmpty())
                            text = ""; replying = null
                        } finally { sending = false }
                    }
                })
            }
        }
    }
}
